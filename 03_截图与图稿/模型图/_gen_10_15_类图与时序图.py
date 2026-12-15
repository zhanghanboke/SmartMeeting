# -*- coding: utf-8 -*-
"""图 3-3 ~ 3-8：2 张类图 + 4 张时序图（一次运行生成 6 张 PNG）。

数据来源：src/main/java/com/wbu/smartmeeting 下 service / service.impl / model / whisper / media（最终源码对账）。
用法：python _gen_10_15_类图与时序图.py
"""
import os
import sys
import math

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from _绘制工具 import Canvas, PALETTE

HERE = os.path.dirname(os.path.abspath(__file__))
LINE = "#4A4E69"
INK = "#1F2A36"
GREY = "#5A6673"
FG = "#23364A"


def out(name):
    return os.path.join(HERE, name)


# ======================================================================
# 通用：UML 记号
# ======================================================================

def tri(c, tip, ang, size=11, color=LINE, hollow=True):
    """三角形（空心=继承/实现；实心=普通箭头）。ang 为指向 tip 的方向（度，y 向下）。"""
    a = math.radians(ang)
    ux, uy = math.cos(a), math.sin(a)
    bx, by = tip[0] - size * ux, tip[1] - size * uy
    px, py = -uy, ux
    w = size * 0.58
    sp = [c.P(*tip), c.P(bx + px * w, by + py * w), c.P(bx - px * w, by - py * w)]
    if hollow:
        try:
            c.d.polygon(sp, fill="#FFFFFF", outline=color, width=int(1.7 * c.s))
        except TypeError:
            c.d.polygon(sp, fill="#FFFFFF")
        c.d.line([sp[0], sp[1], sp[2], sp[0]], fill=color, width=int(1.7 * c.s))
    else:
        c.d.polygon(sp, fill=color)


def diamond(c, tip, ang, size=13, color=LINE, hollow=True):
    """菱形贴在 tip 处，ang 为「从菱体指向 tip」的方向。返回菱体另一端（连线起点）。"""
    a = math.radians(ang)
    ux, uy = math.cos(a), math.sin(a)
    px, py = -uy, ux
    mx, my = tip[0] - size * 0.5 * ux, tip[1] - size * 0.5 * uy
    pts = [tip, (mx + px * size * 0.42, my + py * size * 0.42),
           (tip[0] - size * ux, tip[1] - size * uy),
           (mx - px * size * 0.42, my - py * size * 0.42)]
    sp = [c.P(*p) for p in pts]
    try:
        c.d.polygon(sp, fill="#FFFFFF" if hollow else color, outline=color, width=int(1.7 * c.s))
    except TypeError:
        c.d.polygon(sp, fill="#FFFFFF" if hollow else color)
    return (tip[0] - size * ux, tip[1] - size * uy)


def lbl(c, x, y, txt, size=9.8, color=GREY, bold=False, bg="#FFFFFF"):
    """带白底的标签（mm 居中）。"""
    w = c.tw(txt, size, bold)
    h = size + 4
    c.rect(x - w / 2 - 2, y - h / 2, w + 4, h, fill=bg)
    c.text_c(x, y, txt, size=size, bold=bold, color=color)


def lbl_l(c, x, y, txt, size=9.8, color=GREY, bold=False, bg="#FFFFFF"):
    """带白底的左对齐标签（lm）。"""
    w = c.tw(txt, size, bold)
    h = size + 4
    c.rect(x - 2, y - h / 2, w + 4, h, fill=bg)
    c.text(x, y, txt, size=size, bold=bold, color=color, anchor="lm")


def uml(c, B, key, x, y, w, name, stereo=None, attrs=None, methods=None, pal="service",
        name_size=12.6, body=10.2, lh=14.2, pad=6, lines=None):
    """三栏类框：标题栏（«stereotype» + 类名）/ 属性区 / 方法区。返回 (x,y,w,h)。"""
    fill, border, dcolor = PALETTE[pal]
    attrs = attrs or []
    methods = methods or []
    nl = lines or [name]
    h_name = pad + (15 if stereo else 0) + len(nl) * (name_size + 2.2) + pad - 3
    h_attr = (len(attrs) * lh + pad) if attrs else (pad + 5)
    h_meth = (len(methods) * lh + pad) if methods else (pad + 5)
    h = h_name + h_attr + h_meth

    c.rrect(x, y, w, h, fill="#FFFFFF", outline=border, radius=8, width=1.9)
    c.rrect(x, y, w, h_name, fill=border, outline=border, radius=8, width=0)
    c.rect(x, y + h_name - 8, w, 8, fill=border)
    ty = y + pad - 2
    if stereo:
        c.text_c(x + w / 2, ty + 6, stereo, size=9.4, color="#FFFFFF")
        ty += 15
    for ln in nl:
        c.text_c(x + w / 2, ty + name_size / 2 + 1.5, ln, size=name_size, bold=True, color="#FFFFFF")
        ty += name_size + 2.2

    yy = y + h_name
    c.line(x, yy, x + w, yy, LINE, 1.5)
    for i, a in enumerate(attrs):
        c.text(x + 9, yy + pad - 1 + i * lh + lh / 2, a, size=body, color="#333333", anchor="lm")
    yy += h_attr
    c.line(x, yy, x + w, yy, LINE, 1.5)
    for i, m in enumerate(methods):
        c.text(x + 9, yy + pad - 1 + i * lh + lh / 2, m, size=body, color=dcolor, anchor="lm")

    B[key] = (x, y, w, h)
    return B[key]


def hollow_to(c, p1, p2, color=LINE, size=11, solid=False):
    """继承（实线）/实现（虚线）+ 空心三角（三角尖在 p2）。"""
    dx, dy = p2[0] - p1[0], p2[1] - p1[1]
    L = math.hypot(dx, dy) or 1.0
    ux, uy = dx / L, dy / L
    bx, by = p2[0] - ux * size, p2[1] - uy * size
    if solid:
        c.line(p1[0], p1[1], bx, by, color, 1.9)
    else:
        c.line(p1[0], p1[1], bx, by, color, 1.8, dash=(5, 4))
    tri(c, p2, math.degrees(math.atan2(uy, ux)), size, color, hollow=True)


def dep_to(c, p1, p2, color=LINE, size=9, dash=(5, 4)):
    """依赖：虚线 + 开放箭头（尖在 p2）。"""
    c.line(p1[0], p1[1], p2[0], p2[1], color, 1.7, dash=dash)
    c.arrowhead(p1[0], p1[1], p2[0], p2[1], color, size=size, open_=True)


def legend_class(c, x, y, w=700):
    c.rrect(x, y, w, 76, fill="#FCFCFD", outline="#B8C2CC", radius=8, width=1.3)
    c.text(x + 14, y + 8, "图例", size=11, bold=True, color="#334455")
    col = (w - 40) / 2
    rows = [("impl", "实现 implements（虚线 + 空心三角）"), ("dep", "依赖（虚线 + 开放箭头）"),
            ("assoc", "关联（实线 · 标多重度）"), ("agg", "组合/聚合（空心菱形贴整体端）")]
    for i, (kind, text) in enumerate(rows):
        bx = x + 18 + (i % 2) * col
        by = y + 36 + (i // 2) * 24
        ex = bx + 56
        if kind == "impl":
            c.line(bx, by, ex - 10, by, LINE, 1.7, dash=(5, 4))
            tri(c, (ex, by), 0, 10, LINE, hollow=True)
        elif kind == "dep":
            c.line(bx, by, ex, by, LINE, 1.7, dash=(5, 4))
            c.arrowhead(bx, by, ex, by, LINE, size=8, open_=True)
        elif kind == "assoc":
            c.line(bx, by, ex + 10, by, LINE, 1.8)
            c.text_c(bx + 4, by - 9, "1", size=8.6, color=GREY)
            c.text_c(ex + 6, by - 9, "0..*", size=8.6, color=GREY)
        else:
            bk = diamond(c, (bx, by), 180, 12, LINE, hollow=True)
            c.line(bk[0], by, ex + 14, by, LINE, 1.8)
        c.text(ex + 26, by, text, size=10.2, color="#334455", anchor="lm")


def notes(c, x, y, lines, size=10.4, color="#4A5560", lh=17.5):
    for i, s in enumerate(lines):
        c.text(x, y + i * lh, s, size=size, color=color)


# ======================================================================
# 图 3-3 业务核心类图
# ======================================================================

def fig10():
    W, H = 1600, 1000
    c = Canvas(W, H)
    c.text_c(W / 2, 26, "图 3-10  业务核心类图（Service 接口与实现 · 实体 · 工具与工厂）", size=22, bold=True, color=INK)
    c.text_c(W / 2, 53, "对应 com.wbu.smartmeeting.service / service.impl / model / whisper；属性与方法为源码关键项（getter/setter 省略），DAO 与装配说明见图下注释",
             size=11.2, color=GREY)
    B = {}

    # ---------- 第 1 栏：Service 接口 + WhisperClient ----------
    y1 = 76
    uml(c, B, "UserService", 40, y1, 285, "UserService", "«interface»",
        methods=["+ register(RegisterRequest) : User",
                 "+ login(memberName, pwd) : LoginResult",
                 "+ isValidMember(User) : boolean",
                 "+ updateProfile(userId, name, contact) : User",
                 "+ changePassword(userId, oldPwd, newPwd) : void"], pal="service")
    uml(c, B, "RechargeService", 340, y1, 285, "RechargeService", "«interface»",
        methods=["+ recharge(userId, type, payMethod)",
                 "+ listOrders(userId) : List<RechargeOrder>",
                 "+ listRecentOrders(userId, limit)"], pal="service")
    uml(c, B, "MeetingService", 640, y1, 290, "MeetingService", "«interface»",
        methods=["+ createMeeting(request, hostUserId)",
                 "+ joinByNo(meetingNo, userId) : Meeting",
                 "+ start(meetingNo, operatorId) : Meeting",
                 "+ end(meetingNo, operatorId) : Meeting",
                 "+ markRecording(no, status, path, size, dur)",
                 "+ recoverAbnormalMeetings() : int"], pal="service")
    uml(c, B, "MinutesService", 945, y1, 290, "MinutesService", "«interface»",
        methods=["+ generateAsync(meetingNo)",
                 "+ retry(minutesId, operatorId)",
                 "+ search(userId, keyword) : List<Minutes>",
                 "+ readContentFile(minutes) : String",
                 "+ findByMeetingNo(meetingNo) : Minutes"], pal="service")
    uml(c, B, "WhisperClient", 1250, y1, 310, "WhisperClient", "«interface»",
        methods=["+ transcribe(Path audio, lang) : TranscribeResult",
                 "+ health() : boolean",
                 "+ model() : String"], pal="whisper")

    # ---------- 第 2 栏：实现类 ----------
    y2 = 276
    uml(c, B, "UserServiceImpl", 40, y2, 285, "UserServiceImpl", None,
        attrs=["- userDao : UserDao"],
        methods=["+ register(request) : User",
                 "+ login(memberName, pwd) : LoginResult",
                 "+ updateProfile(userId, name, contact)",
                 "+ changePassword(userId, oldPwd, newPwd)"], pal="app")
    uml(c, B, "RechargeServiceImpl", 340, y2, 285, "RechargeServiceImpl", None,
        attrs=["- userDao : UserDao", "- orderDao : RechargeOrderDao"],
        methods=["+ recharge(userId, type, payMethod)",
                 "+ listOrders(userId) : List<RechargeOrder>"], pal="app")
    uml(c, B, "MeetingServiceImpl", 640, y2, 290, "MeetingServiceImpl", None,
        attrs=["- meetingDao : MeetingDao", "- memberDao : MeetingMemberDao",
               "- eventDao : MeetingEventDao"],
        methods=["+ createMeeting(request, hostUserId)",
                 "+ start(meetingNo, operatorId) : Meeting",
                 "+ end(meetingNo, operatorId) : Meeting",
                 "+ markRecording(...) : void",
                 "+ recoverAbnormalMeetings() : int"], pal="app")
    uml(c, B, "MinutesServiceImpl", 945, y2, 290, "MinutesServiceImpl", None,
        attrs=["- minutesDao : MinutesDao", "- whisperClient : WhisperClient",
               "- executor : ExecutorService"],
        methods=["+ generateAsync(meetingNo)",
                 "+ retry(minutesId, operatorId)",
                 "+ search(userId, keyword) : List<Minutes>",
                 "+ readContentFile(minutes) : String"], pal="app")
    uml(c, B, "OpenAi", 1250, y2, 150, None, None,
        attrs=["- baseUrl : String", "- model : String"],
        methods=["+ transcribe(audio, lang)", "+ health() : boolean"],
        pal="whisper", name_size=11.2, lines=["OpenAiCompatible", "WhisperClient"])
    uml(c, B, "Mock", 1412, y2, 148, "MockWhisperClient", None,
        attrs=["- model : String"],
        methods=["+ transcribe(audio, lang)", "+ health() : boolean"],
        pal="whisper", name_size=11.2)

    # ---------- 第 3 栏：实体 ----------
    y3 = 500
    ew = 200
    xs = [40, 302, 564, 826, 1088, 1350]
    uml(c, B, "User", xs[0], y3, ew, "User", None,
        attrs=["Long id", "String memberName", "String passwordHash", "String contact",
               "UserType userType", "LocalDateTime memberEndTime"], pal="dao")
    uml(c, B, "RechargeOrder", xs[1], y3, ew, "RechargeOrder", None,
        attrs=["String orderNo", "Long userId", "MemberType memberType", "int durationDays",
               "BigDecimal amount", "LocalDateTime afterEndTime"], pal="dao")
    uml(c, B, "Meeting", xs[2], y3, ew, "Meeting", None,
        attrs=["String meetingNo", "String title", "Long hostUserId", "MeetingStatus status",
               "LocalDateTime actualStartTime", "LocalDateTime actualEndTime",
               "RecordingStatus recordingStatus"], pal="dao")
    uml(c, B, "Minutes", xs[3], y3, ew, "Minutes", None,
        attrs=["Long meetingId", "String meetingNo", "String content", "String keywords",
               "String filePath", "MinutesStatus status", "int retryCount"], pal="dao")
    uml(c, B, "MeetingMember", xs[4], y3, ew, "MeetingMember", None,
        attrs=["Long meetingId", "Long userId", "MeetingRole role", "LocalDateTime joinTime",
               "LocalDateTime leaveTime"], pal="dao")
    uml(c, B, "MeetingEvent", xs[5], y3, ew, "MeetingEvent", None,
        attrs=["Long meetingId", "EventType eventType", "Long userId", "String detail",
               "LocalDateTime createTime"], pal="dao")

    # ---------- 第 4 栏：工具 / 工厂 / 枚举 ----------
    y4 = 720
    uml(c, B, "MinutesGenerator", 40, y4, 250, "MinutesGenerator", "«utility»",
        methods=["+ build(meeting, members, result, …)",
                 "+ buildTranscript(result) : String",
                 "+ describeModel(model, provider, lang)"], pal="infra", body=9.9)
    uml(c, B, "KeywordExtractor", 305, y4, 235, "KeywordExtractor", "«utility»",
        methods=["+ extract(title, text, names)",
                 "+ topKeywords(text, topN)"], pal="infra", body=9.9)
    uml(c, B, "WhisperProcessManager", 555, y4, 255, "WhisperProcessManager", "«utility»",
        methods=["+ ensureRunning() : void",
                 "+ health() : boolean",
                 "+ shutdown() : void"], pal="infra", body=9.9)
    uml(c, B, "WhisperClientFactory", 825, y4, 225, "WhisperClientFactory", "«factory»",
        methods=["+ create() : WhisperClient",
                 "+ create(provider, baseUrl, …)"], pal="infra", body=9.9)
    uml(c, B, "PasswordUtil", 1065, y4, 200, "PasswordUtil", "«utility»",
        methods=["+ newSalt() : String",
                 "+ hash(rawPwd, salt) : String",
                 "+ verify(raw, salt, hash) : boolean"], pal="infra", body=9.9)
    uml(c, B, "Enums", 1280, y4, 280, "枚举", "«enumeration»",
        attrs=["UserType：NORMAL, VIP",
               "MemberType：MONTH, QUARTER, YEAR",
               "MeetingStatus：SCHEDULED, ONGOING, ENDED",
               "MinutesStatus：PENDING, DONE, FAILED",
               "RecordingStatus：NONE, RECORDING, SAVED, FAILED",
               "MeetingRole：HOST, PARTICIPANT"], pal="whisper", body=9.9, lh=14.0)

    # ---------- 连线：实现（虚线 + 空心三角指向上方接口） ----------
    for key, iface in [("UserServiceImpl", "UserService"), ("RechargeServiceImpl", "RechargeService"),
                       ("MeetingServiceImpl", "MeetingService"), ("MinutesServiceImpl", "MinutesService")]:
        b, it = B[key], B[iface]
        hollow_to(c, (b[0] + b[2] / 2, b[1]), (it[0] + it[2] / 2, it[1] + it[3]))
    it = B["WhisperClient"]
    hollow_to(c, (B["OpenAi"][0] + 75, B["OpenAi"][1]), (it[0] + 100, it[1] + it[3]))
    hollow_to(c, (B["Mock"][0] + 60, B["Mock"][1]), (it[0] + 240, it[1] + it[3]))

    # ---------- 依赖：实现 → 实体（虚线 + 开放箭头） ----------
    for impl, ent in [("UserServiceImpl", "User"), ("RechargeServiceImpl", "RechargeOrder"),
                      ("MeetingServiceImpl", "Meeting"), ("MinutesServiceImpl", "Minutes")]:
        b, e = B[impl], B[ent]
        dep_to(c, (b[0] + b[2] / 2, b[1] + b[3]), (e[0] + e[2] / 2, e[1]))

    # ---------- 实体关联（横向）+ 组合（菱形贴 Meeting 端，走下方通道） ----------
    def h_assoc(a, b, name, mult_a, mult_b):
        ba, bb = B[a], B[b]
        ay = ba[1] + ba[3] / 2
        by = bb[1] + bb[3] / 2
        yy_ = max(ay, by)
        c.line(ba[0] + ba[2], yy_, bb[0], yy_, LINE, 1.9)
        lbl(c, (ba[0] + ba[2] + bb[0]) / 2, yy_ - 13, name, size=9.6, color="#334455")
        c.text(ba[0] + ba[2] + 5, yy_ + 11, mult_a, size=9.0, color=GREY)
        c.text(bb[0] - 5, yy_ + 11, mult_b, size=9.0, color=GREY, anchor="ra")

    h_assoc("User", "RechargeOrder", "下单", "1", "0..*")
    h_assoc("User", "Meeting", "主持", "1", "0..*")
    h_assoc("Meeting", "Minutes", "纪要", "1", "0..1")

    m = B["Meeting"]
    mb = m[1] + m[3]   # 实体栏底部
    # 组合：Meeting ◇— MeetingMember（通道 1）
    d1 = diamond(c, (m[0] + 100, mb), 90, 13, LINE, hollow=False)   # 实心菱形贴 Meeting 端
    y_c1 = mb + 26
    c.polyline([d1, (m[0] + 100, y_c1), (B["MeetingMember"][0] + 100, y_c1),
                (B["MeetingMember"][0] + 100, mb)], color=LINE, width=1.9)
    lbl(c, (m[0] + 100 + B["MeetingMember"][0] + 100) / 2 - 60, y_c1 - 11, "组合 · 成员 0..*", size=9.6)
    # 组合：Meeting ◇— MeetingEvent（通道 2）
    d2 = diamond(c, (m[0] + 140, mb), 90, 13, LINE, hollow=False)
    y_c2 = mb + 52
    c.polyline([d2, (m[0] + 140, y_c2), (B["MeetingEvent"][0] + 100, y_c2),
                (B["MeetingEvent"][0] + 100, mb)], color=LINE, width=1.9)
    lbl(c, (m[0] + 140 + B["MeetingEvent"][0] + 100) / 2 + 40, y_c2 - 11, "组合 · 事件 0..*", size=9.6)

    # ---------- 图例 + 注释 ----------
    legend_class(c, 40, 818, 700)
    notes(c, 760, 824, [
        "说明：",
        "① 属性/方法为源码关键项（getter/setter、构造器省略）；类名、方法名、字段名与 src/main/java 一致。",
        "② DAO 层省略：实现类分别依赖 UserDao / RechargeOrderDao / MeetingDao / MeetingMemberDao /",
        "    MinutesDao / MeetingEventDao（实现类为 Jdbc*Dao，位于 dao.impl）。",
        "③ MinutesServiceImpl 在后台单线程中调用 MinutesGenerator、KeywordExtractor、WhisperProcessManager，",
        "    并经 WhisperClient（WhisperClientFactory.create() 产出）调本地 whisper 服务。",
        "④ AppContext 手工装配上述实现（充当工厂）；AppEventBus 发布 MeetingChangedEvent / MinutesReadyEvent /",
        "    MinutesFailedEvent；BusinessException(ErrorCode) 为统一业务异常（图中省略）。",
    ], size=10.2, lh=16.2)
    c.save(out("10_类图_业务核心.png"))


# ======================================================================
# 图 3-4 会议媒体子系统类图
# ======================================================================

def fig11():
    W, H = 1580, 1110
    c = Canvas(W, H)
    c.text_c(W / 2, 26, "图 3-11  会议媒体子系统类图（com.wbu.smartmeeting.media）", size=22, bold=True, color=INK)
    c.text_c(W / 2, 53, "模板方法（AbstractFfmpegCapture）+ 接口多态（MediaCapture）+ 协议 28B 包头 / 1200B 分片 + 服务端单播转发 + 按最终源码对账",
             size=11.2, color=GREY)
    B = {}

    # ---------- 协议与值对象 ----------
    ya = 76
    uml(c, B, "PacketCodec", 40, ya, 340, "PacketCodec", "«utility»",
        attrs=["+ HEADER_SIZE = 28 · MAX_PAYLOAD = 1200"],
        methods=["+ encodeFragments(proto, payload) : List<byte[]>",
                 "+ decode(buf, len) : DecodedPacket",
                 "+ registerPacket(roomId, senderId, ts) : byte[]"], pal="whisper", body=10.0)
    uml(c, B, "PacketHeader", 392, ya, 215, "PacketHeader", "«record»",
        attrs=["byte mediaType", "int roomId", "int senderId", "int frameSeq", "int fragSeq",
               "int fragTotal", "long ts"], pal="whisper", body=10.0)
    uml(c, B, "SignalMessage", 620, ya, 330, "SignalMessage", None,
        attrs=["MessageType type", "long seq", "long ts", "ObjectNode data"],
        methods=["+ toJson() : String", "+ fromJson(line) : SignalMessage",
                 "+ static of(type, seq, data)"], pal="whisper", body=10.0)
    uml(c, B, "MessageType", 962, ya, 225, "MessageType", "«enumeration»",
        attrs=["AUTH / CREATE / JOIN / LEAVE", "START / END / MEETING_STARTED",
               "MEDIA_STATE / HEARTBEAT / ERROR"], pal="whisper", body=10.0, lh=14.0)
    uml(c, B, "MediaType", 1199, ya, 190, "MediaType", "«enumeration»",
        attrs=["REGISTER = 0x00", "SCREEN = 0x01", "CAMERA = 0x02", "AUDIO_PCM = 0x03"],
        pal="whisper", body=10.0, lh=14.0)
    uml(c, B, "MediaState", 1401, ya, 159, "MediaState", None,
        attrs=["boolean screen", "boolean camera", "boolean mic"],
        methods=["+ set(s, c, m)", "+ copy() : MediaState"], pal="infra", body=10.0, name_size=12.0)

    # ---------- 客户端 ----------
    yb = 292
    uml(c, B, "MediaClient", 40, yb, 420, "MediaClient", None,
        attrs=["- channel : SignalingChannel", "- sender : UdpMediaSender",
               "- reassembler : FrameReassembler", "- audioPlayer : AudioPlayer"],
        methods=["+ connect(host, tcpPort, udpPort)",
                 "+ authenticate(userId, memberName) : String",
                 "+ createRoom(meetingNo, title) : JoinResult",
                 "+ joinRoom(meetingNo, userId, name) : JoinResult",
                 "+ startMeeting(meetingNo) / endMeeting(meetingNo)",
                 "+ updateMediaState(state) / close()"], pal="media", body=10.0)
    uml(c, B, "SignalingChannel", 475, yb, 270, "SignalingChannel", None,
        attrs=["- socket : Socket", "- pending : Map<Long, CompletableFuture>"],
        methods=["+ connect(host, port, timeoutMs)", "+ call(type, data, timeoutMs)",
                 "+ send(type, data)", "+ close()"], pal="media", body=10.0)
    uml(c, B, "UdpMediaSender", 760, yb, 265, "UdpMediaSender", None,
        attrs=["- queues : Map<Byte, BlockingQueue>", "- frameSeqs : Map<Byte, AtomicInteger>"],
        methods=["+ setIds(roomId, senderId)", "+ submit(mediaType, payload)",
                 "+ sendRegister()", "+ stop()"], pal="media", body=10.0)
    uml(c, B, "FrameReassembler", 1040, yb, 245, "FrameReassembler", None,
        attrs=["- buffers : ConcurrentHashMap"],
        methods=["+ accept(header, payload) : byte[]", "+ sweep(nowMs) : int"], pal="media", body=10.0)
    uml(c, B, "AudioPlayer", 1300, yb, 260, "AudioPlayer", None,
        attrs=["- line : SourceDataLine", "- queues : Map<Integer, Deque<byte[]>>"],
        methods=["+ start()", "+ enqueue(senderId, pcm)", "+ stop()"], pal="media", body=10.0)

    # ---------- 服务端 ----------
    yc = 516
    uml(c, B, "MeetingMediaServer", 40, yc, 380, "MeetingMediaServer", None,
        attrs=["- registry : RoomRegistry", "- serverSocket / udpSocket"],
        methods=["+ start(tcpPort, udpPort)", "+ onMessage(conn, msg)",
                 "+ onDisconnect(conn)", "+ stop()"], pal="media", body=10.0)
    uml(c, B, "RoomRegistry", 460, yc, 235, "RoomRegistry", None,
        attrs=["- byMeetingNo : ConcurrentHashMap", "- byRoomId : ConcurrentHashMap"],
        methods=["+ getOrCreate(meetingNo, host)", "+ byRoomId(roomId) : Room",
                 "+ remove(meetingNo)"], pal="media", body=10.0)
    uml(c, B, "Room", 735, yc, 230, "Room", None,
        attrs=["- meetingNo : String", "- roomId : int", "- hostUserId : long", "- status : String"],
        methods=["+ addMember(userId, name, host)", "+ removeMember(memberId)",
                 "+ snapshot() : List<RoomMember>"], pal="media", body=10.0)
    uml(c, B, "RoomMember", 1005, yc, 215, "RoomMember", None,
        attrs=["- memberId : int", "- userId : long", "- host : boolean",
               "- screen / camera / mic : boolean", "- udpAddress : InetSocketAddress"],
        methods=["+ wants(mediaType) : boolean", "+ toJson() : ObjectNode"], pal="media", body=10.0)
    uml(c, B, "ClientConnection", 1260, yc, 300, "ClientConnection", None,
        attrs=["- sessionId : String", "- userId : long", "- room : Room", "- member : RoomMember"],
        methods=["+ start()", "+ send(msg)", "+ closeQuietly()"], pal="media", body=10.0)

    # ---------- 采集 ----------
    yd = 695
    uml(c, B, "MediaCapture", 40, yd, 230, "MediaCapture", "«interface»",
        methods=["+ start()", "+ stop()", "+ isRunning() : boolean",
                 "+ getDeviceName() : String"], pal="ui", body=10.0)
    uml(c, B, "AbstractFfmpegCapture", 285, yd, 330, "AbstractFfmpegCapture", "«abstract»",
        attrs=["# deviceName : String", "# process : Process"],
        methods=["+ start()   【模板方法】", "# buildCommand() : List<String>",
                 "# parseStdout(buf, len)", "+ stop()"], pal="ui", body=10.0)
    uml(c, B, "CaptureManager", 630, yd, 295, "CaptureManager", None,
        attrs=["- sink : FrameSink", "- state : MediaState", "- deviceInfo : MediaDeviceInfo"],
        methods=["+ updateState(desired)", "+ stopAll()", "+ setDeviceInfo(info)"], pal="ui", body=10.0)
    uml(c, B, "DeviceDetector", 960, yd, 210, "DeviceDetector", "«utility»",
        methods=["+ detect() : MediaDeviceInfo", "+ ffmpegAvailable() : boolean"], pal="infra", body=10.0)
    uml(c, B, "JpegFrameParser", 1186, yd, 180, "JpegFrameParser", None,
        attrs=["- inFrame : boolean"],
        methods=["+ feed(buf, len) : List<byte[]>", "+ reset()"], pal="infra", body=10.0, name_size=11.8)
    uml(c, B, "PcmFrameSlicer", 1380, yd, 180, "PcmFrameSlicer", None,
        attrs=["- filled : int"],
        methods=["+ feed(buf, len) : List<byte[]>"], pal="infra", body=10.0, name_size=11.8)

    # ---------- 子类 + 录制 ----------
    ye = 877
    uml(c, B, "ScreenCapture", 285, ye, 155, "ScreenCapture", None,
        methods=["# buildCommand()", "# parseStdout()"], pal="ui", body=9.8, name_size=11.4)
    uml(c, B, "CameraCapture", 455, ye, 160, "CameraCapture", None,
        methods=["# buildCommand()", "# parseStdout()"], pal="ui", body=9.8, name_size=11.4)
    uml(c, B, "MicCapture", 630, ye, 150, "MicCapture", None,
        methods=["# buildCommand()", "# parseStdout()"], pal="ui", body=9.8, name_size=11.4)
    uml(c, B, "RecordingService", 790, ye, 240, "RecordingService", None,
        attrs=["- process : Process"],
        methods=["+ start(meetingNo, cam, mic, …)", "+ stopAndWait() : RecordingResult",
                 "+ isRecording() : boolean"], pal="service", body=9.8)
    uml(c, B, "RecordingResult", 1062, ye, 210, "RecordingResult", "«record»",
        attrs=["boolean ok", "String relativePath", "long bytes", "long elapsedMs",
               "String message"], pal="service", body=9.8, name_size=11.8)
    uml(c, B, "FfmpegCommandBuilder", 1296, ye, 264, "FfmpegCommandBuilder", "«utility»",
        methods=["+ screenCapture(fps, width)", "+ cameraCapture(device, width)",
                 "+ micCapture(device)", "+ recording(no, cam, mic, …)"], pal="service", body=9.8,
        name_size=11.4)

    # ---------- 聚合：MediaClient ◇— 四个成员（顶部四条通道） ----------
    mb = B["MediaClient"]
    targets = [("AudioPlayer", yb - 50, 60), ("FrameReassembler", yb - 38, 110),
               ("UdpMediaSender", yb - 26, 160), ("SignalingChannel", yb - 14, 210)]
    for key, cy, x0 in targets:
        t = B[key]
        tx = t[0] + t[2] / 2
        bk = diamond(c, (mb[0] + x0, mb[1]), 90, 13, LINE, hollow=True)
        c.polyline([bk, (mb[0] + x0, cy), (tx, cy), (tx, t[1])], color=LINE, width=1.8)

    # ---------- 聚合：MeetingMediaServer ◇— RoomRegistry ◇— Room ◇— RoomMember ----------
    s = B["MeetingMediaServer"]
    rr = B["RoomRegistry"]
    bk = diamond(c, (s[0] + s[2], s[1] + s[3] / 2), 180, 13, LINE, hollow=True)
    c.line(bk[0], s[1] + s[3] / 2, rr[0], rr[1] + rr[3] / 2, LINE, 1.8)
    bk = diamond(c, (rr[0] + rr[2], rr[1] + rr[3] / 2), 180, 13, LINE, hollow=True)
    c.line(bk[0], rr[1] + rr[3] / 2, B["Room"][0], B["Room"][1] + B["Room"][3] / 2, LINE, 1.8)
    bk = diamond(c, (B["Room"][0] + B["Room"][2], B["Room"][1] + B["Room"][3] / 2), 180, 13, LINE, hollow=True)
    c.line(bk[0], B["Room"][1] + B["Room"][3] / 2, B["RoomMember"][0], B["RoomMember"][1] + B["RoomMember"][3] / 2, LINE, 1.8)
    mx_ = (B["Room"][0] + B["Room"][2] + B["RoomMember"][0]) / 2
    my_ = B["Room"][1] + B["Room"][3] / 2
    lbl(c, mx_, my_ - 13, "成员", size=9.2, color="#334455")
    lbl(c, mx_, my_ + 12, "0..*", size=8.8, color=GREY)
    # RoomMember —— ClientConnection（关联）
    c.line(B["RoomMember"][0] + B["RoomMember"][2], B["RoomMember"][1] + B["RoomMember"][3] / 2,
           B["ClientConnection"][0], B["ClientConnection"][1] + B["ClientConnection"][3] / 2, LINE, 1.8)

    # ---------- 聚合：MeetingMediaServer ◇— ClientConnection（上方通道） ----------
    bk = diamond(c, (s[0] + 330, s[1]), 90, 13, LINE, hollow=True)
    cc = B["ClientConnection"]
    c.polyline([bk, (s[0] + 330, 500), (cc[0] + 60, 500), (cc[0] + 60, cc[1])], color=LINE, width=1.8)
    lbl(c, 1150, 477, "组合 · 每条连接一个 ClientConnection", size=9.6)

    # ---------- 采集侧关系 ----------
    # 继承：三个子类 → AbstractFfmpegCapture（实线 + 空心三角）
    ab = B["AbstractFfmpegCapture"]
    for key in ("ScreenCapture", "CameraCapture"):
        b = B[key]
        hollow_to(c, (b[0] + b[2] / 2, b[1]), (b[0] + b[2] / 2, ab[1] + ab[3]), solid=True)
    mc = B["MicCapture"]
    c.line(mc[0] + mc[2] / 2, mc[1], mc[0] + mc[2] / 2, 857, LINE, 1.9)
    c.line(mc[0] + mc[2] / 2, 857, 600, 857, LINE, 1.9)
    c.line(600, 857, 600, ab[1] + ab[3] + 11, LINE, 1.9)
    tri(c, (600, ab[1] + ab[3]), -90, 11, LINE, hollow=True)
    # 实现：AbstractFfmpegCapture ⇢ MediaCapture
    hollow_to(c, (ab[0], ab[1] + ab[3] / 2 + 10), (B["MediaCapture"][0] + B["MediaCapture"][2], B["MediaCapture"][1] + B["MediaCapture"][3] / 2))
    # 聚合：CaptureManager ◇— MediaCapture（上方通道 675）
    cm_ = B["CaptureManager"]
    bk = diamond(c, (cm_[0] + 130, cm_[1]), 90, 13, LINE, hollow=True)
    c.polyline([bk, (cm_[0] + 130, 675), (B["MediaCapture"][0] + 115, 675),
                (B["MediaCapture"][0] + 115, B["MediaCapture"][1])], color=LINE, width=1.8)
    lbl(c, 430, 666, "组合 · 3 路采集（运行时创建）", size=9.6)
    # 依赖：CaptureManager ⇢ DeviceDetector
    dep_to(c, (cm_[0] + cm_[2], cm_[1] + cm_[3] / 2), (B["DeviceDetector"][0], B["DeviceDetector"][1] + B["DeviceDetector"][3] / 2 + 10))
    # 依赖：RecordingService ⇢ RecordingResult（横向）
    rs = B["RecordingService"]
    rres = B["RecordingResult"]
    dep_to(c, (rs[0] + rs[2], rs[1] + 40), (rres[0], rres[1] + 40), size=8)
    # 依赖：RecordingService ⇢ FfmpegCommandBuilder（上方通道 857）
    fb = B["FfmpegCommandBuilder"]
    c.line(rs[0] + 110, rs[1], rs[0] + 110, 857, LINE, 1.7, dash=(5, 4))
    c.line(rs[0] + 110, 857, fb[0] + 130, 857, LINE, 1.7, dash=(5, 4))
    c.line(fb[0] + 130, 857, fb[0] + 130, fb[1] + 9, LINE, 1.7, dash=(5, 4))
    c.arrowhead(fb[0] + 130, fb[1] - 12, fb[0] + 130, fb[1], LINE, size=9, open_=True)
    lbl(c, 1120, 848, "«依赖» 拼装 ffmpeg 命令行", size=9.6)

    # ---------- 图例 ----------
    legend_class(c, 30, 1018, 760)
    c.text(810, 1022, "注：PacketCodec / PacketHeader 被 UdpMediaSender、FrameReassembler 依赖；SignalMessage 被 SignalingChannel、MeetingMediaServer 依赖（虚线略）。",
           size=9.8, color="#4A5560")
    c.text(810, 1038, "JpegFrameParser 供 ScreenCapture / CameraCapture 切帧，PcmFrameSlicer 供 MicCapture 切帧；MediaClient 实现 capture.FrameSink（采集回调入口）；",
           size=9.8, color="#4A5560")
    c.text(810, 1054, "MediaServerMain 为独立启动入口；MediaSettings 为 Config 门面（均未画）。", size=9.8, color="#4A5560")
    c.save(out("11_类图_媒体子系统.png"))


# ======================================================================
# 时序图通用
# ======================================================================

def s_head(c, cx, w, label, pal="ui", y=96, h=42, size=11.0, sub=None):
    fill, border, dcolor = PALETTE[pal]
    c.rrect(cx - w / 2, y, w, h, fill=fill, outline=border, radius=8, width=2.0)
    if sub:
        c.text_c(cx, y + h / 2 - 9, label, size=size, bold=True, color=dcolor)
        c.text_c(cx, y + h / 2 + 9, sub, size=9.2, color=dcolor)
    else:
        c.text_c(cx, y + h / 2, label, size=size, bold=True, color=dcolor)
    return y + h


def s_life(c, cx, y1, y2, color="#8A97A6"):
    c.line(cx, y1, cx, y2, color, 1.4, dash=(4, 4))


def s_act(c, cx, y1, y2, fill="#DCE7F5", border="#7E9CC0"):
    c.rect(cx - 5, y1, 10, y2 - y1, fill=fill, outline=border, width=1.3)


def s_frame(c, x1, y1, x2, y2, tag, guard=None):
    c.rect(x1, y1, x2 - x1, y2 - y1, fill=None, outline="#6B7A90", width=1.6)
    tw = c.tw(tag, 10.2, True) + 14
    c.rect(x1, y1, tw, 18, fill="#6B7A90", outline="#6B7A90")
    c.text_c(x1 + tw / 2, y1 + 9, tag, size=10.2, bold=True, color="#FFFFFF")
    if guard:
        lbl_l(c, x1 + tw + 8, y1, guard, size=9.8, color="#44515E")


def s_msg(c, x1, x2, y, text, kind="call", num=None, color=FG, size=10.6):
    txt = (("%d. " % num) if num is not None else "") + text
    if kind == "self":
        c.line(x1, y - 5, x1 + 34, y - 5, color, 1.8)
        c.line(x1 + 34, y - 5, x1 + 34, y + 11, color, 1.8)
        c.arrowhead(x1, y - 6, x1 + 34, y + 11, color, size=7)
        c.arrowhead(x1 + 34, y + 11, x1, y + 12, color, size=7)
        lbl_l(c, x1 + 42, y + 3, txt, size=size, color=color)
        return
    if kind == "return":
        c.line(x1, y, x2, y, color, 1.5, dash=(6, 4))
        c.arrowhead(x1, y, x2, y, color, size=8, open_=True)
    else:
        xe = x2 - 3 if x2 > x1 else x2 + 3
        c.line(x1, y, xe, y, color, 1.9)
        c.arrowhead(x1, y, x2, y, color, size=8)
    lbl(c, (x1 + x2) / 2, y - 10, txt, size=size, color=color)


def render_seq(c, X, rows, top, step, canvas_w, acts=None):
    """rows: ("call",a,b,text) ("ret",a,b,text) ("self",a,text) ("frame",tag,guard[,extra])
    ("else",guard) ("endframe",)。自动编号；先画激活条与外框，再画消息。
    acts: [(key, 起始消息号, 结束消息号), ...] 激活条按消息号自动对齐。"""
    y = top
    ops = []
    frames = []
    stack = []
    n = 0
    for r in rows:
        k = r[0]
        if k == "frame":
            y += 18          # 外框前留白：让上一行标签与外框/guard 不叠
            f = {"tag": r[1], "guard": r[2], "extra": (r[3] if len(r) > 3 else 0),
                 "y1": y - 30, "y2": None, "div": [], "xs": []}
            stack.append(f)
            frames.append(f)
            y += 6           # 框内首条消息再下移：与贴在框线上的 guard 拉开

        elif k == "else":
            y += 12          # 分支分隔留白
            stack[-1]["div"].append((y - 26, r[1]))
        elif k == "endframe":
            f = stack.pop()
            f["y2"] = y - 24
        else:
            n += 1
            if k == "self":
                ops.append(("self", y, r[1], None, r[2], n))
                xs = [X[r[1]]]
            else:
                ops.append((k, y, r[1], r[2], r[3], n))
                xs = [X[r[1]], X[r[2]]]
            for f in stack:
                f["xs"].extend(xs)
            y += step
    for key, n1, n2 in (acts or []):
        s_act(c, X[key], top + (n1 - 1) * step - 9, top + (n2 - 1) * step + 9)
    for f in frames:
        xs = f["xs"] or [0]
        x1 = max(16, min(xs) - 52)
        x2 = min(canvas_w - 16, max(xs) + 52 + f["extra"])
        s_frame(c, x1, f["y1"], x2, f["y2"], f["tag"], f["guard"])
        for dy, g in f["div"]:
            c.line(x1, dy, x2, dy, "#8A97A6", 1.2, dash=(4, 4))
            lbl_l(c, x1 + 12, dy, g, size=9.8, color="#4A5560")
    for op in ops:
        kind = op[0]
        if kind == "self":
            _, yy, a, _, text, num = op
            s_msg(c, X[a], None, yy, text, kind="self", num=num)
        elif kind == "ret":
            _, yy, a, b, text, num = op
            s_msg(c, X[a], X[b], yy, text, kind="return", num=num)
        else:
            _, yy, a, b, text, num = op
            s_msg(c, X[a], X[b], yy, text, kind="call", num=num)
    return y


def seq_legend(c, x, y, w):
    c.rrect(x, y, w, 30, fill="#FCFCFD", outline="#B8C2CC", radius=8, width=1.2)
    c.text(x + 12, y + 15, "图例：实线实心箭头=同步调用 / 虚线开放箭头=返回 · 细长条=激活期 · opt/alt 外框=条件分支（[guard]） · 编号=消息顺序",
           size=9.8, color="#44515E", anchor="lm")


# ======================================================================
# 图 3-5 登录时序图
# ======================================================================

def fig12():
    W, H = 1400, 832
    c = Canvas(W, H)
    c.text_c(W / 2, 26, "图 3-12  用户登录时序图（UserServiceImpl.login · 密码校验 · 会员到期回写）", size=21, bold=True, color=INK)
    c.text_c(W / 2, 52, "失败统一抛 BusinessException(AUTH_FAILED)「账号或密码错误」（不区分账号不存在 / 密码错）；VIP 已到期则回写 NORMAL 并在 LoginResult.expired 提示",
             size=10.8, color=GREY)
    X = {"user": 90, "lv": 300, "us": 560, "ud": 800, "db": 1020, "pw": 1240}
    c.actor(X["user"], 76, "用户")
    s_head(c, X["lv"], 130, "LoginView", "ui", y=96, h=40)
    s_head(c, X["us"], 150, "UserService", "service", y=96, h=40, sub="UserServiceImpl")
    s_head(c, X["ud"], 120, "UserDao", "dao", y=96, h=40, sub="JdbcUserDao")
    s_head(c, X["db"], 120, "MySQL", "db", y=96, h=40, sub="t_user")
    s_head(c, X["pw"], 140, "PasswordUtil", "infra", y=96, h=40)
    y_end = 786
    for k, cx in X.items():
        s_life(c, cx, 176 if k == "user" else 140, y_end)


    rows = [
        ("call", "user", "lv", "输入会员名称 + 密码，点击「登录」"),
        ("call", "lv", "us", "login(memberName, password)"),
        ("call", "us", "ud", "findByMemberName(name)"),
        ("call", "ud", "db", "SELECT * FROM t_user WHERE member_name = ?"),
        ("ret", "db", "ud", "User 或 null"),
        ("ret", "ud", "us", "User 或 null"),
        ("frame", "opt", "[ user == null ] 失败的两种情况走同一出口", 250),
        ("self", "us", "throw BusinessException(AUTH_FAILED)"),
        ("ret", "us", "lv", "AUTH_FAILED「账号或密码错误」（登录页提示并停留）"),
        ("endframe",),
        ("call", "us", "pw", "verify(password, salt, passwordHash)"),
        ("ret", "pw", "us", "true / false（false → 同样抛 AUTH_FAILED）"),
        ("self", "us", "会员判定：userType == VIP 且 memberEndTime < now ?"),
        ("frame", "opt", "[ VIP 且已到期 ] 到期降级：允许登录，回写 NORMAL"),
        ("call", "us", "ud", "updateAfterRecharge(id, NORMAL, start, end)"),
        ("endframe",),
        ("call", "us", "ud", "updateLoginTime(id, now)"),
        ("call", "ud", "db", "UPDATE t_user SET last_login_time = ?"),
        ("ret", "us", "lv", "LoginResult(user, expired, message)"),
        ("self", "lv", "setCurrentUser(user) → 关闭登录页，打开 MainView"),
    ]
    render_seq(c, X, rows, top=206, step=34, canvas_w=W,
               acts=[("us", 2, 15), ("ud", 3, 14), ("db", 4, 14), ("pw", 9, 10)])
    seq_legend(c, 30, 796, 1340)
    c.save(out("12_时序图_登录.png"))


# ======================================================================
# 图 3-6 会员充值时序图
# ======================================================================

def fig13():
    W, H = 1500, 900
    c = Canvas(W, H)
    c.text_c(W / 2, 26, "图 3-13  会员充值时序图（模拟收银台 · 事务落单 · 有效期顺延）", size=21, bold=True, color=INK)
    c.text_c(W / 2, 52, "套餐：MONTH 30 天 ¥30.00 / QUARTER 90 天 ¥68.00 / YEAR 120 天 ¥198.00；未到期 end=原 end+D、start 不变；首次或已到期 start=T、end=T+D",
             size=10.8, color=GREY)
    X = {"user": 80, "rv": 270, "pay": 480, "rs": 720, "ud": 960, "od": 1160, "db": 1390}
    c.actor(X["user"], 76, "用户")
    s_head(c, X["rv"], 140, "RechargeView", "ui", y=96, h=40)
    s_head(c, X["pay"], 140, "模拟收银台", "ui", y=96, h=40, sub="PayDialog")
    s_head(c, X["rs"], 170, "RechargeService", "service", y=96, h=40, sub="RechargeServiceImpl")
    s_head(c, X["ud"], 120, "UserDao", "dao", y=96, h=40)
    s_head(c, X["od"], 170, "RechargeOrderDao", "dao", y=96, h=40)
    s_head(c, X["db"], 130, "MySQL", "db", y=96, h=40, sub="t_user / t_recharge_order")
    y_end = 812
    for k, cx in X.items():
        s_life(c, cx, 176 if k == "user" else 140, y_end)

    rows = [
        ("call", "user", "rv", "选套餐：月 30 天/¥30 · 季 90 天/¥68 · 年 120 天/¥198"),
        ("call", "rv", "pay", "打开模拟收银台（套餐名、金额）"),
        ("frame", "alt", "[ 用户取消支付 ]", 0),
        ("ret", "pay", "user", "关闭对话框：不落单、不改数据（流程结束）"),
        ("else", "[ 确认支付：选 ALIPAY_SIM / WECHAT_SIM ]"),
        ("call", "user", "pay", "选支付方式 → 点击「确认支付」"),
        ("call", "pay", "rs", "recharge(userId, type, payMethod)"),
        ("endframe",),
        ("call", "rs", "db", "setAutoCommit(false)  开启事务"),
        ("call", "rs", "ud", "findByIdForUpdate(userId, conn)"),
        ("call", "ud", "db", "SELECT … FROM t_user WHERE id = ? FOR UPDATE"),
        ("ret", "db", "rs", "User（行锁，事务内）"),
        ("self", "rs", "T = now，D = days；未到期：end = 原end + D；否则 start = T、end = T + D"),
        ("call", "rs", "od", "insertIfAbsent(order, conn)｜order_no = SM+yyyyMMddHHmmss+4 位随机（冲突重试）"),
        ("call", "od", "db", "INSERT INTO t_recharge_order"),
        ("call", "rs", "ud", "updateAfterRecharge(userId, 'VIP', afterStart, afterEnd, conn)"),
        ("call", "ud", "db", "UPDATE t_user SET user_type='VIP', member_start_time, member_end_time"),
        ("call", "rs", "db", "commit()"),
        ("ret", "rs", "pay", "RechargeOrder（orderNo、afterEndTime）"),
        ("ret", "pay", "rv", "充值成功"),
        ("ret", "rv", "user", "「充值成功！会员有效期至 yyyy-MM-dd HH:mm:ss」"),
    ]
    render_seq(c, X, rows, top=246, step=30, canvas_w=W,
               acts=[("pay", 4, 5), ("rs", 5, 16), ("ud", 7, 14), ("od", 11, 12), ("db", 6, 15)])
    seq_legend(c, 30, 824, 1440)
    c.text(30, 870, "异常分支：任一步抛异常 → rollbackQuietly(conn) 整体回滚并提示「充值失败，请重试」；order_no 冲突时重试生成（不覆盖已有订单）。",
           size=9.9, color="#4A5560")
    c.save(out("13_时序图_会员充值.png"))


# ======================================================================
# 图 3-7 会议开始与录制结束时序图
# ======================================================================

def fig14():
    W, H = 1600, 1052
    c = Canvas(W, H)
    c.text_c(W / 2, 26, "图 3-14  会议开始与录制结束时序图", size=21, bold=True, color=INK)
    c.text_c(W / 2, 52, "开始：MeetingService.start（状态机 SCHEDULED→ONGOING）→ 广播 MEETING_STARTED → 主持人端起采集与录制；结束：先落盘校验 markRecording，再 end + 广播 MEETING_ENDED，最后触发纪要",
             size=10.8, color=GREY)
    X = {"ui": 95, "guest": 305, "ms": 515, "mc": 715, "srv": 915, "rec": 1105, "ff": 1300, "db": 1490}
    s_head(c, X["ui"], 190, "主持人 UI", "ui", y=92, h=44, sub="MeetingRoomController")
    s_head(c, X["guest"], 150, "参会者 UI", "ui", y=92, h=44, sub="MeetingRoomView")
    s_head(c, X["ms"], 165, "MeetingService", "service", y=92, h=44)
    s_head(c, X["mc"], 130, "MediaClient", "media", y=92, h=44)
    s_head(c, X["srv"], 175, "MeetingMediaServer", "media", y=92, h=44)
    s_head(c, X["rec"], 155, "RecordingService", "media", y=92, h=44)
    s_head(c, X["ff"], 145, "FFmpeg 录制子进程", "media", y=92, h=44)
    s_head(c, X["db"], 130, "t_meeting", "db", y=92, h=44, sub="MySQL")
    y_end = 1002
    for cx in X.values():
        s_life(c, cx, 140, y_end)

    rows = [
        ("call", "ui", "ms", "start(meetingNo, operatorId)"),
        ("call", "ms", "db", "assertHost + 状态机校验；UPDATE actual_start_time, status='ONGOING'"),
        ("ret", "ms", "ui", "Meeting（ONGOING）"),
        ("call", "ui", "mc", "startMeeting(meetingNo)"),
        ("call", "mc", "srv", "START{meetingNo}（TCP 9527 · NDJSON 行协议）"),
        ("call", "srv", "guest", "MEETING_STARTED（广播）"),
        ("ret", "srv", "ui", "MEETING_STARTED（响应）"),
        ("self", "ui", "CaptureManager.startAll(true, true, true) → 三路 FFmpeg 采集"),
        ("call", "ui", "rec", "start(meetingNo, cam, mic, cameraName, micName)"),
        ("call", "rec", "ff", "ProcessBuilder 启动录制：gdigrab + dshow 摄像头 overlay + aac"),
        ("ret", "rec", "ui", "RecordingResult(ok=true) → UI 显示「录制中 ●」计时"),
        ("frame", "alt", "[ 非主持人 / 状态不符 ] 业务层 + 服务端双重校验", 60),
        ("ret", "ms", "guest", "BusinessException(FORBIDDEN)「仅会议主持人可执行该操作」"),
        ("ret", "mc", "guest", "MediaException(FORBIDDEN)（服务端二次校验）"),
        ("endframe",),
        ("self", "ui", "点「结束会议」→ CaptureManager.stopAll()（三路采集先停）"),
        ("call", "ui", "rec", "stopAndWait()"),
        ("call", "rec", "ff", "stdin 写 'q' → waitFor(8s)"),
        ("ret", "ff", "rec", "正常退出：写 moov（+faststart 可播），落盘 recordings/meeting_{no}.mp4"),
        ("ret", "rec", "ui", "RecordingResult(ok=true, path, bytes, elapsedMs)"),
        ("frame", "opt", "[ 8s 未退出 ]", 130),
        ("call", "rec", "ff", "taskkill /F /T /PID → 仍未退则 destroyForcibly()"),
        ("endframe",),
        ("call", "ui", "ms", "markRecording(no, SAVED, path, size, duration)"),
        ("call", "ui", "ms", "end(meetingNo, operatorId)"),
        ("call", "ms", "db", "assertHost + ONGOING→ENDED；UPDATE actual_end_time, duration_sec, status"),
        ("ret", "ms", "ui", "Meeting（ENDED）"),
        ("call", "ui", "mc", "endMeeting(meetingNo)"),
        ("call", "mc", "srv", "END{meetingNo}（TCP 9527）"),
        ("call", "srv", "guest", "MEETING_ENDED（广播；5s 后关闭该房间所有连接）"),
        ("self", "ui", "MinutesService.generateAsync(meetingNo) → 触发纪要（见图 3-15）"),
    ]
    render_seq(c, X, rows, top=206, step=28, canvas_w=W,
               acts=[("ms", 1, 23), ("srv", 5, 7), ("srv", 25, 26), ("mc", 4, 5), ("mc", 24, 25),
                     ("rec", 9, 19), ("ff", 10, 11), ("ff", 16, 19)])
    seq_legend(c, 30, 1012, 1540)
    c.save(out("14_时序图_会议开始与录制结束.png"))


# ======================================================================
# 图 3-8 纪要生成与查询时序图
# ======================================================================

def fig15():
    W, H = 1600, 1032
    c = Canvas(W, H)
    c.text_c(W / 2, 26, "图 3-15  会议纪要生成与关键字查询时序图", size=21, bold=True, color=INK)
    c.text_c(W / 2, 52, "生成：end 后后台单线程「抽 wav → 起 whisper 服务 → 转写 → 组文 → 落盘 → 入库 → 发事件」；查询：search(userId, keyword) 按成员表隔离 + 多词 AND",
             size=10.8, color=GREY)
    X = {"ui": 110, "ms": 310, "db": 510, "ff": 710, "pm": 910, "ws": 1110, "wc": 1310, "bus": 1510}
    s_head(c, X["ui"], 200, "UI", "ui", y=92, h=44, sub="MinutesQueryView / 详情 / Toast")
    s_head(c, X["ms"], 180, "MinutesServiceImpl", "service", y=92, h=44, sub="后台单线程 executor")
    s_head(c, X["db"], 145, "t_minutes", "db", y=92, h=44, sub="MySQL")
    s_head(c, X["ff"], 150, "FFmpeg 抽 wav 子进程", "media", y=92, h=44)
    s_head(c, X["pm"], 185, "WhisperProcessManager", "whisper", y=92, h=44)
    s_head(c, X["ws"], 165, "whisper_server.py", "whisper", y=92, h=44, sub="127.0.0.1:8790")
    s_head(c, X["wc"], 200, "OpenAiCompatible", "whisper", y=92, h=44, sub="WhisperClient")
    s_head(c, X["bus"], 140, "AppEventBus", "app", y=92, h=44, sub="观察者")
    y_end = 973
    for cx in X.values():
        s_life(c, cx, 140, y_end)

    rows = [
        ("call", "ui", "ms", "generateAsync(meetingNo)（end 后自动触发；立即返回 CompletableFuture）"),
        ("call", "ms", "db", "MinutesDao.upsert(status='PENDING')"),
        ("call", "ms", "ff", "ffmpeg -i mp4 -vn -ac 1 -ar 16000 -c:a pcm_s16le tmp/xx.wav（waitFor 120s）"),
        ("ret", "ff", "ms", "退出码 0 → wav 落盘（tmp 目录）"),
        ("call", "ms", "pm", "ensureRunning()"),
        ("call", "pm", "ws", "GET /health（1s 超时）"),
        ("ret", "ws", "pm", "不通 → ProcessBuilder(python, whisper_server.py) 拉起，每 2s 轮询 ≤120s"),
        ("ret", "pm", "ms", "服务就绪（/health 200 ok）"),
        ("call", "ms", "wc", "transcribe(wav, \"zh\")"),
        ("call", "wc", "ws", "POST /v1/audio/transcriptions（multipart：file / model / language）"),
        ("ret", "ws", "wc", "{\"text\": \"…\", \"segments\": […] }"),
        ("ret", "wc", "ms", "TranscribeResult(text, elapsedMs, model, segments)"),
        ("self", "ms", "MinutesGenerator.build(...) + KeywordExtractor.extract(title, text, names)"),
        ("self", "ms", "写 minutes/meeting_{no}.txt（UTF-8 · 抬头 + 免责说明 + 带时间戳全文）"),
        ("call", "ms", "db", "upsert(status='DONE'：content / keywords / file_path / word_count / transcribe_ms / model)"),
        ("call", "ms", "bus", "publish(MinutesReadyEvent(meetingNo))"),
        ("call", "bus", "ui", "onMinutesReady → Toast「会议纪要已生成」"),
        ("frame", "alt", "[ 任一步异常 ] 兜底", 0),
        ("call", "ms", "db", "upsert(status='FAILED', error_msg=原因)"),
        ("call", "ms", "bus", "publish(MinutesFailedEvent(meetingNo, reason))"),
        ("ret", "bus", "ui", "显示失败原因 + 「重新生成」→ retry(minutesId, operatorId)（retry_count+1）"),
        ("endframe",),
        ("call", "ui", "ms", "① 用户输入关键字，点「查询」→ search(userId, keyword)"),
        ("self", "ms", "校验：非空 / ≤30 字 / ≤5 词 → 转义 % _ \\ → 按空白拆词"),
        ("call", "ms", "db", "MinutesDao.search(userId, patterns)：EXISTS(t_meeting_member) + 每词三列 LIKE 以 AND 连接"),
        ("ret", "db", "ms", "List<Minutes>（status='DONE' · ORDER BY create_time DESC · LIMIT 50）"),
        ("ret", "ms", "ui", "List<Minutes> → 结果列表（高亮命中片段）"),
        ("call", "ui", "ms", "② 双击某行「查看」→ readContentFile(minutes)"),
        ("self", "ms", "FileUtil.resolveSafe 白名单校验后读 minutes/meeting_{no}.txt（读不到回退 content）"),
        ("ret", "ms", "ui", "纪要全文 → MinutesDetailView 只读展示"),
    ]
    render_seq(c, X, rows, top=200, step=27, canvas_w=W,
               acts=[("ms", 1, 28), ("db", 2, 2), ("db", 15, 15), ("db", 18, 18), ("db", 23, 24),
                     ("ff", 3, 4), ("pm", 5, 8), ("ws", 6, 7), ("ws", 10, 11), ("wc", 9, 12),
                     ("bus", 16, 17), ("bus", 19, 20)])
    seq_legend(c, 30, 985, 1540)
    c.save(out("15_时序图_纪要生成与查询.png"))


if __name__ == "__main__":
    fig10()
    fig11()
    fig12()
    fig13()
    fig14()
    fig15()
