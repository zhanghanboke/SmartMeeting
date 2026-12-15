# -*- coding: utf-8 -*-
"""项目总体实施进度甘特图（计划：2026-12-11 ~ 12-18，按课程 PPT 项目计划日期；WBS 17 项 + 5 里程碑）"""
import os
from datetime import datetime
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import matplotlib.dates as mdates
from matplotlib.patches import Patch

plt.rcParams["font.sans-serif"] = ["Microsoft YaHei", "SimHei"]
plt.rcParams["axes.unicode_minus"] = False

OUT_DIR = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(OUT_DIR, "01_项目总体实施进度甘特图.png")

T0 = datetime(2026, 12, 11, 9, 0)
T1 = datetime(2026, 12, 18, 22, 0)
D = datetime

# (WBS, 任务, 开始, 结束, 负责角色, 实际执行备注)
tasks = [
    ("1",  "需求分析与需求冻结（需求规格 01、场景/测试要点）",   D(2026,12,11,9),  D(2026,12,11,18), "A"),
    ("2",  "系统架构与技术选型（架构设计 02、分层/接口契约）",     D(2026,12,11,14), D(2026,12,11,22), "A"),
    ("3",  "数据库设计与建库脚本（6 表 + 种子账号 + 实测验证）",   D(2026,12,12,8),  D(2026,12,12,12), "A"),
    ("4",  "工程骨架与公共组件（Config/DbUtil/日志/密码/校验）",  D(2026,12,12,12), D(2026,12,12,18), "B"),
    ("5",  "注册 / 登录 / 个人中心（JavaFX + 业务）",             D(2026,12,12,18), D(2026,12,13,12), "A"),
    ("6",  "会员充值 / 订单 / 有效期顺延与重算",                  D(2026,12,13,8),  D(2026,12,13,14), "A"),
    ("7",  "会议媒体：NDJSON 信令 + UDP 分片转发服务",            D(2026,12,13,14), D(2026,12,13,22), "B"),
    ("8",  "会议媒体：FFmpeg 屏幕/摄像头/麦克风采集与对端显示",    D(2026,12,14,8),  D(2026,12,14,16), "B"),
    ("9",  "会议媒体：自动录制（画中画+混音）与开始/结束状态机",    D(2026,12,14,16), D(2026,12,14,22), "B"),
    ("10", "本地 Whisper 服务与模型准备（faster-whisper small）",  D(2026,12,14,8),  D(2026,12,15,8),  "B"),
    ("11", "会议纪要生成（转写→txt/入库）与关键字查询/详情",       D(2026,12,15,8),  D(2026,12,15,14), "A"),
    ("12", "全链路联调与缺陷修复（D-01~D-04）",                   D(2026,12,15,14), D(2026,12,16,12), "A"),
    ("13", "系统测试执行与复测（26 条测试要点 + 101 自动化 + E2E）", D(2026,12,16,8),  D(2026,12,17,12), "C"),
    ("14", "模型图 / 界面截图 / 源码截图 / 工具痕迹整理",          D(2026,12,16,12), D(2026,12,17,18), "B/C"),
    ("15", "实验报告撰写、统稿与 AI 辅助披露",                    D(2026,12,17,8),  D(2026,12,18,12), "A"),
    ("16", "答辩 PPT / 小组周例会记录 / 提交包与 GitHub 推送",     D(2026,12,17,12), D(2026,12,18,15), "A"),
    ("17", "缓冲（风险处置 / 答辩演练）",                          D(2026,12,18,15), D(2026,12,18,22), "全员"),
]

COLORS = {
    "A": "#4A7EBB",   # 角色A 秦永双：组长（进度设计/例会/系统分析与研发文档）
    "B": "#C8973D",   # 角色B 张涵：系统实践（技术核心/部分源码实现）
    "C": "#5B8C5A",   # 角色C 滕轩：测试工程师
    "B/C": "#7FA35B",
    "全员": "#7A5AA6",
}

milestones = [
    ("M1 需求冻结", D(2026,12,11,18), -1),
    ("M2 数据库就绪", D(2026,12,12,12), 1),
    ("M3 媒体贯通（录制成片）", D(2026,12,14,22), 7),
    ("M4 测试与联调通过", D(2026,12,17,12), 11),
    ("M5 报告/答辩材料定稿", D(2026,12,18,15), 14),
]

fig, ax = plt.subplots(figsize=(16.2, 9.4), dpi=110)
fig.patch.set_facecolor("white")
ax.set_facecolor("#FCFCFD")

n = len(tasks)
ys = list(range(n))[::-1]

for (wbs, name, s, e, owner), y in zip(tasks, ys):
    ax.barh(y, (e - s).total_seconds() / 3600.0, left=mdates.date2num(s), height=0.56,
            color=COLORS[owner], edgecolor="#FFFFFF", linewidth=0.8, zorder=3)
    hrs = (e - s).total_seconds() / 3600.0
    ax.text(mdates.date2num(e) + 0.035, y, f"WBS{wbs} · {hrs:.0f}h", va="center", ha="left",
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
days = [D(2026,12,11), D(2026,12,12), D(2026,12,13), D(2026,12,14), D(2026,12,15),
        D(2026,12,16), D(2026,12,17), D(2026,12,18), D(2026,12,19)]
ax.set_xticks(days)
ax.set_xticklabels(["12-11 周五", "12-12 周六", "12-13 周日", "12-14 周一", "12-15 周二",
                    "12-16 周三", "12-17 周四", "12-18 周五", ""], fontsize=10)
ax.xaxis.set_minor_locator(mdates.HourLocator(byhour=[6, 12, 18]))
ax.xaxis.set_minor_formatter(mdates.DateFormatter("%H:%M"))
ax.tick_params(axis="x", which="minor", labelsize=7.5, colors="#888888", length=2)
for d in days[:-1]:
    ax.axvline(mdates.date2num(d), color="#B8C4CF", linewidth=1.0, zorder=1)
ax.grid(axis="x", which="major", color="#D5DCE3", linewidth=0.7, zorder=0)
ax.set_axisbelow(True)

for s in ["top", "right", "left"]:
    ax.spines[s].set_visible(False)
ax.spines["bottom"].set_color("#9AA7B4")

ax.set_title("智能会议系统 项目总体实施进度甘特图（计划工期：2026-12-11 ~ 12-18）",
             fontsize=17, fontweight="bold", color="#1F2A36", pad=28, loc="left", x=0.012)
ax.text(0.012, 1.014,
        "计划工期与课程 PPT 一致（12-11 ~ 12-18）；WBS 任务分解对应《系统架构设计》§11.1；颜色=负责角色；◆=里程碑\n"
        "实际执行（AI 辅助并行）：全部编码、测试、截图取证、报告与交付主要于 12-15 集中完成并提前提交（较计划提前 3 天）",
        transform=ax.transAxes, fontsize=9.6, color="#555555")

legend_items = [Patch(facecolor=COLORS["A"], label="角色A 秦永双：组长（进度/例会/系统分析与研发文档）"),
                Patch(facecolor=COLORS["B"], label="角色B 张涵：系统实践（技术核心/部分源码实现）"),
                Patch(facecolor=COLORS["C"], label="角色C 滕轩：测试工程师（设计/执行/复测）"),
                Patch(facecolor=COLORS["B/C"], label="角色B/C 协作（张涵/滕轩）"),
                Patch(facecolor=COLORS["全员"], label="全员 / 缓冲"),
                plt.Line2D([0], [0], marker="D", color="w", markerfacecolor="#D9534F", markersize=9, label="里程碑")]
ax.legend(handles=legend_items, loc="lower right", bbox_to_anchor=(1.0, -0.155), ncol=3,
          frameon=False, fontsize=9.3)

plt.tight_layout(rect=[0.0, 0.02, 1.0, 0.985])
plt.savefig(OUT, bbox_inches="tight", facecolor="white")
print("saved:", OUT)
