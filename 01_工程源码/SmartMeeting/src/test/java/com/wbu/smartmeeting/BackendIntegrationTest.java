package com.wbu.smartmeeting;

import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.dao.MeetingEventDao;
import com.wbu.smartmeeting.dao.MinutesDao;
import com.wbu.smartmeeting.dao.UserDao;
import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.MeetingEvent;
import com.wbu.smartmeeting.model.MeetingMember;
import com.wbu.smartmeeting.model.Minutes;
import com.wbu.smartmeeting.model.RechargeOrder;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.dto.LoginResult;
import com.wbu.smartmeeting.model.dto.RegisterRequest;
import com.wbu.smartmeeting.model.enums.EventType;
import com.wbu.smartmeeting.model.enums.MeetingRole;
import com.wbu.smartmeeting.model.enums.MeetingStatus;
import com.wbu.smartmeeting.model.enums.MemberType;
import com.wbu.smartmeeting.model.enums.MinutesStatus;
import com.wbu.smartmeeting.model.enums.RecordingStatus;
import com.wbu.smartmeeting.model.enums.UserType;
import com.wbu.smartmeeting.service.MeetingService;
import com.wbu.smartmeeting.service.MinutesService;
import com.wbu.smartmeeting.service.RechargeService;
import com.wbu.smartmeeting.service.UserService;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.DateUtil;
import com.wbu.smartmeeting.util.DbUtil;
import com.wbu.smartmeeting.util.ErrorCode;
import com.wbu.smartmeeting.util.FileUtil;
import com.wbu.smartmeeting.util.IdGenerator;
import com.wbu.smartmeeting.util.PasswordUtil;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 后端真实连库集成测试（MySQL 9 · {@code smart_meeting_pro}）。
 *
 * <p>覆盖主链路：注册 -> 重名拦截 -> 登录（含统一失败文案）-> 充月会员（首次起算）->
 * 再充季度（未到期顺延 90 天、start 不变）-> 到期后充年会员（重新起算 120 天）->
 * 到期登录降级回写 NORMAL -> 建会（9 位会议号）-> 普通用户加入（幂等）-> 非会员建会被拒 ->
 * start/end 状态流转与越权拦截 -> listByUser -> 录制回写 -> 纪要查询（成员隔离 + 多词 AND + 转义）->
 * 启动兜底 recoverAbnormalMeetings。</p>
 *
 * <p>数据隔离：全部用带随机后缀的新账号；结束后按 id 清理本次造的数据（含生成的文件）。
 * 不触碰其它库，也不改种子账号（仅读取校验其哈希口径）。</p>
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class BackendIntegrationTest {

    // ---- 被测服务 ----
    private static UserService userService;
    private static RechargeService rechargeService;
    private static MeetingService meetingService;
    private static MinutesService minutesService;
    private static UserDao userDao;
    private static MinutesDao minutesDao;
    private static MeetingEventDao eventDao;

    // ---- 测试数据 ----
    private static String hostName;
    private static String memberName;
    private static String outsiderName;
    private static long hostId;
    private static long memberId;
    private static long outsiderId;
    private static String meetingNo;
    private static String abnormalMeetingNo;
    private static String savedRecordingMeetingNo;
    private static long minutesId;

    private static final List<String> createdMeetingNos = new ArrayList<>();

    @BeforeAll
    static void beforeAll() {
        boolean dbOk = AppContext.init();
        assertTrue(dbOk, "数据库不可用：请确认 MySQL 已启动、config.local.properties 中 db.password 正确、"
                + "并已执行 sql/init_smart_meeting_pro.sql");

        AppContext ctx = AppContext.getInstance();
        userService = ctx.getUserService();
        rechargeService = ctx.getRechargeService();
        meetingService = ctx.getMeetingService();
        minutesService = ctx.getMinutesService();
        userDao = ctx.getUserDao();
        minutesDao = ctx.getMinutesDao();
        eventDao = ctx.getMeetingEventDao();

        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        hostName = "it" + suffix + "h";
        memberName = "it" + suffix + "m";
        outsiderName = "it" + suffix + "o";
        assertTrue(hostName.length() <= 20 && hostName.matches("^[A-Za-z][A-Za-z0-9_]{3,19}$"), hostName);
    }

    @AfterAll
    static void afterAll() {
        cleanup();
        AppContext.getInstance().shutdown();
    }

    // ------------------------------------------------------------------ 1. 注册 / 登录

    @Test
    @Order(1)
    @DisplayName("1 注册：新账号入库为 NORMAL、会员时间为 NULL；重名与格式被拦截")
    void registerAndValidation() {
        User host = userService.register(new RegisterRequest(hostName, "Demo1234", "Demo1234", "13800000001"));
        assertNotNull(host.getId(), "应回填自增主键");
        assertEquals(UserType.NORMAL, host.getUserType());
        assertNull(host.getMemberStartTime(), "普通用户会员开始时间应为 NULL");
        assertNull(host.getMemberEndTime(), "普通用户会员结束时间应为 NULL");
        assertNotNull(host.getCreateTime(), "创建时间应写入");
        assertNull(host.getLastLoginTime(), "未登录时最后登录时间应为 NULL");
        hostId = host.getId();

        // 重名
        BusinessException dup = assertThrows(BusinessException.class,
                () -> userService.register(new RegisterRequest(hostName, "Demo1234", "Demo1234", "13800000002")));
        assertEquals(ErrorCode.DUPLICATE_MEMBER_NAME, dup.getErrorCode());
        assertEquals("该会员名称已被注册，请更换", dup.getMessage());

        // 格式
        BusinessException badPwd = assertThrows(BusinessException.class,
                () -> userService.register(new RegisterRequest("okname01", "abc", "abc", "13800000002")));
        assertEquals("密码为 8~20 位，需同时包含字母和数字", badPwd.getMessage());
        BusinessException mismatch = assertThrows(BusinessException.class,
                () -> userService.register(new RegisterRequest("okname01", "Demo1234", "Demo1235", "13800000002")));
        assertEquals("两次输入的密码不一致", mismatch.getMessage());
        BusinessException badContact = assertThrows(BusinessException.class,
                () -> userService.register(new RegisterRequest("okname01", "Demo1234", "Demo1234", "1380000")));
        assertEquals("请输入正确的 11 位手机号", badContact.getMessage());

        // 另外两个测试账号：普通参会人 / 非成员
        User member = userService.register(new RegisterRequest(memberName, "Demo1234", "Demo1234", "13800000003"));
        User outsider = userService.register(new RegisterRequest(outsiderName, "Demo1234", "Demo1234", "13800000004"));
        memberId = member.getId();
        outsiderId = outsider.getId();
        assertTrue(memberId > 0 && outsiderId > 0);

        // 库中确实落库，且哈希/盐可被 Java 侧校验（与建库脚本 SHA2 口径一致）
        User inDb = userDao.findById(hostId);
        assertEquals(hostName, inDb.getMemberName());
        assertEquals(64, inDb.getPasswordHash().length());
        assertEquals(32, inDb.getSalt().length());
        assertTrue(PasswordUtil.verify("Demo1234", inDb.getSalt(), inDb.getPasswordHash()));
        assertFalse(inDb.isVipType());
    }

    @Test
    @Order(2)
    @DisplayName("2 登录：成功写 last_login_time；账号不存在与密码错误统一「账号或密码错误」")
    void login() {
        LoginResult result = userService.login(hostName, "Demo1234");
        assertFalse(result.expired());
        assertEquals(UserType.NORMAL, result.user().getUserType());
        assertEquals("普通用户（可加入会议，创建会议需开通会员）", result.message());
        assertNotNull(result.user().getLastLoginTime());
        assertNotNull(userDao.findById(hostId).getLastLoginTime(), "最后登录时间应写库");

        BusinessException wrongPwd = assertThrows(BusinessException.class, () -> userService.login(hostName, "Wrong1234"));
        assertEquals(ErrorCode.AUTH_FAILED, wrongPwd.getErrorCode());
        assertEquals("账号或密码错误", wrongPwd.getMessage());

        BusinessException noSuchUser = assertThrows(BusinessException.class,
                () -> userService.login("nouser_" + hostName, "Demo1234"));
        assertEquals(ErrorCode.AUTH_FAILED, noSuchUser.getErrorCode());
        assertEquals("账号或密码错误", noSuchUser.getMessage(), "账号不存在与密码错误必须同一文案（防枚举）");

        BusinessException empty = assertThrows(BusinessException.class, () -> userService.login("", ""));
        assertEquals("请输入会员名称和密码", empty.getMessage());

        // 种子账号（SQL 用 SHA2(CONCAT(salt, 明文), 256) 生成）必须能被 Java 侧校验通过 —— 跨语言口径一致性验证
        User demo = userDao.findByMemberName("demo01");
        assertNotNull(demo, "种子账号 demo01 应存在（sql/init_smart_meeting_pro.sql）");
        assertTrue(PasswordUtil.verify("Demo1234", demo.getSalt(), demo.getPasswordHash()),
                "建库脚本生成的哈希必须与 PasswordUtil 一致");
    }

    // ------------------------------------------------------------------ 3. 充值

    @Test
    @Order(3)
    @DisplayName("3 充值：首次起算 30 天 -> 未到期顺延 90 天 -> 到期重算 120 天 -> 到期登录降级")
    void recharge() throws Exception {
        // (1) 首次开通：start = payTime, end = payTime + 30 天
        RechargeOrder o1 = rechargeService.recharge(hostId, MemberType.MONTH, "ALIPAY_SIM");
        assertEquals("PAID", o1.getPayStatus());
        assertEquals("ALIPAY_SIM", o1.getPayMethod());
        assertEquals("月会员", o1.getMemberTypeName());
        assertEquals(30, o1.getDurationDays());
        assertEquals(new BigDecimal("30.00"), o1.getAmount());
        assertTrue(IdGenerator.isOrderNo(o1.getOrderNo()), "订单号必须是 SM+18 位数字：" + o1.getOrderNo());
        assertNull(o1.getBeforeEndTime(), "首次开通前无到期时间");
        assertEquals(o1.getPayTime(), o1.getAfterStartTime());
        assertEquals(o1.getPayTime().plusDays(30), o1.getAfterEndTime());
        assertEquals(o1.getCreateTime(), o1.getPayTime());

        User afterO1 = userDao.findById(hostId);
        assertEquals(UserType.VIP, afterO1.getUserType());
        assertEquals(o1.getAfterStartTime(), afterO1.getMemberStartTime());
        assertEquals(o1.getAfterEndTime(), afterO1.getMemberEndTime());
        assertTrue(userService.isValidMember(afterO1));

        // (2) 未到期续费（季度）：顺延 90 天，start 不变
        RechargeOrder o2 = rechargeService.recharge(hostId, MemberType.QUARTER, "WECHAT_SIM");
        assertEquals("季度会员", o2.getMemberTypeName());
        assertEquals(90, o2.getDurationDays());
        assertEquals(new BigDecimal("68.00"), o2.getAmount());
        assertEquals("WECHAT_SIM", o2.getPayMethod());
        assertEquals(o1.getAfterEndTime(), o2.getBeforeEndTime(), "before_end_time 应为充值前的到期时间");
        assertEquals(o1.getAfterStartTime(), o2.getAfterStartTime(), "未到期续费：开始时间不变");
        assertEquals(o1.getAfterEndTime().plusDays(90), o2.getAfterEndTime(), "未到期续费：到期时间顺延 90 天");
        User afterO2 = userDao.findById(hostId);
        assertEquals(o2.getAfterStartTime(), afterO2.getMemberStartTime());
        assertEquals(o2.getAfterEndTime(), afterO2.getMemberEndTime());

        // (3) 已到期（手工把 end 改到昨天）：重新起算 start = payTime, end = payTime + 120 天（年会员原文 120 天）
        LocalDateTime yesterday = DateUtil.now().minusDays(1);
        updateMemberEndTime(hostId, yesterday);
        RechargeOrder o3 = rechargeService.recharge(hostId, MemberType.YEAR, "ALIPAY_SIM");
        assertEquals("年会员", o3.getMemberTypeName());
        assertEquals(120, o3.getDurationDays());
        assertEquals(new BigDecimal("198.00"), o3.getAmount());
        assertEquals(yesterday, o3.getBeforeEndTime());
        assertEquals(o3.getPayTime(), o3.getAfterStartTime(), "已到期：开始时间 = 支付时间");
        assertEquals(o3.getPayTime().plusDays(120), o3.getAfterEndTime(), "已到期：到期时间 = 支付时间 + 120 天");
        User afterO3 = userDao.findById(hostId);
        assertEquals(o3.getAfterStartTime(), afterO3.getMemberStartTime());
        assertEquals(o3.getAfterEndTime(), afterO3.getMemberEndTime());

        // (4) 到期登录：允许登录但回写 user_type=NORMAL，返回到期提示
        updateMemberEndTime(hostId, yesterday);
        LoginResult expiredLogin = userService.login(hostName, "Demo1234");
        assertTrue(expiredLogin.expired(), "会员已到期时 expired 应为 true");
        assertEquals(UserType.NORMAL, expiredLogin.user().getUserType(), "到期应降级为普通用户");
        assertEquals("您的会员已于 " + DateUtil.format(yesterday) + " 到期，续费后可创建会议", expiredLogin.message());
        User downgraded = userDao.findById(hostId);
        assertEquals(UserType.NORMAL, downgraded.getUserType(), "到期降级应回写数据库");
        assertEquals(yesterday, downgraded.getMemberEndTime(), "降级后会员起止时间保留原值");
        assertFalse(userService.isValidMember(downgraded));

        // (5) 再次充值（已过期的普通用户）：重新起算，恢复 VIP
        RechargeOrder o4 = rechargeService.recharge(hostId, MemberType.MONTH, "WECHAT_SIM");
        assertEquals(yesterday, o4.getBeforeEndTime());
        assertEquals(o4.getPayTime(), o4.getAfterStartTime());
        assertEquals(o4.getPayTime().plusDays(30), o4.getAfterEndTime());
        User restored = userDao.findById(hostId);
        assertEquals(UserType.VIP, restored.getUserType());
        assertTrue(userService.isValidMember(restored));

        // 订单列表：按支付时间倒序，共 4 笔
        List<RechargeOrder> orders = rechargeService.listOrders(hostId);
        assertEquals(4, orders.size(), "应有 4 笔充值订单");
        assertEquals(o4.getOrderNo(), orders.get(0).getOrderNo(), "最新订单应排在最前");
        assertEquals(4, orders.stream().map(RechargeOrder::getOrderNo).distinct().count(), "订单号不得重复");
        assertEquals(2, rechargeService.listRecentOrders(hostId, 2).size(), "最近 N 条应受 limit 限制");
    }

    // ------------------------------------------------------------------ 4. 会议

    @Test
    @Order(4)
    @DisplayName("4 会议：非会员被拒、建会 9 位号、普通用户幂等加入、越权与状态机拦截、listByUser")
    void meetingFlow() {
        // 非会员不能创建会议
        BusinessException notMember = assertThrows(BusinessException.class,
                () -> meetingService.createMeeting("非会员不该建成的会议", outsiderId));
        assertEquals(ErrorCode.MEMBER_REQUIRED, notMember.getErrorCode());
        assertEquals("该功能仅会员可用，是否前往充值？", notMember.getMessage());

        // 主题校验
        BusinessException badTitle = assertThrows(BusinessException.class,
                () -> meetingService.createMeeting("   ", hostId));
        assertEquals(ErrorCode.INVALID_PARAM, badTitle.getErrorCode());
        assertEquals("请填写 1~50 个字符的会议主题", badTitle.getMessage());
        BusinessException longTitle = assertThrows(BusinessException.class,
                () -> meetingService.createMeeting("会".repeat(51), hostId));
        assertEquals("请填写 1~50 个字符的会议主题", longTitle.getMessage());

        // 创建（主题去首尾空格）
        Meeting meeting = meetingService.createMeeting("  集成测试会议·项目评审  ", hostId);
        meetingNo = meeting.getMeetingNo();
        createdMeetingNos.add(meetingNo);
        assertTrue(meetingNo.matches(IdGenerator.MEETING_NO_REGEX), "会议号应为 9 位纯数字且首位非 0：" + meetingNo);
        assertEquals("集成测试会议·项目评审", meeting.getTitle());
        assertEquals(MeetingStatus.SCHEDULED, meeting.getStatus());
        assertEquals(hostId, meeting.getHostUserId());
        assertEquals(RecordingStatus.NONE, meeting.getRecordingStatus());
        assertEquals(0, meeting.getAbnormalFlag());
        assertNotNull(meeting.getCreateTime());
        assertEquals(meetingNo, meetingService.findByNo(meetingNo).getMeetingNo());

        // 成员：主持人已写入并置顶
        List<MeetingMember> members = meetingService.listMembers(meetingNo);
        assertEquals(1, members.size());
        assertEquals(MeetingRole.HOST, members.get(0).getRole());
        assertEquals(hostName, members.get(0).getMemberName(), "listMembers 应联表带出会员名称");
        assertNotNull(members.get(0).getJoinTime());

        // 普通用户可加入
        meetingService.joinByNo(meetingNo, memberId);
        members = meetingService.listMembers(meetingNo);
        assertEquals(2, members.size(), "普通用户应能加入会议");
        assertEquals(MeetingRole.HOST, members.get(0).getRole(), "主持人应置顶");
        MeetingMember participant = members.get(1);
        assertEquals(MeetingRole.PARTICIPANT, participant.getRole());
        assertEquals(memberName, participant.getMemberName());
        assertEquals(memberId, participant.getUserId());

        // 会话中离开再重新加入（清 leave_time，不新增行）
        meetingService.leave(meetingNo, memberId);
        assertEquals(2, meetingService.listMembers(meetingNo).size(), "离开不应删除成员行");
        meetingService.joinByNo(meetingNo, memberId);
        List<MeetingMember> again = meetingService.listMembers(meetingNo);
        assertEquals(2, again.size(), "重复加入必须幂等（不新增行）");
        assertNull(again.get(1).getLeaveTime(), "重复加入应清除离开时间");

        // 入参校验
        BusinessException badNo = assertThrows(BusinessException.class, () -> meetingService.joinByNo("12345", memberId));
        assertEquals("请输入 9 位数字会议号", badNo.getMessage());
        String missingNo = findFreeMeetingNo();
        BusinessException notFound = assertThrows(BusinessException.class, () -> meetingService.joinByNo(missingNo, memberId));
        assertEquals(ErrorCode.MEETING_NOT_FOUND, notFound.getErrorCode());
        assertEquals("会议号不存在，请检查后重试", notFound.getMessage());

        // 越权：非主持人不能 start / end
        BusinessException startForbidden = assertThrows(BusinessException.class,
                () -> meetingService.start(meetingNo, memberId));
        assertEquals(ErrorCode.FORBIDDEN, startForbidden.getErrorCode());
        assertEquals("仅会议主持人可执行该操作", startForbidden.getMessage());
        BusinessException endForbidden = assertThrows(BusinessException.class,
                () -> meetingService.end(meetingNo, memberId));
        assertEquals("仅会议主持人可执行该操作", endForbidden.getMessage());

        // 状态机：未开始不能结束
        BusinessException endBeforeStart = assertThrows(BusinessException.class,
                () -> meetingService.end(meetingNo, hostId));
        assertEquals(ErrorCode.MEETING_STATE_INVALID, endBeforeStart.getErrorCode());
        assertEquals("会议尚未开始，无法结束会议", endBeforeStart.getMessage());

        // start
        Meeting started = meetingService.start(meetingNo, hostId);
        assertEquals(MeetingStatus.ONGOING, started.getStatus());
        assertNotNull(started.getActualStartTime());
        assertEquals(MeetingStatus.ONGOING, meetingService.findByNo(meetingNo).getStatus());
        // 重复 start
        BusinessException startTwice = assertThrows(BusinessException.class, () -> meetingService.start(meetingNo, hostId));
        assertEquals(ErrorCode.MEETING_STATE_INVALID, startTwice.getErrorCode());
        assertEquals("会议已在进行中，无需重复开始", startTwice.getMessage());

        // end
        Meeting ended = meetingService.end(meetingNo, hostId);
        assertEquals(MeetingStatus.ENDED, ended.getStatus());
        assertNotNull(ended.getActualEndTime());
        assertNotNull(ended.getDurationSec());
        assertTrue(ended.getDurationSec() >= 0);
        assertEquals(MeetingStatus.ENDED, meetingService.findByNo(meetingNo).getStatus());
        // 重复 end / 已结束后 start / 已结束后加入
        BusinessException endTwice = assertThrows(BusinessException.class, () -> meetingService.end(meetingNo, hostId));
        assertEquals("会议已结束，无需重复结束", endTwice.getMessage());
        BusinessException startAfterEnd = assertThrows(BusinessException.class, () -> meetingService.start(meetingNo, hostId));
        assertEquals("该会议已结束，无法开始", startAfterEnd.getMessage());
        BusinessException joinAfterEnd = assertThrows(BusinessException.class,
                () -> meetingService.joinByNo(meetingNo, outsiderId));
        assertEquals(ErrorCode.MEETING_STATE_INVALID, joinAfterEnd.getErrorCode());
        assertEquals("该会议已结束，无法加入", joinAfterEnd.getMessage());

        // 事件证据链
        List<EventType> types = eventDao.listByMeeting(meeting.getId()).stream()
                .map(MeetingEvent::getEventType).collect(Collectors.toList());
        assertTrue(types.contains(EventType.CREATED), "应记 CREATED：" + types);
        assertTrue(types.contains(EventType.JOIN), "应记 JOIN：" + types);
        assertTrue(types.contains(EventType.LEAVE), "应记 LEAVE：" + types);
        assertTrue(types.contains(EventType.START), "应记 START：" + types);
        assertTrue(types.contains(EventType.END), "应记 END：" + types);

        // listByUser：我主持的 + 我参加的 + 无关用户看不到
        assertTrue(meetingService.listByUser(hostId).stream().anyMatch(m -> meetingNo.equals(m.getMeetingNo())),
                "主持人应能在“我的会议”看到该会议");
        assertTrue(meetingService.listByUser(memberId).stream().anyMatch(m -> meetingNo.equals(m.getMeetingNo())),
                "参会人应能在“我的会议”看到该会议");
        assertFalse(meetingService.listByUser(outsiderId).stream().anyMatch(m -> meetingNo.equals(m.getMeetingNo())),
                "非成员不应看到该会议");

        // 录制回写（null/负数表示不改该列）
        String relPath = "recordings/meeting_" + meetingNo + ".mp4";
        meetingService.markRecording(meetingNo, RecordingStatus.RECORDING, relPath, 0, -1);
        Meeting recording = meetingService.findByNo(meetingNo);
        assertEquals(RecordingStatus.RECORDING, recording.getRecordingStatus());
        assertEquals(relPath, recording.getRecordingPath());
        meetingService.markRecording(meetingNo, RecordingStatus.SAVED, relPath, 123456L, 42);
        Meeting saved = meetingService.findByNo(meetingNo);
        assertEquals(RecordingStatus.SAVED, saved.getRecordingStatus());
        assertEquals(123456L, saved.getRecordingSize());
        assertEquals(42, saved.getDurationSec());
        assertEquals(relPath, saved.getRecordingPath());
        assertTrue(eventDao.listByMeeting(meeting.getId()).stream()
                .anyMatch(e -> e.getEventType() == EventType.RECORD_STOP), "应记 RECORD_STOP");
    }

    // ------------------------------------------------------------------ 5. 纪要查询

    @Test
    @Order(5)
    @DisplayName("5 纪要：成员隔离 + 多词 AND + 转义 + 关键字校验 + 文件读取兜底")
    void minutesSearch() {
        Meeting meeting = meetingService.findByNo(meetingNo);
        LocalDateTime now = DateUtil.now();

        Minutes minutes = new Minutes();
        minutes.setMeetingId(meeting.getId());
        minutes.setMeetingNo(meetingNo);
        minutes.setTitle(meeting.getTitle());
        minutes.setContent("[00:00:03] 大家好，今天评审一下项目进度\n[00:01:12] 张涵说明会议模块的实现情况");
        minutes.setKeywords(hostName + "," + memberName + ",项目,评审,进度");
        minutes.setFilePath("minutes/meeting_" + meetingNo + ".txt");
        minutes.setWordCount(40);
        minutes.setTranscribeMs(1234);
        minutes.setModel("small");
        minutes.setStatus(MinutesStatus.DONE);
        minutes.setRetryCount(0);
        minutes.setCreateTime(now);
        minutes.setUpdateTime(now);
        minutesId = minutesDao.upsert(minutes);
        assertTrue(minutesId > 0, "upsert 应返回主键");
        assertNotNull(minutesDao.findByMeetingNo(meetingNo));

        // upsert 幂等（按 meeting_id 1:1）
        Minutes reload = minutesDao.findByMeetingNo(meetingNo);
        reload.setWordCount(41);
        minutesDao.upsert(reload);
        assertEquals(41, minutesDao.findByMeetingNo(meetingNo).getWordCount());
        assertEquals(1, countMinutesOfMeeting(meeting.getId()), "同一会议只允许一条纪要");

        // 主持人 / 参会人都能查到
        assertTrue(containsMeeting(minutesService.search(hostId, "评审"), meetingNo), "主持人应能查到");
        assertTrue(containsMeeting(minutesService.search(memberId, "评审"), meetingNo), "参会人应能查到");

        // 多词 AND（分散在不同列也可命中）
        assertTrue(containsMeeting(minutesService.search(hostId, "评审 进度"), meetingNo));
        assertTrue(containsMeeting(minutesService.search(hostId, "评审 " + memberName), meetingNo), "按参会人姓名应命中");
        assertFalse(containsMeeting(minutesService.search(hostId, "评审 不存在的关键词xyz"), meetingNo), "多词为 AND");

        // 数据隔离：非成员查不到（不提示存在）
        assertFalse(containsMeeting(minutesService.search(outsiderId, "评审"), meetingNo), "非成员不应查到该纪要");

        // 转义：% 与 _ 视为普通字符，不能变成通配符
        assertFalse(containsMeeting(minutesService.search(hostId, "%"), meetingNo), "% 不得作为通配符命中");
        assertFalse(containsMeeting(minutesService.search(hostId, "评审_进度"), meetingNo));
        assertFalse(containsMeeting(minutesService.search(hostId, "100%"), meetingNo));

        // 关键字校验固定文案
        assertEquals("请输入查询关键字", assertThrows(BusinessException.class,
                () -> minutesService.search(hostId, "   ")).getMessage());
        assertEquals("请输入查询关键字", assertThrows(BusinessException.class,
                () -> minutesService.search(hostId, null)).getMessage());
        assertEquals("关键字不能超过 30 个字符", assertThrows(BusinessException.class,
                () -> minutesService.search(hostId, "字".repeat(31))).getMessage());
        assertEquals("关键字最多 5 个", assertThrows(BusinessException.class,
                () -> minutesService.search(hostId, "a b c d e f")).getMessage());
        assertEquals(ErrorCode.INVALID_PARAM, assertThrows(BusinessException.class,
                () -> minutesService.search(hostId, "")).getErrorCode());

        // 重新生成权限：仅主持人；DONE 且 force=false 时拒绝覆盖
        assertEquals("仅会议主持人可执行该操作", assertThrows(BusinessException.class,
                () -> minutesService.retry(minutesId, memberId, true)).getMessage());
        BusinessException noForce = assertThrows(BusinessException.class,
                () -> minutesService.retry(minutesId, hostId, false));
        assertEquals(ErrorCode.INVALID_PARAM, noForce.getErrorCode());
        assertEquals("该纪要已完成，重新生成将覆盖已有内容，请确认后再试", noForce.getMessage());
        assertFalse(minutesService.isGenerating(meetingNo), "未提交任务时不应处于生成中");

        // 读纪要文件：先走文件，文件缺失时用库中 content 兜底
        String body = "智能会议纪要\n【转写全文】\n[00:00:03] 大家好";
        Path file = FileUtil.resolveSafe("minutes/meeting_" + meetingNo + ".txt");
        FileUtil.writeString(file, body);
        assertEquals(body, minutesService.readContentFile(minutesDao.findByMeetingNo(meetingNo)));
        assertTrue(FileUtil.deleteQuietly(file));
        assertTrue(minutesService.readContentFile(minutesDao.findByMeetingNo(meetingNo)).contains("今天评审一下项目进度"),
                "文件缺失时应以库中正文兜底");

        // 路径白名单：越界路径被拒
        Minutes evil = new Minutes();
        evil.setFilePath("../../Windows/win.ini");
        BusinessException io = assertThrows(BusinessException.class, () -> minutesService.readContentFile(evil));
        assertEquals(ErrorCode.IO_ERROR, io.getErrorCode());
    }

    // ------------------------------------------------------------------ 6. 启动兜底 + 个人中心

    @Test
    @Order(6)
    @DisplayName("6 启动兜底：遗留 ONGOING 会议被置 ENDED+abnormal_flag=1，录制文件可用则 SAVED 否则 FAILED")
    void recoverAbnormalMeetings() throws Exception {
        // (1) 无录制文件的异常中断会议
        Meeting m1 = meetingService.createMeeting("异常中断测试会议（无录制）", hostId);
        abnormalMeetingNo = m1.getMeetingNo();
        createdMeetingNos.add(abnormalMeetingNo);
        meetingService.start(abnormalMeetingNo, hostId);

        // (2) 有可用录制文件（> 50KB）的异常中断会议
        Meeting m2 = meetingService.createMeeting("异常中断测试会议（有录制）", hostId);
        savedRecordingMeetingNo = m2.getMeetingNo();
        createdMeetingNos.add(savedRecordingMeetingNo);
        meetingService.start(savedRecordingMeetingNo, hostId);
        String relPath = "recordings/meeting_" + savedRecordingMeetingNo + ".mp4";
        Path fakeMp4 = FileUtil.resolveSafe(relPath);
        Files.createDirectories(fakeMp4.getParent());
        byte[] payload = new byte[60 * 1024];
        for (int i = 0; i < payload.length; i++) {
            payload[i] = (byte) (i % 251);
        }
        Files.write(fakeMp4, payload);
        meetingService.markRecording(savedRecordingMeetingNo, RecordingStatus.RECORDING, relPath, 0, -1);

        int recovered = meetingService.recoverAbnormalMeetings();
        assertTrue(recovered >= 2, "应至少处理本次造的 2 场异常中断会议，实际 " + recovered);

        Meeting fixed1 = meetingService.findByNo(abnormalMeetingNo);
        assertEquals(MeetingStatus.ENDED, fixed1.getStatus());
        assertEquals(1, fixed1.getAbnormalFlag());
        assertTrue(fixed1.isAbnormal());
        assertNotNull(fixed1.getActualEndTime(), "应补写结束时间（= 启动兜底时刻）");
        assertEquals(RecordingStatus.FAILED, fixed1.getRecordingStatus(), "无录制文件应判为 FAILED");

        Meeting fixed2 = meetingService.findByNo(savedRecordingMeetingNo);
        assertEquals(MeetingStatus.ENDED, fixed2.getStatus());
        assertEquals(1, fixed2.getAbnormalFlag());
        assertEquals(RecordingStatus.SAVED, fixed2.getRecordingStatus(), "录制文件 > 50KB 应判为 SAVED");
        assertNotNull(fixed2.getRecordingSize());
        assertEquals(payload.length, fixed2.getRecordingSize().intValue());
        assertEquals(relPath, fixed2.getRecordingPath());

        assertTrue(eventDao.listByMeeting(fixed1.getId()).stream()
                .anyMatch(e -> e.getEventType() == EventType.RECOVERED), "应记 RECOVERED 事件");
        assertEquals(0, meetingService.recoverAbnormalMeetings(), "已无 ONGOING 会议时再次调用应返回 0");

        // 个人中心：改联系方式 / 改密码 / 改会员名称（= 登录账号）
        userService.updateContact(outsiderId, "13900000009");
        assertEquals("13900000009", userDao.findById(outsiderId).getContact());
        assertEquals("请输入正确的 11 位手机号", assertThrows(BusinessException.class,
                () -> userService.updateContact(outsiderId, "1390000")).getMessage());

        userService.changePassword(outsiderId, "Demo1234", "NewPass123");
        assertEquals("账号或密码错误", assertThrows(BusinessException.class,
                () -> userService.login(outsiderName, "Demo1234")).getMessage());
        assertNotNull(userService.login(outsiderName, "NewPass123").user(), "新密码应能登录");
        assertEquals("原密码不正确", assertThrows(BusinessException.class,
                () -> userService.changePassword(outsiderId, "Bad12345", "Another123")).getMessage());

        String renamed = outsiderName + "x";
        User updated = userService.updateProfile(outsiderId, renamed, "13900000009");
        assertEquals(renamed, updated.getMemberName());
        assertEquals(renamed, userDao.findById(outsiderId).getMemberName());
        assertEquals("该会员名称已被注册，请更换", assertThrows(BusinessException.class,
                () -> userService.updateProfile(outsiderId, hostName, "13900000009")).getMessage());
    }

    // ------------------------------------------------------------------ 辅助

    private static boolean containsMeeting(List<Minutes> list, String no) {
        return list.stream().anyMatch(m -> no.equals(m.getMeetingNo()));
    }

    private static void updateMemberEndTime(long userId, LocalDateTime time) throws SQLException {
        try (Connection conn = DbUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("UPDATE t_user SET member_end_time = ? WHERE id = ?")) {
            ps.setTimestamp(1, java.sql.Timestamp.valueOf(time));
            ps.setLong(2, userId);
            assertEquals(1, ps.executeUpdate(), "应更新到 1 行 t_user");
        }
    }

    private static int countMinutesOfMeeting(long meetingId) {
        String sql = "SELECT COUNT(*) FROM t_minutes WHERE meeting_id = ?";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, meetingId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 找一个库里不存在的会议号（用于“会议号不存在”分支）。 */
    private static String findFreeMeetingNo() {
        for (int i = 0; i < 20; i++) {
            String candidate = IdGenerator.meetingNo();
            if (!meetingService.listByUser(hostId).stream().anyMatch(m -> candidate.equals(m.getMeetingNo()))) {
                try (Connection conn = DbUtil.getConnection();
                     PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM t_meeting WHERE meeting_no = ? LIMIT 1")) {
                    ps.setString(1, candidate);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            return candidate;
                        }
                    }
                } catch (SQLException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        throw new IllegalStateException("无法生成空闲会议号");
    }

    /** 清理本次测试造的数据（按 id 精确删除，不碰其它数据）。 */
    private static void cleanup() {
        String ids = hostId + "," + memberId + "," + outsiderId;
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
            // 清理测试生成的纪要/录制文件
            for (String no : meetingNos) {
                FileUtil.deleteQuietly(FileUtil.resolveSafe("minutes/meeting_" + no + ".txt"));
                FileUtil.deleteQuietly(FileUtil.resolveSafe("recordings/meeting_" + no + ".mp4"));
            }
            // 再按会议号兜底删一次纪要（防 meetingIds 为空但纪要残留）
            for (String no : createdMeetingNos) {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM t_minutes WHERE meeting_no = ?")) {
                    ps.setString(1, no);
                    ps.executeUpdate();
                }
                FileUtil.deleteQuietly(FileUtil.resolveSafe("minutes/meeting_" + no + ".txt"));
                FileUtil.deleteQuietly(FileUtil.resolveSafe("recordings/meeting_" + no + ".mp4"));
            }
        } catch (Exception e) {
            System.err.println("[BackendIntegrationTest] 清理测试数据失败：" + e);
        }
    }
}
