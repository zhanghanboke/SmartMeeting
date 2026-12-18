# -*- coding: utf-8 -*-
"""生成答辩 PPT：02_答辩PPT/武商院智会_智能会议系统_答辩PPT_张涵240591023.pptx（淡蓝主题 · 18 页 · 16:9 · 含演讲者备注讲稿）"""
import os
from PIL import Image
from pptx import Presentation
from pptx.util import Inches, Pt
from pptx.dml.color import RGBColor
from pptx.enum.text import PP_ALIGN, MSO_ANCHOR
from pptx.enum.shapes import MSO_SHAPE
from pptx.oxml.ns import qn
from lxml import etree

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
OUT = os.path.join(HERE, "武商院智会_智能会议系统_答辩PPT_张涵240591023.pptx")

LOGO = os.path.join(ROOT, "01_工程源码", "SmartMeeting", "src", "main", "resources", "ui", "wbu_logo.png")
M = os.path.join(ROOT, "03_截图与图稿", "模型图")
S = os.path.join(ROOT, "03_截图与图稿", "界面截图")
E = os.path.join(ROOT, "03_截图与图稿", "测试证据")
P = os.path.join(ROOT, "03_截图与图稿", "进度与提交痕迹")
PR = os.path.join(ROOT, "02_报告")

BG = "F2F9FF"
INK = "0B2B47"
MUTED = "5B7A99"
BLUE = "3B82F6"
SKY = "38BDF8"
SOFT = "E0F2FE"
WHITE = "FFFFFF"
BORDER = "D9E8F8"
FONT = "Microsoft YaHei"

prs = Presentation()
prs.slide_width = Inches(13.333)
prs.slide_height = Inches(7.5)
BLANK = prs.slide_layouts[6]


def rgb(h):
    return RGBColor.from_string(h)


def _style_run(r, size, bold, color):
    r.font.size = Pt(size)
    r.font.bold = bold
    r.font.color.rgb = rgb(color)
    r.font.name = FONT
    rPr = r._r.get_or_add_rPr()
    ea = rPr.find(qn("a:ea"))
    if ea is None:
        ea = etree.SubElement(rPr, qn("a:ea"))
    ea.set("typeface", FONT)


def box(slide, x, y, w, h, fill=None, line=None, radius=None, shape=MSO_SHAPE.ROUNDED_RECTANGLE, line_w=1.0):
    shp = slide.shapes.add_shape(shape, Inches(x), Inches(y), Inches(w), Inches(h))
    if fill:
        shp.fill.solid(); shp.fill.fore_color.rgb = rgb(fill)
    else:
        shp.fill.background()
    if line:
        shp.line.color.rgb = rgb(line); shp.line.width = Pt(line_w)
    else:
        shp.line.fill.background()
    if radius is not None and shape == MSO_SHAPE.ROUNDED_RECTANGLE:
        try:
            shp.adjustments[0] = radius
        except Exception:
            pass
    try:
        shp.shadow.inherit = False
    except Exception:
        pass
    shp.text_frame.text = ""
    return shp


def text(slide, x, y, w, h, paras, size=12, color=INK, bold=False, align=PP_ALIGN.LEFT,
         anchor=MSO_ANCHOR.TOP, line_spacing=1.12, margin=0.04):
    """paras: str 或 list[str | dict(text,size,bold,color,bullet,space_after,align)]"""
    tb = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = tb.text_frame
    tf.word_wrap = True
    tf.vertical_anchor = anchor
    tf.margin_left = tf.margin_right = Inches(margin)
    tf.margin_top = tf.margin_bottom = Inches(0.03)
    if isinstance(paras, str):
        paras = [paras]
    first = True
    for item in paras:
        if isinstance(item, str):
            item = {"text": item}
        p = tf.paragraphs[0] if first else tf.add_paragraph()
        first = False
        p.alignment = item.get("align", align)
        p.line_spacing = item.get("line_spacing", line_spacing)
        p.space_after = Pt(item.get("space_after", 4))
        pre = "▸ " if item.get("bullet") else ""
        r = p.add_run(); r.text = pre + item["text"]
        _style_run(r, item.get("size", size), item.get("bold", bold), item.get("color", color))
    return tb


def pic(slide, path, x, y, w, h, card=True, pad=0.05, border=BORDER):
    if card:
        box(slide, x, y, w, h, fill=WHITE, line=border, radius=0.055)
    im = Image.open(path); iw, ih = im.size; ar = iw / float(ih)
    bw, bh = w - 2 * pad, h - 2 * pad
    if bw / bh > ar:
        dw, dh = bh * ar, bh
    else:
        dw, dh = bw, bw / ar
    left = x + (w - dw) / 2.0
    top = y + (h - dh) / 2.0
    slide.shapes.add_picture(path, Inches(left), Inches(top), Inches(dw), Inches(dh))


def caption(slide, x, y, w, t, size=9.5, align=PP_ALIGN.CENTER):
    text(slide, x, y, w, 0.26, t, size=size, color=MUTED, align=align)


PAGE = [0]


def bg(slide):
    box(slide, 0, 0, 13.333, 7.5, fill=BG, shape=MSO_SHAPE.RECTANGLE)
    # subtle top-right / bottom-left decoration
    box(slide, 11.6, -1.2, 3.2, 3.2, fill="E0F2FE", shape=MSO_SHAPE.OVAL)
    box(slide, -1.0, 6.2, 2.8, 2.8, fill="E6F4FF", shape=MSO_SHAPE.OVAL)


def slide(title, kicker=None, page=True):
    s = prs.slides.add_slide(BLANK)
    bg(s)
    box(s, 0.60, 0.40, 0.09, 0.52, fill=BLUE, shape=MSO_SHAPE.RECTANGLE)
    text(s, 0.80, 0.30, 11.6, 0.58, title, size=25, bold=True, color=INK)
    if kicker:
        text(s, 0.82, 0.88, 11.8, 0.32, kicker, size=12, color=MUTED)
    text(s, 0.62, 7.10, 7.6, 0.26, "武商院智会 · WBU Meet  ｜  智能会议系统 期末实训答辩", size=9, color="8FA9C4")
    if page:
        PAGE[0] += 1
        text(s, 11.9, 7.08, 0.85, 0.28, "%02d" % PAGE[0], size=10, bold=True, color=BLUE, align=PP_ALIGN.RIGHT)
    return s


def pill(slide, x, y, w, h, label, fill=SOFT, color="0369A1", size=10.5, bold=True, line=None):
    box(slide, x, y, w, h, fill=fill, line=line, radius=0.5)
    text(slide, x, y, w, h, label, size=size, bold=bold, color=color, align=PP_ALIGN.CENTER, anchor=MSO_ANCHOR.MIDDLE)


# ============================================================ 1 封面
s = prs.slides.add_slide(BLANK)
box(s, 0, 0, 13.333, 7.5, fill="0B2B47", shape=MSO_SHAPE.RECTANGLE)
box(s, 8.6, -2.0, 6.5, 6.5, fill="143D66", shape=MSO_SHAPE.OVAL)
box(s, 10.2, 3.4, 5.0, 5.0, fill="0E3358", shape=MSO_SHAPE.OVAL)
box(s, 0, 0, 13.333, 0.12, fill=SKY, shape=MSO_SHAPE.RECTANGLE)
# logo white badge
box(s, 0.85, 0.78, 0.86, 0.86, fill=WHITE, line=None, shape=MSO_SHAPE.OVAL)
s.shapes.add_picture(LOGO, Inches(0.945), Inches(0.875), Inches(0.67), Inches(0.67))
text(s, 1.86, 0.80, 6.0, 0.45, "武汉商学院 · 面向对象程序设计期末综合实训", size=12.5, color="9FC7EC")
text(s, 1.86, 1.16, 7.0, 0.40, "WUHAN BUSINESS UNIVERSITY · FINAL PROJECT DEFENSE", size=9.5, bold=True, color="6FA8DC")
text(s, 0.85, 2.25, 11.6, 0.9, "武商院智会（WBU Meet）· 智能会议系统", size=44, bold=True, color=WHITE)
text(s, 0.88, 3.20, 11.0, 0.48,
     "JavaFX 桌面端 × MySQL 9 × FFmpeg 采集/录制 × 本地 Whisper 纪要 × 自研 TCP/UDP 会议媒体", size=16, color="BFDBFE")
box(s, 0.88, 3.86, 2.2, 0.06, fill=SKY, shape=MSO_SHAPE.RECTANGLE)
# team cards
cards = [("秦永双  240591021", "角色A · 组长（系统分析与研发）", "进度设计 / 例会 / 协助设计 / 编码修复"),
         ("张涵  240591023", "角色B · 系统实践（技术核心）", "技术难点 / 部分源码实现 / 问题修复"),
         ("滕轩  240591024", "角色C · 测试工程师", "测试设计 / 用例执行 / 复测")]
x0 = 0.88
for i, (nm, role, desc) in enumerate(cards):
    x = x0 + i * 3.95
    box(s, x, 4.28, 3.70, 1.28, fill="123A60", line="2E6390", radius=0.12)
    text(s, x + 0.20, 4.42, 3.35, 0.36, nm, size=14, bold=True, color=WHITE)
    text(s, x + 0.20, 4.80, 3.35, 0.30, role, size=11.5, bold=True, color="7DD3FC")
    text(s, x + 0.20, 5.13, 3.40, 0.30, desc, size=9.5, color="BFDBFE")
text(s, 0.88, 6.05, 9.6, 0.34, "指导教师：杨成　｜　24 软件工程（1）班　｜　2026 年 12 月", size=12, color="BFDBFE")
text(s, 10.6, 6.72, 2.4, 0.34, "汇报约 10 分钟 · 现场演示", size=10, color="6FA8DC", align=PP_ALIGN.RIGHT)

# ============================================================ 2 目录
s = slide("汇报提纲", "按课程要求：演示效果、职责划分、项目进度计划、项目管理痕迹（源码提交 / 甘特图）")
items = [("01", "项目概览", "6 大模块 · 技术栈 · 成果数字"),
         ("02", "架构与数据设计", "分层架构 · 媒体运行结构 · 6 表模型"),
         ("03", "核心功能与演示", "登录/充值/会议室/收银台/纪要/查询"),
         ("04", "技术亮点与迭代", "淡蓝主题 v3 · 收银台 · 设备选择 · 倒计时"),
         ("05", "测试与缺陷修复", "26/26 · 107/107 · E2E · D-01~D-04"),
         ("06", "项目管理与分工", "甘特图 · Git 提交 · AI 披露 · 角色分工")]
for i, (no, t, d) in enumerate(items):
    col, row = i % 2, i // 2
    x = 0.70 + col * 6.15
    y = 1.48 + row * 1.78
    box(s, x, y, 5.85, 1.52, fill=WHITE, line=BORDER, radius=0.12)
    box(s, x + 0.22, y + 0.30, 0.86, 0.86, fill=SOFT, line=None, radius=0.25)
    text(s, x + 0.22, y + 0.48, 0.86, 0.5, no, size=22, bold=True, color=BLUE, align=PP_ALIGN.CENTER)
    text(s, x + 1.28, y + 0.28, 4.4, 0.44, t, size=18, bold=True, color=INK)
    text(s, x + 1.28, y + 0.80, 4.45, 0.40, d, size=12, color=MUTED)

# ============================================================ 3 项目概览
s = slide("项目概览：6 大模块闭环 · 单机双实例即可演示", "对应课程「系统需求」6 个模块（PPT 第 2 张）")
mods = [("1 会议注册", "会员名称/联系方式/用户类型/会员起止/创建时间 6 字段落库"),
        ("2 登录", "账号密码校验·统一失败文案·到期降级·退出登录"),
        ("3 会议（核心）", "FFmpeg 采集屏幕/摄像头/麦克风 + 屏幕共享 + 自动录制 MP4"),
        ("4 会员充值", "月 30 / 季 90 / 年 120 天 · 模拟支付（现代化收银台）"),
        ("5 会议纪要", "本地 Whisper（OpenAI 兼容）转写 → 纪要 txt + 入库"),
        ("6 纪要查询", "关键字多词 AND · %_ 转义 · 数据隔离 · 全文查看")]
for i, (t, d) in enumerate(mods):
    col, row = i % 3, i // 3
    x = 0.68 + col * 4.12
    y = 1.42 + row * 1.52
    box(s, x, y, 3.92, 1.34, fill=WHITE, line=BORDER, radius=0.12)
    box(s, x, y, 0.09, 1.34, fill=BLUE, shape=MSO_SHAPE.RECTANGLE)
    text(s, x + 0.24, y + 0.14, 3.55, 0.38, t, size=14, bold=True, color=INK)
    text(s, x + 0.24, y + 0.58, 3.58, 0.66, d, size=10.5, color=MUTED)
text(s, 0.68, 4.60, 4.0, 0.32, "技术栈", size=13, bold=True, color=INK)
pills = [("Java 21", 0.95), ("JavaFX 21.0.6", 1.50), ("MySQL 9.0.1", 1.28), ("FFmpeg 7.1.1", 1.22),
         ("faster-whisper small", 1.85), ("OpenAI 兼容接口", 1.55), ("Maven 3.10", 1.10), ("Git / GitHub", 1.18)]
x = 0.68
for p, w in pills:
    pill(s, x, 4.94, w, 0.40, p, size=10.5)
    x += w + 0.11
text(s, 0.68, 5.40, 12.05, 0.48, [
    {"text": "选型与被否决：JavaFX 21 纯代码 UI（否决 Swing / Web / FXML）· 原生 JDBC+DAO（否决 MyBatis / JPA / 连接池）· FFmpeg CLI 子进程（否决 JavaCV / JNA）· 本地 faster-whisper 服务（否决 openai-whisper / whisper.cpp / 云端 API）· 自研 TCP 信令 + UDP 单播转发（否决组播 / TCP 长连接）", "size": 9.4, "color": "0369A1", "space_after": 0},
], size=9.4)
nums = [("128", "Java 源码类（真实统计）"), ("107", "自动化测试通过"), ("26/26", "测试要点通过"), ("15", "设计模型图"), ("74 图 / 9 表", "实验报告")]
for i, (n, l) in enumerate(nums):
    x = 0.68 + i * 2.45
    box(s, x, 5.98, 2.25, 0.86, fill=WHITE, line=BORDER, radius=0.12)
    text(s, x, 6.01, 2.25, 0.44, n, size=21, bold=True, color=BLUE, align=PP_ALIGN.CENTER)
    text(s, x, 6.45, 2.25, 0.30, l, size=10, color=MUTED, align=PP_ALIGN.CENTER)

# ============================================================ 4 架构
s = slide("系统架构设计：8 包分层 · 接口+实现 · 面向对象落位", "图 3-1 系统总体结构图（《系统架构设计》§4）")
pic(s, os.path.join(M, "01_系统总体结构图.png"), 0.62, 1.36, 7.25, 5.50)
text(s, 8.10, 1.46, 4.65, 5.20, [
    {"text": "分层与依赖方向", "size": 15, "bold": True, "color": INK, "space_after": 3},
    {"text": "ui → app → service → dao → util；service → media / whisper；ui 不写 SQL、service 不依赖 JavaFX", "size": 11, "color": MUTED, "bullet": True},
    {"text": "面向对象四要素", "size": 15, "bold": True, "color": INK, "space_after": 3, "space_after": 3},
    {"text": "封装：DAO 全 PreparedStatement、密码 SHA-256+盐；继承：AbstractFfmpegCapture 模板方法（3 子类）", "size": 11, "color": MUTED, "bullet": True},
    {"text": "多态：4 个 Service 接口+4 实现、WhisperClient 两实现可切换；观察者：AppEventBus + MediaListener", "size": 11, "color": MUTED, "bullet": True},
    {"text": "核心子系统", "size": 15, "bold": True, "color": INK, "space_after": 3},
    {"text": "media 39 类：协议(28B 包头+1200B 分片)/服务端(9527 TCP+9528 UDP)/客户端/采集/录制/音频", "size": 11, "color": MUTED, "bullet": True},
    {"text": "whisper 6 类：OpenAI 兼容客户端 + 进程管理（.venv 自动探测、/health 200 且 loaded=true 判据）", "size": 11, "color": MUTED, "bullet": True},
    {"text": "选型与被否决", "size": 15, "bold": True, "color": INK, "space_after": 3},
    {"text": "否决 Swing / Web / FXML；否决 MyBatis / JPA / HikariCP；否决 JavaCV / JNA；否决 openai-whisper / whisper.cpp / 云端 API；否决 UDP 组播 / TCP 长连接", "size": 11, "color": MUTED, "bullet": True},
], size=11)

# ============================================================ 5 运行结构
s = slide("运行结构与会议媒体链路：FFmpeg 采集 → UDP 分片 → 对端显示 / 自动录制", "图 3-2 运行结构图 + 图 3-14 会议开始与录制结束时序图")
pic(s, os.path.join(M, "02_系统运行结构图.png"), 0.62, 1.36, 6.00, 4.30)
pic(s, os.path.join(M, "14_时序图_会议开始与录制结束.png"), 6.78, 1.36, 5.95, 4.30)
text(s, 0.66, 5.80, 12.05, 1.15, [
    {"text": "进程 1 内嵌 MeetingMediaServer（TCP 9527 NDJSON 信令 + UDP 9528 媒体转发），进程 2 作为参会者接入；参会端实测收到屏幕/摄像头 397 帧、音频 63 帧", "size": 11.5, "color": INK, "bullet": True},
    {"text": "开始会议自动启动 FFmpeg 录制（桌面主画面 1280×720 + 摄像头画中画 + 麦克风 AAC → MP4），结束写 q 优雅收尾（超时 taskkill 兜底）；实测 MP4 612,643B / 10.27s（h264 + aac）", "size": 11.5, "color": INK, "bullet": True},
], size=11.5)

# ============================================================ 6 数据模型
s = slide("数据模型与持久化：MySQL 9 · 6 表 · 单事务一致性", "《数据模型与建表契约》定稿 + init_smart_meeting_pro.sql（可重复建库 + 种子账号）")
rows = [("t_user", "会员：member_name 唯一、SHA-256(salt+明文)、user_type、会员起止、last_login_time"),
        ("t_recharge_order", "充值订单：20 位订单号 SM+时间+随机、套餐/天数/金额、支付方式/状态 PAID、前后会员时间"),
        ("t_meeting", "会议：9 位数字会议号唯一、状态机 SCHEDULED→ONGOING→ENDED、录制路径/大小/时长、abnormal_flag"),
        ("t_meeting_member", "会议成员：HOST/PARTICIPANT，重复加入幂等（唯一键）"),
        ("t_minutes", "纪要：status PENDING/DONE/FAILED、content 转写全文、keywords、file_path、word_count、transcribe_ms、model、retry_count"),
        ("t_meeting_event", "会议事件链：CREATED/JOIN/LEAVE/START/END/RECORD_*/CAPTURE_*/MINUTES_*/RECOVERED")]
y = 1.46
for i, (t, d) in enumerate(rows):
    box(s, 0.68, y, 12.0, 0.72, fill=WHITE, line=BORDER, radius=0.10)
    box(s, 0.68, y, 0.08, 0.72, fill=BLUE if i % 2 == 0 else SKY, shape=MSO_SHAPE.RECTANGLE)
    text(s, 0.92, y + 0.14, 2.45, 0.44, t, size=13, bold=True, color=INK)
    text(s, 3.42, y + 0.10, 9.10, 0.54, d, size=10.5, color=MUTED)
    y += 0.84
text(s, 0.70, 6.56, 12.0, 0.40,
     "一致性：充值单事务（SELECT … FOR UPDATE 锁行 → 订单 + t_user 同事务提交）；纪要租约/去重；启动兜底 recoverAbnormalMeetings()", size=11, bold=True, color="0369A1")

# ============================================================ 7 演示①
s = slide("核心功能演示 ①：登录 · 注册 · 主界面 · 会员充值", "淡蓝主题 v3 真实运行截图（ShotMain 驱动采集，25 张界面截图）")
pics = [(os.path.join(S, "A01_登录页.png"), "登录页（淡蓝极光 + 白色卡片 + 校徽）"),
        (os.path.join(S, "A08_主界面_我的会议_会员.png"), "主界面：我的会议列表（会员身份徽标）"),
        (os.path.join(S, "A17_会员充值页_普通用户三档套餐.png"), "会员充值：三档套餐卡（季度「推荐」）"),
        (os.path.join(S, "A05_主界面_我的会议_普通用户空状态.png"), "普通用户空状态（可加入会议）")]
for i, (pth, cap) in enumerate(pics):
    col, row = i % 2, i // 2
    x = 0.66 + col * 6.12
    y = 1.40 + row * 2.82
    pic(s, pth, x, y, 5.95, 2.42)
    caption(s, x, y + 2.46, 5.95, cap, 10)
text(s, 6.55, 7.09, 5.15, 0.26,
     "隐私声明：演示账号均为合成测试数据 · 密码不显示明文 · 不含真实用户个人信息", size=8.6, color="0369A1", align=PP_ALIGN.RIGHT)

# ============================================================ 8 演示②会议室
s = slide("核心功能演示 ②：会议室——设备选择 / 手动开关 / 共享屏幕 / 自动录制", "右侧「本机设备」下拉可切换摄像头/麦克风；底部胶囊手动开关；顶栏「会议倒计时」")
pic(s, os.path.join(S, "A10_会议室_待开始_主持人视角.png"), 0.60, 1.36, 6.05, 3.78)
caption(s, 0.60, 5.14, 6.05, "待开始：会议时长可调（15~120 分钟）+ 本机设备选择 + 刷新", 10)
pic(s, os.path.join(S, "A11_会议室_进行中_录制中_屏幕共享与摄像头.png"), 6.72, 1.36, 6.05, 3.78)
caption(s, 6.72, 5.14, 6.05, "进行中：共享屏幕/摄像头/麦克风胶囊已选 + 录制中计时 + 倒计时", 10)
text(s, 0.70, 5.52, 12.0, 1.40, [
    {"text": "设备选择：摄像头候选 [Integrated Camera, WebcastMate, VTubeStudioCam, ToDesk Camera, OBS Virtual Camera]；麦克风 4 个候选；采集中切换自动停旧 FFmpeg 进程并按新设备重启", "size": 11, "color": INK, "bullet": True},
    {"text": "手动开关（独立实测 PASS）：开摄像头/麦克风出帧 56/74；关闭后新增 0 帧；再开恢复 42/24 帧；切换 OBS→ToDesk（+81 帧）、麦克风→LenovoMicrophone（+74 帧）", "size": 11, "color": INK, "bullet": True},
    {"text": "结束会议自动写 q 优雅落盘 recordings/meeting_{会议号}.mp4，并保留语音文件 meeting_{会议号}.wav；FFprobe 实测 612,643B / 10.27s / h264 1280×720 15fps + aac 48kHz", "size": 11, "color": INK, "bullet": True},
], size=11)

# ============================================================ 9 演示③收银台
s = slide("核心功能演示 ③：模拟收银台三态流程（亮点：仍为模拟支付，体验贴近真实）", "不接真实支付宝/微信 API、不产生真实扣款；下单/改会员仍走真实单事务")
pic(s, os.path.join(S, "A18_模拟收银台_选择支付方式.png"), 0.60, 1.36, 3.05, 3.86)
caption(s, 0.60, 5.22, 3.05, "① 选支付方式：订单摘要 + 15:00 倒计时 + 演示分支", 9.5)
pic(s, os.path.join(S, "A18b_支付处理中_进度.png"), 3.80, 1.36, 3.05, 3.86)
caption(s, 3.80, 5.22, 3.05, "② 支付处理中：进度环 + 3 步状态（不可关窗）", 9.5)
pic(s, os.path.join(S, "A19_支付成功_回执.png"), 7.00, 1.36, 3.05, 3.86)
caption(s, 7.00, 5.22, 3.05, "③ 支付成功回执：订单号/模拟流水号/有效期", 9.5)
pic(s, os.path.join(S, "A19b_支付失败_演示分支.png"), 10.20, 1.36, 2.52, 3.86)
caption(s, 10.20, 5.22, 2.52, "演示分支：模拟支付失败（可重试/关闭）", 9.5)
text(s, 0.70, 5.58, 12.0, 1.36, [
    {"text": "状态机：选支付方式（订单摘要 + 支付宝/微信模拟单选卡 + 15:00 支付倒计时，归零→支付超时且不落单）→ 确认支付 → 支付处理中（创建订单锁账户 → 请求支付渠道 → 等待结果确认）→ 支付成功回执（订单号、模拟交易流水号 21 位、支付方式、实付金额、支付时间、会员套餐/有效期、已支付 PAID）", "size": 10.8, "color": INK, "bullet": True},
    {"text": "异常反馈：失败/超时/系统异常 → 原因 + 「重新支付」/「关闭」，未扣款无会员变更；选单取消不落单；「演示分支」下拉供答辩现场演示异常状态；充值记录新增「状态」列", "size": 10.8, "color": INK, "bullet": True},
], size=10.8)

# ============================================================ 10 演示④纪要查询
s = slide("核心功能演示 ④：会议纪要生成（本地 Whisper）与关键字查询", "结束会议自动触发；语音文件 wav 与 MP4 一并保留；OpenAI 兼容接口，离线免费")
pic(s, os.path.join(S, "A14_纪要详情_全文查看.png"), 0.62, 1.36, 5.55, 4.10)
caption(s, 0.62, 5.48, 5.55, "纪要详情：抬头 14 字段 + 关键词 + [hh:mm:ss] 时间戳正文 + 免责声明", 10)
pic(s, os.path.join(S, "A15_纪要查询_关键字命中.png"), 6.38, 1.36, 5.55, 4.10)
caption(s, 6.38, 5.48, 5.55, "关键字查询：命中关键词列含参会人姓名、摘要片段高亮、状态徽标", 10)
text(s, 0.70, 5.78, 12.0, 1.15, [
    {"text": "链路：结束落盘 → upsert PENDING → 后台线程 ffmpeg 抽 16k 单声道 wav（持久化保留）→ WhisperProcessManager 保证服务就绪（/health 200 且 loaded=true，自动拉起 .venv + whisper_server.py）→ POST /v1/audio/transcriptions（verbose_json）", "size": 10.6, "color": INK, "bullet": True},
    {"text": "实测：20.00s 音频 3.11s（RTF 0.16）；18.85s 测试录音 2.95s 生成 DONE（word_count=122, transcribe_ms=2952）；静音录音触发 suspicious 护栏 FAILED「未识别到有效语音内容」；停服→FAILED→重启 retry→DONE（retry_count=1）", "size": 10.6, "color": INK, "bullet": True},
], size=10.6)

# ============================================================ 11 亮点迭代
s = slide("技术亮点与迭代：淡蓝主题 v3 · 校徽品牌 · 设备热切换 · 倒计时可调", "两轮界面/体验迭代（V2 品牌焕新 → V3 淡蓝主题 + 功能补强），均由真实截图与实测验证")
pic(s, os.path.join(S, "A01_登录页.png"), 0.62, 1.42, 4.30, 2.72)
caption(s, 0.62, 4.16, 4.30, "淡蓝极光登录页 + 校徽品牌「武商院智会」", 10)
pic(s, os.path.join(S, "A20_充值后_会员生效与最近充值记录.png"), 5.12, 1.42, 4.30, 2.72)
caption(s, 5.12, 4.16, 4.30, "淡蓝白卡片 + 浅蓝侧栏 + 成功条/状态列", 10)
pic(s, os.path.join(E, "T05_缺陷修复复测_25全通过.png"), 9.62, 1.56, 3.05, 2.40)
caption(s, 9.62, 4.16, 3.05, "缺陷修复专项复测 25/25 全通过", 9.5)
text(s, 0.70, 4.56, 12.0, 2.35, [
    {"text": "界面：smartmeeting.css v3 全量重写（#F2F9FF→#E8F4FF 画布、白卡片、天蓝→蔚蓝渐变主色、淡蓝侧栏/极光登录、Alert 统一）；内联 SVG 图标库（Icons）；页面淡入；校徽用作窗口/任务栏/品牌/弹窗图标", "size": 11, "color": INK, "bullet": True},
    {"text": "会议倒计时：顶栏胶囊「会议倒计时 HH:MM:SS」每秒递减，≤5 分钟/超时红警示；默认 60 分钟（meeting.countdown.seconds），会前主持人可在 15/30/45/60/90/120 分钟间调整", "size": 11, "color": INK, "bullet": True},
    {"text": "设备能力：摄像头/麦克风手动胶囊开关（主持人与参会者均可）、本机设备下拉+刷新+采集热切换、DeviceSwitchCheck 实测 PASS", "size": 11, "color": INK, "bullet": True},
    {"text": "语音文件持久化：recordings/meeting_{会议号}.wav 与 MP4 同目录保留；支付体验：三态收银台 + 演示异常分支；会议时长/设备选择/倒计时均同步进入报告与 09 需求核对说明", "size": 11, "color": INK, "bullet": True},
], size=11)

# ============================================================ 12 测试
s = slide("系统测试与结果：26/26 测试要点通过 · 107/107 自动化通过", "四层测试：JUnit 107 → 服务层验收 26 条(27 断言) → 真实媒体 E2E → 界面驱动截图 25 张")
pic(s, os.path.join(E, "T04_mvn_test_107全通过.png"), 0.62, 1.46, 6.05, 3.02)
caption(s, 0.62, 4.52, 6.05, "mvn -o test：19 个测试类 107 个用例全部通过（BUILD SUCCESS）", 10)
pic(s, os.path.join(E, "T01_ffprobe实录mp4与产物文件.png"), 6.80, 1.46, 5.95, 3.02)
caption(s, 6.80, 4.52, 5.95, "真实录制 MP4 的 ffprobe：h264 1280×720 15fps + aac 48kHz，10.27s", 10)
stats = [("26 / 26", "测试要点 TC-01~TC-26"), ("27", "验收断言记录（全 PASS）"), ("107 / 107", "JUnit 自动化测试"), ("397 / 63", "参会端收到视频/音频帧"), ("25 张", "界面截图（A01~A22）"), ("10 张", "DB/终端证据图")]
for i, (n, l) in enumerate(stats):
    x = 0.62 + i * 2.02
    box(s, x, 4.98, 1.86, 1.10, fill=WHITE, line=BORDER, radius=0.12)
    text(s, x, 5.04, 1.86, 0.46, n, size=19, bold=True, color=BLUE, align=PP_ALIGN.CENTER)
    text(s, x, 5.52, 1.86, 0.44, l, size=9.5, color=MUTED, align=PP_ALIGN.CENTER)
text(s, 0.70, 6.24, 12.0, 0.62, [
    {"text": "测试证据：D01~D05 数据库真实数据（t_user/t_recharge_order/t_meeting/t_minutes/成员事件）、T01 ffprobe、T02 纪要 txt 全文、T03 Whisper /health 与转写日志、T04 mvn test、T05 缺陷复测；另有 DeviceSwitchCheck 设备切换实测 PASS", "size": 10.8, "color": INK, "bullet": True},
], size=10.8)

# ============================================================ 13 缺陷
s = slide("缺陷发现 → 定位 → 修复 → 复测（真实记录，不隐瞒失败）", "课程要求：按测试用例顺序展示修复问题后的系统；缺陷台账见 05_过程文档/08_缺陷跟踪.md")
tbl_rows = [("D-01", "KeywordExtractor 静态 Set.of 重复词「不过」→ ExceptionInInitializerError（8 用例报错）", "停用词表去重初始化（Set.copyOf(List.of(...))）", "8/8 通过"),
            ("D-02", "Multipart 起始边界断言失败（--boundary CRLF 口径不一致）", "统一构建器与断言口径", "5/5 通过"),
            ("D-03", "Whisper /health 未校验 loaded=true（模型加载中被误判就绪）", "health() 须 HTTP 200 且 loaded==true", "8/8；全量 107/107"),
            ("D-04", "RollingFileHandler 日志行类名断言失败", "统一 LogFormatter 与断言口径", "4/4；全量 107/107")]
shape = s.shapes.add_table(1 + len(tbl_rows), 4, Inches(0.66), Inches(1.42), Inches(8.55), Inches(2.75))
tbl = shape.table
for ci, w in enumerate([0.95, 3.85, 2.40, 1.35]):
    tbl.columns[ci].width = Inches(w)
heads = ["编号", "现象 / 根因", "修复", "复测"]
for ci, h in enumerate(heads):
    cell = tbl.cell(0, ci)
    cell.fill.solid(); cell.fill.fore_color.rgb = rgb("E0F2FE")
    cell.text_frame.word_wrap = True
    p = cell.text_frame.paragraphs[0]; r = p.add_run(); r.text = h; _style_run(r, 10.5, True, "0369A1")
for ri, row in enumerate(tbl_rows):
    for ci, val in enumerate(row):
        cell = tbl.cell(ri + 1, ci)
        cell.fill.solid(); cell.fill.fore_color.rgb = rgb(WHITE)
        cell.text_frame.word_wrap = True
        p = cell.text_frame.paragraphs[0]; r = p.add_run(); r.text = val; _style_run(r, 9.5, ci == 0, INK)
pic(s, os.path.join(E, "T05_缺陷修复复测_25全通过.png"), 9.40, 1.50, 3.42, 1.75)
caption(s, 9.40, 3.28, 3.42, "专项复测 25/25（4 个测试类，BUILD SUCCESS）", 9)
text(s, 0.70, 4.32, 12.0, 2.35, [
    {"text": "非缺陷观察（如实记录）：D-05 真实麦克风实录静音（mean −58.2dB）→ Whisper suspicious → 纪要 FAILED「未识别到有效语音内容」属静音护栏生效；改用含中文语音测试录制 mp4 验证 3.2s DONE 全链路；D-06 验收脚本清理外键约束（改为先删子表）", "size": 10.8, "color": INK, "bullet": True},
    {"text": "环境/治理：E-01 pip 阿里云镜像过慢→腾讯云镜像；E-02 hf-mirror API 502→直链下载 464MB 模型；E-03 Integrated Camera 黑帧→自动选 OBS Virtual Camera；E-04 设计文档 12 处冲突→裁决 A1~A18；E-05 过程文档含口令入历史→重写历史脱敏并核查无残留", "size": 10.6, "color": INK, "bullet": True},
    {"text": "代码审查加固 R-01~R-11（全修复并回归 107/107）：R-01 启动兜底补生成纪要 · R-02 结束幂等不降级 SAVED · R-03 CAS 并发起止会 · R-04 采集实例竞态 · R-05 窗口去重+入会失败补偿 · R-06 包头 28B 对齐 · R-07~R-08 并发集合/撞号重试 · R-09 资料原子更新 · R-10 加入幂等+设备异步刷新 · R-11 停机保留 PENDING / 重组硬上限 128 帧（详见 13_代码审查与修复记录.md）", "size": 10.6, "color": INK, "bullet": True},
    {"text": "结论：4 个产品缺陷已全部修复并复测通过；无遗留阻断缺陷；局限已知并写入报告（Whisper small 同音字需人工校对、本地 CPU int8 约 RTF 0.16）", "size": 10.6, "bold": True, "color": "0369A1", "bullet": True},
], size=10.8)

# ============================================================ 14 项目管理痕迹
s = slide("项目管理痕迹：甘特图 · Git 提交 · 远程仓库 · AI 使用披露", "课程要求：源码提交、网络图或甘特图；答辩汇报含职责划分与项目进度计划")
pic(s, os.path.join(P, "01_项目总体实施进度甘特图.png"), 0.62, 1.44, 7.05, 3.60)
caption(s, 0.62, 5.08, 7.05, "图 1-1 甘特图：计划 2026-12-11 ~ 12-25（两周，WBS 17 + 5 里程碑；关键路径 14.5 天）", 10)
pic(s, os.path.join(P, "02_git_log_提交记录.png"), 7.82, 1.44, 4.90, 2.30)
caption(s, 7.82, 3.78, 4.90, "git log：按阶段多次提交（源码/文档/图稿同仓留痕）", 9.5)
pic(s, os.path.join(P, "03_远程仓库绑定与推送验证.png"), 7.82, 4.12, 4.90, 1.28)
caption(s, 7.82, 5.42, 4.90, "远程仓库 zhanghanboke/SmartMeeting 已推送", 9.5)
text(s, 0.70, 5.62, 7.1, 1.35, [
    {"text": "项目管理：两周计划 12-11~12-25（WBS 17 项 + 里程碑 M1~M5，关键路径 14.5 天）；小组周例会 1 次并输出会议记录（05_过程文档/10_小组周例会会议记录.docx）；缺陷台账/调试台账/AI 使用记录（01~09 + 95）/09 需求核对说明", "size": 10.6, "color": INK, "bullet": True},
    {"text": "GitHub 公开仓库：https://github.com/zhanghanboke/SmartMeeting（不含数据库口令/模型/ffmpeg exe）；提交包 zip 约 37MB 含报告终稿 + PPT + 源码 + 文档 + 图稿", "size": 10.6, "color": INK, "bullet": True},
], size=10.6)

# ============================================================ 15 AI 辅助与验证闭环
s = slide("AI 辅助与验证闭环：提示词 → 生成 → 核验 → 落档（全过程留痕）",
          "课程要求 AI 使用披露：AI 使用记录 01~09 + 95 共 10 份留档，所有交付数字均经真实运行 / 测试 / 数据库复核")
ai_cards = [
    ("E0F2FE", "0369A1", "① AI 用在何处（10 份留档）", [
        "需求澄清与 26 条测试要点草案（01 需求澄清对话记录）",
        "架构 / 数据契约 / 接口与类设计草案（02 Phase1 提示词与返回）",
        "编码骨架与难点方案：媒体、录制、Whisper、收银台（03 Phase2 / 04 Phase3）",
        "调试与缺陷台账（05）、界面品牌与淡蓝主题迭代（06 / 07）、本端自预览与联机（08）、网络图与成员账号（09）",
        "对照设计图还原与差异评价（95）",
    ]),
    ("DCFCE7", "15803D", "② 验证闭环（生成 → 核验 → 回退）", [
        "编译 + 自动化：mvn -o test 19 类 107 例，0 失败 0 错误",
        "真机实测：MP4 612,643B / 10.27s、纪要 DONE 122 词、397 视频帧 + 63 音频帧、DeviceSwitchCheck PASS",
        "数据库 / 文件对账：6 表真实数据、D01~D05 证据图、ffprobe 与产物文件逐一核对",
        "文档对账：报告 74 图 / 9 表、PPT 18 页、源码 128 类，与 AI 记录逐项对账",
        "不通过即修：D-01~D-04（4 缺陷）、R-01~R-11（11 项加固）全部修复并复测",
    ]),
    ("FEF3C7", "B45309", "③ 边界与纠偏（不编造 · 不越界）", [
        "不编造：所有数字取真实运行 / 测试 / 数据库；未实测项写明「局限」而非猜测",
        "人工把关：AI 产出逐项审查后才入库，缺陷与加固均由人工定位修复、真实复测",
        "隐私：口令 / 手机号不入库、不入包；历史口令已重写历史脱敏，演示用合成账号",
        "如实披露：AI 使用记录 01~09 + 95 随过程文档提交，提示词 / 返回 / 核验结果可追溯",
    ]),
]
for i, (fill, col, title, bullets) in enumerate(ai_cards):
    x = 0.64 + i * 4.14
    box(s, x, 1.42, 3.98, 2.72, fill=WHITE, line=BORDER, radius=0.10)
    box(s, x, 1.42, 3.98, 0.46, fill=fill, radius=0.10)
    text(s, x + 0.18, 1.49, 3.62, 0.34, title, size=13, bold=True, color=col)
    text(s, x + 0.16, 1.96, 3.68, 2.10, [{"text": b, "size": 9.6, "color": INK, "bullet": True, "space_after": 4} for b in bullets], size=9.6)
# 闭环流程条：提示词 → 生成 → 核验 → 通过落档 / 不通过回退
flow = [("提示词（人工设计 / 约束）", "E0F2FE", "0369A1"),
        ("AI 生成草案", "E0F2FE", "0369A1"),
        ("人工核验：编译 · 107 测试 · 真机实测 · DB / 文档对账", "DCFCE7", "15803D"),
        ("通过 → 落档（报告 / PPT / 源码）", "DCFCE7", "15803D"),
        ("不通过 → 回退修复（D-01~04、R-01~11）", "FEF3C7", "B45309")]
for i, (lab, fill, col) in enumerate(flow):
    fx = 0.64 + i * 2.45
    box(s, fx, 4.32, 2.25, 0.72, fill=fill, line=None, radius=0.14)
    text(s, fx + 0.05, 4.36, 2.15, 0.64, lab, size=9.2, bold=True, color=col, align=PP_ALIGN.CENTER, anchor=MSO_ANCHOR.MIDDLE)
    if i < 4:
        text(s, fx + 2.23, 4.50, 0.24, 0.36, "→", size=14, bold=True, color=BLUE, align=PP_ALIGN.CENTER)
text(s, 0.68, 5.22, 12.05, 0.62, [
    {"text": "证据索引：05_过程文档/AI使用记录/（01~09 + 95 + README）· 13_代码审查与修复记录.md · 08_缺陷跟踪.md（R-01~R-11 附表）· 03_截图与图稿/测试证据/（D01~D05、T01~T05）", "size": 10.6, "bold": True, "color": "0369A1", "space_after": 2},
    {"text": "一句话总结：AI 提效在「起草与查漏」，结论只认「跑出来的证据」——107 个测试、26 条验收、真实 MP4/WAV/DB 才写入报告与 PPT", "size": 10.6, "color": INK, "space_after": 0},
], size=10.6)

# ============================================================ 16 项目管理网络图
s = slide("项目管理网络图：单代号 AON / 关键路径法 CPM（与甘特图配套）",
          "课程 PPT「项目管理工具：① 网络图 ② 甘特图」——本页为①，② 见上页；时间单位天，总工期 = max(EF) = 14.5 天（两周 12-11~12-25）")
pic(s, os.path.join(P, "04_项目管理网络图.png"), 0.50, 1.30, 12.34, 5.55)
caption(s, 0.50, 6.86, 12.34, "六参数：ES 最早开始 / EF 最早完成 / LS 最迟开始 / LF 最迟完成 + 工期 + 负责角色 + 总时差 TF；红框红线=关键路径（TF=0）", 9.5)

# ============================================================ 15 分工与演示
s = slide("小组分工与现场演示流程", "角色A · 组长：秦永双｜角色B · 系统实践（技术核心）：张涵｜角色C · 测试工程师：滕轩；演示按 26 条测试用例顺序")
roles = [("角色A · 组长（系统分析与研发）", "秦永双 240591021", "项目进度设计（WBS/甘特图/里程碑）、组织小组例会并输出会议记录、协助系统设计（需求规格 20 用例/26 测试要点/总体架构/数据契约/模型图对账）、代码编写协同与问题修复 D-01~D-04、文档与报告统稿"),
         ("角色B · 系统实践（技术核心）", "张涵 240591023", "技术核心难点突破（设备探测/FFmpeg 采集与录制收尾/Whisper 联调/收银台与设备热切换）、项目设计部分源码实现与核心编码落地（media/whisper/ui/app 等 128 类）、缺陷修复与回归联调、配合进度/汇报数据"),
         ("角色C · 测试工程师", "滕轩 240591024", "功能测试设计（26 条测试要点）；测试用例执行（107 自动化、26 条验收断言、真实 E2E、25 张界面截图与 10 张证据图）；缺陷复测回归与测试记录/缺陷跟踪台账")]
y = 1.42
for role, name, desc in roles:
    box(s, 0.64, y, 5.95, 1.52, fill=WHITE, line=BORDER, radius=0.12)
    box(s, 0.64, y, 0.09, 1.52, fill=BLUE, shape=MSO_SHAPE.RECTANGLE)
    text(s, 0.88, y + 0.14, 3.5, 0.36, role, size=13.5, bold=True, color=INK)
    text(s, 4.30, y + 0.16, 2.15, 0.34, name, size=11, bold=True, color=BLUE, align=PP_ALIGN.RIGHT)
    text(s, 0.88, y + 0.56, 5.55, 0.90, desc, size=10.3, color=MUTED)
    y += 1.64
steps = ["① 注册：登录页→注册页填 6 字段→成功提示回登录回填（TC-01~04）",
         "② 登录：正确进入主界面 / 错误密码统一提示 / 到期 VIP 降级（TC-05~08）",
         "③ 非会员拦截：普通用户新建会议→弹窗引导去充值（TC-14①）",
         "④ 充值：三档套餐→模拟收银台（15:00 倒计时/支付方式卡）→处理中 3 步→成功回执→记录状态列；演示分支选「模拟支付失败」→失败态→重新支付（TC-09~13）",
         "⑤ 建会/加入：会员创建→9 位会议号；第二实例加入→成员 2 人（TC-14/15）",
         "⑥ 会议室：设置会议时长→选设备→开摄像头/麦克风胶囊→共享屏幕→开始会议（倒计时+录制中）→结束保存 MP4（TC-16~18）",
         "⑦ 纪要：自动生成 DONE→查看全文；停服/静音→FAILED→重新生成；查询：命中/多词 AND/转义/无结果/隔离（TC-19~26）"]
box(s, 6.85, 1.42, 5.86, 5.46, fill=WHITE, line=BORDER, radius=0.10)
text(s, 7.06, 1.56, 5.45, 0.36, "现场演示顺序（对应 26 条测试要点）", size=13, bold=True, color=INK)
text(s, 7.06, 2.02, 5.48, 4.76, [{"text": st, "size": 10.6, "color": INK, "space_after": 5} for st in steps], size=10.6)

# ============================================================ 16 总结
s = prs.slides.add_slide(BLANK)
box(s, 0, 0, 13.333, 7.5, fill="0B2B47", shape=MSO_SHAPE.RECTANGLE)
box(s, 10.0, -2.2, 6.0, 6.0, fill="143D66", shape=MSO_SHAPE.OVAL)
box(s, -1.4, 5.4, 4.6, 4.6, fill="0E3358", shape=MSO_SHAPE.OVAL)
box(s, 0, 7.38, 13.333, 0.12, fill=SKY, shape=MSO_SHAPE.RECTANGLE)
text(s, 0.85, 0.55, 11.5, 0.6, "总结与展望", size=30, bold=True, color=WHITE)
box(s, 0.88, 1.25, 2.0, 0.06, fill=SKY, shape=MSO_SHAPE.RECTANGLE)
text(s, 0.88, 1.55, 6.2, 0.36, "完成情况", size=16, bold=True, color="7DD3FC")
text(s, 0.88, 2.00, 6.1, 3.9, [
    {"text": "6 大模块全部落地并可单机双实例演示：注册/登录/充值/会议（采集·共享·录制）/纪要（本地 Whisper）/查询", "size": 12.5, "color": "E0F2FE", "bullet": True},
    {"text": "107 个自动化测试 + 26 条测试要点全通过；4 个缺陷修复复测；25 张界面截图、73 图/9 表报告", "size": 12.5, "color": "E0F2FE", "bullet": True},
    {"text": "淡蓝主题 v3、校徽品牌、SVG 图标与淡入动效，界面统一清爽", "size": 12.5, "color": "E0F2FE", "bullet": True},
], size=12.5)
text(s, 7.25, 1.55, 5.4, 0.36, "特色与局限", size=16, bold=True, color="7DD3FC")
text(s, 7.25, 2.00, 5.35, 3.9, [
    {"text": "自研 TCP/UDP 会议媒体（28B 包头 + 1200B 分片）+ FFmpeg 录制画中画/混音 + 本地 Whisper 离线纪要（OpenAI 兼容接口，零费用）", "size": 12.5, "color": "E0F2FE", "bullet": True},
    {"text": "模拟收银台三态 + 演示异常分支；设备下拉热切换 + 手动开关；会议倒计时可调", "size": 12.5, "color": "E0F2FE", "bullet": True},
    {"text": "局限：Whisper small 同音字需校对；模拟支付/不接真实 API；本机 CPU int8；设备自动探测按本机情况适配", "size": 12.5, "color": "BFDBFE", "bullet": True},
], size=12.5)
text(s, 0.88, 6.05, 11.6, 0.60, "谢谢聆听，请老师批评指正！", size=26, bold=True, color=WHITE, align=PP_ALIGN.CENTER)
text(s, 0.88, 6.72, 11.6, 0.34, "武商院智会 · WBU Meet ｜ 秦永双 240591021（组长）· 张涵 240591023 · 滕轩 240591024 ｜ 指导教师：杨成", size=11, color="9FC7EC", align=PP_ALIGN.CENTER)

# 备注：按 10 分钟汇报时间轴逐页讲稿（直接排练用）
NOTES = [
    "【0:00–0:25｜秦永双】各位老师好，我们是 24 软件工程（1）班的三人小组：我秦永双任角色A 组长，张涵任角色B 系统实践（技术核心），滕轩任角色C 测试工程师。我们汇报的项目是「武商院智会（WBU Meet）· 智能会议系统」。接下来约 10 分钟：我先介绍整体与框架，张涵现场演示，滕轩汇报测试与缺陷，最后我汇报项目管理与总结。",
    "【0:25–0:40｜秦永双】汇报按六个部分展开：项目概览、架构与数据设计、核心功能演示、技术亮点与迭代、测试与缺陷修复、项目管理与分工；对应课程要求的演示效果、职责划分、进度计划、管理痕迹四块内容。",
    "【0:40–1:30｜秦永双】系统覆盖课程 6 个模块并形成闭环：注册、登录、会议（FFmpeg 采集 + 屏幕共享 + 自动录制 MP4）、会员充值（月30 天 ¥30 / 季90 天 ¥68 / 年120 天 ¥198，模拟支付）、纪要（本地 Whisper → txt + 入库）、关键字查询（多词 AND + %_ 转义 + 数据隔离）。技术栈：Java 21 + JavaFX 21.0.6 + MySQL 9 + FFmpeg 7.1.1 + faster-whisper。选型都对比过并写明否决项：UI 否决 Swing/Web/FXML，数据访问否决 MyBatis/JPA，录制选 FFmpeg CLI 否决 JavaCV。底部数字均来自真实统计：128 个 Java 源码类、107 个自动化测试全过、26/26 测试要点通过、报告 74 图 9 表。",
    "【1:30–2:25｜秦永双】架构是 8 个包分层：ui → app → service → dao → util，service 再依赖 media 和 whisper；约束是 ui 不写 SQL、service 不依赖 JavaFX。面向对象四要素都有落位：封装（DAO 全 PreparedStatement、密码 SHA-256 加盐）、继承（AbstractFfmpegCapture 模板方法 + 3 个子类）、多态（4 个 Service 接口 + 4 个实现、Whisper 客户端两种实现可切换）、观察者（AppEventBus + MediaListener）。右下是选型与被否决清单，详细类图与契约见报告第 3 章。",
    "【2:25–3:10｜秦永双】运行结构是单机双实例：进程 1 启动时内嵌媒体服务（TCP 9527 走 NDJSON 信令，UDP 9528 转发媒体帧），进程 2 作为参会者接入。左图是运行结构，右图是会议开始与录制结束时序。实测参会端收到屏幕/摄像头 397 帧、音频 63 帧；结束时 FFmpeg 写 q 优雅收尾，录得 MP4 612,643B / 10.27 秒，h264 1280×720 + AAC 48kHz。",
    "【3:10–3:50｜秦永双】数据库 6 张表：t_user、t_recharge_order、t_meeting、t_meeting_member、t_minutes、t_meeting_event。关键一致性：充值走单个事务，先 SELECT … FOR UPDATE 锁行，再同事务写订单并更新会员起止时间；入会唯一键保证幂等；启动时 recoverAbnormalMeetings() 兜底恢复异常中断的会议。表结构与建库脚本见 04_数据库设计说明与 sql/init_smart_meeting_pro.sql。",
    "【3:50–4:20｜张涵】接下来我现场演示，两个实例分别在左右半屏。① 左侧主持人 zhanghan01（VIP）登录，右侧 demo01（普通用户）登录：错误密码统一提示，不泄露账号是否存在。② 注册页填写 6 项信息，成功后回登录页回填。③ 主界面：普通用户空状态、会员徽标与记录。④ 充值页三档套餐：月 30 天 ¥30 / 季 90 天 ¥68 / 年 120 天 ¥198。（页脚隐私声明：演示账号均为合成测试数据。）",
    "【4:20–5:20｜张涵】会议室是核心：① 主持人新建会议拿到 9 位会议号；待开始页可调会议时长（15~120 分钟），右侧「本机设备」下拉选择摄像头/麦克风并刷新。② 右侧 demo01 输入会议号加入。③ 开始会议后顶栏出现「会议倒计时」与「录制中」。④ 底部胶囊手动开关摄像头/麦克风，并共享屏幕——右下角是本端自预览画中画（屏幕 + 摄像头），不是黑屏。⑤ 结束会议自动保存 recordings/meeting_{会议号}.mp4，语音 wav 同目录保留，随后自动触发纪要。",
    "【5:20–6:00｜张涵】充值走模拟收银台三态：选支付方式（订单摘要 + 支付宝/微信模拟单选 + 15 分钟倒计时）→ 支付处理中（3 步进度，期间不可关窗）→ 支付成功回执（订单号、模拟流水号、实付金额、会员有效期）。异常用「演示分支」下拉触发模拟失败：给出原因和「重新支付」，失败/取消/超时都不落单、不扣款。这里不接真实支付 API、不产生真实扣款；但下单与会员时间变更仍走真实 MySQL 单事务。",
    "【6:00–6:50｜张涵】结束会议后后台线程自动生成纪要：从 MP4 抽 16k 单声道 wav → 调本地 Whisper（OpenAI 兼容 /v1/audio/transcriptions）→ 生成 minutes/meeting_{会议号}.txt 并入库。点开纪要详情可看抬头 14 个字段、关键词与带时间戳全文。右侧是「纪要查询」：进入页面不用搜，默认就列出你最近 20 条可查看的纪要（刚才结束的会议生成完成后会自动出现）；输入关键字再精确查：多词是 AND、% 和 _ 会转义、只查自己有权限的数据；点「清空」回到最近列表。如实说明两个护栏：静音录音判 FAILED「未识别到有效语音内容」；服务停掉也会 FAILED，重启后点「重新生成」可恢复 DONE。",
    "【6:50–7:30｜张涵】亮点一：淡蓝主题 v3 与「武商院智会」品牌——校徽用作窗口与品牌图标、内联 SVG 图标库、页面淡入，整体统一；亮点二：设备手动胶囊开关 + 本机设备下拉热切换，切换时自动停旧进程再按新设备重启；亮点三：会议倒计时可调（默认 60 分钟，≤5 分钟红色警示）；另外语音 wav 与 MP4 一并持久化保留，收银台带演示异常分支。右侧 T05 是缺陷修复后专项复测 25/25。",
    "【7:30–8:00｜滕轩】测试分四层：JUnit 自动化 19 个测试类 107 个用例全绿（0 失败 0 错误）；26 条测试要点 26/26 通过，对应 27 条验收断言；真实媒体 E2E 收到 397 视频帧、63 音频帧，MP4 经 ffprobe 校验；界面驱动采集 25 张截图，另有 D01~D05 数据库证据，证据图在 T01~T05。",
    "【8:00–8:35｜滕轩】开发期按测试用例顺序真实记录 4 个缺陷：D-01 停用词重复导致初始化异常、D-02 Multipart 边界口径不一致、D-03 Whisper 就绪判据未校验 loaded、D-04 日志格式断言失败，均已修复并复测通过；交付后代码审查又加固 11 项风险 R-01~R-11（恢复兜底补生成纪要、结束幂等、CAS 并发、采集竞态、28B 包头对齐等），回归仍 107/107。结论：无遗留阻断缺陷。",
    "【8:35–9:00｜秦永双】项目管理痕迹：甘特图按两周准备期 2026-12-11~12-25 编制，WBS 17 项 + 5 个里程碑，关键路径 14.5 天；Git 多次分阶段提交，文档、源码、图稿同仓留痕；远程仓库 GitHub 公开 zhanghanboke/SmartMeeting 已推送；小组开过 1 次周例会并输出会议记录，另有缺陷台账与 AI 使用记录。",
    "【9:00–9:20｜秦永双】AI 使用如实披露：AI 主要用在起草——需求澄清、架构与契约草案、代码骨架、文档图表，共留档 10 份（AI 使用记录 01~09 加 95 差异评价）。但结论只认验证：每条 AI 产出都要过编译、107 个自动化测试、真机实测与数据库/文档对账，不通过就回退修复。边界也明确：不编造数字、隐私脱敏、口令不入库不入包，AI 代码不直接交付。",
    "【9:20–9:35｜秦永双】这是与甘特图配套的项目管理网络图（单代号 AON + 关键路径法）：每个节点标 ES/EF/LS/LF、工期、负责角色与总时差，红框红线为关键路径 TF=0，总工期 max(EF)=14.5 天，与两周计划一致。",
    "【9:35–9:50｜秦永双】分工按课程三角色：我作为角色A 组长负责进度设计、例会与系统分析文档；张涵作为角色B 系统实践负责技术难点、核心编码（128 类中的 media/whisper/ui/app 等）与缺陷修复；滕轩作为角色C 测试工程师负责测试设计、用例执行与复测。右侧是现场演示顺序，严格按 26 条测试用例编号展开。",
    "【9:50–10:00｜秦永双】总结：6 大模块全部落地并可单机双实例演示，107 个自动化测试与 26 条测试要点全通过，4 个缺陷修复、11 项加固完成。局限也如实写进报告：Whisper small 同音字需人工校对、支付为模拟不接真实 API、本机 CPU 推理。我们完整走了一遍面向对象分析设计到测试交付的闭环。谢谢各位老师，请批评指正！演示环境仍开着，欢迎现场指定用例验证。",
]
assert len(NOTES) == len(prs.slides), (len(NOTES), len(prs.slides))
for _i, _sl in enumerate(prs.slides):
    _sl.notes_slide.notes_text_frame.text = NOTES[_i]

prs.save(OUT)
print("saved:", OUT, "slides:", len(prs.slides))
