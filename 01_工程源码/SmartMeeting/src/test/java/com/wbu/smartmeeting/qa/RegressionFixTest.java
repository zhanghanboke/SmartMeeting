package com.wbu.smartmeeting.qa;

import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.dao.MeetingDao;
import com.wbu.smartmeeting.dao.MinutesDao;
import com.wbu.smartmeeting.dao.impl.JdbcMinutesDao;
import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.Minutes;
import com.wbu.smartmeeting.model.RechargeOrder;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.dto.RegisterRequest;
import com.wbu.smartmeeting.model.enums.EventType;
import com.wbu.smartmeeting.model.enums.MeetingStatus;
import com.wbu.smartmeeting.model.enums.MemberType;
import com.wbu.smartmeeting.model.enums.MinutesStatus;
import com.wbu.smartmeeting.model.enums.RecordingStatus;
import com.wbu.smartmeeting.service.MeetingService;
import com.wbu.smartmeeting.service.RechargeService;
import com.wbu.smartmeeting.service.UserService;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.DateUtil;
import com.wbu.smartmeeting.util.DbUtil;
import com.wbu.smartmeeting.util.ErrorCode;
import com.wbu.smartmeeting.util.FileUtil;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 代码审查缺陷修复的回归测试（真实连库 smart_meeting_pro，随机后缀账号，结束清理自己造的行）。
 *
 * <p>覆盖：M1 会议 start/end 并发（CAS 只允许一个成功）、H1 启动补生成清单（listEndedSavedWithoutMinutes）、
 * L3 建会撞号走 insertIfAbsent 自愈、L4 updateProfile 大小写自改名不误报 + 原子更新。</p>
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RegressionFixTest {

    private static final int THREADS = 4;

    private static UserService userService;
    private static RechargeService rechargeService;
    private static MeetingService meetingService;
    private static MeetingDao meetingDao;
    private static MinutesDao minutesDao;

    private static String hostName;
    private static String profileName;
    private static long hostId;
    private static long profileId;

    private static final List<String> createdMeetingNos = new ArrayList<>();

    @BeforeAll
    static void beforeAll() {
        assertTrue(AppContext.init(), "数据库不可用：请确认 MySQL 已启动、config.local.properties 中 db.password 正确");
        AppContext ctx = AppContext.getInstance();
        userService = ctx.getUserService();
        rechargeService = ctx.getRechargeService();
        meetingService = ctx.getMeetingService();
        meetingDao = ctx.getMeetingDao();
        minutesDao = ctx.getMinutesDao();

        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        hostName = "rq" + suffix + "h";
        profileName = "Rq" + suffix + "p"; // 首字母大写，供 L4「仅改大小写」用例

        User host = userService.register(new RegisterRequest(hostName, "Demo1234", "Demo1234", "13811110001"));
        hostId = host.getId();
        RechargeOrder order = rechargeService.recharge(hostId, MemberType.MONTH, "ALIPAY_SIM");
        assertNotNull(order.getOrderNo());

        User profileUser = userService.register(new RegisterRequest(profileName, "Demo1234", "Demo1234", "13811110002"));
        profileId = profileUser.getId();
        assertEquals(profileName, profileUser.getMemberName());
    }

    @AfterAll
    static void afterAll() {
        cleanup();
    }

    // ------------------------------------------------------------------ H1 + L3

    @Test
    @Order(1)
    @DisplayName("L3 createMeeting：正常生成 9 位会议号且只落 1 行（唯一键自愈不影响正常路径）")
    void createMeetingStillWorks() {
        long before = countMeetingsByHost(hostId);
        Meeting m = meetingService.createMeeting("回归·建会正常路径", hostId);
        createdMeetingNos.add(m.getMeetingNo());

        assertTrue(m.getMeetingNo().matches("^[1-9]\\d{8}$"), "会议号应 9 位纯数字且首位非 0：" + m.getMeetingNo());
        assertEquals(MeetingStatus.SCHEDULED, m.getStatus());
        assertNotNull(m.getId());
        assertEquals(before + 1, countMeetingsByHost(hostId), "应只新增 1 行 t_meeting");
        assertEquals(1, countMeetingRowsByNo(m.getMeetingNo()), "会议号唯一");
        assertEquals("回归·建会正常路径", meetingService.findByNo(m.getMeetingNo()).getTitle());
    }

    @Test
    @Order(2)
    @DisplayName("M1 并发 start/end：4 线程同时 start 只有 1 个成功；4 线程同时 end 只有 1 个成功")
    void concurrentStartAndEnd() throws Exception {
        Meeting m = meetingService.createMeeting("回归·并发开始结束", hostId);
        String no = m.getMeetingNo();
        createdMeetingNos.add(no);

        // ---- 并发 start ----
        AtomicInteger startSuccess = new AtomicInteger();
        List<Throwable> startFailures = runConcurrently(THREADS, () -> {
            meetingService.start(no, hostId);
            startSuccess.incrementAndGet();
        });
        assertEquals(1, startSuccess.get(), "并发 start 只允许 1 个成功，失败数=" + startFailures.size());
        assertEquals(THREADS - 1, startFailures.size());
        for (Throwable t : startFailures) {
            BusinessException be = assertInstanceOf(BusinessException.class, t, "失败应是业务异常：" + t);
            assertEquals(ErrorCode.MEETING_STATE_INVALID, be.getErrorCode(), "失败码应为 MEETING_STATE_INVALID：" + be.getMessage());
            assertTrue(be.getMessage().contains("会议已在进行中") || be.getMessage().contains("会议状态已变化"),
                    "并发失败的提示应可读：" + be.getMessage());
        }
        Meeting afterStart = meetingService.findByNo(no);
        assertEquals(MeetingStatus.ONGOING, afterStart.getStatus());
        assertNotNull(afterStart.getActualStartTime(), "应写入实际开始时间");
        assertEquals(1, countEvents(no, EventType.START), "START 事件只应记 1 条（不重复记）");

        // ---- 并发 end ----
        AtomicInteger endSuccess = new AtomicInteger();
        List<Throwable> endFailures = runConcurrently(THREADS, () -> {
            meetingService.end(no, hostId);
            endSuccess.incrementAndGet();
        });
        assertEquals(1, endSuccess.get(), "并发 end 只允许 1 个成功，失败数=" + endFailures.size());
        assertEquals(THREADS - 1, endFailures.size());
        for (Throwable t : endFailures) {
            BusinessException be = assertInstanceOf(BusinessException.class, t, "失败应是业务异常：" + t);
            assertEquals(ErrorCode.MEETING_STATE_INVALID, be.getErrorCode(), "失败码应为 MEETING_STATE_INVALID：" + be.getMessage());
            assertTrue(be.getMessage().contains("会议已结束") || be.getMessage().contains("会议状态已变化"),
                    "并发失败的提示应可读：" + be.getMessage());
        }
        Meeting afterEnd = meetingService.findByNo(no);
        assertEquals(MeetingStatus.ENDED, afterEnd.getStatus());
        assertNotNull(afterEnd.getActualEndTime());
        assertNotNull(afterEnd.getDurationSec());
        assertTrue(afterEnd.getDurationSec() >= 0, "duration_sec 应 >= 0，实际 " + afterEnd.getDurationSec());
        assertEquals(1, countEvents(no, EventType.END), "END 事件只应记 1 条（不重复记）");

        // 并发之后状态机仍然自洽：已结束的会议不能再 start
        BusinessException again = assertThrows(BusinessException.class, () -> meetingService.start(no, hostId));
        assertEquals(ErrorCode.MEETING_STATE_INVALID, again.getErrorCode());
        assertEquals("该会议已结束，无法开始", again.getMessage());
    }

    @Test
    @Order(3)
    @DisplayName("H1 listEndedSavedWithoutMinutes：ENDED+SAVED 且 t_minutes 无行才返回；有 PENDING 行或录制 FAILED 都不返回")
    void listEndedSavedWithoutMinutes() {
        // (1) ENDED + SAVED + 无纪要行 -> 应被列出
        Meeting m1 = meetingService.createMeeting("回归·补生成候选", hostId);
        String no1 = m1.getMeetingNo();
        createdMeetingNos.add(no1);
        meetingService.start(no1, hostId);
        meetingService.markRecording(no1, RecordingStatus.SAVED, "recordings/meeting_" + no1 + ".mp4", 60000L, 5);
        meetingService.end(no1, hostId);
        assertTrue(meetingService.listEndedSavedWithoutMinutes().contains(no1),
                "ENDED + SAVED + 无纪要行：应进入启动补生成清单");

        // (2) 手工插一条 PENDING 纪要行（模拟已尝试生成过）-> 不再列出
        Minutes pending = new Minutes();
        pending.setMeetingId(m1.getId());
        pending.setMeetingNo(no1);
        pending.setTitle(m1.getTitle());
        pending.setStatus(MinutesStatus.PENDING);
        pending.setRetryCount(0);
        pending.setCreateTime(DateUtil.now());
        pending.setUpdateTime(DateUtil.now());
        long minutesId = minutesDao.upsert(pending);
        assertTrue(minutesId > 0);
        assertFalse(meetingService.listEndedSavedWithoutMinutes().contains(no1),
                "t_minutes 已有该 meeting_no 的记录（PENDING）就不应再列入补生成，避免重复生成");

        // (3) FAILED 行同理不列入（走 retry）
        Minutes failed = minutesDao.findByMeetingNo(no1);
        failed.setStatus(MinutesStatus.FAILED);
        failed.setErrorMsg("录制文件不可用，无法转写");
        minutesDao.upsert(failed);
        assertFalse(meetingService.listEndedSavedWithoutMinutes().contains(no1), "FAILED 的会议走 retry，不列入补生成");

        // (4) 录制状态为 FAILED 的已结束会议不列入
        Meeting m2 = meetingService.createMeeting("回归·录制失败不补生成", hostId);
        String no2 = m2.getMeetingNo();
        createdMeetingNos.add(no2);
        meetingService.start(no2, hostId);
        meetingService.markRecording(no2, RecordingStatus.FAILED, "recordings/meeting_" + no2 + ".mp4", 0, -1);
        meetingService.end(no2, hostId);
        assertFalse(meetingService.listEndedSavedWithoutMinutes().contains(no2), "录制 FAILED 的会议不应列入补生成");

        // (5) 仍在进行中的会议不列入
        Meeting m3 = meetingService.createMeeting("回归·进行中不补生成", hostId);
        String no3 = m3.getMeetingNo();
        createdMeetingNos.add(no3);
        meetingService.start(no3, hostId);
        meetingService.markRecording(no3, RecordingStatus.SAVED, "recordings/meeting_" + no3 + ".mp4", 60000L, 5);
        assertFalse(meetingService.listEndedSavedWithoutMinutes().contains(no3), "ONGOING 的会议不应列入补生成");
        meetingService.end(no3, hostId);
        assertTrue(meetingService.listEndedSavedWithoutMinutes().contains(no3), "结束后应列入补生成");
    }

    // ------------------------------------------------------------------ L4

    @Test
    @Order(4)
    @DisplayName("L4 updateProfile：仅改大小写不误报重复；改成别人的名字报 DUPLICATE；联系方式同步原子生效")
    void updateProfileCaseAndUniqueness() {
        String lower = profileName.toLowerCase();
        // (1) 仅改大小写（MySQL ci 排序规则下按新名查重会查到自己）-> 必须成功
        User updated = userService.updateProfile(profileId, lower, "13811110002");
        assertEquals(lower, updated.getMemberName());
        assertEquals(lower, userDaoFind(profileId).getMemberName(), "库里应是新的大小写写法");

        // (2) 改回原大小写 -> 同样成功（大小写互换两次都不算重复）
        User back = userService.updateProfile(profileId, profileName, "13811110002");
        assertEquals(profileName, back.getMemberName());
        assertEquals(profileName, userDaoFind(profileId).getMemberName());

        // (3) 改成种子账号的名字 -> 重复（大小写不敏感：vip001 / DEMO01 都要拦住）
        for (String taken : new String[]{"vip001", "DEMO01"}) {
            BusinessException dup = assertThrows(BusinessException.class,
                    () -> userService.updateProfile(profileId, taken, "13811110002"), "应拦住：" + taken);
            assertEquals(ErrorCode.DUPLICATE_MEMBER_NAME, dup.getErrorCode());
            assertEquals("该会员名称已被注册，请更换", dup.getMessage());
        }
        assertEquals(profileName, userDaoFind(profileId).getMemberName(), "被拒绝后库里的名称不应变化");

        // (4) 改名 + 改联系方式一起提交 -> 单条 SQL 都生效
        String renamed = "rq" + System.nanoTime() % 1_000_000L + "z";
        User both = userService.updateProfile(profileId, renamed, "13911110003");
        assertEquals(renamed, both.getMemberName());
        assertEquals("13911110003", both.getContact());
        User inDb = userDaoFind(profileId);
        assertEquals(renamed, inDb.getMemberName());
        assertEquals("13911110003", inDb.getContact());
        profileName = renamed;

        // (5) 改名重复时联系方式也不应被改掉（原子性：被拒后两列都没变）
        BusinessException dup2 = assertThrows(BusinessException.class,
                () -> userService.updateProfile(profileId, "demo01", "13700000000"));
        assertEquals(ErrorCode.DUPLICATE_MEMBER_NAME, dup2.getErrorCode());
        User unchanged = userDaoFind(profileId);
        assertEquals(renamed, unchanged.getMemberName());
        assertEquals("13911110003", unchanged.getContact(), "唯一键冲突时联系方式不应被半更新");

        // (6) 格式校验仍生效
        assertEquals("会员名称为 4~20 位，需以字母开头，仅含字母、数字、下划线", assertThrows(BusinessException.class,
                () -> userService.updateProfile(profileId, "3bad", "13911110003")).getMessage());
        assertEquals("请输入正确的 11 位手机号", assertThrows(BusinessException.class,
                () -> userService.updateProfile(profileId, profileName, "139")).getMessage());
    }

    // ------------------------------------------------------------------ 辅助

    /** 并发执行同一动作：全部线程在 barrier 上对齐后同时开跑，返回各自捕获的 Throwable（成功为 null 不计入）。 */
    private static List<Throwable> runConcurrently(int threads, Runnable action) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CyclicBarrier barrier = new CyclicBarrier(threads);
        List<Future<Throwable>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    try {
                        barrier.await(5, TimeUnit.SECONDS);
                        action.run();
                        return null;
                    } catch (Throwable t) {
                        return t;
                    }
                }));
            }
            List<Throwable> failures = new ArrayList<>();
            for (Future<Throwable> f : futures) {
                Throwable t = f.get(60, TimeUnit.SECONDS);
                if (t != null) {
                    failures.add(t);
                }
            }
            return failures;
        } finally {
            pool.shutdownNow();
        }
    }

    private static User userDaoFind(long id) {
        User u = AppContext.getInstance().getUserDao().findById(id);
        assertNotNull(u, "用户应存在：id=" + id);
        return u;
    }

    private static long countMeetingsByHost(long hostUserId) {
        return queryLong("SELECT COUNT(*) FROM t_meeting WHERE host_user_id = ?", hostUserId);
    }

    private static long countMeetingRowsByNo(String meetingNo) {
        String sql = "SELECT COUNT(*) FROM t_meeting WHERE meeting_no = ?";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, meetingNo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long countEvents(String meetingNo, EventType type) {
        String sql = "SELECT COUNT(*) FROM t_meeting_event WHERE meeting_no = ? AND event_type = ?";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, meetingNo);
            ps.setString(2, type.name());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long queryLong(String sql, long param) {
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 清理本次造的数据（按 id 精确删除，不动种子账号）。 */
    private static void cleanup() {
        String ids = hostId + "," + profileId;
        try (Connection conn = DbUtil.getConnection()) {
            List<Long> meetingIds = new ArrayList<>();
            List<String> meetingNos = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, meeting_no FROM t_meeting WHERE host_user_id IN (" + ids + ")")) {
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        meetingIds.add(rs.getLong(1));
                        meetingNos.add(rs.getString(2));
                    }
                }
            }
            try (Statement st = conn.createStatement()) {
                if (!meetingIds.isEmpty()) {
                    String mids = meetingIds.stream().map(String::valueOf).collect(Collectors.joining(","));
                    st.executeUpdate("DELETE FROM t_meeting_event WHERE meeting_id IN (" + mids + ")");
                    st.executeUpdate("DELETE FROM t_minutes WHERE meeting_id IN (" + mids + ")");
                    st.executeUpdate("DELETE FROM t_meeting_member WHERE meeting_id IN (" + mids + ")");
                    st.executeUpdate("DELETE FROM t_meeting WHERE id IN (" + mids + ")");
                }
                st.executeUpdate("DELETE FROM t_meeting_member WHERE user_id IN (" + ids + ")");
                st.executeUpdate("DELETE FROM t_recharge_order WHERE user_id IN (" + ids + ")");
                st.executeUpdate("DELETE FROM t_user WHERE id IN (" + ids + ")");
            }
            for (String no : meetingNos) {
                FileUtil.deleteQuietly(FileUtil.resolveSafe("minutes/meeting_" + no + ".txt"));
                FileUtil.deleteQuietly(FileUtil.resolveSafe("recordings/meeting_" + no + ".mp4"));
            }
        } catch (Exception e) {
            System.err.println("[RegressionFixTest] 清理测试数据失败：" + e);
        }
    }
}
