"""生成课程实践答辩 PPT。

运行：python docs/build_ppt.py
输出：docs/答辩汇报.pptx
"""
from pathlib import Path

from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_SHAPE
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.util import Inches, Pt
from pptx.oxml.ns import qn
from lxml import etree

DOCS = Path(__file__).resolve().parent
ASSETS = DOCS / "assets"
OUTPUT = DOCS / "答辩汇报.pptx"

FONT = "Microsoft YaHei"

NAVY = RGBColor(0x0F, 0x2A, 0x5C)
BLUE = RGBColor(0x2F, 0x6F, 0xED)
TEAL = RGBColor(0x0E, 0x93, 0x84)
AMBER = RGBColor(0xD9, 0x77, 0x06)
RED = RGBColor(0xB9, 0x1C, 0x1C)
PURPLE = RGBColor(0x6D, 0x28, 0xD9)
INK = RGBColor(0x1E, 0x29, 0x3B)
MUTED = RGBColor(0x64, 0x74, 0x8B)
BG = RGBColor(0xF7, 0xF9, 0xFC)
WHITE = RGBColor(0xFF, 0xFF, 0xFF)
LIGHT_BLUE = RGBColor(0xE8, 0xF0, 0xFF)
LIGHT_TEAL = RGBColor(0xE6, 0xFF, 0xF7)
LIGHT_AMBER = RGBColor(0xFF, 0xF7, 0xED)
LIGHT_RED = RGBColor(0xFE, 0xF2, 0xF2)
LIGHT_PURPLE = RGBColor(0xF3, 0xEE, 0xFF)
LINE = RGBColor(0xD8, 0xDF, 0xEA)

W, H = 13.333, 7.5


def set_font(run, size=14, bold=False, color=INK, font=FONT, italic=False):
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.italic = italic
    run.font.color.rgb = color
    run.font.name = font
    rpr = run._r.get_or_add_rPr()
    for tag in ("a:ea", "a:cs"):
        element = rpr.find(qn(tag))
        if element is None:
            element = etree.SubElement(rpr, qn(tag))
        element.set("typeface", font)


def textbox(slide, x, y, w, h, text="", size=16, bold=False, color=INK,
            align=PP_ALIGN.LEFT, anchor=MSO_ANCHOR.TOP, spacing=1.0,
            font=FONT, margins=(0.02, 0.02, 0.02, 0.02)):
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = box.text_frame
    tf.word_wrap = True
    tf.vertical_anchor = anchor
    tf.margin_left = Inches(margins[0])
    tf.margin_right = Inches(margins[1])
    tf.margin_top = Inches(margins[2])
    tf.margin_bottom = Inches(margins[3])
    p = tf.paragraphs[0]
    p.alignment = align
    p.line_spacing = spacing
    parts = text.split("\n")
    for idx, part in enumerate(parts):
        if idx > 0:
            p = tf.add_paragraph()
            p.alignment = align
            p.line_spacing = spacing
        run = p.add_run()
        run.text = part
        set_font(run, size, bold, color, font)
    return box


def rich_textbox(slide, x, y, w, h, lines, anchor=MSO_ANCHOR.TOP,
                 margins=(0.02, 0.02, 0.02, 0.02), spacing=1.0):
    """lines: list of dict(text,size,bold,color,space_before,space_after,align,font)"""
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = box.text_frame
    tf.word_wrap = True
    tf.vertical_anchor = anchor
    tf.margin_left = Inches(margins[0])
    tf.margin_right = Inches(margins[1])
    tf.margin_top = Inches(margins[2])
    tf.margin_bottom = Inches(margins[3])
    first = True
    for line in lines:
        p = tf.paragraphs[0] if first else tf.add_paragraph()
        first = False
        p.alignment = line.get("align", PP_ALIGN.LEFT)
        p.line_spacing = line.get("spacing", spacing)
        p.space_before = Pt(line.get("space_before", 0))
        p.space_after = Pt(line.get("space_after", 0))
        # 支持同一行内不同样式：text 可以是 str 或 [(str, dict)]
        segments = line["text"]
        if isinstance(segments, str):
            segments = [(segments, {})]
        for segment, style in segments:
            run = p.add_run()
            run.text = segment
            set_font(run,
                     style.get("size", line.get("size", 14)),
                     style.get("bold", line.get("bold", False)),
                     style.get("color", line.get("color", INK)),
                     style.get("font", line.get("font", FONT)))
    return box


def rect(slide, x, y, w, h, fill, line=None, radius=0.06, shape=MSO_SHAPE.ROUNDED_RECTANGLE,
         line_width=1.2, shadow=False):
    shp = slide.shapes.add_shape(shape, Inches(x), Inches(y), Inches(w), Inches(h))
    shp.fill.solid()
    shp.fill.fore_color.rgb = fill
    if line is None:
        shp.line.fill.background()
    else:
        shp.line.color.rgb = line
        shp.line.width = Pt(line_width)
    if shape == MSO_SHAPE.ROUNDED_RECTANGLE:
        try:
            shp.adjustments[0] = radius
        except Exception:
            pass
    if not shadow:
        shp.shadow.inherit = False
    shp.text_frame.text = ""
    return shp


def circle(slide, x, y, d, fill, line=None):
    return rect(slide, x, y, d, d, fill, line, shape=MSO_SHAPE.OVAL)


def arrow(slide, x1, y1, x2, y2, color=MUTED, width=1.6):
    connector = slide.shapes.add_connector(1, Inches(x1), Inches(y1), Inches(x2), Inches(y2))
    connector.line.color.rgb = color
    connector.line.width = Pt(width)
    line = connector.line._get_or_add_ln()
    tail = etree.SubElement(line, qn("a:tailEnd"))
    tail.set("type", "triangle")
    tail.set("w", "med")
    tail.set("len", "med")
    return connector


def page(slide, index, total, title=None, subtitle=None):
    if title:
        textbox(slide, 0.62, 0.32, 12.1, 0.62, title, 29, True, NAVY)
        rect(slide, 0.64, 1.02, 0.86, 0.055, BLUE, None, shape=MSO_SHAPE.RECTANGLE)
        if subtitle:
            textbox(slide, 0.64, 1.12, 12.0, 0.4, subtitle, 13.5, False, MUTED)
    textbox(slide, 0.62, 7.13, 8.0, 0.24,
            "校园活动预约与电子票核销平台 · 课程实践汇报", 9, False, MUTED)
    textbox(slide, 11.6, 7.13, 1.1, 0.24, f"{index:02d} / {total:02d}", 9, False, MUTED,
            align=PP_ALIGN.RIGHT)


def blank(prs, bg=BG):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    fill = slide.background.fill
    fill.solid()
    fill.fore_color.rgb = bg
    return slide


def notes(slide, text):
    slide.notes_slide.notes_text_frame.text = text


def pill(slide, x, y, w, h, text, fill, color=WHITE, size=11, bold=True):
    rect(slide, x, y, w, h, fill, None, radius=0.5)
    textbox(slide, x, y + 0.01, w, h - 0.02, text, size, bold, color,
            align=PP_ALIGN.CENTER, anchor=MSO_ANCHOR.MIDDLE)


def build():
    prs = Presentation()
    prs.slide_width = Inches(W)
    prs.slide_height = Inches(H)
    total = 17

    # ---------------------------------------------------------------- 01 封面
    s = blank(prs, NAVY)
    # 装饰
    rect(s, 10.6, -1.2, 4.4, 4.4, RGBColor(0x16, 0x3A, 0x78), None, shape=MSO_SHAPE.OVAL)
    rect(s, 11.8, 4.9, 2.6, 2.6, RGBColor(0x1B, 0x46, 0x8C), None, shape=MSO_SHAPE.OVAL)
    rect(s, 0.75, 1.15, 0.1, 2.2, BLUE, None, shape=MSO_SHAPE.RECTANGLE)
    textbox(s, 0.98, 1.12, 7.0, 0.36, "SPRING CLOUD ALIBABA · 微服务课程实践", 12, True,
            RGBColor(0x8F, 0xB6, 0xFF))
    textbox(s, 0.95, 1.62, 9.2, 1.6, "校园活动预约与电子票核销平台", 39, True, WHITE)
    textbox(s, 0.98, 3.18, 9.4, 0.6, "用「诚信积分 + 电子票核销」解决免费活动的履约难题", 18,
            False, RGBColor(0xCF, 0xDB, 0xF5))
    textbox(s, 0.98, 4.08, 6.4, 0.4, "课程结束实践汇报", 14, False, RGBColor(0x9F, 0xB4, 0xD8))
    textbox(s, 0.98, 6.2, 7.5, 0.36, "汇报人：____________    学号：____________", 12,
            False, RGBColor(0x9F, 0xB4, 0xD8))
    textbox(s, 0.98, 6.58, 6.0, 0.36, "2026 年 10 月", 12, False, RGBColor(0x9F, 0xB4, 0xD8))
    pill(s, 9.2, 6.2, 3.2, 0.46, "Seata AT · Redis · RabbitMQ · Sentinel", RGBColor(0x1B, 0x46, 0x8C),
         RGBColor(0xCF, 0xDB, 0xF5), 9)
    notes(s, "开场：校园免费活动最大的问题不是没名额，而是报了不来。我们用诚信积分做履约约束，用电子票核销做闭环。")

    # ---------------------------------------------------------------- 02 大纲
    s = blank(prs)
    page(s, 2, total, "汇报大纲", "从问题到方案、从架构到验证，6 个部分讲清一个完整闭环")
    items = [
        ("01", "问题与目标", "免费活动的三输局面，以及我们的解决思路"),
        ("02", "需求与角色", "学生 / 主办方 / 检票员 / 管理员四类角色"),
        ("03", "架构与拆分", "5 个服务、4 个数据库，为什么必须上分布式事务"),
        ("04", "关键技术", "Seata AT、防超卖、积分状态机、消息补偿、安全治理"),
        ("05", "测试与验证", "115 个自动化测试 + 25 项运行期检查"),
        ("06", "总结与展望", "完成情况、不足与下一步"),
    ]
    for i, (num, title, desc) in enumerate(items):
        col = i % 2
        row = i // 2
        x = 0.72 + col * 6.18
        y = 1.75 + row * 1.66
        rect(s, x, y, 5.86, 1.36, WHITE, LINE, radius=0.08)
        circle(s, x + 0.26, y + 0.34, 0.66, LIGHT_BLUE)
        textbox(s, x + 0.26, y + 0.4, 0.66, 0.5, num, 14, True, BLUE, align=PP_ALIGN.CENTER)
        textbox(s, x + 1.12, y + 0.22, 4.4, 0.4, title, 18, True, NAVY)
        textbox(s, x + 1.12, y + 0.7, 4.5, 0.5, desc, 11.5, False, MUTED)
    notes(s, "先讲为什么做，再讲怎么做，最后讲做到了什么程度、还差什么。")

    # ---------------------------------------------------------------- 03 痛点
    s = blank(prs)
    page(s, 3, total, "痛点：免费活动缺少「履约约束」", "报名不来的本质，不是支付问题，而是违约成本为零")
    pains = [
        ("报名不来", "200 个名额报满，实际到场 80 人", "座位、物料、组织成本大量浪费", RED, LIGHT_RED),
        ("代抢占位", "一人帮多人报名，真正想参加的人抢不到", "名额分配失真，公平性受损", AMBER, LIGHT_AMBER),
        ("名额浪费", "临时有事不退票，名额被锁死", "主办方无法二次释放名额", BLUE, LIGHT_BLUE),
        ("现场混乱", "纸质名单逐一核对，排队时间长", "无法实时统计到场率", TEAL, LIGHT_TEAL),
    ]
    for i, (title, line1, line2, color, fill) in enumerate(pains):
        x = 0.7 + i * 3.12
        rect(s, x, 1.78, 2.86, 3.45, WHITE, LINE, radius=0.08)
        rect(s, x, 1.78, 2.86, 0.12, color, None, shape=MSO_SHAPE.RECTANGLE)
        circle(s, x + 0.26, 2.1, 0.62, fill)
        textbox(s, x + 0.26, 2.16, 0.62, 0.5, f"0{i+1}", 14, True, color, align=PP_ALIGN.CENTER)
        textbox(s, x + 0.26, 2.88, 2.4, 0.42, title, 19, True, INK)
        textbox(s, x + 0.26, 3.35, 2.38, 0.92, line1, 12.5, False, INK, spacing=1.15)
        textbox(s, x + 0.26, 4.42, 2.38, 0.62, line2, 11, False, MUTED, spacing=1.1)
    rect(s, 0.7, 5.55, 11.95, 1.08, NAVY, None, radius=0.06)
    textbox(s, 0.98, 5.72, 11.4, 0.36, "核心判断", 12, True, RGBColor(0x8F, 0xB6, 0xFF))
    textbox(s, 0.98, 6.05, 11.3, 0.42,
            "免费活动缺的不是支付，而是履约约束：把「押金」抽象为诚信积分，把「验票」抽象为扫码核销。",
            16, True, WHITE)
    notes(s, "四个痛点对应四个技术点：履约约束、唯一索引、名额释放、二维码核销。")

    # ---------------------------------------------------------------- 04 解决思路
    s = blank(prs)
    page(s, 4, total, "解决思路：诚信积分 + 电子票核销", "用 5 分诚信保证金，把「报名」变成一次有成本的承诺")
    # 左侧流程
    steps = [
        ("报名", "扣 5 分保证金", BLUE, LIGHT_BLUE),
        ("到场核销", "5 分原路返还", TEAL, LIGHT_TEAL),
        ("爽约", "保证金不退\n再扣 5 分", RED, LIGHT_RED),
    ]
    for i, (title, sub, color, fill) in enumerate(steps):
        x = 0.85 + i * 2.06
        rect(s, x, 2.05, 1.78, 1.55, fill, color, radius=0.1)
        textbox(s, x, 2.18, 1.78, 0.42, title, 18, True, color, align=PP_ALIGN.CENTER)
        textbox(s, x + 0.08, 2.66, 1.62, 0.82, sub, 10, False, INK, align=PP_ALIGN.CENTER, spacing=1.05)
        if i < 2:
            arrow(s, x + 1.8, 2.82, x + 2.02, 2.82, MUTED, 1.4)
    textbox(s, 0.85, 3.78, 6.0, 0.3, "一次报名 → 三种结局，全部由状态机与积分流水记录", 10.5, False, MUTED)
    # 右侧规则
    rect(s, 7.05, 1.85, 5.55, 4.3, WHITE, LINE, radius=0.08)
    textbox(s, 7.32, 2.02, 4.9, 0.4, "三条硬规则", 16, True, NAVY)
    rules = [
        ("100 分起步", "账户上限 200，最低 0，防止刷分与负分"),
        ("60 分门槛", "诚信分低于 60 不能报名热门活动"),
        ("2 小时截止", "活动开始前 2 小时可取消，名额与积分实时返还"),
    ]
    for i, (head, desc) in enumerate(rules):
        y = 2.55 + i * 1.16
        circle(s, 7.32, y + 0.06, 0.3, BLUE)
        textbox(s, 7.32, y + 0.09, 0.3, 0.24, "✓", 10, True, WHITE, align=PP_ALIGN.CENTER)
        textbox(s, 7.78, y, 4.5, 0.34, head, 13.5, True, INK)
        textbox(s, 7.78, y + 0.34, 4.45, 0.44, desc, 10.5, False, MUTED, spacing=1.1)
    rect(s, 0.85, 5.55, 11.75, 0.98, LIGHT_AMBER, AMBER, radius=0.06, line_width=1.0)
    textbox(s, 1.05, 5.7, 11.35, 0.68,
            "关键设计：积分不是「收费」，而是「信用抵押」；票不是「凭证图片」，而是订单状态机的可视化结果。",
            13.5, True, RGBColor(0x92, 0x40, 0x0E), anchor=MSO_ANCHOR.MIDDLE)
    notes(s, "强调保证金会返还，学生没有实际金钱损失；爽约才有净损失 10 分。")

    # ---------------------------------------------------------------- 05 角色
    s = blank(prs)
    page(s, 5, total, "四类角色，一条完整业务闭环", "认证在网关、授权在服务，权限模型用 RBAC 而非硬编码 if")
    roles = [
        ("VIEWER", "学生观众", "浏览 / 报名 / 取消\n电子票 / 诚信分 / 实名", BLUE, LIGHT_BLUE),
        ("ORGANIZER", "主办方", "发布草稿 / 提交审核\n下架 / 名单 / 签到率", TEAL, LIGHT_TEAL),
        ("CHECKER", "检票员", "扫码 / 手输票号\n重复核销拦截", AMBER, LIGHT_AMBER),
        ("ADMIN", "管理员", "活动审核 / 认证审核\n角色授予 / 爽约判定", RED, LIGHT_RED),
    ]
    for i, (code, title, desc, color, fill) in enumerate(roles):
        x = 0.7 + i * 3.12
        rect(s, x, 1.82, 2.86, 3.25, WHITE, LINE, radius=0.08)
        rect(s, x, 1.82, 2.86, 0.86, fill, None, radius=0.08)
        rect(s, x, 2.4, 2.86, 0.28, fill, None, shape=MSO_SHAPE.RECTANGLE)
        textbox(s, x, 1.94, 2.86, 0.3, code, 10.5, True, color, align=PP_ALIGN.CENTER)
        textbox(s, x, 2.18, 2.86, 0.4, title, 18, True, INK, align=PP_ALIGN.CENTER)
        textbox(s, x + 0.24, 2.95, 2.4, 1.9, desc, 12.5, False, INK,
                align=PP_ALIGN.CENTER, anchor=MSO_ANCHOR.MIDDLE, spacing=1.2)
    rect(s, 0.7, 5.42, 11.95, 1.02, NAVY, None, radius=0.06)
    textbox(s, 0.95, 5.55, 11.5, 0.34, "权限落地", 10.5, True, RGBColor(0x8F, 0xB6, 0xFF))
    textbox(s, 0.95, 5.86, 11.45, 0.42,
            "网关校验 JWT「有没有登录」→ 注入 X-User-Id / X-User-Roles → 服务内 @PreAuthorize 判断「有没有权限」",
            13, True, WHITE)
    notes(s, "一个用户可以多角色，admin 同时具备四类角色，方便演示。")

    # ---------------------------------------------------------------- 06 架构
    s = blank(prs)
    page(s, 6, total, "系统架构：5 个服务、4 个数据库", "网关统一入口，服务按业务边界拆库，基础设施层统一支撑")
    s.shapes.add_picture(str(ASSETS / "architecture.png"), Inches(3.18), Inches(1.56), width=Inches(8.48))
    # 左侧要点
    points = [
        ("统一入口", "JWT 认证只在网关做一次，下游只信任身份头"),
        ("独立建库", "4 个服务 4 个库，跨库写操作必须用 Seata"),
        ("基础设施", "Nacos 注册、Sentinel 限流、Redis 缓存、MQ 延迟消息"),
    ]
    for i, (head, desc) in enumerate(points):
        y = 1.62 + i * 1.55
        rect(s, 0.62, y, 2.35, 1.3, WHITE, LINE, radius=0.07)
        rect(s, 0.62, y, 0.08, 1.3, BLUE, None, shape=MSO_SHAPE.RECTANGLE)
        textbox(s, 0.82, y + 0.14, 2.0, 0.32, head, 13, True, NAVY)
        textbox(s, 0.82, y + 0.5, 2.0, 0.66, desc, 9.5, False, MUTED, spacing=1.1)
    notes(s, "架构图重点讲三层：接入层、业务层、数据层；中间件是横向支撑。")

    # ---------------------------------------------------------------- 07 服务拆分
    s = blank(prs)
    page(s, 7, total, "为什么必须拆、拆完为什么必须上 Seata", "一次报名会同时写 3 个库：订单、名额、积分")
    services = [
        ("order-service", "campus_order", "报名 / 取消 / 核销", RED, LIGHT_RED, "TM"),
        ("activity-service", "campus_activity", "名额条件更新", TEAL, LIGHT_TEAL, "RM"),
        ("credit-service", "campus_credit", "积分扣减 / 返还", PURPLE, LIGHT_PURPLE, "RM"),
    ]
    for i, (name, db, desc, color, fill, tag) in enumerate(services):
        x = 0.9 + i * 4.05
        rect(s, x, 1.9, 3.55, 1.75, fill, color, radius=0.08)
        textbox(s, x + 0.22, 2.05, 2.5, 0.34, name, 15, True, color)
        textbox(s, x + 0.22, 2.4, 3.1, 0.3, db, 10.5, False, MUTED)
        textbox(s, x + 0.22, 2.78, 3.1, 0.58, desc, 12.5, False, INK)
        pill(s, x + 2.65, 2.02, 0.72, 0.3, tag, color, WHITE, 9)
    # 箭头
    arrow(s, 4.45, 2.78, 4.95, 2.78, RED, 1.6)
    arrow(s, 8.5, 2.78, 9.0, 2.78, RED, 1.6)
    textbox(s, 0.9, 3.72, 11.8, 0.26,
            "红色箭头：order-service 作为 TM 通过 Feign 调用 activity / credit，XID 随请求头透传", 9.5, False, RED)
    # 下方解释
    rect(s, 0.9, 4.05, 5.9, 2.35, WHITE, LINE, radius=0.08)
    textbox(s, 1.12, 4.2, 5.4, 0.4, "不拆行不行？", 15, True, NAVY)
    textbox(s, 1.12, 4.62, 5.45, 0.82,
            "功能上可以单体实现，但技术栈要求覆盖注册发现、限流熔断、分布式事务、消息队列。拆成 4 个服务后，"
            "每个技术点都有真实落点；一次报名跨 3 个库，正好构成 Seata AT 的三分支。",
            10.5, False, INK, spacing=1.15)
    rect(s, 1.12, 5.55, 5.35, 0.55, NAVY, None, radius=0.05)
    textbox(s, 1.24, 5.62, 5.15, 0.4,
            '@GlobalTransactional(name = "campus-enroll-tx")', 9, True,
            RGBColor(0xCF, 0xDB, 0xF5), font="Consolas")
    rect(s, 7.1, 4.05, 5.55, 2.35, LIGHT_BLUE, BLUE, radius=0.08, line_width=1.0)
    textbox(s, 7.32, 4.2, 5.1, 0.4, "边界取舍", 15, True, BLUE)
    bullets = [
        ("电子票不单独建服务", "它是订单的凭证字段，独立只会多一个事务分支"),
        ("积分不放进 user-service", "高频写 + 流水审计，访问模式不同"),
        ("电子票码 HMAC 防伪", "核销最终以数据库状态为准"),
    ]
    for i, (head, desc) in enumerate(bullets):
        y = 4.6 + i * 0.6
        textbox(s, 7.32, y, 5.05, 0.32, "•  " + head, 10.5, True, INK)
        textbox(s, 7.32, y + 0.28, 5.05, 0.28, "    " + desc, 9, False, MUTED)
    notes(s, "答辩点：不是为拆而拆，是技术栈和业务边界共同决定的；电子票和积分的位置都能解释。")

    # ---------------------------------------------------------------- 08 报名时序
    s = blank(prs)
    page(s, 8, total, "核心链路：报名（Seata AT 三分支）", "Redis 预扣在全局事务之前快速失败，成功后再开事务")
    steps = [
        ("1", "小程序 → 网关", "POST /api/order/enroll，Bearer JWT；网关校验并注入 X-User-Id / X-User-Roles", BLUE, LIGHT_BLUE),
        ("2", "order-service", "Redis 锁 + Lua 预扣名额；查活动状态，校验诚信分门槛与重复报名", TEAL, LIGHT_TEAL),
        ("3", "Seata 全局事务", "订单 INSERT → 活动名额 -1 → 积分 -5；三个库由同一个 XID 串起来", RED, LIGHT_RED),
        ("4", "提交之后", "发送提醒 / 爽约延迟消息；任一步失败 → undo_log 反向补偿", AMBER, LIGHT_AMBER),
    ]
    for i, (num, head, desc, color, fill) in enumerate(steps):
        y = 1.58 + i * 1.1
        rect(s, 0.7, y, 8.5, 0.95, WHITE, LINE, radius=0.07)
        rect(s, 0.7, y, 0.08, 0.95, color, None, shape=MSO_SHAPE.RECTANGLE)
        circle(s, 0.98, y + 0.27, 0.4, fill)
        textbox(s, 0.98, y + 0.33, 0.4, 0.28, num, 11, True, color, align=PP_ALIGN.CENTER)
        textbox(s, 1.55, y + 0.12, 3.0, 0.3, head, 12.5, True, color)
        textbox(s, 1.55, y + 0.46, 7.3, 0.36, desc, 9.5, False, INK)
    rect(s, 0.7, 6.05, 8.5, 0.85, NAVY, None, radius=0.05)
    rich_textbox(s, 0.86, 6.1, 8.2, 0.75, [
        {"text": '@GlobalTransactional(name = "campus-enroll-tx", timeoutMills = 60000)',
         "size": 8.5, "bold": True, "color": RGBColor(0xCF, 0xDB, 0xF5), "font": "Consolas"},
        {"text": 'public EnrollmentOrder enroll(ActivityInfo activity, Long userId, EnrollmentOrder existing)',
         "size": 8.5, "color": RGBColor(0x9F, 0xB4, 0xD8), "font": "Consolas"},
    ])
    x0 = 9.5
    rect(s, x0, 1.55, 3.2, 5.35, WHITE, LINE, radius=0.08)
    textbox(s, x0 + 0.22, 1.7, 2.75, 0.36, "一句话讲清", 14, True, NAVY)
    bullets = [
        ("先锁后扣", "Redis 锁 + Lua 预扣，挡住重复与无效请求"),
        ("再开事务", "@GlobalTransactional 包住 3 个分支"),
        ("失败回滚", "任一步异常，undo_log 反向补偿"),
        ("最后发消息", "提醒 + 爽约判定，失败由定时任务兜底"),
    ]
    for i, (head, desc) in enumerate(bullets):
        y = 2.12 + i * 1.1
        circle(s, x0 + 0.24, y + 0.02, 0.26, BLUE)
        textbox(s, x0 + 0.24, y + 0.05, 0.26, 0.2, str(i + 1), 9, True, WHITE, align=PP_ALIGN.CENTER)
        textbox(s, x0 + 0.62, y - 0.02, 2.35, 0.28, head, 11.5, True, INK)
        textbox(s, x0 + 0.62, y + 0.26, 2.38, 0.66, desc, 9.5, False, MUTED, spacing=1.08)
    notes(s, "这条链路是答辩核心：先讲 Redis 预扣的快速失败，再讲三个分支和回滚。")

    # ---------------------------------------------------------------- 09 Seata 原理
    s = blank(prs)
    page(s, 9, total, "Seata AT：业务零侵入的分布式事务", "一阶段记录 undo_log，二阶段提交或反向补偿")
    # 三栏
    cols = [
        ("TM", "order-service", "发起全局事务\n@GlobalTransactional", RED, LIGHT_RED),
        ("TC", "Seata Server", "协调者\n生成 XID / 驱动提交回滚", AMBER, LIGHT_AMBER),
        ("RM", "activity / credit", "分支事务\n拦截 SQL / 写 undo_log", TEAL, LIGHT_TEAL),
    ]
    for i, (tag, name, desc, color, fill) in enumerate(cols):
        x = 0.75 + i * 4.15
        rect(s, x, 1.75, 3.6, 2.1, fill, color, radius=0.08)
        pill(s, x + 1.45, 1.9, 0.72, 0.3, tag, color, WHITE, 10)
        textbox(s, x, 2.3, 3.6, 0.36, name, 15, True, color, align=PP_ALIGN.CENTER)
        textbox(s, x + 0.3, 2.72, 3.0, 0.95, desc, 11, False, INK, align=PP_ALIGN.CENTER, spacing=1.15)
    arrow(s, 4.38, 2.8, 4.88, 2.8, MUTED, 1.4)
    arrow(s, 8.2, 2.8, 8.7, 2.8, MUTED, 1.4)
    # 二阶段流程
    flow = [
        ("① 开启事务", "TM 向 TC 申请 XID", BLUE),
        ("② 分支执行", "RM 记录 before/after image", TEAL),
        ("③ 全局提交", "异步删除 undo_log", TEAL),
        ("③ 全局回滚", "按 before image 补偿", RED),
    ]
    for i, (head, desc, color) in enumerate(flow):
        x = 0.75 + i * 3.05
        rect(s, x, 4.28, 2.78, 1.0, WHITE, color, radius=0.06, line_width=1.2)
        textbox(s, x + 0.16, 4.4, 2.4, 0.3, head, 12.5, True, color)
        textbox(s, x + 0.16, 4.72, 2.45, 0.42, desc, 9.5, False, MUTED, spacing=1.05)
    rect(s, 0.75, 5.55, 11.8, 0.92, LIGHT_BLUE, BLUE, radius=0.06, line_width=1.0)
    textbox(s, 0.95, 5.68, 11.4, 0.66,
            "XID 透传：order 的 Feign 拦截器写入 TX_XID → 下游 XidFilter 绑定 RootContext → SQL 被 DataSourceProxy 拦截为分支事务。",
            12, True, RGBColor(0x1E, 0x3A, 0x8A), anchor=MSO_ANCHOR.MIDDLE)
    notes(s, "AT 的核心是 undo_log 和全局锁；为什么不用 TCC：三条链路都是短事务，AT 侵入最小。")

    # ---------------------------------------------------------------- 10 防超卖
    s = blank(prs)
    page(s, 10, total, "防超卖：三层防线，Redis 挂了也不超卖", "把「快速失败」和「最终事实」分开，是这一页的核心")
    layers = [
        ("第 1 层", "Redis + Lua 预扣", "判断与扣减在脚本里原子完成；在开启全局事务前挡住绝大多数无效请求", BLUE, LIGHT_BLUE, "挡住 90%+"),
        ("第 2 层", "数据库条件更新", "UPDATE ... SET remaining=remaining-1 WHERE remaining > 0", TEAL, LIGHT_TEAL, "最终防线"),
        ("第 3 层", "唯一索引兜底", "uk_activity_user：同一人同一活动只能有一条报名记录", PURPLE, LIGHT_PURPLE, "并发兜底"),
    ]
    for i, (tag, title, desc, color, fill, badge) in enumerate(layers):
        y = 1.75 + i * 1.55
        rect(s, 0.75, y, 11.75, 1.32, WHITE, LINE, radius=0.07)
        rect(s, 0.75, y, 0.1, 1.32, color, None, shape=MSO_SHAPE.RECTANGLE)
        textbox(s, 1.0, y + 0.14, 0.9, 0.3, tag, 10, True, color)
        textbox(s, 1.95, y + 0.12, 3.2, 0.38, title, 15.5, True, INK)
        textbox(s, 1.95, y + 0.56, 7.6, 0.62, desc, 11, False, MUTED, spacing=1.1)
        pill(s, 10.55, y + 0.44, 1.7, 0.42, badge, fill, color, 10)
    rect(s, 0.75, 6.4, 11.75, 0.55, NAVY, None, radius=0.05)
    textbox(s, 0.95, 6.47, 11.4, 0.4,
            "Redis 是闸门，数据库是事实；闸门失效时，数据库条件更新仍然保证不超卖。", 12.5, True, WHITE)
    notes(s, "三层防线要按顺序讲；强调第 2 层是最终事实，Redis 只是快速失败。")

    # ---------------------------------------------------------------- 11 积分与状态机
    s = blank(prs)
    page(s, 11, total, "诚信积分规则与报名状态机", "所有状态流转都写成 UPDATE ... WHERE status=原状态，天然幂等")
    # 左：规则
    rect(s, 0.7, 1.75, 6.0, 4.55, WHITE, LINE, radius=0.08)
    textbox(s, 0.95, 1.9, 5.5, 0.36, "积分规则", 15, True, NAVY)
    rows = [
        ("初始分", "100", "上限 200，最低 0"),
        ("报名", "-5", "履约保证金"),
        ("核销 / 取消", "+5", "原路返还"),
        ("爽约", "-10（净）", "保证金不退 + 再扣 5"),
        ("热门门槛", "60", "低于 60 分不可报名"),
    ]
    for i, (name, value, desc) in enumerate(rows):
        y = 2.42 + i * 0.72
        textbox(s, 0.95, y, 1.3, 0.3, name, 11.5, True, INK)
        color = RED if value.startswith("-") else (TEAL if value.startswith("+") else BLUE)
        textbox(s, 2.3, y - 0.02, 1.1, 0.34, value, 14, True, color)
        textbox(s, 3.45, y, 2.9, 0.3, desc, 10, False, MUTED)
    # 右：状态机
    rect(s, 7.0, 1.75, 5.65, 4.55, LIGHT_BLUE, BLUE, radius=0.08, line_width=1.0)
    textbox(s, 7.25, 1.9, 5.1, 0.36, "报名状态机", 15, True, NAVY)
    # 状态块
    rect(s, 7.6, 2.55, 1.55, 0.6, WHITE, BLUE, radius=0.3)
    textbox(s, 7.6, 2.64, 1.55, 0.4, "PENDING", 9.5, True, BLUE, align=PP_ALIGN.CENTER)
    rect(s, 9.75, 2.55, 1.55, 0.6, WHITE, TEAL, radius=0.3)
    textbox(s, 9.75, 2.64, 1.55, 0.4, "CHECKED", 9.5, True, TEAL, align=PP_ALIGN.CENTER)
    rect(s, 7.6, 4.0, 1.55, 0.6, WHITE, AMBER, radius=0.3)
    textbox(s, 7.6, 4.09, 1.55, 0.4, "CANCELLED", 9.5, True, AMBER, align=PP_ALIGN.CENTER)
    rect(s, 9.75, 4.0, 1.55, 0.6, WHITE, RED, radius=0.3)
    textbox(s, 9.75, 4.09, 1.55, 0.4, "NO_SHOW", 9.5, True, RED, align=PP_ALIGN.CENTER)
    # 箭头与标签
    arrow(s, 9.18, 2.85, 9.72, 2.85, TEAL, 1.3)
    textbox(s, 9.18, 2.5, 0.55, 0.25, "核销", 8, True, TEAL)
    arrow(s, 8.35, 3.18, 8.35, 3.98, AMBER, 1.3)
    textbox(s, 7.22, 3.55, 1.05, 0.24, "取消（2h 前）", 7.5, True, AMBER, align=PP_ALIGN.RIGHT)
    arrow(s, 9.0, 3.15, 9.92, 3.98, RED, 1.3)
    textbox(s, 9.98, 3.44, 1.15, 0.24, "结束未核销", 7.5, True, RED)
    textbox(s, 7.3, 5.0, 5.1, 1.05,
            "所有流转都带原状态条件：并发扫码时只有一条 UPDATE 能成功，第二次直接提示「已核销」。",
            10.5, False, INK, spacing=1.15)
    textbox(s, 7.3, 6.02, 5.1, 0.34,
            "取消后可重新报名（复用原订单行）；爽约不可再报名。", 9.5, False, MUTED)
    textbox(s, 0.98, 5.95, 5.4, 0.34,
            "每一笔变动写 credit_log：变动值 / 余额 / 业务类型 / 关联订单", 9.5, False, MUTED)
    notes(s, "注意爽约的净损失是 10 分：报名时扣的 5 分不退，再额外扣 5 分。")

    # ---------------------------------------------------------------- 12 消息
    s = blank(prs)
    page(s, 12, total, "消息与补偿：允许延迟，但不能丢", "延迟消息负责「准时」，定时任务负责「兜底」")
    # 时间轴
    arrow(s, 1.0, 2.9, 12.1, 2.9, LINE, 3)
    nodes = [
        ("报名成功", "T0", "发送两条延迟消息", BLUE, 1.0),
        ("活动前 30min", "T1", "提醒到场", TEAL, 4.6),
        ("活动结束", "T2", "停止核销", AMBER, 7.3),
        ("结束后 1h", "T3", "爽约判定", RED, 10.0),
    ]
    for title, tag, desc, color, x in nodes:
        circle(s, x - 0.12, 2.77, 0.27, color)
        textbox(s, x - 0.6, 2.0, 1.4, 0.28, tag, 10, True, color, align=PP_ALIGN.CENTER)
        textbox(s, x - 0.85, 2.28, 2.1, 0.3, title, 11, True, INK, align=PP_ALIGN.CENTER)
        textbox(s, x - 0.95, 3.14, 2.35, 0.5, desc, 9.5, False, MUTED, align=PP_ALIGN.CENTER)
    # 说明卡
    cards = [
        ("延迟消息", "x-delayed-message + x-delay，按毫秒投递", BLUE, LIGHT_BLUE),
        ("死信队列", "消费失败重试 3 次 → campus.order.dlq", RED, LIGHT_RED),
        ("定时兜底", "@Scheduled 每 10 分钟扫描已结束活动", TEAL, LIGHT_TEAL),
    ]
    for i, (head, desc, color, fill) in enumerate(cards):
        x = 0.8 + i * 4.05
        rect(s, x, 4.3, 3.75, 1.45, fill, color, radius=0.08, line_width=1.0)
        textbox(s, x + 0.2, 4.45, 3.3, 0.32, head, 13, True, color)
        textbox(s, x + 0.2, 4.82, 3.3, 0.72, desc, 10, False, INK, spacing=1.1)
    rect(s, 0.8, 6.2, 11.9, 0.55, NAVY, None, radius=0.05)
    textbox(s, 1.0, 6.27, 11.5, 0.4,
            "取舍：爽约是补偿动作、允许最终一致，所以用 MQ + 本地事务，而不是 Seata。", 12, True, WHITE)
    notes(s, "主动说明为什么爽约不走 Seata：不是所有场景都需要强一致，这是加分点。")

    # ---------------------------------------------------------------- 13 安全治理
    s = blank(prs)
    page(s, 13, total, "安全与治理：认证一次，授权到方法", "JWT + 网关身份透传 + 方法级 RBAC + Sentinel 治理")
    quad = [
        ("JWT 认证", "HS256 签名，7 天有效期\n网关统一解析，载荷含角色", "JWT_SECRET 可覆盖，生产必须更换", BLUE, LIGHT_BLUE),
        ("身份透传", "先删除伪造的 X-User-*\n再按 JWT 写入真实身份", "下游只信任网关写入的身份头", TEAL, LIGHT_TEAL),
        ("方法级 RBAC", "@PreAuthorize(\"hasRole('ADMIN')\")\n401 / 403 语义正确", "注解式鉴权，无手写 if", PURPLE, LIGHT_PURPLE),
        ("限流熔断", "网关 QPS + 详情热点参数\n报名 QPS + 慢调用熔断", "规则代码装载，不依赖 Dashboard", AMBER, LIGHT_AMBER),
    ]
    for i, (head, desc, extra, color, fill) in enumerate(quad):
        col = i % 2
        row = i // 2
        x = 0.8 + col * 6.1
        y = 1.75 + row * 2.3
        rect(s, x, y, 5.8, 2.0, WHITE, LINE, radius=0.08)
        rect(s, x, y, 0.1, 2.0, color, None, shape=MSO_SHAPE.RECTANGLE)
        textbox(s, x + 0.3, y + 0.2, 5.2, 0.36, head, 15, True, color)
        textbox(s, x + 0.3, y + 0.66, 5.1, 0.75, desc, 10.5, False, INK, spacing=1.2)
        textbox(s, x + 0.3, y + 1.52, 5.1, 0.3, extra, 9, False, MUTED)
    textbox(s, 0.8, 6.55, 11.9, 0.4,
            "一个安全细节：网关的「删头 + 写头」必须在同一个 headers 回调里，否则会把自己写入的身份头删掉。",
            10.5, False, MUTED)
    notes(s, "这个细节是我们测试中发现的严重 bug，答辩时可以主动讲，体现工程严谨性。")

    # ---------------------------------------------------------------- 14 测试
    s = blank(prs)
    page(s, 14, total, "测试与验证：115 个用例 + 25 项运行期检查", "自动化测试与真实中间件联调，结论都可复核")
    # 大数字
    textbox(s, 0.7, 1.72, 2.0, 1.05, "115", 52, True, BLUE)
    textbox(s, 0.75, 2.72, 3.0, 0.34, "自动化测试用例", 12, False, MUTED)
    textbox(s, 0.75, 3.12, 3.2, 0.34, "95 单元 + 20 MySQL 集成", 10.5, True, TEAL)
    textbox(s, 0.75, 3.45, 3.5, 0.3, "另有 25 项运行期检查 + 10 页 UI", 9.5, False, MUTED)
    # 条形图（形状绘制）
    data = [
        ("common", 14, 0, BLUE),
        ("gateway", 8, 0, BLUE),
        ("user", 11, 6, TEAL),
        ("activity", 20, 0, BLUE),
        ("credit", 8, 5, TEAL),
        ("order", 34, 9, TEAL),
    ]
    max_v = 43
    x0, y0, bar_max = 4.35, 1.72, 5.3
    for i, (name, unit, mysql, color) in enumerate(data):
        y = y0 + i * 0.5
        textbox(s, 3.65, y - 0.02, 0.68, 0.26, name, 8.5, False, MUTED, align=PP_ALIGN.RIGHT)
        w_unit = bar_max * unit / max_v
        w_mysql = bar_max * mysql / max_v
        rect(s, x0, y, max(w_unit, 0.03), 0.24, BLUE, None, shape=MSO_SHAPE.RECTANGLE)
        if mysql:
            rect(s, x0 + w_unit, y, w_mysql, 0.24, TEAL, None, shape=MSO_SHAPE.RECTANGLE)
        total_v = unit + mysql
        textbox(s, x0 + w_unit + w_mysql + 0.08, y - 0.02, 0.6, 0.26, str(total_v), 9, True, INK)
    # 图例
    rect(s, 9.8, 1.78, 0.18, 0.18, BLUE, None, shape=MSO_SHAPE.RECTANGLE)
    textbox(s, 10.03, 1.74, 1.1, 0.26, "单元测试", 9, False, MUTED)
    rect(s, 10.9, 1.78, 0.18, 0.18, TEAL, None, shape=MSO_SHAPE.RECTANGLE)
    textbox(s, 11.13, 1.74, 1.4, 0.26, "MySQL 集成", 9, False, MUTED)
    # 证据
    rect(s, 0.72, 4.68, 5.35, 1.7, LIGHT_TEAL, TEAL, radius=0.08, line_width=1.0)
    textbox(s, 0.95, 4.8, 4.9, 0.34, "运行期联调（25 项）", 12, True, TEAL)
    textbox(s, 0.95, 5.16, 4.95, 1.15,
            "Nacos 5 个服务；Seata 回滚后订单 0、名额不变；Redis 宕机仍可报名；MQ 延迟 3s 消费、坏消息进 DLQ；Sentinel 200 并发 4 个 5001。",
            9.5, False, INK, spacing=1.1)
    rect(s, 6.3, 4.68, 6.35, 1.7, LIGHT_BLUE, BLUE, radius=0.08, line_width=1.0)
    textbox(s, 6.53, 4.8, 5.9, 0.34, "自动化测试（115）", 12, True, BLUE)
    textbox(s, 6.53, 5.16, 5.95, 1.15,
            "95 个单元 + 20 个 MySQL 集成；覆盖 JWT、身份头、报名/取消/核销、积分、票码、建库脚本；共修复 10 个缺陷。",
            9.5, False, INK, spacing=1.1)
    textbox(s, 0.72, 6.55, 11.8, 0.28,
            "测试命令：mvn clean package -Dmysql.it=true（115）  |  运行环境：docs/RUNTIME-ENV.md", 9, False, MUTED)
    notes(s, "先报自动化 115，再报运行期 25 项检查；主动说明小程序 UI 和正式压测还没做。")

    # ---------------------------------------------------------------- 15 性能压测
    s = blank(prs)
    page(s, 15, total, "性能压测：读路径稳定，写路径是瓶颈", "JMeter 5.6.3 单机压测，真实运行环境，不是估算值")
    stats = [
        ("活动详情 · 直连", "P95 6ms", "54 req/s · 0 失败", TEAL, LIGHT_TEAL),
        ("活动详情 · 网关", "P95 83ms", "202 req/s · 0 失败", BLUE, LIGHT_BLUE),
        ("微信 mock 登录", "P95 75ms", "30 并发 · 0 失败", PURPLE, LIGHT_PURPLE),
    ]
    for i, (name, value, desc, color, fill) in enumerate(stats):
        y = 1.7 + i * 1.32
        rect(s, 0.72, y, 5.9, 1.12, WHITE, LINE, radius=0.07)
        rect(s, 0.72, y, 0.08, 1.12, color, None, shape=MSO_SHAPE.RECTANGLE)
        textbox(s, 0.96, y + 0.12, 2.5, 0.3, name, 11, True, MUTED)
        textbox(s, 0.96, y + 0.42, 2.3, 0.5, value, 22, True, color)
        textbox(s, 2.95, y + 0.48, 3.3, 0.3, desc, 9.5, False, INK)
    textbox(s, 0.75, 5.72, 5.85, 0.3, "读路径在 100 并发下仍为 0 失败；网关额外延迟约 30ms。", 9.5, False, MUTED)

    rect(s, 7.0, 1.7, 5.62, 4.05, LIGHT_RED, RED, radius=0.08, line_width=1.0)
    textbox(s, 7.25, 1.85, 5.1, 0.36, "报名 · 30 并发同一活动", 13, True, RED)
    textbox(s, 7.25, 2.25, 2.5, 0.7, "28 / 30", 30, True, RED)
    textbox(s, 7.25, 2.9, 2.5, 0.3, "成功 / 总请求", 9.5, False, MUTED)
    textbox(s, 9.55, 2.3, 2.9, 0.32, "P95 7.5s", 18, True, INK)
    textbox(s, 9.55, 2.68, 2.9, 0.32, "3.5 req/s", 13, True, RED)
    rect(s, 7.25, 3.35, 5.1, 0.48, NAVY, None, radius=0.04)
    textbox(s, 7.38, 3.43, 4.9, 0.32, "Global lock wait timeout", 9.5, True,
            RGBColor(0xFF, 0xC7, 0xC7), font="Consolas")
    textbox(s, 7.25, 3.95, 5.1, 0.6,
            "原因：所有事务更新同一条 activity 行，Seata 全局锁把并发串行化。", 9.5, False, INK, spacing=1.1)
    textbox(s, 7.25, 4.62, 5.1, 0.95,
            "改进：扩大 Seata 锁重试 / 名额按活动分片 / Redis 预扣 + 异步落库 / 报名队列削峰。",
            9.5, False, INK, spacing=1.15)
    rect(s, 0.72, 6.55, 11.9, 0.5, NAVY, None, radius=0.05)
    textbox(s, 0.95, 6.61, 11.4, 0.36,
            "结论：读路径可用，写路径要按热门活动单独扩容——这是答辩时最能体现性能意识的发现。", 11, True, WHITE)
    notes(s, "读路径数据很好，不要回避报名写路径的 2 个失败；主动解释 Seata 全局锁与热点行，并给出四种改进方案。")

    # ---------------------------------------------------------------- 16 总结
    s = blank(prs)
    page(s, 16, total, "总结与展望", "把「能演示」做到「能讲清、能验证、能继续做」")
    cols = [
        ("做完了什么", BLUE, LIGHT_BLUE, [
            "7 个 Maven 模块、4 个业务服务、10 个小程序页面",
            "报名 / 取消 / 核销三条 Seata AT 链路",
            "Nacos / Redis / MQ / Sentinel 运行期联调通过",
            "115 测试 + 25 检查；10 页 UI 已走查",
        ]),
        ("还差什么", AMBER, LIGHT_AMBER, [
            "未做真机验证",
            "/inner/** 内部接口缺少内网隔离",
            "Docker Compose 路径未验证",
            "缺多机压测；Seata TC 未做高可用",
        ]),
        ("下一步", TEAL, LIGHT_TEAL, [
            "真机回归 + JMeter 多机压测",
            "候补递补与名额释放通知",
            "积分申诉、消息表补偿",
            "接入链路追踪与指标看板",
        ]),
    ]
    for i, (head, color, fill, items) in enumerate(cols):
        x = 0.72 + i * 4.12
        rect(s, x, 1.8, 3.86, 4.55, WHITE, LINE, radius=0.08)
        rect(s, x, 1.8, 3.86, 0.62, fill, None, radius=0.08)
        rect(s, x, 2.2, 3.86, 0.22, fill, None, shape=MSO_SHAPE.RECTANGLE)
        textbox(s, x, 1.9, 3.86, 0.36, head, 14, True, color, align=PP_ALIGN.CENTER)
        for j, item in enumerate(items):
            y = 2.65 + j * 0.86
            circle(s, x + 0.26, y + 0.08, 0.16, color)
            textbox(s, x + 0.54, y, 3.1, 0.72, item, 10, False, INK, spacing=1.12)
    rect(s, 0.72, 6.55, 11.9, 0.5, NAVY, None, radius=0.05)
    textbox(s, 0.95, 6.61, 11.4, 0.36,
            "一句话：用微服务把「诚信约束」做成一个可落地、可验证、可讲清的校园产品。", 11.5, True, WHITE)
    notes(s, "收尾不要只报喜：主动说不足和下一步，评委更容易给高分。")

    # ---------------------------------------------------------------- 16 Q&A
    s = blank(prs, NAVY)
    rect(s, 9.9, -1.6, 5.2, 5.2, RGBColor(0x16, 0x3A, 0x78), None, shape=MSO_SHAPE.OVAL)
    rect(s, 0.75, 1.4, 0.1, 1.4, BLUE, None, shape=MSO_SHAPE.RECTANGLE)
    textbox(s, 1.0, 1.35, 9.5, 0.4, "THANK YOU", 13, True, RGBColor(0x8F, 0xB6, 0xFF))
    textbox(s, 0.98, 1.85, 9.4, 1.0, "谢谢聆听，欢迎提问", 40, True, WHITE)
    textbox(s, 1.0, 3.15, 9.3, 0.5, "Q & A", 22, True, RGBColor(0xCF, 0xDB, 0xF5))
    textbox(s, 1.0, 5.7, 8.5, 0.4, "校园活动预约与电子票核销平台", 13, False, RGBColor(0x9F, 0xB4, 0xD8))
    textbox(s, 1.0, 6.1, 8.5, 0.4, "基于 Spring Cloud Alibaba 的微服务课程实践", 11, False,
            RGBColor(0x9F, 0xB4, 0xD8))
    notes(s, "Q&A 准备：为什么用微服务、为什么 AT 不用 TCC、怎么防超卖、消息重复消费怎么办。")

    prs.save(OUTPUT)

    # 校验
    check = Presentation(OUTPUT)
    assert len(check.slides) == total, len(check.slides)
    texts = []
    for slide in check.slides:
        for shape in slide.shapes:
            if shape.has_text_frame:
                texts.append(shape.text_frame.text)
    joined = "\n".join(texts)
    for keyword in ["校园活动预约与电子票核销平台", "Seata AT", "115", "谢谢聆听"]:
        assert keyword in joined, keyword
    print(f"generated {OUTPUT} | slides={len(check.slides)} width={check.slide_width} height={check.slide_height}")


if __name__ == "__main__":
    build()
