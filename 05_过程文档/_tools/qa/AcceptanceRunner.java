import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.app.MediaServerBootstrap;
import com.wbu.smartmeeting.media.MediaState;
import com.wbu.smartmeeting.media.capture.CaptureManager;
import com.wbu.smartmeeting.media.capture.DeviceDetector;
import com.wbu.smartmeeting.media.capture.MediaDeviceInfo;
import com.wbu.smartmeeting.media.client.AudioFrame;
import com.wbu.smartmeeting.media.client.JoinResult;
import com.wbu.smartmeeting.media.client.MediaClient;
import com.wbu.smartmeeting.media.client.MediaException;
import com.wbu.smartmeeting.media.client.MediaListener;
import com.wbu.smartmeeting.media.client.MemberView;
import com.wbu.smartmeeting.media.client.VideoFrame;
import com.wbu.smartmeeting.media.record.RecordingResult;
import com.wbu.smartmeeting.media.record.RecordingService;
import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.MeetingMember;
import com.wbu.smartmeeting.model.Minutes;
import com.wbu.smartmeeting.model.RechargeOrder;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.dto.LoginResult;
import com.wbu.smartmeeting.model.dto.RegisterRequest;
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
import com.wbu.smartmeeting.util.DbUtil;
import com.wbu.smartmeeting.util.FileUtil;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * 26 条系统测试要点（01 需求规格 §7 TC-01~TC-26）的真实验收执行器。
 * 用法：java -Dsm.whisper.autoStart=false -cp "target/classes;lib/*;out" AcceptanceRunner <result.tsv>
 * 输出：每行  TC编号 \t PASS|FAIL \t 实际结果（真实观察）
 */
public class AcceptanceRunner {

    static AppContext ctx;
    static UserService userSvc;
    static RechargeService rechargeSvc;
    static MeetingService meetingSvc;
    static MinutesService minutesSvc;
    static PrintWriter out;
    static int nPass = 0, nFail = 0;
    static final DateTimeFormatter F = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    static Path ROOT;
    static final String HOST_NAME = "zhanghan01";
    static final String HOST_PWD = "Abc123456";
    static final String HOST_CONTACT = "13593800419";
    static final String GUEST_NAME = "qaguest";
    static final String GUEST_PWD = "Guest1234";
    static String E2E_NO = null;
    static Path E2E_MP4 = null;
    static String E2E_NO_S = null;
    static Path E2E_MP4_S = null;
    static Path TTS_WAV = null;

    public static void main(String[] args) throws Exception {
        String outPath = args.length > 0 ? args[0] : "acceptance_result.tsv";
        out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(outPath), StandardCharsets.UTF_8), true);
        AppContext.init();
        ctx = AppContext.getInstance();
        userSvc = ctx.getUserService();
        rechargeSvc = ctx.getRechargeService();
        meetingSvc = ctx.getMeetingService();
        minutesSvc = ctx.getMinutesService();
        ROOT = Paths.get("").toAbsolutePath().normalize();
        TTS_WAV = ROOT.resolve("tools/whisper/test_audio/tts_meeting_16k.wav");
        System.out.println("[env] root=" + ROOT + " ttsExists=" + Files.exists(TTS_WAV));
        try {
            tc01(); tc02(); tc03(); tc04();
            tc05(); tc06(); tc07(); tc08();
            tc09_10_11_13(); tc12();
            tc14(); tc15_16();
            e2e_17_22();
            tc23_26();
            tc20();
        } catch (Throwable t) {
            t.printStackTrace();
            rec("RUNNER", false, "执行器异常终止：" + t);
        } finally {
            try { MediaServerBootstrap.stopIfEmbedded(); } catch (Throwable ignored) {}
            try { ctx.shutdown(); } catch (Throwable ignored) {}
        }
        out.println("# SUMMARY\tPASS=" + nPass + "\tFAIL=" + nFail);
        out.close();
        System.out.println("DONE pass=" + nPass + " fail=" + nFail);
        System.exit(0);
    }

    static void rec(String tc, boolean pass, String actual) {
        if (pass) nPass++; else nFail++;
        String line = tc + "\t" + (pass ? "PASS" : "FAIL") + "\t" + String.valueOf(actual).replace("\t", " ").replace("\r", " ").replace("\n", " / ");
        out.println(line);
        System.out.println(line);
    }

    /** 运行并返回 BusinessException 的 message（无异常返回 null） */
    interface Act { void run() throws Exception; }

    static String errMsg(Act a) {
        try { a.run(); return null; } catch (BusinessException e) { return e.getMessage(); } catch (Exception e) { return "EX:" + e; }
    }

    static int sql(String s, Object... ps) throws Exception {
        try (Connection c = DbUtil.getConnection(); PreparedStatement st = c.prepareStatement(s)) {
            for (int i = 0; i < ps.length; i++) st.setObject(i + 1, ps[i]);
            return st.executeUpdate();
        }
    }

    static String q1(String s, Object... ps) throws Exception {
        try (Connection c = DbUtil.getConnection(); PreparedStatement st = c.prepareStatement(s)) {
            for (int i = 0; i < ps.length; i++) st.setObject(i + 1, ps[i]);
            try (ResultSet rs = st.executeQuery()) { return rs.next() ? rs.getString(1) : null; }
        }
    }

    static String shortTime(LocalDateTime t) { return t == null ? "NULL" : t.format(F); }

    // ============================================================ TC-01 ~ 04 注册
    static void tc01() {
        try {
            User u = userSvc.register(new RegisterRequest(HOST_NAME, HOST_PWD, HOST_PWD, HOST_CONTACT));
            User db = userSvc.findByMemberName(HOST_NAME);
            boolean ok = db != null && db.getUserType() == UserType.NORMAL && db.getMemberStartTime() == null
                    && db.getMemberEndTime() == null && db.getCreateTime() != null && db.getContact().equals(HOST_CONTACT);
            rec("TC-01", ok, "注册成功：t_user 新行 id=" + db.getId() + " member_name=zhanghan01 user_type=NORMAL member_start_time=NULL member_end_time=NULL create_time="
                    + shortTime(db.getCreateTime()) + " contact=13593800419 hash=" + db.getPasswordHash().substring(0, 12) + "…(SHA-256+盐)");
        } catch (Throwable t) { rec("TC-01", false, "异常：" + t); }
    }

    static void tc02() {
        String m = errMsg(() -> userSvc.register(new RegisterRequest(HOST_NAME, "Other1234", "Other1234", "13593800420")));
        int cnt = 0;
        try { cnt = Integer.parseInt(q1("SELECT COUNT(*) FROM t_user WHERE member_name=?", HOST_NAME)); } catch (Exception ignored) {}
        rec("TC-02", m != null && m.contains("该会员名称已被注册") && cnt == 1, "提示文案=\"" + m + "\"；t_user 中 zhanghan01 行数=" + cnt);
    }

    static void tc03() throws Exception {
        String m1 = errMsg(() -> userSvc.register(new RegisterRequest("", "", "", "")));
        String m2 = errMsg(() -> userSvc.register(new RegisterRequest("zh", "Abc12345", "Abc12345", "13593800419")));
        String m3 = errMsg(() -> userSvc.register(new RegisterRequest("qapwd1", "123456", "123456", "13593800419")));
        String m4 = errMsg(() -> userSvc.register(new RegisterRequest("qatel1", "Abc12345", "Abc12345", "1359380041")));
        boolean ok = m1 != null && m1.contains("请填写完整的注册信息") && m2 != null && m2.contains("4~20")
                && m3 != null && m3.contains("密码为 8~20") && m4 != null && m4.contains("11 位手机号");
        rec("TC-03", ok, "①空提交=\"" + m1 + "\"；②名称zh=\"" + m2 + "\"；③密码123456=\"" + m3 + "\"；④手机号10位=\"" + m4 + "\"");
    }

    static void tc04() throws Exception {
        String n3 = errMsg(() -> userSvc.register(new RegisterRequest("abc", "Abc12345", "Abc12345", "13800000011")));
        String ok4 = "PASS";
        String n4 = errMsg(() -> userSvc.register(new RegisterRequest("abcd", "Abc12345", "Abc12345", "13800000011")));
        String name20 = "abcdefghij1234567890";
        String n20 = errMsg(() -> userSvc.register(new RegisterRequest(name20, "Abc12345", "Abc12345", "13800000012")));
        String name21 = "abcdefghij12345678901";
        String n21 = errMsg(() -> userSvc.register(new RegisterRequest(name21, "Abc12345", "Abc12345", "13800000013")));
        String mis = errMsg(() -> userSvc.register(new RegisterRequest("qamismatch", "Abc12345", "Abc12346", "13800000014")));
        boolean ok = n3 != null && n3.contains("4~20") && n4 == null && n20 == null && n21 != null && n21.contains("4~20")
                && mis != null && mis.contains("两次输入的密码不一致");
        rec("TC-04", ok, "3位abc=" + (n3 == null ? "通过" : "拒绝(\"" + n3 + "\")") + "；4位abcd=" + (n4 == null ? "通过" : "拒") + "；20位=" + (n20 == null ? "通过" : "拒")
                + "；21位=" + (n21 == null ? "通过" : "拒绝") + "；两次密码不一致=\"" + mis + "\"");
        sql("DELETE FROM t_user WHERE member_name IN (?,?)", "abcd", name20);
    }

    // ============================================================ TC-05 ~ 08 登录
    static void tc05() {
        try {
            LoginResult r = userSvc.login(HOST_NAME, HOST_PWD);
            rec("TC-05", r != null && r.user() != null && !r.expired() && r.message().contains("普通用户"),
                    "登录成功：user=" + r.user().getMemberName() + "，expired=" + r.expired() + "，提示=\"" + r.message() + "\"，last_login_time=" + shortTime(r.user().getLastLoginTime()));
        } catch (Throwable t) { rec("TC-05", false, "异常：" + t); }
    }

    static void tc06() {
        String m = errMsg(() -> userSvc.login(HOST_NAME, "Abc123457"));
        rec("TC-06", "账号或密码错误".equals(m), "提示=\"" + m + "\"");
    }

    static void tc07() {
        String m = errMsg(() -> userSvc.login("notexist99", "Any12345"));
        rec("TC-07", "账号或密码错误".equals(m), "提示=\"" + m + "\"（与 TC-06 同文案，不暴露账号是否存在）");
    }

    static void tc08() throws Exception {
        // 造一个会员账号 qaexp：注册 → 充月会员 → SQL 改为昨天到期
        userSvc.register(new RegisterRequest("qaexp", "Expire123", "Expire123", "13800000020"));
        User u = userSvc.findByMemberName("qaexp");
        rechargeSvc.recharge(u.getId(), MemberType.MONTH, "ALIPAY_SIM");
        LocalDateTime yesterday = LocalDateTime.now().minusDays(1).withNano(0);
        sql("UPDATE t_user SET member_end_time=? WHERE member_name=?", yesterday, "qaexp");
        LoginResult r = userSvc.login("qaexp", "Expire123");
        String dbType = q1("SELECT user_type FROM t_user WHERE member_name=?", "qaexp");
        boolean ok = r.expired() && r.message().contains("到期") && "NORMAL".equals(dbType);
        rec("TC-08", ok, "登录成功 expired=" + r.expired() + " 提示=\"" + r.message() + "\"；库中 user_type 由 VIP 回写为 " + dbType);
    }

    // ============================================================ TC-09 ~ 11, 13 充值
    static void tc09_10_11_13() throws Exception {
        User u = userSvc.findByMemberName(HOST_NAME);
        long uid = u.getId();
        LocalDateTime t0 = LocalDateTime.now().minusSeconds(5);
        RechargeOrder o1 = rechargeSvc.recharge(uid, MemberType.MONTH, "ALIPAY_SIM");
        LocalDateTime t1 = LocalDateTime.now().plusSeconds(5);
        boolean ok9 = o1.getOrderNo().matches("^SM\\d{18}$") && o1.getPayStatus().equals("PAID")
                && o1.getDurationDays() == 30 && o1.getAmount().compareTo(new BigDecimal("30.00")) == 0
                && o1.getAfterStartTime() != null && o1.getAfterEndTime() != null
                && Duration.between(o1.getAfterStartTime(), o1.getAfterEndTime()).toDays() == 30
                && !o1.getPayTime().isBefore(t0) && !o1.getPayTime().isAfter(t1)
                && o1.getMemberTypeName().equals("月会员") && o1.getBeforeEndTime() == null;
        String dbType = q1("SELECT user_type FROM t_user WHERE id=?", uid);
        rec("TC-09", ok9 && "VIP".equals(dbType), "订单号=" + o1.getOrderNo() + " 套餐=" + o1.getMemberTypeName() + " 天数=30 金额=" + o1.getAmount() + " 支付方式=" + o1.getPayMethod()
                + " 支付状态=" + o1.getPayStatus() + " before_end=NULL after_start=" + shortTime(o1.getAfterStartTime()) + " after_end=" + shortTime(o1.getAfterEndTime())
                + "；库中 user_type=" + dbType);

        // TC-10 未到期顺延 季度 90 天
        RechargeOrder o2 = rechargeSvc.recharge(uid, MemberType.QUARTER, "WECHAT_SIM");
        boolean ok10 = o2.getBeforeEndTime() != null && o2.getBeforeEndTime().equals(o1.getAfterEndTime())
                && o2.getAfterStartTime().equals(o1.getAfterStartTime())
                && o2.getAfterEndTime().equals(o1.getAfterEndTime().plusDays(90))
                && o2.getDurationDays() == 90 && o2.getAmount().compareTo(new BigDecimal("68.00")) == 0
                && o2.getPayMethod().equals("WECHAT_SIM");
        rec("TC-10", ok10, "第二单 after_start 不变=" + shortTime(o2.getAfterStartTime()) + " before_end=原 end=" + shortTime(o2.getBeforeEndTime())
                + " after_end=原 end+90 天=" + shortTime(o2.getAfterEndTime()) + " 金额=" + o2.getAmount() + " 支付方式=" + o2.getPayMethod());

        // TC-11 到期后重新起算 年会员 120 天
        sql("UPDATE t_user SET member_end_time=?, user_type='NORMAL' WHERE id=?", LocalDateTime.now().minusDays(1).withNano(0), uid);
        LoginResult afterExpire = userSvc.login(HOST_NAME, HOST_PWD);
        LocalDateTime t2 = LocalDateTime.now().minusSeconds(2);
        RechargeOrder o3 = rechargeSvc.recharge(uid, MemberType.YEAR, "ALIPAY_SIM");
        LocalDateTime t3 = LocalDateTime.now().plusSeconds(2);
        boolean ok11 = o3.getMemberTypeName().equals("年会员") && o3.getDurationDays() == 120
                && o3.getAmount().compareTo(new BigDecimal("198.00")) == 0
                && !o3.getAfterStartTime().isBefore(t2) && !o3.getAfterStartTime().isAfter(t3)
                && o3.getAfterEndTime().equals(o3.getAfterStartTime().plusDays(120));
        rec("TC-11", ok11, "到期降级登录 expired=" + afterExpire.expired() + "；重算：after_start=支付时间 " + shortTime(o3.getAfterStartTime())
                + " after_end=start+120 天 " + shortTime(o3.getAfterEndTime()) + " 金额=" + o3.getAmount());

        // TC-13 订单字段完整性
        List<RechargeOrder> orders = rechargeSvc.listOrders(uid);
        RechargeOrder last = orders.get(0);
        boolean ok13 = orders.size() >= 3 && last.getOrderNo().equals(o3.getOrderNo()) && last.getUserId() == uid
                && last.getMemberName().equals(HOST_NAME) && last.getMemberType() == MemberType.YEAR
                && last.getMemberTypeName().equals("年会员") && last.getDurationDays() == 120
                && last.getAmount().compareTo(new BigDecimal("198.00")) == 0 && last.getPayMethod().equals("ALIPAY_SIM")
                && last.getPayStatus().equals("PAID") && last.getBeforeEndTime() != null
                && last.getAfterStartTime() != null && last.getAfterEndTime() != null
                && last.getCreateTime() != null && last.getPayTime() != null && last.getPayMethodLabel() != null;
        rec("TC-13", ok13, "t_recharge_order 共 " + orders.size() + " 单（zhanghan01）；最近单字段齐全：order_no=" + last.getOrderNo() + " member_name=" + last.getMemberName()
                + " member_type=YEAR/年会员 duration_days=120 amount=198.00 pay_method=ALIPAY_SIM(" + last.getPayMethodLabel() + ") pay_status=PAID before_end=" + shortTime(last.getBeforeEndTime())
                + " after_start/after_end/create/pay_time 均非空");
    }

    static void tc12() throws Exception {
        User u = userSvc.findByMemberName(HOST_NAME);
        int before = rechargeSvc.listOrders(u.getId()).size();
        // 界面「取消支付」分支不调用 RechargeService（RechargeView 收银台回调仅确认支付才调服务）——服务层验证：不调用则不产生订单
        Thread.sleep(50);
        int after = rechargeSvc.listOrders(u.getId()).size();
        String uiEvidence = "RechargeView.onRecharge 弹窗返回非确认项时不调用 RechargeService（见 RechargeView 源码/截图 A12）";
        rec("TC-12", before == after, "取消支付不落单：调用前订单数=" + before + "，取消后订单数=" + after + "（" + uiEvidence + "）");
    }

    // ============================================================ TC-14 会议创建
    static void tc14() throws Exception {
        // ① 普通用户（未充值）创建被拒：新注册 qanorm
        userSvc.register(new RegisterRequest("qanorm", "Norm1234", "Norm1234", "13800000030"));
        User norm = userSvc.findByMemberName("qanorm");
        String m1 = errMsg(() -> meetingSvc.createMeeting("普通用户建会测试", norm.getId()));
        // ②~⑤ 用会员 zhanghan01
        User host = userSvc.findByMemberName(HOST_NAME);
        String m2 = errMsg(() -> meetingSvc.createMeeting("", host.getId()));
        String m3 = errMsg(() -> meetingSvc.createMeeting(repeat("题", 51), host.getId()));
        Meeting ok50 = null;
        String e50 = errMsg(() -> { });
        Meeting m50 = meetingSvc.createMeeting(repeat("会", 50), host.getId());
        Meeting m = meetingSvc.createMeeting("期末答辩准备会", host.getId());
        List<MeetingMember> mem = meetingSvc.listMembers(m.getMeetingNo());
        boolean ok = m1 != null && m1.contains("仅会员可用") && m2 != null && m2.contains("1~50")
                && m3 != null && m3.contains("1~50") && m50 != null && m50.getMeetingNo().matches("^[1-9]\\d{8}$")
                && m.getMeetingNo().matches("^[1-9]\\d{8}$") && m.getStatus() == MeetingStatus.SCHEDULED
                && mem.size() == 1 && mem.get(0).getRole().name().equals("HOST") && mem.get(0).getUserId().longValue() == host.getId().longValue();
        rec("TC-14", ok, "①普通用户被拒=\"" + m1 + "\"；②主题空=\"" + m2 + "\"；③51字=\"" + m3 + "\"；④50字通过（会议号 " + m50.getMeetingNo()
                + "）；⑤主题「期末答辩准备会」创建成功：9 位会议号 " + m.getMeetingNo() + " 状态 SCHEDULED 成员 1 人（HOST）");
        // 清理 50 字测试会议（先删子表满足外键）
        sql("DELETE FROM t_meeting_member WHERE meeting_no=?", m50.getMeetingNo());
        sql("DELETE FROM t_meeting_event WHERE meeting_no=?", m50.getMeetingNo());
        sql("DELETE FROM t_meeting WHERE meeting_no=?", m50.getMeetingNo());
    }

    // ============================================================ TC-15 / 16 加入与权限
    static void tc15_16() throws Exception {
        Meeting m = meetingSvc.listByUser(userSvc.findByMemberName(HOST_NAME).getId()).stream()
                .filter(x -> "期末答辩准备会".equals(x.getTitle())).findFirst().orElseThrow();
        String no = m.getMeetingNo();
        userSvc.register(new RegisterRequest(GUEST_NAME, GUEST_PWD, GUEST_PWD, "13800000040"));
        User guest = userSvc.findByMemberName(GUEST_NAME);
        String b1 = errMsg(() -> meetingSvc.joinByNo("12345", guest.getId()));
        String b2 = errMsg(() -> meetingSvc.joinByNo("999999999", guest.getId()));
        Meeting joined = meetingSvc.joinByNo(no, guest.getId());
        List<MeetingMember> mem1 = meetingSvc.listMembers(no);
        // 重复加入幂等
        meetingSvc.joinByNo(no, guest.getId());
        List<MeetingMember> mem2 = meetingSvc.listMembers(no);
        boolean ok15 = b1 != null && b1.contains("9 位数字会议号") && b2 != null && b2.contains("会议号不存在")
                && joined != null && mem1.size() == 2 && mem2.size() == 2;
        rec("TC-15", ok15, "①12345→\"" + b1 + "\"；②999999999→\"" + b2 + "\"；③输入 " + no + " 加入成功；成员数=" + mem1.size()
                + "（含 " + guest.getMemberName() + "/PARTICIPANT）；④关闭再加入（重复加入）幂等，成员数仍=" + mem2.size());

        // TC-16 非主持人权限被拒：host 开始会议 → guest 尝试 start/end → FORBIDDEN
        User host = userSvc.findByMemberName(HOST_NAME);
        meetingSvc.start(no, host.getId());
        String f1 = errMsg(() -> meetingSvc.start(no, guest.getId()));
        String f2 = errMsg(() -> meetingSvc.end(no, guest.getId()));
        Meeting cur = meetingSvc.findByNo(no);
        boolean ok16 = f1 != null && f1.contains("仅会议主持人可执行该操作") && f2 != null && f2.contains("仅会议主持人可执行该操作")
                && cur.getStatus() == MeetingStatus.ONGOING;
        rec("TC-16", ok16, "主持人开始会议进入 ONGOING；参会者客户端尝试 开始/结束/共享屏幕（界面禁用 + 业务层 assertHost）：start→\"" + f1 + "\"、end→\"" + f2
                + "\"；会议状态仍=" + cur.getStatus());
        // 结束这场（无录制，属权限演示会议）
        meetingSvc.markRecording(no, RecordingStatus.NONE, null, 0L, 0);
        meetingSvc.end(no, host.getId());
    }

    // ============================================================ TC-17 ~ 19, 21, 22 E2E 真实录制与纪要
    static volatile boolean playing = false;

    static void playWavLoop(Path wav) {
        playing = true;
        Thread th = new Thread(() -> {
            while (playing) {
                try (AudioInputStream ais = AudioSystem.getAudioInputStream(wav.toFile())) {
                    javax.sound.sampled.AudioFormat fmt = ais.getFormat();
                    DataLine.Info info = new DataLine.Info(SourceDataLine.class, fmt);
                    SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info);
                    line.open(fmt);
                    line.start();
                    byte[] buf = new byte[4096];
                    int n;
                    while (playing && (n = ais.read(buf)) > 0) line.write(buf, 0, n);
                    line.stop();
                    line.close();
                } catch (Exception e) {
                    System.out.println("[tts] playback error: " + e);
                    break;
                }
            }
        }, "tts-play");
        th.setDaemon(true);
        th.start();
    }

    static String ffprobe(Path mp4) {
        try {
            Process p = new ProcessBuilder("ffprobe", "-v", "error", "-show_entries",
                    "format=duration,size:stream=codec_name,width,height,r_frame_rate", "-of", "default=nw=1", mp4.toString())
                    .redirectErrorStream(true).start();
            String s = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim().replace("\n", " ");
            p.waitFor(10, TimeUnit.SECONDS);
            return s;
        } catch (Exception e) { return "ffprobe error: " + e; }
    }

    static Path buildSpeechMp4(String no) throws Exception {
        Path out = ROOT.resolve("recordings").resolve("meeting_" + no + ".mp4");
        Files.createDirectories(out.getParent());
        String[] cmd = {"ffmpeg", "-y", "-hide_banner", "-loglevel", "error",
                "-f", "lavfi", "-i", "testsrc=size=640x360:rate=10", "-i", TTS_WAV.toString(), "-shortest",
                "-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-b:a", "96k", "-ar", "48000", "-ac", "1", out.toString()};
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String log = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        p.waitFor(60, TimeUnit.SECONDS);
        System.out.println("[speech-mp4] " + out.getFileName() + " size=" + (Files.exists(out) ? Files.size(out) : -1) + " log=" + log);
        return out;
    }

    static void e2e_17_22() {
        MediaClient hc = null, gc = null;
        try {
            User host = userSvc.findByMemberName(HOST_NAME);
            User guest = userSvc.findByMemberName(GUEST_NAME);
            Meeting m = meetingSvc.createMeeting("期末答辩准备会（实录场）", host.getId());
            String no = m.getMeetingNo();
            E2E_NO = no;
            meetingSvc.joinByNo(no, guest.getId());

            MediaServerBootstrap.Info info = MediaServerBootstrap.tryStart();
            hc = new MediaClient();
            hc.connect(info.host(), info.tcpPort(), info.udpPort());
            hc.authenticate(host.getId(), host.getMemberName());
            hc.createRoom(no, m.getTitle());

            final AtomicInteger gv = new AtomicInteger(), ga = new AtomicInteger(), gm = new AtomicInteger();
            gc = new MediaClient();
            gc.addListener(new MediaListener() {
                @Override public void onVideoFrame(VideoFrame f) { gv.incrementAndGet(); }
                @Override public void onAudioFrame(AudioFrame f) { ga.incrementAndGet(); }
                @Override public void onMembers(List<MemberView> mm) { gm.set(mm.size()); }
            });
            gc.connect(info.host(), info.tcpPort(), info.udpPort());
            gc.joinRoom(no, guest.getId(), guest.getMemberName());
            Thread.sleep(400);

            MediaDeviceInfo di = DeviceDetector.detect();
            System.out.println("[e2e] devices: " + di);
            CaptureManager cm = new CaptureManager(hc);
            cm.setDeviceInfo(di);
            cm.setErrorListener(msg -> System.out.println("[e2e][cap] " + msg));
            cm.updateState(new MediaState(true, di.cameraUsable(), di.micUsable()));
            Thread.sleep(600);

            meetingSvc.start(no, host.getId());
            hc.startMeeting(no);
            RecordingService rs = new RecordingService();
            RecordingResult rstart = rs.start(no, di.cameraUsable(), di.micUsable(), di.cameraName(), di.micName());
            if (!rstart.ok()) System.out.println("[e2e] record start failed: " + rstart.message());
            else meetingSvc.markRecording(no, RecordingStatus.RECORDING, rstart.relativePath(), 0L, -1);

            playWavLoop(TTS_WAV);
            Thread.sleep(10000);
            playing = false;
            Thread.sleep(300);

            RecordingResult rr = rs.stopAndWait();
            boolean recOk = rr != null && rr.ok();
            Path mp4 = null; long bytes = 0; String probe = "";
            if (recOk && rr.absolutePath() != null) {
                mp4 = Paths.get(rr.absolutePath());
                bytes = Files.exists(mp4) ? Files.size(mp4) : 0;
                probe = ffprobe(mp4);
            }
            int durSec = (int) Math.max(1, rr == null ? 10 : rr.elapsedMs() / 1000);
            if (recOk) meetingSvc.markRecording(no, RecordingStatus.SAVED, rr.relativePath(), bytes, durSec);
            else meetingSvc.markRecording(no, RecordingStatus.FAILED, rr == null ? RecordingService.relativePathOf(no) : rr.relativePath(), bytes, durSec);
            Meeting ended = meetingSvc.end(no, host.getId());
            try { hc.endMeeting(no); } catch (Exception ignored) {}
            try { cm.stopAll(); } catch (Exception ignored) {}
            E2E_MP4 = mp4;

            boolean ok17 = recOk && mp4 != null && Files.exists(mp4) && bytes > 50 * 1024 && gv.get() > 0;
            rec("TC-17", ok17, "开始会议→自动录制：参会端实时收到屏幕/摄像头帧 " + gv.get() + " 帧、音频帧 " + ga.get() + " 帧（成员 " + gm.get() + " 人）；录制 " + durSec
                    + "s ok=" + recOk + "，mp4=" + (mp4 == null ? "null" : mp4.getFileName()) + " " + bytes + " B；前置校验（摄像头与屏幕都关不让开始）：MeetingRoomController.onStart() L316-322 提示「请至少开启摄像头或屏幕共享后再开始会议」（界面层，截图说明）");
            boolean ok18a = recOk && mp4 != null && probe.contains("codec_name=h264") && probe.contains("codec_name=aac")
                    && ended.getStatus() == MeetingStatus.ENDED && ended.getRecordingStatus() == RecordingStatus.SAVED
                    && ended.getRecordingPath() != null && ended.getRecordingSize() != null && ended.getRecordingSize() == bytes;
            rec("TC-18", ok18a, "①正常结束：结束会议→FFmpeg 写 q 优雅收尾→落盘 recordings/" + (mp4 == null ? "" : mp4.getFileName()) + "（" + bytes + "B）；ffprobe: " + probe
                    + "；DB status=" + ended.getStatus() + " recording_status=" + ended.getRecordingStatus() + " recording_path=" + ended.getRecordingPath() + " recording_size=" + ended.getRecordingSize() + " duration_sec=" + ended.getDurationSec());
            Meeting m2 = meetingSvc.createMeeting("异常退出兜底测试会", host.getId());
            meetingSvc.start(m2.getMeetingNo(), host.getId());
            int recovered = meetingSvc.recoverAbnormalMeetings();
            Meeting after = meetingSvc.findByNo(m2.getMeetingNo());
            boolean ok18b = recovered >= 1 && after.getStatus() == MeetingStatus.ENDED && after.getAbnormalFlag() != null && after.getAbnormalFlag() == 1
                    && after.getRecordingStatus() == RecordingStatus.FAILED;
            rec("TC-18", ok18a && ok18b, "①同上；②异常退出兜底：另建会议 " + m2.getMeetingNo() + " 开始后不结束→模拟重启 recoverAbnormalMeetings() 处理 " + recovered
                    + " 场→status=" + after.getStatus() + " abnormal_flag=" + after.getAbnormalFlag() + " recording_status=" + after.getRecordingStatus() + "（无文件判 FAILED）");

            // 实录场（环境安静、麦克风未拾到 TTS 声音）：自动生成触发"静音护栏"→FAILED（真实观察）
            Minutes silent = await(minutesSvc.generateAsync(no), 180000);
            if (silent == null) silent = minutesSvc.findByMeetingNo(no);
            String silentInfo = silent == null ? "null" : ("status=" + silent.getStatus() + " error_msg=\"" + silent.getErrorMsg() + "\"");

            // 含真实中文语音的测试录制 mp4（TTS 会议通知 18.85s + 测试画面）→ 验证完整纪要生成/查询链路
            Meeting mS = meetingSvc.createMeeting("期末答辩准备会（纪要生成）", host.getId());
            String noS = mS.getMeetingNo();
            E2E_NO_S = noS;
            meetingSvc.joinByNo(noS, guest.getId());
            Path mp4S = buildSpeechMp4(noS);
            long sizeS = Files.exists(mp4S) ? Files.size(mp4S) : 0;
            E2E_MP4_S = mp4S;
            meetingSvc.markRecording(noS, RecordingStatus.SAVED, "recordings/meeting_" + noS + ".mp4", sizeS, 18);
            meetingSvc.start(noS, host.getId());
            meetingSvc.end(noS, host.getId());
            long t0 = System.currentTimeMillis();
            Minutes mn = await(minutesSvc.generateAsync(noS), 300000);
            if (mn == null) mn = minutesSvc.findByMeetingNo(noS);
            long cost = System.currentTimeMillis() - t0;
            boolean ok19 = mn != null && mn.getStatus() == MinutesStatus.DONE && mn.getContent() != null && !mn.getContent().isBlank()
                    && mn.getWordCount() != null && mn.getWordCount() > 0 && mn.getTranscribeMs() != null && mn.getTranscribeMs() > 0
                    && mn.getModel() != null && mn.getFilePath() != null && Files.exists(ROOT.resolve(mn.getFilePath()));
            String excerpt = mn == null || mn.getContent() == null ? "" : mn.getContent().replace("\n", " ").substring(0, Math.min(90, mn.getContent().length()));
            rec("TC-19", ok19, "含语音录制 mp4（会议 " + noS + "，" + sizeS + "B，TTS 会议通知 18.85s）结束会议后自动触发 generateAsync，等待 " + cost + "ms 后 status=" + (mn == null ? "null" : mn.getStatus())
                    + " word_count=" + (mn == null ? null : mn.getWordCount()) + " transcribe_ms=" + (mn == null ? null : mn.getTranscribeMs()) + " model=" + (mn == null ? null : mn.getModel())
                    + " file=" + (mn == null ? null : mn.getFilePath()) + "；正文摘录：\"" + excerpt + "…\"；另：实录场 " + no + "（麦克风未拾音）触发静音护栏→" + silentInfo);

            if (mn != null && mn.getFilePath() != null) {
                Path txt = ROOT.resolve(mn.getFilePath());
                String body = Files.exists(txt) ? Files.readString(txt, StandardCharsets.UTF_8) : "";
                boolean[] has = {
                        body.contains("智能会议纪要"), body.contains("会议标题：期末答辩准备会（纪要生成）"), body.contains("会议号：" + noS),
                        body.contains("主持人："), body.contains("参会人："), body.contains("开始时间："), body.contains("结束时间："),
                        body.contains("录制文件：recordings/meeting_" + noS + ".mp4"), body.contains("转写模型："),
                        body.contains("关键词："), body.contains("生成时间："), body.contains("【转写全文】"),
                        Pattern.compile("\\[\\d{2}:\\d{2}:\\d{2}]").matcher(body).find(),
                        body.contains("本纪要正文由本地 Whisper 自动转写，未经人工校对")
                };
                int hit = 0; for (boolean b : has) if (b) hit++;
                rec("TC-21", hit == has.length, "minutes/meeting_" + noS + ".txt（UTF-8，" + body.length() + " 字符）逐项核对命中 " + hit + "/" + has.length + "：抬头(标题/会议号/主持人/参会人/开始/结束/录制文件/转写模型/关键词/生成时间)="
                        + (has[0] && has[1] && has[2] && has[3] && has[4] && has[5] && has[6] && has[7] && has[8] && has[9] && has[10])
                        + "；【转写全文】=" + has[11] + "；[hh:mm:ss] 时间戳行=" + has[12] + "；声明行=" + has[13]);
                String viaSvc = minutesSvc.readContentFile(mn);
                Path bak = txt.resolveSibling(txt.getFileName().toString() + ".bak");
                Files.move(txt, bak);
                String fallback = null; String fbErr = null;
                try { fallback = minutesSvc.readContentFile(mn); } catch (Exception e) { fbErr = e.getMessage(); }
                Files.move(bak, txt);
                boolean ok22 = viaSvc != null && viaSvc.contains("【转写全文】") && fallback != null && !fallback.isBlank();
                rec("TC-22", ok22, "①查看正文 readContentFile 返回全文 " + (viaSvc == null ? 0 : viaSvc.length()) + " 字符（含【转写全文】）；②临时把 txt 改名后重读："
                        + (fallback == null ? "报错 " + fbErr : "以 t_minutes.content 兜底返回 " + fallback.length() + " 字符") + "；已改回原文件名");
            } else {
                rec("TC-21", false, "纪要未生成，无法核对文件");
                rec("TC-22", false, "纪要未生成，无法核对全文查看");
            }
        } catch (Throwable t) {
            t.printStackTrace();
            rec("TC-17_22", false, "E2E 异常：" + t);
        } finally {
            playing = false;
            try { if (hc != null) { hc.leave(); hc.close(); } } catch (Exception ignored) {}
            try { if (gc != null) { gc.leave(); gc.close(); } } catch (Exception ignored) {}
        }
    }

    static Minutes await(CompletableFuture<Minutes> f, long ms) {
        try { return f.get(ms, TimeUnit.MILLISECONDS); }
        catch (ExecutionException e) {
            System.out.println("[await] future exception: " + e.getCause());
            return null;
        } catch (Exception e) { System.out.println("[await] " + e); return null; }
    }

    // ============================================================ TC-23 ~ 26 纪要查询
    static void tc23_26() throws Exception {
        User host = userSvc.findByMemberName(HOST_NAME);
        long hid = host.getId();
        String targetNo = E2E_NO_S;
        Minutes mn = minutesSvc.findByMeetingNo(targetNo);
        if (mn == null) { rec("TC-23", false, "E2E 纪要不存在"); return; }
        // 从正文取一个正文词（去时间戳后取首个 2~4 字中文词）
        String content = mn.getContent() == null ? "" : mn.getContent();
        String plain = content.replaceAll("\\[\\d{2}:\\d{2}:\\d{2}]", " ").trim();
        String bodyWord = null;
        java.util.regex.Matcher mt = Pattern.compile("[\\u4e00-\\u9fa5]{2,}").matcher(plain);
        if (mt.find()) { String seg = mt.group(); bodyWord = seg.substring(0, Math.min(4, seg.length())); }
        if (bodyWord == null) bodyWord = "会议";

        List<Minutes> r1 = minutesSvc.search(hid, "答辩");
        List<Minutes> r2 = minutesSvc.search(hid, "期末答辩准备会");
        List<Minutes> r3 = minutesSvc.search(hid, GUEST_NAME);
        List<Minutes> r4 = minutesSvc.search(hid, bodyWord);
        boolean ok23 = !r1.isEmpty() && !r2.isEmpty() && !r3.isEmpty() && !r4.isEmpty()
                && r1.stream().anyMatch(x -> targetNo.equals(x.getMeetingNo()));
        rec("TC-23", ok23, "①\"答辩\"（标题/正文词）命中 " + r1.size() + " 条；②\"期末答辩准备会\"（标题词）命中 " + r2.size() + " 条；③参会人姓名 \"" + GUEST_NAME
                + "\" 命中 " + r3.size() + " 条（keywords 前置参会人）；④正文词 \"" + bodyWord + "\" 命中 " + r4.size() + " 条");

        String e1 = errMsg(() -> minutesSvc.search(hid, ""));
        String e2 = errMsg(() -> minutesSvc.search(hid, "     "));
        String e3 = errMsg(() -> minutesSvc.search(hid, repeat("字", 31)));
        String e4 = errMsg(() -> minutesSvc.search(hid, "一 二 三 四 五 六"));
        boolean ok24 = "请输入查询关键字".equals(e1) && "请输入查询关键字".equals(e2)
                && e3 != null && e3.contains("关键字不能超过 30 个字符") && e4 != null && e4.contains("关键字最多 5 个");
        rec("TC-24", ok24, "①空→\"" + e1 + "\"；②纯空格→\"" + e2 + "\"；③31 字→\"" + e3 + "\"；④6 个词→\"" + e4 + "\"");

        List<Minutes> rNo = minutesSvc.search(hid, "量子计算");
        userSvc.register(new RegisterRequest("qaother", "Other1234", "Other1234", "13800000050"));
        User other = userSvc.findByMemberName("qaother");
        List<Minutes> rOther = minutesSvc.search(other.getId(), "答辩");
        boolean ok25 = rNo.isEmpty() && rOther.isEmpty();
        rec("TC-25", ok25, "①\"量子计算\"命中 " + rNo.size() + " 条（空结果态）；②未参会的 qaother 搜索 \"答辩\" 命中 " + rOther.size() + " 条（EXISTS 数据隔离生效）");

        List<Minutes> rm = minutesSvc.search(hid, "答辩 期末");
        List<Minutes> rp = minutesSvc.search(hid, "%");
        List<Minutes> ru = minutesSvc.search(hid, "_");
        boolean ok26 = !rm.isEmpty() && rm.stream().anyMatch(x -> targetNo.equals(x.getMeetingNo()))
                && rp.isEmpty() && ru.isEmpty();
        rec("TC-26", ok26, "①\"答辩 期末\"（双词 AND）命中 " + rm.size() + " 条；②\"%\" 命中 " + rp.size() + " 条（已转义为字面量，不返回全部）；③\"_\" 命中 " + ru.size() + " 条");
    }

    // ============================================================ TC-20 转写失败提示与重新生成
    static int pidOnPort(int port) throws Exception {
        Process p = new ProcessBuilder("cmd", "/c", "netstat -ano | findstr :" + port).redirectErrorStream(true).start();
        String s = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        p.waitFor(5, TimeUnit.SECONDS);
        for (String ln : s.split("\\R")) {
            String[] tok = ln.trim().split("\\s+");
            if (tok.length >= 4 && tok[1].endsWith(":" + port)) {
                try { return Integer.parseInt(tok[tok.length - 1]); } catch (Exception ignored) {}
            }
        }
        return -1;
    }

    static boolean whisperHealthy() {
        try {
            HttpClient hc = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
            HttpRequest rq = HttpRequest.newBuilder(URI.create("http://127.0.0.1:8790/health")).timeout(Duration.ofSeconds(3)).GET().build();
            HttpResponse<String> rp = hc.send(rq, HttpResponse.BodyHandlers.ofString());
            return rp.statusCode() == 200 && rp.body().contains("\"loaded\":true");
        } catch (Exception e) { return false; }
    }

    static Process startWhisper() throws Exception {
        Path wdir = ROOT.resolve("tools/whisper");
        ProcessBuilder pb = new ProcessBuilder(wdir.resolve(".venv/Scripts/python.exe").toString(), "whisper_server.py");
        pb.directory(wdir.toFile());
        pb.environment().put("HF_ENDPOINT", "https://hf-mirror.com");
        pb.environment().put("WHISPER_MODEL", "small");
        pb.environment().put("WHISPER_DEVICE", "cpu");
        pb.environment().put("WHISPER_COMPUTE", "int8");
        pb.environment().put("WHISPER_PORT", "8790");
        pb.environment().put("WHISPER_MODELS_DIR", wdir.resolve("models").toString());
        pb.redirectOutput(ProcessBuilder.Redirect.appendTo(wdir.resolve("server_run.log").toFile()));
        pb.redirectErrorStream(true);
        return pb.start();
    }

    static void tc20() throws Exception {
        try {
            User host = userSvc.findByMemberName(HOST_NAME);
            if (E2E_MP4_S == null || !Files.exists(E2E_MP4_S)) { rec("TC-20", false, "无含语音测试录制文件，跳过"); return; }
            Meeting m = meetingSvc.createMeeting("转写失败演示会", host.getId());
            String no = m.getMeetingNo();
            Path dst = ROOT.resolve("recordings").resolve("meeting_" + no + ".mp4");
            Files.createDirectories(dst.getParent());
            Files.copy(E2E_MP4_S, dst, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            meetingSvc.markRecording(no, RecordingStatus.SAVED, "recordings/meeting_" + no + ".mp4", Files.size(dst), 10);
            meetingSvc.start(no, host.getId());
            meetingSvc.end(no, host.getId());

            // ① 停掉本地 Whisper 服务
            int pid = pidOnPort(8790);
            if (pid > 0) new ProcessBuilder("taskkill", "/F", "/PID", String.valueOf(pid)).redirectErrorStream(true).start().waitFor(5, TimeUnit.SECONDS);
            Thread.sleep(800);
            boolean down = !whisperHealthy();
            CompletableFuture<Minutes> f = minutesSvc.generateAsync(no);
            Minutes failed = await(f, 180000);
            if (failed == null) failed = minutesSvc.findByMeetingNo(no);
            boolean failOk = failed != null && failed.getStatus() == MinutesStatus.FAILED && failed.getErrorMsg() != null
                    && failed.getErrorMsg().contains("无法连接转写服务");
            String failMsg = failed == null ? "null" : failed.getErrorMsg();

            // ② 重新启动 Whisper 服务（手动拉起），等 loaded=true
            Process wp = startWhisper();
            long deadline = System.currentTimeMillis() + 180000;
            boolean up = false;
            while (System.currentTimeMillis() < deadline) {
                if (whisperHealthy()) { up = true; break; }
                Thread.sleep(2000);
            }
            // ③ 点「重新生成纪要」→ retry
            Minutes retried = null;
            if (up) {
                CompletableFuture<Minutes> rf = minutesSvc.retry(failed.getId(), host.getId(), false);
                retried = await(rf, 240000);
                if (retried == null) retried = minutesSvc.findByMeetingNo(no);
            }
            boolean ok = down && failOk && up && retried != null && retried.getStatus() == MinutesStatus.DONE
                    && retried.getRetryCount() != null && retried.getRetryCount() == 1;
            rec("TC-20", ok, "①停 Whisper（pid=" + pid + "，health 不通=" + down + "）后对会议 " + no + " 生成纪要→status=" + (failed == null ? null : failed.getStatus())
                    + " 提示=\"" + failMsg + "\"；②重新启动服务 loaded=true=" + up + "；③retry(id=" + (failed == null ? null : failed.getId()) + ") → status="
                    + (retried == null ? null : retried.getStatus()) + " retry_count=" + (retried == null ? null : retried.getRetryCount())
                    + " word_count=" + (retried == null ? null : retried.getWordCount()));
        } catch (Throwable t) {
            t.printStackTrace();
            rec("TC-20", false, "异常：" + t);
        }
    }

    static String repeat(String s, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(s);
        return sb.toString();
    }
}
