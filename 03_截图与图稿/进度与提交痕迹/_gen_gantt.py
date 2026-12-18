# -*- coding: utf-8 -*-
"""项目总体实施进度甘特图（计划：2026-12-11 ~ 12-25，两周准备期；WBS 17 项 + 5 里程碑；关键路径 14.5 天）"""
import os
from datetime import datetime, timedelta
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import matplotlib.dates as mdates
from matplotlib.patches import Patch

plt.rcParams["font.sans-serif"] = ["Microsoft YaHei", "SimHei"]
plt.rcParams["axes.unicode_minus"] = False

OUT_DIR = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(OUT_DIR, "01_项目总体实施进度甘特图.png")

D0 = datetime(2026, 12, 11, 9, 0)     # 计划起点：12-11 09:00（第 0 天）


def at(days: float) -> datetime:
    """第 days 天（可为 0.5 天/小时粒度）对应的日期时间"""
    return D0 + timedelta(days=days)


T0 = at(0)
T1 = at(14.5) + timedelta(hours=1)     # 12-25 22:00
D = datetime

# (WBS, 任务, 开始(天偏移), 结束(天偏移), 负责角色, 与网络图同工期)
tasks = [
    ("1",  "需求分析与需求冻结（需求规格 01、场景/测试要点）",       0.0,  1.0,  "A"),
    ("2",  "系统架构与技术选型（架构设计 02、分层/接口契约）",       1.0,  2.0,  "A"),
    ("3",  "数据库设计与建库脚本（6 表 + 种子账号 + 实测验证）",     2.0,  3.0,  "A"),
    ("4",  "工程骨架与公共组件（Config/DbUtil/日志/密码/校验）",     2.0,  3.0,  "B"),
    ("5",  "注册 / 登录 / 个人中心（JavaFX + 业务）",                 3.0,  4.0,  "A"),
    ("6",  "会员充值 / 订单 / 有效期顺延与重算",                     4.0,  5.0,  "A"),
    ("7",  "会议媒体：NDJSON 信令 + UDP 分片转发服务",               3.0,  5.0,  "B"),
    ("8",  "会议媒体：FFmpeg 屏幕/摄像头/麦克风采集与对端显示",      5.0,  7.0,  "B"),
    ("9",  "会议媒体：自动录制（画中画+混音）与开始/结束状态机",     7.0,  8.5,  "B"),
    ("10", "本地 Whisper 服务与模型准备（faster-whisper small）",    2.0,  3.5,  "B"),
    ("11", "会议纪要生成（转写→txt/入库）与关键字查询/详情",         8.5,  10.5, "A"),
    ("12", "全链路联调与缺陷修复（D-01~D-04）",                      10.5, 11.5, "A"),
    ("13", "系统测试执行与复测（26 条测试要点 + 自动化 + E2E）",     11.5, 12.25, "C"),
    ("14", "模型图 / 界面截图 / 源码截图 / 工具痕迹整理",            11.5, 12.25, "B/C"),
    ("15", "实验报告撰写、统稿与 AI 辅助披露",                       12.25, 13.25, "A"),
    ("16", "答辩 PPT / 提交包与 GitHub 推送",                        13.25, 14.0, "A"),
    ("17", "缓冲（答辩演练 / 录屏 / 风险处置）",                     14.0, 14.5, "全员"),
]

COLORS = {
    "A": "#4A7EBB",   # 角色A 秦永双：组长（进度设计/例会/系统分析与研发文档）
    "B": "#C8973D",   # 角色B 张涵：系统实践（技术核心/部分源码实现）
    "C": "#5B8C5A",   # 角色C 滕轩：测试工程师
    "B/C": "#7FA35B",
    "全员": "#7A5AA6",
}

# 里程碑（天偏移, 行索引；-1 表示顶部行）
milestones = [
    ("M1 需求冻结", at(1.0), -1),
    ("M2 数据库就绪", at(3.0), 2),
    ("M3 媒体贯通（录制成片）", at(8.5), 8),
    ("M4 测试与联调通过", at(12.25), 12),
    ("M5 报告/答辩材料定稿", at(14.0), 15),
]

fig, ax = plt.subplots(figsize=(16.6, 9.4), dpi=110)
fig.patch.set_facecolor("white")
ax.set_facecolor("#FCFCFD")

n = len(tasks)
ys = list(range(n))[::-1]

# 周末浅底（12-12~12-13、12-19~12-20）
for we in [(datetime(2026, 12, 12, 0), datetime(2026, 12, 14, 0)),
           (datetime(2026, 12, 19, 0), datetime(2026, 12, 21, 0))]:
    ax.axvspan(mdates.date2num(we[0]), mdates.date2num(we[1]), color="#F1F4F8", zorder=0)

for (wbs, name, s_off, e_off, owner), y in zip(tasks, ys):
    s, e = at(s_off), at(e_off)
    ax.barh(y, (e - s).total_seconds() / 86400.0, left=mdates.date2num(s), height=0.56,
            color=COLORS[owner], edgecolor="#FFFFFF", linewidth=0.8, zorder=3)
    hrs = (e - s).total_seconds() / 3600.0
    ax.text(mdates.date2num(e) + 0.03, y, f"WBS{wbs} · {hrs:.0f}h", va="center", ha="left",
            fontsize=8.6, color="#666666", zorder=5)

for label, t, yi in milestones:
    x = mdates.date2num(t)
    yv = n - 0.35 if yi < 0 else ys[yi]
    ax.plot([x], [yv], marker="D", markersize=9, color="#D9534F", zorder=6,
            markeredgecolor="white", markeredgewidth=1.0)
    ax.annotate(label, xy=(x, yv), xytext=(4, 12 if label.startswith("M1") else 10),
                textcoords="offset points", fontsize=8.8, color="#B0302B", fontweight="bold", zorder=7)
    ax.axvline(x, color="#D9534F", linestyle=(0, (2, 3)), linewidth=0.9, alpha=0.45, zorder=1)

ax.set_yticks(ys)
ax.set_yticklabels([f"WBS{t[0]}  {t[1]}" for t in tasks], fontsize=9.6)
ax.tick_params(axis="y", length=0, pad=6)

ax.set_xlim(mdates.date2num(T0), mdates.date2num(T1))
days = [datetime(2026, 12, d) for d in range(11, 27)]
wk = ["周五", "周六", "周日", "周一", "周二", "周三", "周四", "周五",
      "周六", "周日", "周一", "周二", "周三", "周四", "周五", ""]
ax.set_xticks(days)
ax.set_xticklabels([f"{d.strftime('%m-%d')}\n{w}" if w else "" for d, w in zip(days, wk)], fontsize=8.4)
ax.xaxis.set_minor_locator(mdates.HourLocator(byhour=[21]))
ax.xaxis.set_minor_formatter(mdates.DateFormatter("%H:%M"))
ax.tick_params(axis="x", which="minor", labelsize=6.6, colors="#999999", length=1.5)
for d in days[:-1]:
    ax.axvline(mdates.date2num(d), color="#B8C4CF", linewidth=0.9, zorder=1)
ax.grid(axis="x", which="major", color="#D5DCE3", linewidth=0.6, zorder=0)
ax.set_axisbelow(True)

for s in ["top", "right", "left"]:
    ax.spines[s].set_visible(False)
ax.spines["bottom"].set_color("#9AA7B4")

ax.set_title("智能会议系统 项目总体实施进度甘特图（计划工期：2026-12-11 ~ 12-25 · 两周）",
             fontsize=17, fontweight="bold", color="#1F2A36", pad=28, loc="left", x=0.012)
ax.text(0.012, 1.016,
        "按课程安排的两周准备期 12-11 ~ 12-25 编制（WBS 17 项 + 5 个里程碑；关键路径 14.5 天）；颜色=负责角色；◆=里程碑；灰底=周末\n"
        "实际执行（AI 辅助并行）：核心编码、联调、测试、代码审查与材料于 12-15~12-18 集中完成；12-19~12-25 为答辩材料精修、演练与缓冲",
        transform=ax.transAxes, fontsize=9.4, color="#555555")

legend_items = [Patch(facecolor=COLORS["A"], label="角色A 秦永双：组长（进度/例会/系统分析与研发文档）"),
                Patch(facecolor=COLORS["B"], label="角色B 张涵：系统实践（技术核心/部分源码实现）"),
                Patch(facecolor=COLORS["C"], label="角色C 滕轩：测试工程师（测试设计/执行/复测）"),
                Patch(facecolor=COLORS["B/C"], label="角色B/C 协作（张涵/滕轩）"),
                Patch(facecolor=COLORS["全员"], label="全员 / 缓冲"),
                plt.Line2D([0], [0], marker="D", color="w", markerfacecolor="#D9534F", markersize=9, label="里程碑")]
ax.legend(handles=legend_items, loc="lower right", bbox_to_anchor=(1.0, -0.17), ncol=3,
          frameon=False, fontsize=9.1)

plt.tight_layout(rect=[0.0, 0.02, 1.0, 0.985])
plt.savefig(OUT, bbox_inches="tight", facecolor="white")
print("saved:", OUT)
