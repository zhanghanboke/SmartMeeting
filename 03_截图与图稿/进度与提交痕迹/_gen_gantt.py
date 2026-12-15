# -*- coding: utf-8 -*-
"""项目总体实施进度甘特图（计划：2026-12-15 ~ 12-20，按架构设计 §11.1 里程碑 WBS）"""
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

T0 = datetime(2026, 12, 15, 18, 0)
T1 = datetime(2026, 12, 20, 22, 0)

# (WBS, 任务, 开始, 结束, 负责角色, 关键路径?)
D = datetime
tasks = [
    ("1",  "需求分析与需求冻结（需求规格 01）",              D(2026,12,15,18), D(2026,12,15,22), "B"),
    ("2",  "系统架构与技术选型（架构设计 02）",              D(2026,12,15,18), D(2026,12,15,22), "B"),
    ("3",  "数据库设计与建库脚本（6 表 + 种子 + 验证）",      D(2026,12,15,20), D(2026,12,16,8),  "B"),
    ("4",  "工程骨架与公共组件（Config/DbUtil/日志/密码/校验）", D(2026,12,15,22), D(2026,12,16,10), "A"),
    ("5",  "注册 / 登录 / 个人中心（JavaFX）",               D(2026,12,16,8),  D(2026,12,16,14), "A"),
    ("6",  "会员充值 / 订单 / 有效期顺延与重算",             D(2026,12,16,13), D(2026,12,16,18), "A"),
    ("7",  "会议媒体：信令协议 + UDP 分片转发服务",           D(2026,12,16,18), D(2026,12,17,2),  "A"),
    ("8",  "会议媒体：FFmpeg 屏幕/摄像头/麦克风采集与对端显示", D(2026,12,17,8),  D(2026,12,17,15), "A"),
    ("9",  "会议媒体：自动录制（画中画+混音）与开始/结束状态机", D(2026,12,17,15), D(2026,12,17,21), "A"),
    ("10", "本地 Whisper 服务与模型准备（faster-whisper small）", D(2026,12,16,8), D(2026,12,18,10), "A"),
    ("11", "会议纪要生成（转写→txt→入库）与关键字查询/详情",   D(2026,12,18,10), D(2026,12,18,18), "A"),
    ("12", "全链路联调与缺陷修复",                           D(2026,12,18,18), D(2026,12,19,12), "全员"),
    ("13", "系统测试执行与复测（26 条测试用例）",              D(2026,12,19,8),  D(2026,12,19,18), "C"),
    ("14", "模型图 / 表格 / 运行截图 / 工具痕迹整理",          D(2026,12,19,12), D(2026,12,19,22), "B/C"),
    ("15", "实验报告撰写、统稿与 AI 辅助披露",                D(2026,12,19,18), D(2026,12,20,10), "B"),
    ("16", "提交包打包、GitHub 推送与干净环境复跑",           D(2026,12,20,8),  D(2026,12,20,15), "A"),
    ("17", "缓冲（预留风险处置时间）",                        D(2026,12,20,15), D(2026,12,20,22), "全员"),
]

COLORS = {
    "A": "#4A7EBB",   # 角色A 张涵：系统实践
    "B": "#C8973D",   # 角色B 秦永双：分析设计+文档
    "C": "#5B8C5A",   # 角色C 滕轩：系统测试
    "B/C": "#7FA35B",
    "全员": "#7A5AA6",
}

# 里程碑: (名称, 时间, 行索引)
milestones = [
    ("M1 需求冻结", D(2026,12,15,22), -1),
    ("M2 数据库就绪", D(2026,12,16,8), 2),
    ("M3 媒体贯通（录制成片）", D(2026,12,17,21), 8),
    ("M4 全链路联调通过", D(2026,12,19,12), 11),
    ("M5 报告定稿提交", D(2026,12,20,15), 15),
]

fig, ax = plt.subplots(figsize=(16.2, 9.4), dpi=110)
fig.patch.set_facecolor("white")
ax.set_facecolor("#FCFCFD")

n = len(tasks)
ys = list(range(n))[::-1]  # 第 1 条在最上面

for (wbs, name, s, e, owner), y in zip(tasks, ys):
    ax.barh(y, (e - s).total_seconds() / 3600.0, left=mdates.date2num(s), height=0.56,
            color=COLORS[owner], edgecolor="#FFFFFF", linewidth=0.8, zorder=3)
    # 任务编号 + 天数/小时
    hrs = (e - s).total_seconds() / 3600.0
    ax.text(mdates.date2num(e) + 0.035, y, f"WBS{wbs} · {hrs:.0f}h", va="center", ha="left",
            fontsize=8.6, color="#666666", zorder=5)

# 里程碑
for label, t, yi in milestones:
    x = mdates.date2num(t)
    if yi < 0:
        yv = n - 0.35
    else:
        yv = ys[yi]
    ax.plot([x], [yv], marker="D", markersize=9, color="#D9534F", zorder=6,
            markeredgecolor="white", markeredgewidth=1.0)
    ax.annotate(label, xy=(x, yv), xytext=(4, 12 if label.startswith("M1") else 10),
                textcoords="offset points", fontsize=8.8, color="#B0302B", fontweight="bold", zorder=7)
    ax.axvline(x, color="#D9534F", linestyle=(0, (2, 3)), linewidth=0.9, alpha=0.45, zorder=1)

# y 轴标签
ax.set_yticks(ys)
ax.set_yticklabels([f"WBS{t[0]}  {t[1]}" for t in tasks], fontsize=9.6)
ax.tick_params(axis="y", length=0, pad=6)

# x 轴：日期 + 时段
ax.set_xlim(mdates.date2num(T0), mdates.date2num(T1))
days = [D(2026,12,15), D(2026,12,16), D(2026,12,17), D(2026,12,18), D(2026,12,19), D(2026,12,20), D(2026,12,21)]
ax.set_xticks(days)
ax.set_xticklabels(["12-15 周二", "12-16 周三", "12-17 周四", "12-18 周五", "12-19 周六", "12-20 周日", ""], fontsize=10)
ax.xaxis.set_minor_locator(mdates.HourLocator(byhour=[6, 12, 18]))
ax.xaxis.set_minor_formatter(mdates.DateFormatter("%H:%M"))
ax.tick_params(axis="x", which="minor", labelsize=7.5, colors="#888888", length=2)
for d in days[:-1]:
    ax.axvline(mdates.date2num(d), color="#B8C4CF", linewidth=1.0, zorder=1)
ax.axvspan(mdates.date2num(D(2026,12,15,18)), mdates.date2num(D(2026,12,16,8)), color="#EEF3F9", zorder=0)
ax.axvspan(mdates.date2num(D(2026,12,19,22)), mdates.date2num(D(2026,12,20,8)), color="#F4F4F4", zorder=0)
ax.grid(axis="x", which="major", color="#D5DCE3", linewidth=0.7, zorder=0)
ax.set_axisbelow(True)

for s in ["top", "right", "left"]:
    ax.spines[s].set_visible(False)
ax.spines["bottom"].set_color("#9AA7B4")

# 标题
ax.set_title("智能会议系统 项目总体实施进度甘特图（计划工期：2026-12-15 ~ 12-20）",
             fontsize=17, fontweight="bold", color="#1F2A36", pad=26, loc="left", x=0.012)
ax.text(0.012, 1.012, "WBS 任务分解来自《系统架构设计》§11.1 里程碑；颜色=负责角色；◆=里程碑；灰底=夜间/计划缓冲时段",
        transform=ax.transAxes, fontsize=9.8, color="#555555")

# 图例
legend_items = [Patch(facecolor=COLORS["A"], label="角色A 张涵：系统实践（编码/修复）"),
                Patch(facecolor=COLORS["B"], label="角色B 秦永双：分析设计 + 文档"),
                Patch(facecolor=COLORS["C"], label="角色C 滕轩：系统测试"),
                Patch(facecolor=COLORS["B/C"], label="角色B/C 协作"),
                Patch(facecolor=COLORS["全员"], label="全员 / 缓冲"),
                plt.Line2D([0], [0], marker="D", color="w", markerfacecolor="#D9534F", markersize=9, label="里程碑")]
ax.legend(handles=legend_items, loc="lower right", bbox_to_anchor=(1.0, -0.155), ncol=3,
          frameon=False, fontsize=9.5)

plt.tight_layout(rect=[0.0, 0.02, 1.0, 0.99])
plt.savefig(OUT, bbox_inches="tight", facecolor="white")
print("saved:", OUT)
