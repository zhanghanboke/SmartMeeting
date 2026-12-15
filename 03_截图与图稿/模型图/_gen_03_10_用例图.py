# -*- coding: utf-8 -*-
"""图 3-3 ~ 3-9 用例图（总览 + 6 模块细化），一次运行生成 7 张 PNG。

对应文档：05_过程文档/01_需求规格与场景定义.md §5 用例清单（UC-01 ~ UC-20）。
配色沿用 _绘制工具.PALETTE；淡黄色椭圆 = «include»/«extend» 子用例。
"""
import os
import sys
import math

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from _绘制工具 import Canvas, PALETTE

HERE = os.path.dirname(os.path.abspath(__file__))
LINK_C = "#7A8A99"
UC_TXT = "#222222"


# ------------------------------------------------------------------ 基础工具
def head(c, w, title, subs):
    c.text_c(w / 2, 26, title, size=23, bold=True, color="#1F2A36")
    y = 54
    for s in subs:
        c.text_c(w / 2, y, s, size=12.5, color="#555555")
        y += 22


def boundary(c, x, y, w, h, label="«系统边界» 智能会议系统"):
    c.rrect(x, y, w, h, fill="#FDFDFE", outline="#7A8A99", radius=14, width=1.8)
    tw = c.tw(label, 13.5, True) + 30
    c.rrect(x + 22, y - 15, tw, 30, fill="#FFFFFF", outline="#7A8A99", radius=9, width=1.5)
    c.text_c(x + 22 + tw / 2, y, label, size=13.5, bold=True, color="#33414F")


def group(c, x, y, w, h, name, pal_name):
    fill, border, dark = PALETTE[pal_name]
    c.rrect(x, y, w, h, fill=None, outline=border, radius=12, width=1.8)
    tw = c.tw(name, 13, True) + 28
    c.rrect(x + 14, y - 15, tw, 30, fill=border, outline=border, radius=8, width=0)
    c.text_c(x + 14 + tw / 2, y, name, size=13, bold=True, color="#FFFFFF")


def uc(c, repo, key, cx, cy, rx, ry, lines, pal="ui", size=12.5):
    """椭圆用例；lines[0] 以 UC-/« 开头时加粗。文本宽度按该行所处高度处的椭圆弦宽校验。"""
    fill, border, dark = PALETTE[pal]
    c.ellipse(cx, cy, rx, ry, fill=fill, outline=border, width=2)
    gap = 4.0
    total = len(lines) * (size + gap) - gap
    y = cy - total / 2
    for i, ln in enumerate(lines):
        bold = (i == 0 and (ln.startswith("UC-") or ln.startswith("«")))
        ly = y + size / 2
        c.text_c(cx, ly, ln, size=size, bold=bold, color=dark if bold else UC_TXT)
        dy = abs(ly - cy)
        half = rx * math.sqrt(max(0.0, 1 - (dy / ry) ** 2))
        w = c.tw(ln, size, bold)
        if w > 2 * half * 0.94:
            print("  [TEXT-OVERFLOW] %s '%s' w=%.0f chord=%.0f (rx=%s)" % (key, ln, w, 2 * half, rx))
        y += size + gap
    repo[key] = dict(key=key, cx=cx, cy=cy, rx=rx, ry=ry)


def note(c, x, y, w, h, lines, title=None, size=12):
    fill, border, dark = PALETTE["note"]
    c.rrect(x, y, w, h, fill=fill, outline=border, radius=10, width=1.6)
    ty = y + 12
    if title:
        c.text(x + 16, ty, title, size=size + 1.5, bold=True, color=dark)
        ty += size + 12
    for ln in lines:
        c.text(x + 16, ty, ln, size=size, color="#4A4526")
        ty += size + 6
        if ty > y + h - 6:
            print("  [NOTE-OVERFLOW] '%s' 超出注释框" % ln[:18])


def edge_point(cx, cy, rx, ry, ax, ay):
    """从 (ax,ay) 指向椭圆中心的射线与椭圆边界的交点。"""
    ux, uy = cx - ax, cy - ay
    A = (ux / rx) ** 2 + (uy / ry) ** 2
    B = 2 * ((ax - cx) * ux / rx ** 2 + (ay - cy) * uy / ry ** 2)
    C = ((ax - cx) / rx) ** 2 + ((ay - cy) / ry) ** 2 - 1
    disc = B * B - 4 * A * C
    if disc < 0:
        return cx, cy
    t = (-B - math.sqrt(disc)) / (2 * A)
    if t < 0 or t > 1:
        return cx, cy
    return ax + t * ux, ay + t * uy


def hits(x1, y1, x2, y2, e, shrink=3):
    for i in range(2, 100):
        t = i / 100.0
        x = x1 + (x2 - x1) * t
        y = y1 + (y2 - y1) * t
        if ((x - e["cx"]) / (e["rx"] - shrink)) ** 2 + ((y - e["cy"]) / (e["ry"] - shrink)) ** 2 < 1:
            return True
    return False


def link(c, repo, fig, a, b, label=None, dash=None, color=LINK_C, width=1.3,
         label_pos=0.5, label_dy=-13, size=11.5):
    """a: ('actor', x, y) 或 'UC-xx'；b: 'UC-xx'。虚线仅用于 include/extend。"""
    tgt = repo[b]
    if isinstance(a, tuple):
        ax, ay = a[0], a[1]
    else:
        src = repo[a]
        ax, ay = src["cx"], src["cy"]
        # 从源椭圆边界出
        ax, ay = edge_point(src["cx"], src["cy"], src["rx"], src["ry"], ax, ay)  # not used
        raise RuntimeError("use actor anchor")
    px, py = edge_point(tgt["cx"], tgt["cy"], tgt["rx"], tgt["ry"], ax, ay)
    for k, e in repo.items():
        if k == b:
            continue
        if hits(ax, ay, px, py, e):
            print("  [LINE-CROSS] %s: %s -> %s 穿过 %s" % (fig, a if isinstance(a, str) else "actor", b, k))
    c.line(ax, ay, px, py, color=color, width=width, dash=dash)
    if label:
        mx = ax + (px - ax) * label_pos
        my = ay + (py - ay) * label_pos + label_dy
        lw = c.tw(label, size) + 10
        c.rect(mx - lw / 2, my - size * 0.78, lw, size * 1.7, fill="#FFFFFF")
        c.text_c(mx, my, label, size=size, color="#5A6B7A")
    return (px, py)


def link_uc(c, repo, fig, a, b, label=None, dash=(6, 4), color=LINK_C, width=1.3,
            label_pos=0.5, label_dy=-13, size=11.5):
    """用例 → 用例（include/extend），两端都截到椭圆边界。"""
    s, t = repo[a], repo[b]
    ax, ay = edge_point(s["cx"], s["cy"], s["rx"], s["ry"], t["cx"], t["cy"])
    px, py = edge_point(t["cx"], t["cy"], t["rx"], t["ry"], s["cx"], s["cy"])
    for k, e in repo.items():
        if k in (a, b):
            continue
        if hits(ax, ay, px, py, e):
            print("  [LINE-CROSS] %s: %s -> %s 穿过 %s" % (fig, a, b, k))
    c.line(ax, ay, px, py, color=color, width=width, dash=dash)
    c.arrowhead(ax, ay, px, py, color, 9, open_=True)
    if label:
        mx = ax + (px - ax) * label_pos
        my = ay + (py - ay) * label_pos + label_dy
        lw = c.tw(label, size) + 10
        c.rect(mx - lw / 2, my - size * 0.78, lw, size * 1.7, fill="#FFFFFF")
        c.text_c(mx, my, label, size=size, color="#5A6B7A")


def link_elbow(c, repo, fig, anchor, way, b, label=None, color=LINK_C, width=1.3):
    """折线关联：anchor → way points → b 的边界。"""
    tgt = repo[b]
    pts = [anchor] + list(way)
    lx, ly = pts[-1]
    px, py = edge_point(tgt["cx"], tgt["cy"], tgt["rx"], tgt["ry"], lx, ly)
    pts.append((px, py))
    for i in range(len(pts) - 1):
        x1, y1 = pts[i]
        x2, y2 = pts[i + 1]
        for k, e in repo.items():
            if k == b and i == len(pts) - 2:
                continue
            if hits(x1, y1, x2, y2, e):
                print("  [LINE-CROSS] %s: actor elbow -> %s 穿过 %s" % (fig, b, k))
        c.line(x1, y1, x2, y2, color=color, width=width)


def actor(c, cx, cy, name, size=13.5):
    c.actor(cx, cy, name, size=size)
    return (cx + 18, cy + 36)


# ------------------------------------------------------------------ 图 3-3 总览
def fig_overview():
    fig = "03_用例总览图"
    c = Canvas(1560, 1040)
    head(c, 1560, "图 3-3  智能会议系统用例总览图", [
        "系统边界内 6 个模块共 20 个用例（UC-01~UC-20，与《01 需求规格与场景定义》§5 用例清单一一对应）；左侧 4 类参与者只连其主要驱动的用例，细线表示关联（association）",
    ])
    boundary(c, 176, 92, 1352, 916)
    repo = {}
    boxes = [
        # (x, y, name, pal, rows, [(key, cx, cy, rx, ry, [lines])])
    ]
    # 组框
    group(c, 194, 132, 654, 154, "① 会议注册模块", "ui")
    group(c, 194, 304, 654, 274, "④ 会议用户会员功能", "service")
    group(c, 194, 596, 654, 394, "③ 会议模块", "media")
    group(c, 862, 132, 654, 274, "② 登录模块", "app")
    group(c, 862, 424, 654, 274, "⑤ 会议纪要模块", "whisper")
    group(c, 862, 716, 654, 274, "⑥ 会议纪要查询", "dao")

    S = 12.5
    # 注册（2）row1: cy=224 ; x1=358 x2=684
    uc(c, repo, "UC-01", 358, 224, 140, 48, ["UC-01", "用户注册成功"], "ui", S)
    uc(c, repo, "UC-02", 684, 224, 140, 48, ["UC-02", "注册校验与重名拦截"], "ui", 12)
    # 登录（3）
    uc(c, repo, "UC-03", 1026, 224, 140, 48, ["UC-03", "用户登录成功"], "app", S)
    uc(c, repo, "UC-04", 1352, 224, 140, 48, ["UC-04", "登录失败"], "app", S)
    uc(c, repo, "UC-05", 1189, 344, 140, 48, ["UC-05", "会员到期降级"], "app", S)
    # 充值（3）
    uc(c, repo, "UC-06", 358, 396, 140, 48, ["UC-06", "套餐选择与模拟支付"], "service", 12)
    uc(c, repo, "UC-07", 684, 396, 140, 48, ["UC-07", "未到期续费顺延"], "service", S)
    uc(c, repo, "UC-08", 521, 516, 140, 48, ["UC-08", "到期后重新起算"], "service", S)
    # 会议（5）：row1 y=688 → UC-09,UC-13 ; row2 y=808 → UC-11,UC-12 ; row3 y=928 → UC-10
    uc(c, repo, "UC-09", 358, 688, 140, 48, ["UC-09", "创建会议"], "media", S)
    uc(c, repo, "UC-13", 684, 688, 140, 48, ["UC-13", "非主持人操作被拒"], "media", S)
    uc(c, repo, "UC-11", 358, 808, 140, 48, ["UC-11", "开始会议并自动录制"], "media", 12)
    uc(c, repo, "UC-12", 684, 808, 140, 48, ["UC-12", "结束会议并自动保存"], "media", 12)
    uc(c, repo, "UC-10", 521, 928, 140, 48, ["UC-10", "按会议号加入"], "media", 12)
    # 纪要（3）
    uc(c, repo, "UC-14", 1026, 516, 140, 48, ["UC-14", "会议结束自动生成纪要"], "whisper", 12)
    uc(c, repo, "UC-15", 1352, 516, 140, 48, ["UC-15", "转写失败与重新生成"], "whisper", 12)
    uc(c, repo, "UC-16", 1189, 636, 140, 48, ["UC-16", "查看纪要文件与入库内容"], "whisper", 12)
    # 查询（4）
    uc(c, repo, "UC-17", 1026, 808, 140, 48, ["UC-17", "关键字查询命中并查看全文"], "dao", 12)
    uc(c, repo, "UC-18", 1352, 808, 140, 48, ["UC-18", "空关键字校验"], "dao", S)
    uc(c, repo, "UC-19", 1026, 928, 140, 48, ["UC-19", "无结果提示"], "dao", S)
    uc(c, repo, "UC-20", 1352, 928, 140, 48, ["UC-20", "多关键字与模糊匹配"], "dao", 12)

    # 参与者
    a1 = actor(c, 96, 140, "普通用户")
    a2 = actor(c, 96, 380, "会员用户")
    a3 = actor(c, 96, 745, "会议主持人")
    a4 = actor(c, 96, 895, "参会者")

    link(c, repo, fig, a1, "UC-01")
    link(c, repo, fig, a2, "UC-06")
    link(c, repo, fig, a3, "UC-09")
    link(c, repo, fig, a3, "UC-11")
    link(c, repo, fig, a4, "UC-10")
    c.save(os.path.join(HERE, fig + ".png"))


# ------------------------------------------------------------------ 图 3-4 注册
def fig_register():
    fig = "04_用例_注册"
    c = Canvas(1400, 880)
    head(c, 1400, "图 3-4  用户注册用例图（模块 1 会议注册模块）", [
        "新用户发起 UC-01；UC-02 以 «extend» 挂接为校验失败分支；淡黄色椭圆为 «include» / «extend» 子用例",
    ])
    boundary(c, 200, 96, 1170, 730)
    repo = {}
    uc(c, repo, "UC-01", 560, 250, 190, 58, ["UC-01", "用户注册成功"], "ui", 13)
    uc(c, repo, "UC-02", 1040, 250, 190, 58, ["UC-02", "注册校验与重名拦截"], "ui", 13)
    uc(c, repo, "IN-1", 560, 500, 170, 52, ["«include»", "校验注册信息"], "note", 12.5)
    uc(c, repo, "EX-1", 1040, 500, 200, 52, ["«extend»", "提示格式错误 / 重名"], "note", 12.5)
    a = actor(c, 104, 240, "新用户")
    link(c, repo, fig, a, "UC-01", color="#5A6B7A")
    link_uc(c, repo, fig, "UC-01", "IN-1", "«include»", label_pos=0.5, label_dy=-2)
    link_uc(c, repo, fig, "UC-02", "UC-01", "«extend»", label_pos=0.5, label_dy=-15)
    link_uc(c, repo, fig, "EX-1", "UC-02", "«extend»", label_pos=0.5, label_dy=0)
    note(c, 240, 620, 1090, 128, [
        "前置条件：数据库可连接；会员名称 4~20 位、字母开头且全库唯一；密码 8~20 位含字母与数字；联系方式为 11 位手机号；两次密码一致",
        "后置条件（成功）：t_user 新增 1 行 —— user_type='NORMAL'、member_start_time/member_end_time 为 NULL、create_time=当前时间；提示“注册成功，请使用会员名称登录”",
        "异常分支：会员名称重复 →“该会员名称已被注册，请更换”；字段格式错 → 对应字段下方红色提示；数据库不可用 →“注册失败，请稍后重试”；异常均不落库",
    ], title="前置条件 / 后置条件 / 异常分支", size=12)
    c.save(os.path.join(HERE, fig + ".png"))


# ------------------------------------------------------------------ 图 3-5 登录
def fig_login():
    fig = "05_用例_登录"
    c = Canvas(1400, 880)
    head(c, 1400, "图 3-5  用户登录用例图（模块 2 登录模块）", [
        "前置：会员名称已注册、账号与密码非空 ｜ 后置：成功写 last_login_time 并进入主界面；到期则 user_type 回写 NORMAL ｜ 失败仅提示不改库",
    ])
    boundary(c, 200, 96, 1170, 730)
    repo = {}
    uc(c, repo, "UC-03", 500, 210, 180, 56, ["UC-03", "用户登录成功"], "app", 13)
    uc(c, repo, "UC-04", 1000, 210, 180, 56, ["UC-04", "登录失败"], "app", 13)
    uc(c, repo, "UC-05", 500, 450, 180, 56, ["UC-05", "会员到期降级"], "app", 13)
    uc(c, repo, "IN-1", 1000, 450, 210, 54, ["«include»", "校验密码哈希（SHA-256+盐）"], "note", 12.5)
    uc(c, repo, "EX-1", 500, 710, 250, 52, ["«extend»", "回写 user_type=NORMAL 并提示续费"], "note", 12.5)
    a = actor(c, 104, 300, "用户")
    link(c, repo, fig, a, "UC-03", color="#5A6B7A")
    link(c, repo, fig, a, "UC-05", color="#5A6B7A")
    link_uc(c, repo, fig, "UC-04", "UC-03", "«extend»", label_pos=0.5, label_dy=-14)
    link_uc(c, repo, fig, "UC-03", "IN-1", "«include»", label_pos=0.55, label_dy=-4)
    link_uc(c, repo, fig, "UC-04", "IN-1", "«include»", label_pos=0.5, label_dy=0)
    link_uc(c, repo, fig, "EX-1", "UC-05", "«extend»", label_pos=0.5, label_dy=0)
    note(c, 790, 590, 560, 190, [
        "失败文案：账号或密码错误（不区分“账号不存在”",
        "与“密码错误”，防账号枚举，测试按同一文案断言）",
        "到期提示：您的会员已于 {到期时间} 到期，续费后可创建会议",
        "空输入：请输入会员名称和密码",
        "数据库异常：系统繁忙，请检查数据库连接后重试",
    ], title="提示文案口径（固定，供测试断言）", size=11.5)
    c.save(os.path.join(HERE, fig + ".png"))


# ------------------------------------------------------------------ 图 3-6 会员充值
def fig_recharge():
    fig = "06_用例_会员充值"
    c = Canvas(1480, 900)
    head(c, 1480, "图 3-6  会员充值用例图（模块 4 会议用户会员功能）", [
        "套餐：月会员 30 天 / 季度 90 天 / 年会员 120 天（原文如此）；模拟支付不接真实支付 API ｜ 时长按“未到期顺延 / 已到期重新起算”两种前提分支",
    ])
    boundary(c, 200, 96, 1240, 740)
    repo = {}
    uc(c, repo, "UC-06", 450, 190, 170, 58, ["UC-06", "套餐选择与模拟支付"], "service", 13)
    uc(c, repo, "UC-07", 830, 190, 170, 58, ["UC-07", "未到期续费顺延"], "service", 13)
    uc(c, repo, "UC-08", 1210, 190, 170, 58, ["UC-08", "到期后重新起算"], "service", 13)
    uc(c, repo, "EX-1", 450, 430, 185, 52, ["«extend»", "取消支付（不落单、不改数据）"], "note", 12.5)
    uc(c, repo, "IN-1", 830, 430, 180, 54, ["«include»", "计算会员有效期"], "note", 13)
    uc(c, repo, "IN-2", 1240, 430, 175, 54, ["«include»", "写订单 + 更新 t_user（事务）"], "note", 12.5)
    a = actor(c, 104, 240, "用户")
    link(c, repo, fig, a, "UC-06", color="#5A6B7A")
    link_uc(c, repo, fig, "EX-1", "UC-06", "«extend»", label_pos=0.5, label_dy=0)
    link_uc(c, repo, fig, "UC-06", "IN-1", "«include»", label_pos=0.55, label_dy=-12)
    link_uc(c, repo, fig, "UC-07", "IN-1")
    link_uc(c, repo, fig, "UC-08", "IN-1")
    link_uc(c, repo, fig, "UC-06", "IN-2", "«include»", label_pos=0.42, label_dy=-12)
    note(c, 220, 560, 720, 152, [
        "前置条件：已登录（普通用户或会员均可充值）；套餐卡片单选，支付方式二选一",
        "后置条件：t_recharge_order 新增 1 行（order_no = SM + 14 位 + 4 位随机，pay_status='PAID'，",
        "   记 before_end_time / after_start_time / after_end_time / pay_time）；t_user.user_type='VIP'",
        "顺延（UC-07）：after_end_time = before_end_time + D，member_start_time 不变",
        "重算（UC-08）：after_start_time = pay_time，after_end_time = pay_time + D（D=30/90/120）",
        "异常：取消/关闭收银台 → 不生成订单、不改任何数据；事务失败 → 整体回滚",
    ], title="前置条件 / 后置条件 / 分支规则", size=12)
    c.save(os.path.join(HERE, fig + ".png"))


# ------------------------------------------------------------------ 图 3-7 会议
def fig_meeting():
    fig = "07_用例_会议"
    c = Canvas(1560, 1010)
    head(c, 1560, "图 3-7  会议模块用例图（模块 3 会议模块）", [
        "状态机 SCHEDULED → ONGOING → ENDED；仅主持人可开始/结束；开始即由主持人端 FFmpeg 自动录制，结束落盘 recordings/meeting_{会议号}.mp4",
    ])
    boundary(c, 230, 96, 1290, 858)
    repo = {}
    uc(c, repo, "UC-09", 540, 175, 170, 54, ["UC-09", "创建会议"], "media", 13)
    uc(c, repo, "UC-11", 540, 380, 185, 54, ["UC-11", "开始会议并自动录制"], "media", 13)
    uc(c, repo, "UC-12", 540, 585, 195, 54, ["UC-12", "结束会议并自动保存文件"], "media", 13)
    uc(c, repo, "IN-1", 1050, 320, 205, 56, ["«include»", "FFmpeg 采集屏幕 / 摄像头 / 麦克风"], "note", 12.5)
    uc(c, repo, "IN-2", 1050, 555, 220, 56, ["«include»", "FFmpeg 录制（画中画 + 混音）", "落盘 mp4"], "note", 12.5)
    uc(c, repo, "UC-10", 560, 715, 175, 52, ["UC-10", "按会议号加入"], "media", 13)
    uc(c, repo, "UC-13", 1100, 800, 195, 54, ["UC-13", "非主持人操作被拒"], "media", 12.5)
    a1 = actor(c, 120, 290, "会议主持人")
    a2 = actor(c, 120, 800, "参会者")
    link(c, repo, fig, a1, "UC-09", color="#5A6B7A")
    link(c, repo, fig, a1, "UC-11", color="#5A6B7A")
    link(c, repo, fig, a1, "UC-12", color="#5A6B7A")
    link(c, repo, fig, a2, "UC-10", color="#5A6B7A")
    link(c, repo, fig, a2, "UC-13", color="#5A6B7A")
    link_uc(c, repo, fig, "UC-11", "IN-1", "«include»", label_pos=0.5, label_dy=-10)
    link_uc(c, repo, fig, "UC-11", "IN-2", "«include»", label_pos=0.5, label_dy=-10)
    link_uc(c, repo, fig, "UC-12", "IN-2", "«include»", label_pos=0.45, label_dy=-14)
    note(c, 250, 878, 1250, 70, [
        "前置条件：主持人=会议创建者；SCHEDULED 才可开始、ONGOING 才可结束，且摄像头与屏幕共享至少开其一   ｜   后置条件：ending→status='ENDED'、",
        "recording_path=recordings/meeting_{会议号}.mp4、recording_status='SAVED'、duration_sec / recording_size 已回填   ｜   权限：非主持人按钮禁用 + 业务层二次校验",
    ], size=11.5)
    c.save(os.path.join(HERE, fig + ".png"))


# ------------------------------------------------------------------ 图 3-8 纪要
def fig_minutes():
    fig = "08_用例_纪要"
    c = Canvas(1480, 950)
    head(c, 1480, "图 3-8  会议纪要用例图（模块 5 会议纪要模块）", [
        "会议结束且 recording_status='SAVED' 即自动触发；本地 Whisper（OpenAI Audio Transcriptions 兼容）转写 → minutes/meeting_{会议号}.txt + t_minutes 持久化",
    ])
    boundary(c, 230, 96, 1010, 804)
    repo = {}
    uc(c, repo, "UC-14", 520, 175, 190, 54, ["UC-14", "会议结束自动生成纪要"], "whisper", 13)
    uc(c, repo, "UC-15", 520, 400, 185, 54, ["UC-15", "转写失败与重新生成"], "whisper", 13)
    uc(c, repo, "UC-16", 520, 620, 200, 54, ["UC-16", "查看纪要文件与入库内容"], "whisper", 13)
    uc(c, repo, "IN-1", 975, 290, 185, 52, ["«include»", "ffmpeg 抽 16kHz 单声道 wav"], "note", 12.5)
    uc(c, repo, "IN-2", 975, 520, 215, 54, ["«include»", "POST /v1/audio/transcriptions"], "note", 12.5)
    uc(c, repo, "EX-1", 975, 760, 180, 52, ["«extend»", "重新生成（retry）"], "note", 12.5)
    a1 = actor(c, 120, 280, "会议主持人")
    a2 = actor(c, 1330, 520, "本地 Whisper 服务")
    link(c, repo, fig, a1, "UC-14", color="#5A6B7A")
    link(c, repo, fig, a1, "UC-15", color="#5A6B7A")
    link(c, repo, fig, a1, "UC-16", color="#5A6B7A")
    link(c, repo, fig, a2, "IN-2", color="#5A6B7A")
    link_uc(c, repo, fig, "UC-14", "IN-1", "«include»", label_pos=0.5, label_dy=-10)
    link_uc(c, repo, fig, "UC-14", "IN-2", "«include»", label_pos=0.5, label_dy=-12)
    link_uc(c, repo, fig, "UC-15", "IN-2", "«include»", label_pos=0.45, label_dy=-12)
    link_uc(c, repo, fig, "EX-1", "UC-15", "«extend»", label_pos=0.5, label_dy=4)
    note(c, 250, 812, 960, 76, [
        "生成中（t_minutes.status='PENDING'）按钮禁用；失败 → status='FAILED' + error_msg，" ,
        "提示“纪要生成失败：{原因}，可点击 [重新生成纪要] 重试”；重新生成 retry_count+1，成功覆盖 txt 与 content",
    ], size=11.5)
    c.save(os.path.join(HERE, fig + ".png"))


# ------------------------------------------------------------------ 图 3-9 纪要查询
def fig_query():
    fig = "09_用例_纪要查询"
    c = Canvas(1460, 900)
    head(c, 1460, "图 3-9  会议纪要查询用例图（模块 6 会议纪要查询）", [
        "关键字 ≤30 字、≤5 词（空格分隔、多词 AND）；匹配 title / content / keywords 三列，输入参会人姓名可命中；仅查自己参会的纪要，最多返回 50 条",
    ])
    boundary(c, 200, 96, 1230, 760)
    repo = {}
    uc(c, repo, "UC-17", 520, 170, 205, 54, ["UC-17", "关键字查询命中并查看全文"], "dao", 13)
    uc(c, repo, "UC-18", 520, 370, 170, 50, ["UC-18", "空关键字校验"], "dao", 13)
    uc(c, repo, "UC-19", 520, 570, 175, 50, ["UC-19", "无结果提示"], "dao", 13)
    uc(c, repo, "UC-20", 520, 770, 195, 52, ["UC-20", "多关键字与模糊匹配"], "dao", 13)
    uc(c, repo, "IN-1", 1080, 170, 180, 52, ["«include»", "LIKE 转义 % _ \\"], "note", 12.5)
    uc(c, repo, "IN-2", 1080, 370, 185, 52, ["«include»", "EXISTS 数据隔离"], "note", 12.5)
    uc(c, repo, "EX-1", 1080, 570, 180, 52, ["«extend»", "命中片段高亮"], "note", 12.5)
    a = actor(c, 104, 300, "用户")
    link(c, repo, fig, a, "UC-17", color="#5A6B7A")
    link(c, repo, fig, a, "UC-18", color="#5A6B7A")
    link(c, repo, fig, a, "UC-19", color="#5A6B7A")
    link_elbow(c, repo, fig, a, [(150, 424), (150, 770)], "UC-20", color="#5A6B7A")
    link_uc(c, repo, fig, "UC-17", "IN-1", "«include»", label_pos=0.5, label_dy=-2)
    link_uc(c, repo, fig, "UC-17", "IN-2", "«include»", label_pos=0.5, label_dy=-10)
    link_uc(c, repo, fig, "EX-1", "UC-17", "«extend»", label_pos=0.5, label_dy=4)
    note(c, 990, 660, 420, 168, [
        "隔离：EXISTS (t_meeting_member",
        "  .meeting_id, .user_id=当前用户)",
        "排序：create_time DESC，LIMIT 50",
        "空关键字/超限：不发查询，仅提示",
    ], title="查询口径", size=11.5)
    c.save(os.path.join(HERE, fig + ".png"))


if __name__ == "__main__":
    print("== fig 03 总览")
    fig_overview()
    print("== fig 04 注册")
    fig_register()
    print("== fig 05 登录")
    fig_login()
    print("== fig 06 充值")
    fig_recharge()
    print("== fig 07 会议")
    fig_meeting()
    print("== fig 08 纪要")
    fig_minutes()
    print("== fig 09 查询")
    fig_query()
