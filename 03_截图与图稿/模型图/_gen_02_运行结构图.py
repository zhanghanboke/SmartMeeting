# -*- coding: utf-8 -*-
"""图 3-2 系统运行结构图（部署/进程视角，三列布局）"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from _绘制工具 import Canvas, PALETTE

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "02_系统运行结构图.png")
c = Canvas(1560, 900)

c.text_c(780, 26, "智能会议系统 运行结构（部署 · 进程视角）", size=24, bold=True, color="#1F2A36")
c.text_c(780, 56, "同一台 Windows 演示机（或局域网多机）：进程 1 内嵌会议媒体服务；进程 2…N 通过 TCP 9527 信令 + UDP 9528 媒体接入；各客户端直连 MySQL；Whisper 服务按需拉起",
         size=12.5, color="#555555")


def panel(x, y, w, h, title, pal):
    fill, border, dcolor = PALETTE[pal]
    c.rrect(x, y, w, h, fill="#FFFFFF", outline=border, radius=12, width=2.2)
    c.rrect(x, y, w, 32, fill=border, outline=border, radius=12, width=0)
    c.rect(x, y + 20, w, 12, fill=border)
    c.text(x + 16, y + 7, title, size=13.5, bold=True, color="#FFFFFF")


# ===== 左：进程 1 =====
panel(30, 80, 570, 600, "进程 1：主持人客户端（首个启动，内嵌会议媒体服务，主持人端录制）", "ui")
left_boxes = [
    (136, 46, "JavaFX 界面（会议室）", ["屏幕 960×540 + 摄像头画中画 240×135 · 成员列表 · 录制计时 · 纪要状态"], "ui"),
    (194, 44, "MediaClient（客户端门面）", ["信令收发 · UDP 收发 · FrameReassembler 帧重组"], "media"),
    (250, 44, "CaptureManager（三路采集）", ["ScreenCapture / CameraCapture / MicCapture 启停与降级"], "media"),
    (306, 44, "RecordingService（主持人端录制）", ["ONGOING 起录 · ENDED 写 q 收尾 · 落盘校验"], "media"),
    (362, 44, "AppContext / Service / Dao", ["UserService · RechargeService · MeetingService · MinutesService · JDBC"], "service"),
    (418, 44, "MinutesService（后台单线程）", ["抽 16k wav → 转写 → 纪要 txt → t_minutes 入库 → 事件"], "service"),
    (474, 44, "WhisperProcessManager", ["/health 1s 探测 → 未启动则 ProcessBuilder 拉起 → 2s 轮询 ≤120s"], "whisper"),
    (530, 44, "AppEventBus（观察者）", ["发布 MinutesReadyEvent 等 → Platform.runLater 分发 UI"], "app"),
]
for y, h, t, lines, pal in left_boxes:
    c.box(50, y, 530, h, t, lines, pal=pal, title_size=12.5, body_size=10.3, head_h=22, body_gap=1.5)

# ===== 中：子进程与共享服务 =====
c.box(640, 136, 400, 84, "FFmpeg 采集子进程 ×3（stdout 管道）",
      ["gdigrab 桌面 1280×720 MJPEG 8fps", "dshow 摄像头 640×360 MJPEG 10fps", "dshow 麦克风 16kHz/16bit/mono PCM s16le"],
      pal="media", title_size=12.5, body_size=10.5, head_h=24, body_gap=2.5)
c.box(640, 250, 400, 86, "FFmpeg 录制子进程 ×1（主持人端）",
      ["gdigrab 桌面 + dshow 摄像头（右下角画中画 overlay）+ dshow 麦克风", "libx264 veryfast + aac → -movflags +faststart mp4", "停止：stdin 写 q → waitFor(8s) → taskkill /F /T 兜底"],
      pal="media", title_size=12.5, body_size=10.5, head_h=24, body_gap=2.5)
c.box(640, 360, 400, 100, "MeetingMediaServer（内嵌于进程 1）",
      ["TCP 9527：NDJSON 信令（AUTH/CREATE/JOIN/START/END/", "MEDIA_STATE/HEARTBEAT/MEMBER_* …）", "UDP 9528：28B 包头 + 1200B 分片；服务端单播转发", "房间内存态（RoomRegistry）· 心跳 15s 超时清扫"],
      pal="media", title_size=12.5, body_size=10.5, head_h=24, body_gap=2)
c.box(640, 482, 400, 96, "whisper_server.py（Python · Flask + faster-whisper）",
      ["127.0.0.1:8790 · GET /health", "POST /v1/audio/transcriptions（OpenAI 兼容 multipart）", "模型 small（tools/whisper/models）· CPU int8 · VAD 过滤"],
      pal="whisper", title_size=12.5, body_size=10.5, head_h=24, body_gap=2)

# ===== 右：进程 2..N =====
panel(1080, 80, 450, 600, "进程 2…N：参会者客户端（同机多开 / 局域网）", "app")
right_boxes = [
    (136, 46, "JavaFX 界面（会议室）", ["对端屏幕/摄像头预览 · 成员列表 · 媒体开关标记"], "ui"),
    (194, 44, "MediaClient", ["JOIN → 收 UDP 帧 → ImageView / SourceDataLine 播放"], "media"),
    (250, 44, "CaptureManager（默认全关）", ["可手动开摄像头/麦克风（同机多实例避免抢占 dshow）"], "media"),
    (306, 44, "AppContext / Service / Dao", ["加入会议 · 查看成员 · 充值 · 纪要查询（EXISTS 隔离）"], "service"),
]
for y, h, t, lines, pal in right_boxes:
    c.box(1100, y, 410, h, t, lines, pal=pal, title_size=12.5, body_size=10.3, head_h=22, body_gap=1.5)
c.box(1100, 362, 410, 140, "角色与权限（业务层二次校验）",
      ["· 普通用户：可加入会议、可查自己参会的纪要；创建会议被拒并引导充值", "· 会员用户：可创建会议并作为主持人",
       "· 主持人：开始/结束会议、开关屏幕共享、自动录制、重新生成纪要", "· 非主持人：结束/开始按钮禁用；屏幕共享禁用；仅能预览本机设备",
       "· 年会员 120 天（任务书原文）；套餐 月30 / 季90 / 年120 天"],
      pal="note", title_size=12.5, body_size=10.3, head_h=24, body_gap=3, body_align="left")
c.box(1100, 516, 410, 58, "本地配置", ["config.properties（模板）+ config.local.properties（本机口令，不入 Git）+ -Dsm.xxx"],
      pal="infra", title_size=12.5, body_size=10.3, head_h=22, body_gap=2)

# ===== 外部系统 =====
c.box(30, 700, 470, 92, "MySQL 9.0 · 127.0.0.1:3306 · smart_meeting_pro", ["t_user · t_recharge_order · t_meeting · t_meeting_member · t_minutes · t_meeting_event", "InnoDB / utf8mb4 · 枚举存大写字符串 · 媒体服务端不碰数据库"], pal="db", title_size=12.5, body_size=10.5, head_h=24, body_gap=3)
c.box(530, 700, 480, 92, "本地文件存储（storage.root 默认 = 工程根）", ["recordings/meeting_{会议号}.mp4 · minutes/meeting_{会议号}.txt", "logs/smartmeeting.log（5MB×3）+ logs/whisper_server.log · tmp/ 临时 wav"], pal="db", title_size=12.5, body_size=10.5, head_h=24, body_gap=3)
c.box(1040, 700, 490, 92, "GitHub 公开仓库 zhanghanboke/SmartMeeting", ["git commit 分阶段留痕（源码 + 文档 + SQL + 报告）；.gitignore 排除口令/模型/exe", "报告「提交痕迹」章节引 git log 与 GitHub 页面截图"], pal="app", title_size=12.5, body_size=10.5, head_h=24, body_gap=3)

# ===== 连线 =====
# 左内部：UI ↔ MediaClient（短竖线）
c.arrow(120, 182, 120, 194, color="#7A3512", width=2, head=6, both=True)
# 采集：CaptureManager(中左) ↔ FFmpeg采集
c.arrow(580, 272, 640, 190, color="#7A3512", width=2.2, head=8, both=True)
c.text_c(596, 222, "stdout 帧", size=10.2, color="#7A3512")
# 录制：RecordingService ↔ FFmpeg录制
c.arrow(580, 328, 640, 292, color="#7A3512", width=2.2, head=8, both=True)
c.text_c(594, 322, "启/停", size=10.2, color="#7A3512")
# MediaClient ↔ MeetingMediaServer
c.arrow(580, 216, 640, 398, color="#2F4F73", width=2.2, head=8, both=True)
# MediaServer ↔ 右 MediaClient
c.arrow(1040, 398, 1100, 216, color="#2F4F73", width=2.2, head=8, both=True)
# MinutesService ↔ whisper_server
c.arrow(580, 440, 640, 512, color="#7A5AA6", width=2.2, head=8, both=True)
c.text_c(604, 486, "HTTP 8790", size=10.2, color="#4B2E7A")
# WhisperProcessManager ⇢ whisper_server（拉起）
c.arrow(580, 500, 640, 552, color="#7A5AA6", width=2, head=7, dash=(5, 4))
c.text_c(600, 540, "拉起", size=10.2, color="#4B2E7A")
# FFmpeg 录制 → 文件存储（走右侧走廊）
pts = [(1040, 320), (1060, 320), (1060, 746), (1016, 746)]
c.polyline(pts, color="#7A3512", width=2.2)
c.arrowhead(1060, 746, 1012, 746, color="#7A3512", size=8)
c.text(1002, 656, "mp4 落盘 →", size=10.5, color="#7A3512")
# 左进程 → MySQL（JDBC）
c.arrow(265, 680, 265, 700, color="#1E5454", width=2.2, head=8)
c.text(280, 682, "JDBC 3306", size=10.5, color="#1E5454")
# 右进程 → MySQL（底部走廊折线）
c.polyline([(1305, 680), (1305, 690), (470, 690), (470, 698)], color="#1E5454", width=2, dash=(5, 4))
c.arrowhead(470, 690, 470, 700, color="#1E5454", size=8)
c.text(760, 683, "JDBC 3306（各客户端直连 MySQL）", size=10.5, color="#1E5454")
# 文件 → GitHub（git push）
c.arrow(1010, 746, 1040, 746, color="#2F5D2E", width=2.2, head=8)
c.text(1016, 728, "git", size=10.2, color="#2F5D2E")

c.text(30, 812, "图例：实线箭头 = 进程/服务间调用或数据流；虚线箭头 = 进程拉起（ProcessBuilder）。进程 1 与进程 2 也可分布在局域网两台机器（media.server.host 配为进程 1 所在 IP）。",
       size=12, color="#555555")
c.text(30, 836, "采集与录制口径：FFmpeg 采集只采「本机设备」；录制由主持人客户端在会议 ONGOING 时自动启动，录制画面=主持人端桌面 + 摄像头画中画 + 麦克风。",
       size=12, color="#555555")
c.text(30, 860, "进程 2 的 MediaClient 通过 TCP 9527（NDJSON 信令）与 UDP 9528（28B 包头媒体分片）接入进程 1 的 MeetingMediaServer；未登记 UDP 地址/未开对应媒体开关的成员不会收到转发。",
       size=12, color="#555555")

c.save(OUT)
