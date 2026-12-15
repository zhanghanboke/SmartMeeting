# -*- coding: utf-8 -*-
"""
SmartMeeting 报告图稿绘制工具（PIL，2x 超采样）
用法：from _绘制工具 import Canvas
说明：逻辑坐标按 1x 设计，内部 * scale 渲染；中文用微软雅黑。
"""
import math
from PIL import Image, ImageDraw, ImageFont

FONT_REG = "C:/Windows/Fonts/msyh.ttc"
FONT_BOLD = "C:/Windows/Fonts/msyhbd.ttc"

# 统一配色（浅色主题，适合打印）
PALETTE = {
    "ui":      ("#E8F1FB", "#4A7EBB", "#1F4E79"),
    "app":     ("#EEF4EC", "#5B8C5A", "#2F5D2E"),
    "service": ("#FFF6E5", "#C8973D", "#7A5510"),
    "media":   ("#FDEDE4", "#C06A3D", "#7A3512"),
    "whisper": ("#F1ECFA", "#7A5AA6", "#4B2E7A"),
    "dao":     ("#E7F5F4", "#3D8B8B", "#1E5454"),
    "infra":   ("#F2F2F2", "#8A8A8A", "#444444"),
    "db":      ("#FDE9E9", "#C0504D", "#7A2620"),
    "white":   ("#FFFFFF", "#9A9A9A", "#222222"),
    "note":    ("#FFFDF0", "#D8C36A", "#665511"),
    "dark":    ("#2F3B4C", "#2F3B4C", "#FFFFFF"),
}


class Canvas:
    def __init__(self, w, h, scale=2, bg="#FFFFFF"):
        self.w, self.h, self.s = w, h, scale
        self.img = Image.new("RGB", (w * scale, h * scale), bg)
        self.d = ImageDraw.Draw(self.img)
        self._fonts = {}

    # ---------- 基础 ----------
    def font(self, size, bold=False):
        key = (round(size, 1), bold)
        if key not in self._fonts:
            self._fonts[key] = ImageFont.truetype(
                FONT_BOLD if bold else FONT_REG, max(6, int(round(size * self.s))))
        return self._fonts[key]

    def P(self, x, y):
        return (x * self.s, y * self.s)

    def tw(self, txt, size, bold=False):
        """文本宽度（逻辑坐标）"""
        return self.d.textlength(txt, font=self.font(size, bold)) / self.s

    def text(self, x, y, txt, size=14, bold=False, color="#222222", anchor="la"):
        self.d.text(self.P(x, y), txt, font=self.font(size, bold), fill=color, anchor=anchor)

    def text_c(self, cx, cy, txt, size=14, bold=False, color="#222222"):
        self.d.text(self.P(cx, cy), txt, font=self.font(size, bold), fill=color, anchor="mm")

    def mtext_c(self, cx, y_top, lines, size=13, bold=False, color="#222222", gap=4):
        """多行文本居中，从 y_top 起（首行顶部），返回结束 y"""
        f = self.font(size, bold)
        lh = size + gap
        y = y_top
        for ln in lines:
            self.d.text(self.P(cx, y + size / 2), ln, font=f, fill=color, anchor="mm")
            y += lh
        return y

    def mtext_l(self, x, y_top, lines, size=13, bold=False, color="#222222", gap=4):
        f = self.font(size, bold)
        y = y_top
        for ln in lines:
            self.d.text(self.P(x, y_top + size / 2), ln, font=f, fill=color, anchor="lm")
            y += size + gap
            y_top = y
        return y

    # ---------- 图形 ----------
    def rrect(self, x, y, w, h, fill=None, outline=None, radius=10, width=2):
        self.d.rounded_rectangle(
            [x * self.s, y * self.s, (x + w) * self.s, (y + h) * self.s],
            radius=radius * self.s, fill=fill, outline=outline, width=int(width * self.s))

    def rect(self, x, y, w, h, fill=None, outline=None, width=2):
        self.d.rectangle([x * self.s, y * self.s, (x + w) * self.s, (y + h) * self.s],
                         fill=fill, outline=outline, width=int(width * self.s))

    def ellipse(self, cx, cy, rx, ry, fill=None, outline=None, width=2):
        self.d.ellipse([(cx - rx) * self.s, (cy - ry) * self.s, (cx + rx) * self.s, (cy + ry) * self.s],
                       fill=fill, outline=outline, width=int(width * self.s))

    def line(self, x1, y1, x2, y2, color="#555555", width=2, dash=None):
        if not dash:
            self.d.line([self.P(x1, y1), self.P(x2, y2)], fill=color, width=int(width * self.s))
            return
        # 虚线
        total = math.hypot(x2 - x1, y2 - y1)
        if total <= 0:
            return
        ux, uy = (x2 - x1) / total, (y2 - y1) / total
        d_on, d_off = dash
        pos = 0.0
        while pos < total:
            e = min(pos + d_on, total)
            self.d.line([self.P(x1 + ux * pos, y1 + uy * pos), self.P(x1 + ux * e, y1 + uy * e)],
                        fill=color, width=int(width * self.s))
            pos += d_on + d_off

    def polyline(self, pts, color="#555555", width=2, dash=None):
        for i in range(len(pts) - 1):
            self.line(pts[i][0], pts[i][1], pts[i + 1][0], pts[i + 1][1], color, width, dash)

    def arrowhead(self, x1, y1, x2, y2, color="#555555", size=9, open_=False):
        ang = math.atan2(y2 - y1, x2 - x1)
        a1 = ang + math.radians(152)
        a2 = ang - math.radians(152)
        p1 = (x2 + size * math.cos(a1), y2 + size * math.sin(a1))
        p2 = (x2 + size * math.cos(a2), y2 + size * math.sin(a2))
        if open_:
            self.d.line([self.P(*p1), self.P(x2, y2), self.P(*p2)], fill=color, width=int(2 * self.s))
        else:
            self.d.polygon([self.P(x2, y2), self.P(*p1), self.P(*p2)], fill=color)

    def arrow(self, x1, y1, x2, y2, color="#555555", width=2, dash=None, head=9, both=False,
              open_head=False, label=None, label_size=12, label_color=None, label_bg="#FFFFFF", label_pos=0.5, label_dy=-10):
        ang = math.atan2(y2 - y1, x2 - x1)
        # 让线段止于箭头底部附近
        sx2 = x2 - (head * 0.7) * math.cos(ang) if not open_head else x2
        sy2 = y2 - (head * 0.7) * math.sin(ang) if not open_head else y2
        sx1 = x1 + (head * 0.7) * math.cos(ang) if both else x1
        sy1 = y1 + (head * 0.7) * math.sin(ang) if both else y1
        self.line(sx1, sy1, sx2, sy2, color, width, dash)
        self.arrowhead(x1 if both else sx1, y1 if both else sy1, x2, y2, color, head, open_head)
        if both:
            self.arrowhead(x2, y2, x1, y1, color, head, open_head)
        if label:
            mx, my = x1 + (x2 - x1) * label_pos, y1 + (y2 - y1) * label_pos + label_dy
            lw = self.tw(label, label_size) + 8
            self.d.rectangle([self.P(mx - lw / 2 - 4, my - label_size), self.P(mx + lw / 2 - 4, my + label_size)],
                             fill=label_bg)
            self.text(mx - 4, my, label, size=label_size, color=label_color or color, anchor="mm")

    def box(self, x, y, w, h, title=None, lines=None, pal="white", title_size=15, body_size=12.5,
            radius=10, border_w=2.2, title_color=None, head_h=32, body_gap=4, body_align="center"):
        """带标题栏的圆角卡片：上半(或左侧无)标题条 + 正文若干行"""
        fill, border, dcolor = PALETTE[pal] if isinstance(pal, str) else pal
        self.rrect(x, y, w, h, fill=fill, outline=border, radius=radius, width=border_w)
        if title:
            # 标题条（顶部圆角感：先画上方圆角矩形再覆盖底部）
            self.rrect(x, y, w, head_h, fill=border, outline=border, radius=radius, width=0)
            self.rect(x, y + head_h - radius, w, radius, fill=border)
            self.text_c(x + w / 2, y + head_h / 2, title, size=title_size, bold=True,
                        color=title_color or "#FFFFFF")
            ty = y + head_h + 8
        else:
            ty = y + 8
        lines = lines or []
        if lines:
            if body_align == "center":
                total = len(lines) * (body_size + body_gap) - body_gap
                ty = ty + (h - (ty - y) - total) / 2
                return self.mtext_c(x + w / 2, ty, lines, size=body_size, color=dcolor, gap=body_gap)
            else:
                return self.mtext_l(x + 12, ty, lines, size=body_size, color=dcolor, gap=body_gap)
        return ty

    def pill(self, x, y, w, h, text, pal="white", size=12.5, bold=False):
        fill, border, dcolor = PALETTE[pal] if isinstance(pal, str) else pal
        self.rrect(x, y, w, h, fill=fill, outline=border, radius=h / 2, width=1.8)
        self.text_c(x + w / 2, y + h / 2, text, size=size, bold=bold, color=dcolor)

    def actor(self, cx, cy, name, size=13.5, color="#333333"):
        """UML 小人：cx,cy 为头顶中心；返回底部 y"""
        r = 11
        self.ellipse(cx, cy + r, r, r, fill="#FFFFFF", outline=color, width=2)
        self.line(cx, cy + 2 * r, cx, cy + 2 * r + 30, color, 2)
        self.line(cx - 20, cy + 2 * r + 14, cx + 20, cy + 2 * r + 14, color, 2)
        self.line(cx, cy + 2 * r + 30, cx - 16, cy + 2 * r + 54, color, 2)
        self.line(cx, cy + 2 * r + 30, cx + 16, cy + 2 * r + 54, color, 2)
        self.text_c(cx, cy + 2 * r + 70, name, size=size, bold=True, color=color)
        return cy + 2 * r + 82

    def save(self, path):
        # 缩小回逻辑尺寸（保留超采样质量）
        out = self.img.resize((self.w, self.h), Image.LANCZOS)
        out.save(path)
        print("saved:", path, out.size)
