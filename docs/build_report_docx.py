"""把 docs/REPORT.md 转换为课程实践报告 DOCX（封面、目录、页码、表格样式）。

依赖：pandoc（本机已安装）、python-docx。
运行：python docs/build_report_docx.py
输出：docs/课程实践报告.docx
"""
import re
import shutil
import subprocess
from pathlib import Path

from docx import Document
from docx.enum.section import WD_SECTION
from docx.enum.style import WD_STYLE_TYPE
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK, WD_LINE_SPACING
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor

DOCS = Path(__file__).resolve().parent
ROOT = DOCS.parent
BODY_MD = DOCS / "assets" / "_report_body.md"
REFERENCE = DOCS / "assets" / "reference.docx"
OUTPUT = DOCS / "课程实践报告.docx"

FONT_EA_BODY = "宋体"
FONT_EA_HEAD = "黑体"
FONT_EA_TITLE = "黑体"
FONT_LATIN = "Times New Roman"
INK = RGBColor(0x1E, 0x29, 0x3B)


def set_style_font(style, latin=FONT_LATIN, ea=FONT_EA_BODY, size=None, bold=None, color=None):
    style.font.name = latin
    if size is not None:
        style.font.size = Pt(size)
    if bold is not None:
        style.font.bold = bold
    if color is not None:
        style.font.color.rgb = color
    rpr = style.element.get_or_add_rPr()
    rfonts = rpr.find(qn("w:rFonts"))
    if rfonts is None:
        rfonts = OxmlElement("w:rFonts")
        rpr.append(rfonts)
    for attr in ("w:ascii", "w:hAnsi", "w:cs"):
        rfonts.set(qn(attr), latin)
    rfonts.set(qn("w:eastAsia"), ea)


def ensure_para_style(doc, name):
    try:
        return doc.styles[name]
    except KeyError:
        return doc.styles.add_style(name, WD_STYLE_TYPE.PARAGRAPH)


def build_reference():
    doc = Document()
    normal = doc.styles["Normal"]
    set_style_font(normal, size=12, color=INK)
    normal.paragraph_format.line_spacing_rule = WD_LINE_SPACING.ONE_POINT_FIVE
    normal.paragraph_format.space_after = Pt(3)

    body = ensure_para_style(doc, "Body Text")
    set_style_font(body, size=12)
    body.paragraph_format.first_line_indent = Pt(24)
    body.paragraph_format.line_spacing = 1.5
    body.paragraph_format.space_after = Pt(3)

    first = ensure_para_style(doc, "First Paragraph")
    first.paragraph_format.first_line_indent = Pt(24)
    set_style_font(first, size=12)

    h1 = doc.styles["Heading 1"]
    set_style_font(h1, ea=FONT_EA_HEAD, size=18, bold=True, color=RGBColor(0, 0, 0))
    h1.paragraph_format.page_break_before = True
    h1.paragraph_format.space_before = Pt(6)
    h1.paragraph_format.space_after = Pt(18)
    h1.paragraph_format.alignment = WD_ALIGN_PARAGRAPH.CENTER

    h2 = doc.styles["Heading 2"]
    set_style_font(h2, ea=FONT_EA_HEAD, size=14, bold=True, color=RGBColor(0, 0, 0))
    h2.paragraph_format.space_before = Pt(12)
    h2.paragraph_format.space_after = Pt(8)

    h3 = doc.styles["Heading 3"]
    set_style_font(h3, ea=FONT_EA_HEAD, size=12, bold=True, color=RGBColor(0, 0, 0))
    h3.paragraph_format.space_before = Pt(8)
    h3.paragraph_format.space_after = Pt(5)

    title = doc.styles["Title"]
    set_style_font(title, ea=FONT_EA_TITLE, size=26, bold=True, color=RGBColor(0x0F, 0x2A, 0x5C))

    subtitle = doc.styles["Subtitle"]
    set_style_font(subtitle, ea="楷体", size=15, bold=False, color=RGBColor(0x33, 0x44, 0x55))

    caption = doc.styles["Caption"]
    set_style_font(caption, size=10.5, color=RGBColor(0x44, 0x44, 0x44))
    caption.paragraph_format.alignment = WD_ALIGN_PARAGRAPH.CENTER

    for name in ("Source Code", "Verbatim Char"):
        try:
            style = doc.styles[name]
        except KeyError:
            continue
        style.font.name = "Consolas"
        style.font.size = Pt(9)

    if "Source Code" not in [s.name for s in doc.styles]:
        code = doc.styles.add_style("Source Code", WD_STYLE_TYPE.PARAGRAPH)
        code.font.name = "Consolas"
        code.font.size = Pt(9)
        code.paragraph_format.first_line_indent = Pt(0)
        code.paragraph_format.line_spacing = 1.0
        code.paragraph_format.space_after = Pt(4)

    for name in ("Compact", "TOC 1", "TOC 2", "TOC 3"):
        try:
            style = doc.styles[name]
        except KeyError:
            continue
        style.font.size = Pt(12 if name in ("Compact", "TOC 1", "TOC 2") else 10.5)
        style.font.name = FONT_LATIN
        style.element.get_or_add_rPr()
        rfonts = style.element.rPr.find(qn("w:rFonts"))
        if rfonts is None:
            rfonts = OxmlElement("w:rFonts")
            style.element.rPr.append(rfonts)
        rfonts.set(qn("w:eastAsia"), FONT_EA_BODY)
        style.paragraph_format.line_spacing = 1.5
        style.paragraph_format.space_after = Pt(3)
        if name == "TOC 2":
            style.paragraph_format.left_indent = Cm(0.74)
        if name == "TOC 3":
            style.paragraph_format.left_indent = Cm(1.48)

    doc.save(REFERENCE)


def strip_front_matter(text):
    if text.startswith("---"):
        parts = text.split("---", 2)
        if len(parts) == 3:
            return parts[2].lstrip("\n")
    return text


def pandoc_convert():
    BODY_MD.write_text(strip_front_matter((DOCS / "REPORT.md").read_text(encoding="utf-8")),
                       encoding="utf-8")
    pandoc = shutil.which("pandoc")
    if not pandoc:
        raise RuntimeError("未找到 pandoc，请先安装或加入 PATH")
    cmd = [
        pandoc, str(BODY_MD.relative_to(DOCS)), "-o", OUTPUT.name,
        "--reference-doc", str(REFERENCE.relative_to(DOCS)),
        "-f", "markdown+pipe_tables+link_attributes",
        "-t", "docx",
    ]
    subprocess.run(cmd, cwd=DOCS, check=True)


def set_cell_shading(cell, hex_color):
    tc_pr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), hex_color)
    tc_pr.append(shd)


def set_cell_borders(cell, color="D0D7E2", size="6"):
    tc_pr = cell._tc.get_or_add_tcPr()
    borders = OxmlElement("w:tcBorders")
    for edge in ("top", "left", "bottom", "right"):
        element = OxmlElement(f"w:{edge}")
        element.set(qn("w:val"), "single")
        element.set(qn("w:sz"), size)
        element.set(qn("w:space"), "0")
        element.set(qn("w:color"), color)
        borders.append(element)
    tc_pr.append(borders)


def remove_table_borders(table):
    tbl_pr = table._tbl.tblPr
    borders = OxmlElement("w:tblBorders")
    for edge in ("top", "left", "bottom", "right", "insideH", "insideV"):
        element = OxmlElement(f"w:{edge}")
        element.set(qn("w:val"), "nil")
        borders.append(element)
    tbl_pr.append(borders)


def style_tables(doc):
    for table in doc.tables:
        if table.cell(0, 0).text.strip() == "课程名称":
            continue  # 封面信息表不加框线和表头底色
        table.alignment = WD_TABLE_ALIGNMENT.CENTER
        table.autofit = True
        tbl_pr = table._tbl.tblPr
        tbl_w = tbl_pr.find(qn("w:tblW"))
        if tbl_w is None:
            tbl_w = OxmlElement("w:tblW")
            tbl_pr.append(tbl_w)
        tbl_w.set(qn("w:type"), "pct")
        tbl_w.set(qn("w:w"), "5000")

        # 部分表格列数多、内容短，按语义分配列宽，避免「编号」「D-01」被拆成两行
        headers = [cell.text.strip() for cell in table.rows[0].cells]
        widths = None
        if "编号" in headers and "级别" in headers:
            widths = [1.5, 1.2, 8.0, 5.1]
        elif "场景" in headers and "实际结果" in headers:
            widths = [4.6, 11.2]
        if widths and len(widths) == len(headers):
            table.autofit = False
            for i, width in enumerate(widths):
                table.columns[i].width = Cm(width)
            for row in table.rows:
                for i, cell in enumerate(row.cells):
                    cell.width = Cm(widths[i])

        for row_index, row in enumerate(table.rows):
            tr_pr = row._tr.get_or_add_trPr()
            header = OxmlElement("w:tblHeader")
            tr_pr.append(header)
            for cell in row.cells:
                set_cell_borders(cell)
                if row_index == 0:
                    set_cell_shading(cell, "E8EEF9")
                for paragraph in cell.paragraphs:
                    paragraph.paragraph_format.first_line_indent = Pt(0)
                    paragraph.paragraph_format.line_spacing = 1.0
                    paragraph.paragraph_format.space_after = Pt(1)
                    if row_index < len(table.rows) - 1:
                        paragraph.paragraph_format.keep_with_next = True
                    if row_index == 0:
                        paragraph.alignment = WD_ALIGN_PARAGRAPH.CENTER
                    for run in paragraph.runs:
                        run.font.size = Pt(9)
                        run.font.name = FONT_LATIN
                        run._element.rPr.rFonts.set(qn("w:eastAsia"), FONT_EA_BODY)
                        if row_index == 0:
                            run.font.bold = True


def add_page_field(paragraph, instruction):
    fld = OxmlElement("w:fldSimple")
    fld.set(qn("w:instr"), instruction)
    run = OxmlElement("w:r")
    text = OxmlElement("w:t")
    text.text = "1"
    run.append(text)
    fld.append(run)
    paragraph._p.append(fld)


def setup_section(doc):
    section = doc.sections[0]
    section.page_width = Cm(21)
    section.page_height = Cm(29.7)
    section.top_margin = Cm(2.5)
    section.bottom_margin = Cm(2.5)
    section.left_margin = Cm(2.6)
    section.right_margin = Cm(2.6)
    section.header_distance = Cm(1.4)
    section.footer_distance = Cm(1.4)

    # 封面不显示页眉页脚
    section.different_first_page_header_footer = True

    # 页码从 0 开始，封面为 0，正文第一页显示 1
    sect_pr = section._sectPr
    pg_num = OxmlElement("w:pgNumType")
    pg_num.set(qn("w:start"), "0")
    sect_pr.append(pg_num)

    header = section.header
    hp = header.paragraphs[0]
    hp.text = "校园活动预约与电子票核销平台 · 课程实践报告"
    hp.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    for run in hp.runs:
        run.font.size = Pt(9)
        run.font.color.rgb = RGBColor(0x66, 0x66, 0x66)
        run.font.name = FONT_LATIN
        run._element.rPr.rFonts.set(qn("w:eastAsia"), FONT_EA_BODY)
    # 页眉下划线
    p_pr = hp._p.get_or_add_pPr()
    borders = OxmlElement("w:pBdr")
    bottom = OxmlElement("w:bottom")
    bottom.set(qn("w:val"), "single")
    bottom.set(qn("w:sz"), "4")
    bottom.set(qn("w:space"), "1")
    bottom.set(qn("w:color"), "BFBFBF")
    borders.append(bottom)
    p_pr.append(borders)

    footer = section.footer
    fp = footer.paragraphs[0]
    fp.alignment = WD_ALIGN_PARAGRAPH.CENTER
    def small(text):
        r = fp.add_run(text)
        r.font.size = Pt(9)
        r.font.name = FONT_LATIN
        r._element.rPr.rFonts.set(qn("w:eastAsia"), FONT_EA_BODY)
        return r

    small("第 ")
    add_page_field(fp, "PAGE")
    small(" 页 / 共 ")
    add_page_field(fp, "NUMPAGES")
    small(" 页")
    for fld in fp._p.findall(qn("w:fldSimple")):
        for run in fld.findall(qn("w:r")):
            run_pr = OxmlElement("w:rPr")
            size = OxmlElement("w:sz")
            size.set(qn("w:val"), "18")
            run_pr.append(size)
            run.insert(0, run_pr)


def cover(doc):
    """在文档最前面插入封面。"""
    elements = []
    body = doc._body._body

    def para(text, size, ea=FONT_EA_BODY, latin=FONT_LATIN, bold=False,
             color=INK, space_before=0, space_after=0, align=WD_ALIGN_PARAGRAPH.CENTER):
        p = doc.add_paragraph()
        p.alignment = align
        p.paragraph_format.first_line_indent = Pt(0)
        p.paragraph_format.space_before = Pt(space_before)
        p.paragraph_format.space_after = Pt(space_after)
        run = p.add_run(text)
        run.font.size = Pt(size)
        run.font.bold = bold
        run.font.color.rgb = color
        run.font.name = latin
        run._element.rPr.rFonts.set(qn("w:eastAsia"), ea)
        elements.append(p._p)
        return p

    para("", 12, space_after=40)
    para("课程实践报告", 15, ea="楷体", color=RGBColor(0x55, 0x66, 0x77), space_after=36)
    para("校园活动预约与电子票核销平台", 28, ea=FONT_EA_TITLE, bold=True,
         color=RGBColor(0x0F, 0x2A, 0x5C), space_after=10)
    para("——基于 Spring Cloud Alibaba 的微服务设计与实现", 15, ea="楷体",
         color=RGBColor(0x33, 0x44, 0x55), space_after=56)

    # 封面信息表
    info = [
        ("课程名称", "微服务架构与 Spring Cloud Alibaba"),
        ("实践题目", "校园活动预约与电子票核销平台"),
        ("姓    名", "________________"),
        ("学    号", "________________"),
        ("班    级", "________________"),
        ("指导教师", "________________"),
        ("完成日期", "2026 年 10 月"),
    ]
    table = doc.add_table(rows=len(info), cols=2)
    remove_table_borders(table)
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = False
    tbl_pr = table._tbl.tblPr
    layout = OxmlElement("w:tblLayout")
    layout.set(qn("w:type"), "fixed")
    tbl_pr.append(layout)
    tbl_w = OxmlElement("w:tblW")
    tbl_w.set(qn("w:type"), "dxa")
    tbl_w.set(qn("w:w"), "7140")  # 12.6cm
    tbl_pr.append(tbl_w)
    for r, (key, value) in enumerate(info):
        row = table.rows[r]
        row.height = Cm(0.95)
        for c, text in enumerate((key, value)):
            cell = table.cell(r, c)
            cell.width = Cm(3.6 if c == 0 else 9.0)
            p = cell.paragraphs[0]
            p.alignment = WD_ALIGN_PARAGRAPH.RIGHT if c == 0 else WD_ALIGN_PARAGRAPH.LEFT
            p.paragraph_format.space_before = Pt(4)
            p.paragraph_format.space_after = Pt(4)
            run = p.add_run(text)
            run.font.size = Pt(12)
            run.font.name = FONT_LATIN
            run._element.rPr.rFonts.set(qn("w:eastAsia"), FONT_EA_BODY)
            if c == 0:
                run.font.bold = True
    elements.append(table._tbl)

    para("", 12, space_after=40)
    para("2026 年 10 月", 14, ea=FONT_EA_BODY, space_after=0)

    # 分页
    p = doc.add_paragraph()
    p.add_run().add_break(WD_BREAK.PAGE)
    elements.append(p._p)

    for element in reversed(elements):
        body.insert(0, element)


def insert_toc(doc):
    """在摘要之后、第 1 章之前插入真正的 Word 目录域。"""
    target = None
    for p in doc.paragraphs:
        text = p.text.strip()
        if text.startswith("第 1 章") or text.startswith("第1章"):
            target = p
            break
    if target is None:
        return

    toc_heading = doc.add_paragraph("目    录")
    toc_heading.style = doc.styles["TOC Heading"]
    toc_heading.alignment = WD_ALIGN_PARAGRAPH.CENTER
    toc_heading.paragraph_format.page_break_before = True
    toc_heading.paragraph_format.space_before = Pt(0)
    toc_heading.paragraph_format.space_after = Pt(18)
    for run in toc_heading.runs:
        run.font.size = Pt(18)
        run.font.bold = True
        run.font.name = FONT_LATIN
        run._element.rPr.rFonts.set(qn("w:eastAsia"), FONT_EA_HEAD)

    p = doc.add_paragraph()
    p.paragraph_format.first_line_indent = Pt(0)
    p.paragraph_format.line_spacing = 1.5

    begin_run = p.add_run()
    begin = OxmlElement("w:fldChar")
    begin.set(qn("w:fldCharType"), "begin")
    begin.set(qn("w:dirty"), "true")
    begin_run._r.append(begin)

    instr_run = p.add_run()
    instr = OxmlElement("w:instrText")
    instr.set(qn("xml:space"), "preserve")
    instr.text = ' TOC \\o "1-3" \\h \\z \\u '
    instr_run._r.append(instr)

    separate_run = p.add_run()
    separate = OxmlElement("w:fldChar")
    separate.set(qn("w:fldCharType"), "separate")
    separate_run._r.append(separate)

    p.add_run("目录将在文档打开时自动更新；若未显示，请全选后按 F9 更新域。")

    end_run = p.add_run()
    end = OxmlElement("w:fldChar")
    end.set(qn("w:fldCharType"), "end")
    end_run._r.append(end)

    target._p.addprevious(toc_heading._p)
    target._p.addprevious(p._p)


def update_fields(doc):
    """保留接口：本次由 Word COM 更新目录，不再设置 updateFields，避免每次打开弹窗。"""
    return


def update_toc_with_word():
    script = DOCS / "update_toc.ps1"
    pdf = DOCS / "课程实践报告.pdf"
    powershell = shutil.which("powershell") or r"C:\Windows\System32\WindowsPowerShell\v1.0\powershell.exe"
    subprocess.run([powershell, "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", str(script),
                    str(OUTPUT), str(pdf)], check=True, cwd=DOCS)


def style_captions(doc):
    for p in doc.paragraphs:
        text = p.text.strip()
        if re.match(r"^(图|表)\s*\d+[-–]\d+", text):
            p.alignment = WD_ALIGN_PARAGRAPH.CENTER
            p.paragraph_format.first_line_indent = Pt(0)
            p.paragraph_format.space_before = Pt(3)
            p.paragraph_format.space_after = Pt(8)
            for run in p.runs:
                run.font.size = Pt(10.5)
                run.font.name = FONT_LATIN
                run._element.rPr.rFonts.set(qn("w:eastAsia"), FONT_EA_BODY)


def main():
    build_reference()
    pandoc_convert()

    doc = Document(OUTPUT)
    setup_section(doc)
    cover(doc)
    insert_toc(doc)
    style_tables(doc)
    style_captions(doc)
    update_fields(doc)

    props = doc.core_properties
    props.title = "校园活动预约与电子票核销平台——课程实践报告"
    props.subject = "Spring Cloud Alibaba 微服务课程实践"
    props.author = "____________"
    props.keywords = "微服务, Spring Cloud Alibaba, Seata, Redis, RabbitMQ, 诚信积分"
    props.comments = "由 docs/REPORT.md 生成"

    doc.save(OUTPUT)
    update_toc_with_word()

    # 校验
    check = Document(OUTPUT)
    text = "\n".join(p.text for p in check.paragraphs)
    assert "校园活动预约与电子票核销平台" in text
    assert "第 7 章" in text
    assert "参考文献" in text
    assert len(check.tables) >= 10, f"tables={len(check.tables)}"
    print(f"generated {OUTPUT} | paragraphs={len(check.paragraphs)} tables={len(check.tables)} "
          f"images={len(check.inline_shapes)}")


if __name__ == "__main__":
    main()
