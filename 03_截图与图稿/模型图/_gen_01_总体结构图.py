# -*- coding: utf-8 -*-
"""图 3-1 系统总体结构图（分层架构）"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from _绘制工具 import Canvas, PALETTE

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "01_系统总体结构图.png")
c = Canvas(1560, 1160)

c.text_c(780, 26, "智能会议系统 总体结构（分层架构）", size=24, bold=True, color="#1F2A36")
c.text_c(780, 56, "分层单向依赖：ui → app → service → dao → util；service → media / whisper；全部界面纯 Java 代码构建（JavaFX 21.0.6）",
         size=13, color="#555555")


def band(y, h, name, sub, pal):
    fill, border, dcolor = PALETTE[pal]
    c.rrect(30, y, 1500, h, fill="#FCFCFC", outline=border, radius=10, width=1.6)
    c.rrect(30, y, 118, h, fill=border, outline=border, radius=10, width=0)
    c.rect(30 + 118 - 12, y + 2, 12, h - 4, fill="#FCFCFC")
    c.rect(30, y + 2, 118 - 14, h - 4, fill=border)
    c.rrect(30, y, 105, h, fill=border, outline=border, radius=10, width=0)
    c.text_c(82, y + h / 2 - 12, name, size=15, bold=True, color="#FFFFFF")
    c.text_c(82, y + h / 2 + 12, sub, size=11.5, color="#FFFFFF")


def row_boxes(x0, y, items, w, h, gap, pal, tsize=13, bsize=11.5, lines_map=None):
    x = x0
    for it in items:
        lines = (lines_map or {}).get(it)
        c.box(x, y, w, h, it, lines, pal=pal, title_size=tsize, body_size=bsize)
        x += w + gap


# ---------- 1 表现层 ----------
band(80, 168, "表现层", "ui", "ui")
row1 = ["LoginView 登录", "RegisterView 注册", "MainView 主壳（左侧导航）", "ProfileView 个人中心", "RechargeView 会员充值"]
row2 = ["MeetingCreateView 创建会议", "MeetingJoinView 加入会议", "MeetingRoomView + Controller", "MinutesQueryView 纪要查询", "MinutesDetailView 纪要详情"]
c.box(152, 92, 1368, 70, None, None, pal="white")  # 外框留白（视觉分组）
for i in range(5):
    c.box(164 + i * 268, 98, 252, 56, row1[i], None, pal="ui", title_size=13.5)
    c.box(164 + i * 268, 160, 252, 56, row2[i], None, pal="ui", title_size=13.5)
c.text_c(780, 236, "UiCommon（弹窗/Toast/样式工具） · SessionContext（登录会话） · ViewNavigator（页面切换） · ui/app.css",
         size=12, color="#1F4E79")

# ---------- 2 应用装配层 ----------
band(258, 80, "装配层", "app", "app")
apps = ["SmartMeetingApp（JavaFX 入口）", "AppContext（手工装配 · 工厂）", "AppEventBus（观察者）", "MediaServerBootstrap"]
for i, a in enumerate(apps):
    c.box(170 + i * 338, 272, 320, 50, a, None, pal="app", title_size=13.5)

# ---------- 3 业务服务层 ----------
band(348, 122, "业务层", "service", "service")
svcs = ["UserService（接口+Impl）", "RechargeService（接口+Impl）", "MeetingService（接口+Impl）", "MinutesService（接口+Impl）"]
for i, s in enumerate(svcs):
    c.box(170 + i * 340, 362, 322, 46, s, None, pal="service", title_size=13.5)
c.box(170, 414, 322, 44, "MinutesGenerator（纪要模板组装）", None, pal="service", title_size=12.5)
c.box(502, 414, 322, 44, "KeywordExtractor（关键词提取）", None, pal="service", title_size=12.5)
c.text_c(1216, 424, "业务规则：注册校验 · 登录与到期降级 · 会员 30/90/120 天", size=11.5, color="#7A5510")
c.text_c(1216, 446, "顺延或重算 · 会议状态机与主持人权限 · 纪要生成编排 · 关键字查询", size=11.5, color="#7A5510")

# ---------- 4 会议媒体子系统 ----------
band(480, 244, "会议媒体", "media", "media")
c.text_c(850, 500, "FFmpeg 子进程采集 → stdout 切 MJPEG / PCM 帧 → UDP:9528 分片 → 服务端单播转发 → ImageView / SourceDataLine；主持人端 FFmpeg 录制（画中画 + AAC），q 优雅收尾",
         size=12, color="#7A3512")
groups = [
    ("protocol 协议", ["MessageType 枚举", "SignalMessage 信封", "PacketHeader 28B 包头", "PacketCodec 编解码/分片"], 230),
    ("server 媒体服务", ["MeetingMediaServer", "RoomRegistry / Room", "RoomMember", "ClientConnection", "MediaServerMain（独立启动）"], 248),
    ("client 客户端", ["MediaClient 门面", "SignalingChannel（NDJSON）", "UdpMediaSender（有界队列）", "FrameReassembler 重组", "MediaListener 回调"], 248),
    ("capture 采集", ["MediaCapture <<接口>>", "AbstractFfmpegCapture（模板方法）", "ScreenCapture / CameraCapture / MicCapture", "CaptureManager / JpegFrameParser", "PcmFrameSlicer / DeviceDetector"], 372),
    ("record / audio", ["RecordingService", "FfmpegCommandBuilder", "AudioPlayer", "MediaState"], 242),
]
x = 160
for title, lines, w in groups:
    c.box(x, 520, w, 190, title, lines, pal="media", title_size=13, body_size=11.5, body_gap=5, body_align="left")
    x += w + 10

# ---------- 5 智能语音子系统 ----------
band(736, 118, "智能语音", "whisper", "whisper")
wh = ["WhisperClient <<接口>>", "OpenAiCompatibleWhisperClient", "MockWhisperClient", "WhisperClientFactory", "WhisperProcessManager", "MultipartBodyBuilder"]
for i, w in enumerate(wh):
    c.box(160 + i * 230, 766, 220, 52, w, None, pal="whisper", title_size=12.5)
c.text_c(850, 836, "HTTP multipart POST /v1/audio/transcriptions（OpenAI 兼容）→ 本地 whisper_server.py（127.0.0.1:8790，faster-whisper small / CPU int8）",
         size=12, color="#4B2E7A")

# ---------- 6 数据访问层 ----------
band(866, 104, "数据访问层", "dao", "dao")
daos = ["UserDao", "RechargeOrderDao", "MeetingDao", "MeetingMemberDao", "MinutesDao", "MeetingEventDao"]
for i, d in enumerate(daos):
    c.box(164 + i * 214, 888, 200, 44, d, None, pal="dao", title_size=13.5)
c.text_c(850, 950, "实现：impl.JdbcUserDao · JdbcRechargeOrderDao · JdbcMeetingDao · JdbcMeetingMemberDao · JdbcMinutesDao · JdbcMeetingEventDao（全部 PreparedStatement 参数化）",
         size=12, color="#1E5454")

# ---------- 7 基础设施层 + 外部系统 ----------
band(982, 142, "基础设施", "util · 外部", "infra")
utils1 = ["Config", "DbUtil", "JsonUtil", "PasswordUtil", "AppLogger", "FxUtil"]
utils2 = ["Validator", "FileUtil", "IdGenerator", "DateUtil", "BusinessException", "ErrorCode"]
for r, arr in enumerate([utils1, utils2]):
    for i, u in enumerate(arr):
        c.pill(160 + i * 138, 1002 + r * 44, 130, 32, u, pal="infra", size=12.5)
ext = [("MySQL 9", ["smart_meeting_pro", "6 张表 · InnoDB"], "db"),
       ("FFmpeg 7.1.1", ["gdigrab / dshow", "libx264 · aac"], "db"),
       ("Whisper 服务", ["127.0.0.1:8790", "faster-whisper small"], "whisper"),
       ("文件存储", ["recordings/ · minutes/", "logs/ · tmp/"], "note")]
x = 1020
for t, lines, pal in ext:
    c.box(x, 998, 120, 108, t, lines, pal=pal, title_size=12.5, body_size=10.5, head_h=26, body_gap=3)
    x += 126

# ---------- 层间依赖箭头 ----------
for ax in (250, 780, 1310):
    for (y1, y2) in [(248, 258), (338, 348), (470, 480), (724, 736), (854, 866), (970, 982)]:
        c.arrow(ax, y1 + 0.5, ax, y2 - 0.5, color="#7A8A99", width=2, head=6)

c.save(OUT)
