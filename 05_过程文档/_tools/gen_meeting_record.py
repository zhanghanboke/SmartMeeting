# -*- coding: utf-8 -*-
"""生成 05_过程文档/10_小组周例会会议记录.md 与 .docx（第一次小组周例会 · 含会议记录）"""
import os
from docx import Document
from docx.shared import Pt, Cm, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.oxml.ns import qn
from docx.oxml import OxmlElement

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))          # 08_期末实训_智能会议系统
OUT_DOCX = os.path.join(ROOT, "05_过程文档", "10_小组周例会会议记录.docx")
OUT_MD = os.path.join(ROOT, "05_过程文档", "10_小组周例会会议记录.md")

TITLE = "智能会议系统项目组 · 第 1 次小组周例会会议记录"
META = [
    ("会议名称", "项目周例会（进度核对 · 问题跟踪 · 交付分工）"),
    ("会议时间", "2026 年 12 月 15 日（周二）18:00 — 18:40"),
    ("会议形式", "项目组工作区线下会议 + AI 辅助开发过程同步"),
    ("应到 / 实到", "3 人 / 3 人"),
    ("主持人", "秦永双（角色A · 组长）"),
    ("记录人", "张涵（角色B · 系统实践/技术核心）"),
    ("参会人员", "秦永双（角色A · 组长）、张涵（角色B · 系统实践/技术核心）、滕轩（角色C · 测试工程师）"),
]
AGENDA = [
    ("1. 项目进度核对（主持人/组长：秦永双）",
     ["对照两周项目计划（2026-12-11 ~ 12-25）与甘特图核对当前进度：需求、架构、数据库、核心后端/媒体/Whisper/前端骨架与报告框架已按计划推进；后续按里程碑继续完成联调、测试、审查与答辩准备。",
      "确认计划口径按两周准备期 12-11 ~ 12-25 编制甘特图（WBS 17 项 + 5 个里程碑：M1 需求冻结 / M2 数据库就绪 / M3 媒体贯通 / M4 测试与联调通过 / M5 报告与答辩材料定稿，关键路径 14.5 天）。"]),
    ("2. 需求与设计完成情况（角色A 组长/系统分析：秦永双）",
     ["6 大模块需求逐条落实：注册（6 字段落库）、登录（统一失败文案、到期降级回写 NORMAL）、会议（FFmpeg 采集屏幕/摄像头/麦克风、UDP 分片转发、自动录制 MP4）、会员充值（月 30 / 季 90 / 年 120 天，模拟支付不接真实 API）、会议纪要（本地 Whisper，OpenAI 兼容接口，txt + 库持久化）、纪要查询（多词 AND、% _ 转义、EXISTS 数据隔离）。",
      "设计文档与模型图：需求规格 01、系统架构 02、数据契约 03、数据库说明 04、模型图 15 张（总体/运行结构、用例总览 + 6 细化、类图 2、时序图 4）；关键口径按主理人裁决 A1~A18 执行（会议号 9 位数字、年会员 120 天照原文、纪要每行一字段、设备自动探测选 OBS Virtual Camera、静音护栏 suspicious 拦截等）。"]),
    ("3. 开发联调与技术难点（角色B 系统实践/技术核心：张涵）",
     ["媒体链路实测：参会端收到屏幕/摄像头 397 帧 + 音频 63 帧；真实录制 MP4 612,643 B（h264 1280×720 15fps + aac 48kHz，10.27s）；本地 Whisper 20.00s→3.11s（RTF 0.16）。",
      "本轮新增：语音文件 recordings/meeting_{会议号}.wav 持久化；模拟收银台三态（选支付方式+15:00 倒计时 → 3 步处理进度 → 成功回执 / 失败超时重试），并加「演示分支」便于答辩演示失败/超时；会议室本机设备下拉选择 + 刷新 + 热切换、摄像头/麦克风胶囊手动开关、顶栏会议倒计时且会前可调 15~120 分钟；界面统一淡蓝主题 v3 并重采 25 张界面截图。"]),
    ("4. 测试与缺陷跟踪（测试工程师：滕轩）",
     ["测试执行：26 条测试要点（TC-01~TC-26）全部通过；JUnit 自动化 101/101 通过；真实媒体 E2E + 界面驱动截图 + 数据库/ffprobe/Whisper 证据齐全。",
      "缺陷：D-01 KeywordExtractor 静态初始化重复词、D-02 Multipart 边界断言、D-03 Whisper health 未判 loaded=true、D-04 日志断言口径——均已修复并专项复测 25/25、全量 101/101 通过；D-05 静音护栏判定为非缺陷（保留并改用含语音测试音源验证）；D-06 验收脚本外键清理问题已修复。设备切换实测 DeviceSwitchCheck PASS（切换摄像头/麦克风与手动开关出帧/停帧/恢复均通过）。"]),
    ("5. 课程交付物与答辩准备（全体）",
     ["交付物核对：源码工程（Maven 可构建运行）、报告终稿（74 图/9 表）、设计文档与 AI 使用记录、模型图 15 张、界面截图 25 张、测试证据图 10 张、甘特图、Git 提交记录 + GitHub 远程仓库（zhanghanboke/SmartMeeting）、提交包 zip。",
      "本次补齐：小组周例会会议记录（本文件）、答辩汇报 PPT（02_答辩PPT/）；答辩演示按 26 条测试用例顺序演练（注册→登录→非会员拦截→充值（含演示失败分支）→建会/加入→开始会议/共享/设备切换/录制/倒计时→结束落盘→纪要生成与重试→查询命中/隔离/转义）。"]),
]
DECISIONS = [
    ("R-01", "角色分工确认（最终）：秦永双任角色A 组长（负责进度设计/组织例会/系统分析与研发文档协同）；张涵任角色B 系统实践（技术核心难点突破/项目设计部分源码实现）；滕轩任角色C 测试工程师（测试设计/执行/复测）；同步修改报告分工表、三份总结与说明文档。", "秦永双", "12-15 已完成"),
    ("R-02", "甘特图按两周准备期 2026-12-11 ~ 12-25 编制（17 个 WBS + 5 里程碑，关键路径 14.5 天），与网络图同口径。", "秦永双", "12-15 已完成"),
    ("R-03", "Whisper 使用本地 faster-whisper（OpenAI 接口兼容，离线免费），不采购云端 OpenAI API Key（按量计费需费用）；配置保留一键切换能力。", "全员", "已确认"),
    ("R-04", "支付保持模拟（不接真实支付宝/微信 API、不扣款），新增演示分支（正常支付 / 演示：模拟支付失败 / 演示：模拟支付超时）用于答辩演示状态与反馈。", "张涵", "12-15 已完成"),
    ("R-05", "会议倒计时默认 60 分钟，支持主持人在待开始状态通过「会议时长」下拉在 15/30/45/60/90/120 分钟间调整（配置 meeting.countdown.seconds 可改默认）。", "张涵", "12-15 已完成"),
    ("R-06", "课程交付物补做：小组周例会会议记录（≥1 次，本记录）、答辩 PPT；录屏/答辩视频不纳入本次自动生成，由小组答辩前按需录制。", "全员", "12-15 已完成/按要求"),
]
ACTIONS = [
    ("A-01", "按最终角色分工（角色A 秦永双组长 / 角色B 张涵系统实践 / 角色C 滕轩测试）同步报告表 5、三份实训总结、00_先看这里、README、09 需求核对说明", "秦永双", "12-15 已闭环"),
    ("A-02", "重绘 12-11~12-25 两周甘特图并替换报告图 1-1", "秦永双", "12-15 已完成"),
    ("A-03", "实现收银台「演示分支」与会议室「会议时长」可调并重拍截图", "张涵", "12-15 已完成"),
    ("A-04", "完成后回归：mvn test 101/101、ShotMain 25 张截图 0 报错、DeviceSwitchCheck PASS", "张涵/滕轩", "12-15 已完成"),
    ("A-05", "答辩 PPT 定稿、演示顺序演练（按 26 条测试用例）、提交包重新打包并校验", "全员", "12-25 前（12-18 已提前完成）"),
]
RISKS = [
    ("R-1", "答辩机设备差异（摄像头黑帧/无虚拟摄像头）", "提前确认 OBS 虚拟摄像机可用，或配置 media.camera.device；运行说明已写明排查方法", "低"),
    ("R-2", "本地 Whisper small 同音字误识", "纪要含免责声明，支持主持人「重新生成」；答辩演示用清晰语音/测试音源", "中"),
    ("R-3", "云端 OpenAI API 需付费", "保持本地离线方案（零费用）；不改用云端", "已规避"),
]

# ============================================================ Markdown
lines = [f"# {TITLE}\n"]
for k, v in META:
    lines.append(f"- **{k}**：{v}")
lines.append("\n## 一、会议议程与讨论记录\n")
for head, items in AGENDA:
    lines.append(f"### {head}\n")
    for it in items:
        lines.append(f"- {it}")
    lines.append("")
lines.append("## 二、会议决议\n")
lines.append("| 编号 | 决议内容 | 责任人 | 期限 / 状态 |")
lines.append("|---|---|---|---|")
for r in DECISIONS:
    lines.append("| " + " | ".join(r) + " |")
lines.append("\n## 三、待办事项（Action Items）\n")
lines.append("| 编号 | 事项 | 责任人 | 期限 / 状态 |")
lines.append("|---|---|---|---|")
for a in ACTIONS:
    lines.append("| " + " | ".join(a) + " |")
lines.append("\n## 四、风险与应对\n")
lines.append("| 编号 | 风险 | 应对措施 | 等级 |")
lines.append("|---|---|---|---|")
for r in RISKS:
    lines.append("| " + " | ".join(r) + " |")
lines.append("\n## 五、下次会议安排\n")
lines.append("- 时间：2026 年 12 月 18 日（答辩前）；议题：答辩 PPT 终审、按测试用例顺序的演示演练、提交包与现场环境检查。\n")
lines.append("---\n\n主持人签字：____________　　记录人签字：____________　　日期：2026-12-15\n")
open(OUT_MD, "w", encoding="utf-8").write("\n".join(lines))

# ============================================================ DOCX
doc = Document()
sec = doc.sections[0]
sec.page_width, sec.page_height = Cm(21.0), Cm(29.7)
sec.left_margin = sec.right_margin = Cm(2.2)
sec.top_margin = sec.bottom_margin = Cm(2.0)

def _font(run, size=10.5, bold=False, name="宋体", color=None):
    run.font.name = name
    run._element.get_or_add_rPr()
    rf = run._element.rPr.find(qn("w:rFonts"))
    if rf is None:
        rf = OxmlElement("w:rFonts"); run._element.rPr.append(rf)
    rf.set(qn("w:eastAsia"), name); rf.set(qn("w:ascii"), name); rf.set(qn("w:hAnsi"), name)
    run.font.size = Pt(size); run.font.bold = bold
    if color: run.font.color.rgb = RGBColor.from_string(color)

def para(text="", size=10.5, bold=False, name="宋体", align=None, space_after=3, color=None, line=1.3):
    p = doc.add_paragraph()
    pf = p.paragraph_format; pf.space_after = Pt(space_after); pf.line_spacing = line
    if align == "center": p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    if text:
        r = p.add_run(text); _font(r, size, bold, name, color)
    return p

def heading(text, size=13, color="0B3B6F"):
    p = para(text, size=size, bold=True, name="微软雅黑", color=color, space_after=4)
    p.paragraph_format.space_before = Pt(8)
    return p

def shade(cell, hexfill):
    tcPr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement("w:shd"); shd.set(qn("w:val"), "clear"); shd.set(qn("w:color"), "auto"); shd.set(qn("w:fill"), hexfill)
    tcPr.append(shd)

def add_table(header, rows, widths):
    t = doc.add_table(rows=1 + len(rows), cols=len(header))
    t.style = "Table Grid"; t.alignment = WD_TABLE_ALIGNMENT.CENTER
    for ci, h in enumerate(header):
        c = t.rows[0].cells[ci]; c.width = Cm(widths[ci])
        p = c.paragraphs[0]; r = p.add_run(h); _font(r, 10, True, "微软雅黑", "0B2B47")
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER; shade(c, "E0F2FE")
    for ri, row in enumerate(rows):
        for ci, val in enumerate(row):
            c = t.rows[ri + 1].cells[ci]; c.width = Cm(widths[ci])
            p = c.paragraphs[0]; r = p.add_run(val); _font(r, 9.5, ci == 0, "宋体")
            p.paragraph_format.line_spacing = 1.2
            if ci == 0: p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    return t

# 标题
p = para("武汉商学院 · 面向对象程序设计期末综合实训", size=10, name="微软雅黑", align="center", color="5B7A99", space_after=2)
p = para(TITLE, size=18, bold=True, name="微软雅黑", align="center", color="0B3B6F", space_after=2)
p = para("（2026—2027 学年第 1 学期 · 项目组第 1 次周例会）", size=10, name="宋体", align="center", color="5B7A99", space_after=8)

# 基本信息表
t = doc.add_table(rows=len(META), cols=2); t.style = "Table Grid"; t.alignment = WD_TABLE_ALIGNMENT.CENTER
for i, (k, v) in enumerate(META):
    c0, c1 = t.rows[i].cells
    c0.width = Cm(3.4); c1.width = Cm(13.2)
    r0 = c0.paragraphs[0].add_run(k); _font(r0, 10, True, "微软雅黑", "0B3B47"); shade(c0, "F0F8FF")
    r1 = c1.paragraphs[0].add_run(v); _font(r1, 10, False, "宋体")
para("", space_after=4)

heading("一、会议议程与讨论记录")
for head, items in AGENDA:
    para(head, size=11, bold=True, name="微软雅黑", space_after=2, color="1D4E89")
    for it in items:
        p = para("● " + it, size=10, space_after=2, line=1.3)

heading("二、会议决议")
add_table(["编号", "决议内容", "责任人", "期限 / 状态"], DECISIONS, [1.4, 10.0, 2.0, 3.2])
para("", space_after=4)

heading("三、待办事项（Action Items）")
add_table(["编号", "事项", "责任人", "期限 / 状态"], ACTIONS, [1.4, 10.0, 2.4, 2.8])
para("", space_after=4)

heading("四、风险与应对")
add_table(["编号", "风险", "应对措施", "等级"], RISKS, [1.3, 5.6, 8.4, 1.3])
para("", space_after=4)

heading("五、下次会议安排")
para("● 时间：2026 年 12 月 18 日（答辩前）；议题：答辩 PPT 终审、按 26 条测试用例顺序的现场演示演练、提交包与演示环境检查。", size=10, space_after=6)

para("主持人签字：______________　　记录人签字：______________　　日期：2026 年 12 月 15 日", size=10, space_after=0)

doc.save(OUT_DOCX)
print("saved:", OUT_MD)
print("saved:", OUT_DOCX)
