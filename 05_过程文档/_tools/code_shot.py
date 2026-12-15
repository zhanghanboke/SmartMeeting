# -*- coding: utf-8 -*-
r"""
源码 / 终端输出「截图」渲染器（PIL + Pygments，2x 超采样）
用途：把真实源码片段或真实命令输出渲染成带窗口外壳的 PNG，供实验报告「源码截图 / 运行效果」章节使用。
用法示例：
    from code_shot import shot, shot_text
    shot(r"...\MeetingServiceImpl.java", r"...\out.png", 115, 168, title="MeetingServiceImpl.java  (createMeeting)")
    shot_text("$ git log --oneline\n...", r"...\git_log.png", title="终端 — git log")
"""
import os
from PIL import Image, ImageDraw, ImageFont
from pygments import lex
from pygments.lexers import JavaLexer, BashLexer, SqlLexer, JsonLexer, PythonLexer, TextLexer
from pygments.token import Token

S = 2
FONT_EN = "C:/Windows/Fonts/consola.ttf"
FONT_EN_B = "C:/Windows/Fonts/consolab.ttf"
FONT_CJK = "C:/Windows/Fonts/msyh.ttc"

# One-Light 风格配色
C = {
    "kw": "#0033B3", "kw2": "#9E1F8B", "str": "#067D17", "num": "#1750EB", "com": "#7D8B99",
    "cls": "#1F5FA8", "fn": "#795E26", "ann": "#7A5AA6", "op": "#4A5568", "txt": "#24292F",
    "gutter": "#9AA6B2", "bg": "#FBFCFE", "head": "#EEF2F7", "border": "#D5DDE7", "title": "#3B4A5A",
}


def _font(path, px):
    return ImageFont.truetype(path, int(round(px * S)))


class _Mono:
    """Consolas 为主 + 微软雅黑兜底（中文注释/字符串）"""

    def __init__(self, size):
        self.size = size
        self.f_en = _font(FONT_EN, size)
        self.f_en_b = _font(FONT_EN_B, size)
        self.f_cjk = _font(FONT_CJK, size * 0.93)

    def font_for(self, ch, bold=False):
        cp = ord(ch)
        if cp < 0x2E80 and ch not in "①→←↑↓·—…“”‘’":
            return self.f_en_b if bold else self.f_en
        return self.f_cjk

    def width(self, ch, bold=False):
        return self.font_for(ch, bold).getlength(ch) / S


def _color(ttype):
    s = str(ttype)
    if "Comment" in s:
        return C["com"]
    if "Keyword" in s or "Operator.Word" in s:
        return C["kw"] if "Declaration" not in s and "Namespace" not in s and "Type" not in s else C["kw2"]
    if "Name.Class" in s or "Name.Namespace" in s or "Name.Builtin" in s:
        return C["cls"]
    if "Name.Function" in s or "Name.Attribute" in s:
        return C["fn"]
    if "Name.Decorator" in s or "Name.Annotation" in s:
        return C["ann"]
    if "String" in s or "Literal.String" in s:
        return C["str"]
    if "Number" in s:
        return C["num"]
    if "Operator" in s or "Punctuation" in s:
        return C["op"]
    return C["txt"]


def _lex_lines(code, language="java"):
    lexer = {"java": JavaLexer(), "bash": BashLexer(), "sql": SqlLexer(), "json": JsonLexer(),
             "python": PythonLexer()}.get(language, TextLexer())
    lines = [[]]
    for ttype, value in lex(code, lexer):
        parts = value.split("\n")
        for i, part in enumerate(parts):
            if i > 0:
                lines.append([])
            if part:
                lines[-1].append((part, _color(ttype), "Keyword" in str(ttype) or "Name.Class" in str(ttype)))
    return lines


def _render(lines, out_png, title, size=13.6, line_start=1, show_cursor=False, max_w=None, min_w=780,
            placeholder_line=None):
    m = _Mono(size)
    lh = size * 1.62
    head_h = 40
    pad_x = 16
    pad_y = 14
    gutter_w = 54 if line_start is not None else 0

    def line_width(segs):
        return sum(m.width(ch, seg[2]) for seg in segs for ch in seg[0])

    max_line = max([line_width(l) for l in lines] + [200])
    w = int(max(min_w, gutter_w + max_line + pad_x * 2 + 28))
    if max_w:
        w = min(w, max_w)
    h = int(head_h + pad_y * 2 + len(lines) * lh)

    img = Image.new("RGB", (w * S, h * S), "#FFFFFF")
    d = ImageDraw.Draw(img)
    # 卡片背景
    d.rounded_rectangle([0, 0, w * S - 1, h * S - 1], radius=12 * S, fill=C["bg"], outline=C["border"], width=int(1.4 * S))
    # 标题栏
    d.rounded_rectangle([0, 0, w * S - 1, (head_h + 12) * S], radius=12 * S, fill=C["head"])
    d.rectangle([0, head_h * S, w * S, (head_h + 12) * S], fill=C["head"])
    d.line([0, head_h * S, w * S, head_h * S], fill=C["border"], width=int(1.2 * S))
    for i, col in enumerate(["#FF5F56", "#FFBD2E", "#27C93F"]):
        cx = (22 + i * 18) * S
        cy = head_h * S / 2
        r = 6 * S
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=col)
    tf = _font(FONT_CJK, 13.2)
    d.text((86 * S, head_h * S / 2), title, font=tf, fill=C["title"], anchor="lm")

    y = head_h + pad_y
    for li, segs in enumerate(lines):
        if show_cursor and li == len(lines) - 1:
            pass
        if gutter_w and placeholder_line and (li + line_start) in placeholder_line:
            pass
        # 行号
        if gutter_w:
            d.text(((gutter_w + 2) * S, (y + size * 0.12) * S), str(line_start + li), font=_font(FONT_EN, size * 0.92),
                   fill=C["gutter"], anchor="ra")
        x = gutter_w + pad_x
        for text, col, bold in segs:
            for ch in text:
                f = m.font_for(ch, bold)
                d.text((x * S, (y + size * 0.10) * S), ch, font=f, fill=col)
                x += m.width(ch, bold)
        # 高亮行背景（可选 placeholder_line 用于把某行淡黄底）
        y += lh

    out = img.resize((w, h), Image.LANCZOS)
    out.save(out_png)
    print("saved:", out_png, out.size)
    return out_png


def shot(py_path, out_png, start=None, end=None, title=None, size=13.6, language="java", mark_lines=None):
    """把某源文件 [start, end] 行（1-based，闭区间）渲染成 PNG"""
    with open(py_path, encoding="utf-8") as f:
        all_lines = f.read().split("\n")
    s = 1 if start is None else start
    e = len(all_lines) if end is None else end
    code = "\n".join(all_lines[s - 1:e])
    lines = _lex_lines(code, language)
    title = title or f"{os.path.basename(py_path)}  L{s}-{e}"
    return _render(lines, out_png, title, size=size, line_start=s)


def shot_text(text, out_png, title="终端输出", size=13.2, language="bash", min_w=780):
    lines = _lex_lines(text.rstrip("\n"), language)
    return _render(lines, out_png, title, size=size, line_start=None, min_w=min_w)
