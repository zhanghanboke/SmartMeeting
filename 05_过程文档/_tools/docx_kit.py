# -*- coding: utf-8 -*-
"""
实验报告 DOCX 组装小工具（python-docx）
- 在模板的既有段落/表格之后按顺序插入：正文段落、小标题、图片+图注、表格行填充
- 所有文字默认「宋体 / 10.5pt（五号）」，小标题加粗 12pt，图注 10.5pt 居中
"""
import copy
from docx.shared import Pt, Cm, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml.ns import qn
from docx.oxml import OxmlElement
from docx.text.paragraph import Paragraph


def set_run_font(run, name="宋体", size=10.5, bold=False, color=None, italic=False):
    run.font.name = name
    rpr = run._element.get_or_add_rPr()
    rfonts = rpr.find(qn("w:rFonts"))
    if rfonts is None:
        rfonts = OxmlElement("w:rFonts")
        rpr.append(rfonts)
    rfonts.set(qn("w:ascii"), name)
    rfonts.set(qn("w:hAnsi"), name)
    rfonts.set(qn("w:eastAsia"), name)
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.italic = italic
    if color:
        run.font.color.rgb = RGBColor.from_string(color)


def _new_p(par):
    p_el = OxmlElement("w:p")
    par._p.addnext(p_el)
    return Paragraph(p_el, par._parent)


def insert_par(par, text="", size=10.5, bold=False, indent=False, align=None,
               space_before=0, space_after=3, line_spacing=1.3, color=None, font="宋体"):
    """在 par 之后插入一个段落；返回新段落（可继续在其后插入）"""
    np = _new_p(par)
    np.style = par.part.document.styles["Normal"]
    pf = np.paragraph_format
    pf.space_before = Pt(space_before)
    pf.space_after = Pt(space_after)
    pf.line_spacing = line_spacing
    if indent:
        pf.first_line_indent = Pt(size * 2)
    if align == "center":
        np.alignment = WD_ALIGN_PARAGRAPH.CENTER
    elif align == "right":
        np.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    elif align == "left":
        np.alignment = WD_ALIGN_PARAGRAPH.LEFT
    if text:
        r = np.add_run(str(text).replace("`", ""))
        set_run_font(r, font, size, bold, color)
    return np


def add_body(par, text, size=10.5, indent=True, bold=False, align=None, color=None):
    return insert_par(par, text, size=size, bold=bold, indent=indent, align=align, color=color)


def add_subhead(par, text, size=12):
    p = insert_par(par, text, size=size, bold=True, indent=False, space_before=6, space_after=3, color="1F3864")
    p.paragraph_format.keep_with_next = True
    return p


def add_picture(par, img_path, width_cm=15.0, caption=None, caption_size=10.5):
    """插入图片（居中），返回最后一个段落（有 caption 则为图注段落）"""
    p = _new_p(par)
    p.style = par.part.document.styles["Normal"]
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(4)
    p.paragraph_format.space_after = Pt(2)
    p.paragraph_format.keep_with_next = bool(caption)
    run = p.add_run()
    run.add_picture(img_path, width=Cm(width_cm))
    last = p
    if caption:
        cp = insert_par(p, caption, size=caption_size, bold=False, align="center", space_before=0, space_after=6)
        last = cp
    return last


def add_bullets(par, items, size=10.5, prefix="• "):
    last = par
    for it in items:
        last = insert_par(last, prefix + it, size=size, indent=False, space_after=1)
    return last


# ---------------- 表格辅助 ----------------
def set_cell(cell, text, size=10.5, bold=False, align=None, font="宋体", color=None):
    """清空单元格并写入文本（支持 \n 分多段）"""
    for p in cell.paragraphs[1:]:
        p._p.getparent().remove(p._p)
    p = cell.paragraphs[0]
    for child in list(p._p):
        if child.tag == qn("w:r") or child.tag == qn("w:hyperlink"):
            p._p.remove(child)
    lines = str(text).split("\n")
    paras = [p]
    for _ in lines[1:]:
        paras.append(cell.add_paragraph())
    for pp, ln in zip(paras, lines):
        r = pp.add_run(ln)
        set_run_font(r, font, size, bold, color)
        pp.paragraph_format.space_after = Pt(1)
        pp.paragraph_format.line_spacing = 1.15
        if align == "center":
            pp.alignment = WD_ALIGN_PARAGRAPH.CENTER
        elif align == "left":
            pp.alignment = WD_ALIGN_PARAGRAPH.LEFT
        elif align == "right":
            pp.alignment = WD_ALIGN_PARAGRAPH.RIGHT


def clone_row(table, src_idx):
    """复制第 src_idx 行（含格式）并追加到表尾，返回新行"""
    src_tr = table.rows[src_idx]._tr
    new_tr = copy.deepcopy(src_tr)
    table._tbl.append(new_tr)
    return table.rows[-1]


def ensure_rows(table, total_data_rows, template_idx=1):
    """保证表格有 1(表头)+total_data_rows 行，不够则复制 template_idx 行补齐"""
    while len(table.rows) - 1 < total_data_rows:
        clone_row(table, template_idx)
    # 若多了，删掉尾部多余空行
    while len(table.rows) - 1 > total_data_rows:
        tr = table.rows[-1]._tr
        tr.getparent().remove(tr)


def set_col_widths(table, widths_cm):
    """设置各列宽度（对每个 cell 设 width 才稳定）"""
    for row in table.rows:
        for idx, c in enumerate(row.cells):
            if idx < len(widths_cm):
                c.width = Cm(widths_cm[idx])
