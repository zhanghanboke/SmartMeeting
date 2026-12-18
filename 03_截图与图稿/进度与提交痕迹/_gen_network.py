# -*- coding: utf-8 -*-
"""项目管理网络图（单代号 AON / CPM 六参数：ES EF LS LF + 工期 + 负责角色 + 总时差 TF）
与甘特图同口径：计划 2026-12-11 ~ 12-25（两周，14.5 天），WBS 17 项；关键路径法计算 ES/EF/LS/LF/TF。"""
import os
from collections import defaultdict
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.patches import FancyArrowPatch, Rectangle

plt.rcParams["font.sans-serif"] = ["Microsoft YaHei", "SimHei"]
plt.rcParams["axes.unicode_minus"] = False

OUT_DIR = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(OUT_DIR, "04_项目管理网络图.png")

ROLE = {"A": "秦永双(组长)", "B": "张涵(系统实践)", "C": "滕轩(测试)", "B/C": "张涵/滕轩", "ALL": "全员"}
# id: (短名, 工期天, 负责人, 前置)
T = {
    "T1": ("需求分析\n与需求冻结", 1.0, "A", []),
    "T2": ("架构与\n技术选型", 1.0, "A", ["T1"]),
    "T3": ("数据库设计\n与建库脚本", 1.0, "A", ["T2"]),
    "T4": ("工程骨架与\n公共组件", 1.0, "B", ["T2"]),
    "T10": ("本地 Whisper\n服务与模型", 1.5, "B", ["T2"]),
    "T5": ("注册/登录/\n个人中心", 1.0, "A", ["T3", "T4"]),
    "T6": ("会员充值/\n订单/有效期", 1.0, "A", ["T5"]),
    "T7": ("媒体信令 +\nUDP 分片转发", 2.0, "B", ["T4"]),
    "T8": ("FFmpeg 采集\n与对端显示", 2.0, "B", ["T7"]),
    "T9": ("自动录制 +\n开始/结束状态机", 1.5, "B", ["T8"]),
    "T11": ("纪要生成与\n关键字查询", 2.0, "A", ["T6", "T9", "T10"]),
    "T12": ("全链路联调\n与缺陷修复", 1.0, "A", ["T11"]),
    "T13": ("系统测试\n执行与复测", 0.75, "C", ["T12"]),
    "T14": ("图稿/截图/\n证据整理", 0.75, "B/C", ["T12"]),
    "T15": ("报告撰写/\n统稿与 AI 披露", 1.0, "A", ["T13", "T14"]),
    "T16": ("答辩 PPT/周例会/\n提交包与推送", 0.75, "A", ["T15"]),
    "T17": ("缓冲/答辩演练", 0.5, "ALL", ["T16"]),
}
ids = list(T.keys())
succ = defaultdict(list)
for k, (_, _, _, preds) in T.items():
    for p in preds:
        succ[p].append(k)

# 拓扑排序
order, indeg = [], {k: len(T[k][3]) for k in ids}
q = [k for k in ids if indeg[k] == 0]
while q:
    k = q.pop(0); order.append(k)
    for s in succ[k]:
        indeg[s] -= 1
        if indeg[s] == 0: q.append(s)
assert len(order) == len(ids)

ES, EF = {}, {}
for k in order:
    dur = T[k][1]
    ES[k] = max([EF[p] for p in T[k][3]], default=0.0)
    EF[k] = ES[k] + dur
PROJ = max(EF.values())
LS, LF = {}, {}
for k in reversed(order):
    dur = T[k][1]
    LF[k] = min([LS[s] for s in succ[k]], default=PROJ)
    LS[k] = LF[k] - dur
def f1(v):
    return ("%.2f" % v).rstrip("0").rstrip(".")

TF = {k: round(LS[k] - ES[k], 2) for k in ids}
crit = [k for k in ids if abs(TF[k]) < 1e-9]
print("PROJ=%s days; critical=%s" % (f1(PROJ), crit))
for k in ids:
    print("  %-3s ES=%5s EF=%5s LS=%5s LF=%5s TF=%5s dur=%s" % (k, f1(ES[k]), f1(EF[k]), f1(LS[k]), f1(LF[k]), f1(TF[k]), f1(T[k][1])))

# 层级与行号（手工排布减少交叉）
level = {}
for k in order:
    level[k] = max([level[p] + 1 for p in T[k][3]], default=0) if T[k][3] else 0
row = {"T1": 0, "T2": 0, "T4": 0, "T7": 0, "T8": 0, "T9": 0,
       "T3": 1, "T5": 1, "T6": 1, "T11": 1, "T12": 1, "T13": 1,
       "T10": 2, "T14": 2}
row["T15"] = 1.5
row["T16"] = 1.5
row["T17"] = 1.5
# 列由拓扑层级决定（T10 与 T3/T4 同层；T14 与 T13 同层等）
col = {"T1": 0, "T2": 1, "T3": 2, "T4": 2, "T10": 2,
       "T5": 3, "T7": 3, "T6": 4, "T8": 4, "T9": 5, "T11": 6, "T12": 7,
       "T13": 8, "T14": 8, "T15": 9, "T16": 10, "T17": 11}

BW, BH, X0, Y0, DX, DY = 1.12, 1.06, 0.30, 0.10, 1.30, 1.55
fig, ax = plt.subplots(figsize=(16.6, 7.4), dpi=110)
fig.patch.set_facecolor("white")
ax.set_facecolor("#F7FBFF")
ax.set_xlim(0, X0 + 11 * DX + BW + 0.25)
ax.set_ylim(0, Y0 + 2 * DY + BH + 0.18)
ax.invert_yaxis()
ax.axis("off")


def xy(k):
    return X0 + col[k] * DX, Y0 + row[k] * DY


def edge(a, b):
    xa, ya = xy(a); xb, yb = xy(b)
    sc = a in crit and b in crit
    col_e = "#E11D48" if sc else "#7B93AD"
    lw = 2.0 if sc else 1.1
    p1 = (xa + BW, ya + BH * 0.55)
    p2 = (xb, yb + BH * 0.55)
    if abs(ya - yb) < 1e-6:
        arr = FancyArrowPatch(p1, p2, arrowstyle="-|>", mutation_scale=10, color=col_e, lw=lw,
                              connectionstyle="arc3,rad=0.0", zorder=2)
    else:
        # 正交走线：右侧出 → 中点竖直 → 左侧进
        xm = (xa + BW + xb) / 2.0
        ax.plot([p1[0], xm], [p1[1], p1[1]], color=col_e, lw=lw, zorder=2)
        ax.plot([xm, xm], [p1[1], p2[1]], color=col_e, lw=lw, zorder=2)
        arr = FancyArrowPatch((xm, p2[1]), p2, arrowstyle="-|>", mutation_scale=10, color=col_e, lw=lw,
                              connectionstyle="arc3,rad=0.0", zorder=2)
    ax.add_patch(arr)

for k in ids:
    for p in T[k][3]:
        edge(p, k)

for k in ids:
    x, y = xy(k)
    isc = abs(TF[k]) < 1e-9
    ax.add_patch(Rectangle((x, y), BW, BH, facecolor="#FFE4E6" if isc else "#FFFFFF",
                           edgecolor="#E11D48" if isc else "#3B82F6", linewidth=2.0 if isc else 1.2, zorder=4))
    fs_top, fs_name, fs_tag = 7.4, 7.1, 6.4
    ax.text(x + 0.055, y + 0.135, f1(ES[k]), ha="left", va="center", fontsize=fs_top, color="#0B2B47", zorder=5)
    ax.text(x + BW - 0.055, y + 0.135, f1(EF[k]), ha="right", va="center", fontsize=fs_top, color="#0B2B47", zorder=5)
    ax.text(x + BW / 2, y + 0.38, T[k][0], ha="center", va="center", fontsize=fs_name, color="#0B2B47",
            fontweight="bold", linespacing=1.05, zorder=5)
    ax.text(x + 0.055, y + 0.675, f1(T[k][1]) + "d", ha="left", va="center", fontsize=fs_tag, color="#0369A1", zorder=5)
    ax.text(x + BW - 0.055, y + 0.675, ROLE[T[k][2]], ha="right", va="center", fontsize=fs_tag, color="#0369A1", zorder=5)
    ax.text(x + BW / 2, y + 0.795, "TF=%s" % ("0" if isc else f1(TF[k])), ha="center", va="center",
            fontsize=fs_tag, color="#BE123C" if isc else "#5B7A99", fontweight="bold" if isc else "normal", zorder=5)
    ax.text(x + 0.055, y + BH - 0.135, f1(LS[k]), ha="left", va="center", fontsize=fs_top, color="#0B2B47", zorder=5)
    ax.text(x + BW - 0.055, y + BH - 0.135, f1(LF[k]), ha="right", va="center", fontsize=fs_top, color="#0B2B47", zorder=5)

fig.suptitle("智能会议系统 项目管理网络图（单代号 AON / 关键路径法 CPM）", x=0.008, y=0.985, ha="left", va="top",
             fontsize=17, fontweight="bold", color="#0B2B47")
fig.text(0.008, 0.928,
         "对应课程 PPT「项目管理需要的工具：① 项目管理网络图 ② 项目管理甘特图」——本图=①，② 见《01_项目总体实施进度甘特图》；计划工期 2026-12-11 ~ 12-25（两周，14.5 天）；时间单位：天（0 = 12-11 09:00 开始）",
         fontsize=10.2, color="#334155", va="top")
fig.text(0.008, 0.895,
         "关键路径（红色，TF=0；两条等价分支）：T1→T2→T4→T7→T8→T9→T11→T12→（T13 和/或 T14）→T15→T16→T17，总工期 = 1+1+1+2+2+1.5+2+1+0.75+1+0.75+0.5 = 14.5 天",
         fontsize=10.2, color="#BE123C", va="top", fontweight="bold")
fig.text(0.008, 0.862,
         "非关键任务总时差：T3=3.5、T5=3.5、T6=3.5、T10=5.0 天（可在总时差内机动，不拖期；TF=0 即关键任务）",
         fontsize=10.2, color="#334155", va="top")
fig.text(0.008, 0.032,
         "框内：左上=ES 最早开始｜右上=EF 最早完成｜左下=LS 最迟开始｜右下=LF 最迟完成｜左中=工期(d)｜右中=负责角色（A 秦永双 组长｜B 张涵 系统实践｜C 滕轩 测试）｜中下=TF 总时差；红框/红线=关键路径",
         fontsize=8.6, color="#64748B", va="bottom")
fig.text(0.008, 0.008, "计算：正推求 ES/EF → 逆推求 LS/LF → TF = LS − ES；总工期 = max(EF) = 14.5 天；与甘特图（12-11~12-25，两周）同口径",
         fontsize=8.6, color="#64748B", va="bottom")
plt.subplots_adjust(left=0.008, right=0.992, top=0.842, bottom=0.065)
plt.savefig(OUT, bbox_inches="tight", facecolor="white")
print("saved:", OUT)
