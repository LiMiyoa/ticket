"""生成课程实践报告与答辩 PPT 使用的示意图（架构图 / 报名时序图 / ER 图）。

运行：python docs/assets/make_diagrams.py
输出：docs/assets/architecture.png、enroll-sequence.png、er.png
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).resolve().parent
FONT = "C:/Windows/Fonts/msyh.ttc"
FONT_BOLD = "C:/Windows/Fonts/msyhbd.ttc"

INK = (30, 41, 59)
MUTED = (100, 116, 139)
BLUE = (47, 111, 237)
BLUE_BG = (232, 240, 255)
ORANGE = (217, 119, 6)
ORANGE_BG = (255, 247, 237)
RED = (185, 28, 28)
RED_BG = (254, 242, 242)
GREEN = (5, 122, 85)
GREEN_BG = (236, 253, 245)
PURPLE = (109, 40, 217)
PURPLE_BG = (245, 243, 255)
GRAY_BG = (248, 250, 252)
GRAY_LINE = (203, 213, 225)


def font(size, bold=False):
    return ImageFont.truetype(FONT_BOLD if bold else FONT, size)


def rounded(draw, xy, fill, outline, radius=16, width=2):
    draw.rounded_rectangle(xy, radius=radius, fill=fill, outline=outline, width=width)


def text_size(draw, text, ft):
    box = draw.textbbox((0, 0), text, font=ft)
    return box[2] - box[0], box[3] - box[1]


def center(draw, xy, text, ft, fill=INK):
    x0, y0, x1, y1 = xy
    w, h = text_size(draw, text, ft)
    draw.text((x0 + (x1 - x0 - w) / 2, y0 + (y1 - y0 - h) / 2 - 2), text, font=ft, fill=fill)


def wrap(draw, text, ft, max_width):
    lines, current = [], ""
    for ch in text:
        if ch == "\n":
            lines.append(current)
            current = ""
            continue
        if draw.textlength(current + ch, font=ft) <= max_width:
            current += ch
        else:
            lines.append(current)
            current = ch
    if current:
        lines.append(current)
    return lines


def paragraph(draw, xy, text, ft, fill=INK, max_width=None, spacing=8, align="left"):
    x0, y0, x1, y1 = xy
    max_width = max_width or (x1 - x0)
    lines = wrap(draw, text, ft, max_width)
    line_h = ft.size + spacing
    for i, line in enumerate(lines):
        y = y0 + i * line_h
        if y + ft.size > y1 + 2:
            break
        if align == "center":
            w = draw.textlength(line, font=ft)
            draw.text((x0 + (x1 - x0 - w) / 2, y), line, font=ft, fill=fill)
        else:
            draw.text((x0, y), line, font=ft, fill=fill)


def arrow(draw, p1, p2, color=MUTED, width=3, dashed=False, head=12):
    x1, y1 = p1
    x2, y2 = p2
    if dashed:
        total = ((x2 - x1) ** 2 + (y2 - y1) ** 2) ** 0.5
        step = 12
        for i in range(0, int(total), step * 2):
            a = i / total
            b = min((i + step) / total, 1)
            draw.line([(x1 + (x2 - x1) * a, y1 + (y2 - y1) * a),
                       (x1 + (x2 - x1) * b, y1 + (y2 - y1) * b)], fill=color, width=width)
    else:
        draw.line([p1, p2], fill=color, width=width)
    import math
    angle = math.atan2(y2 - y1, x2 - x1)
    left = (x2 - head * math.cos(angle - math.pi / 7), y2 - head * math.sin(angle - math.pi / 7))
    right = (x2 - head * math.cos(angle + math.pi / 7), y2 - head * math.sin(angle + math.pi / 7))
    draw.polygon([(x2, y2), left, right], fill=color)


def label(draw, center_xy, text, ft, fill=MUTED, bg=(255, 255, 255)):
    w = draw.textlength(text, font=ft)
    h = ft.size + 4
    x, y = center_xy
    draw.rectangle([x - w / 2 - 4, y - h / 2, x + w / 2 + 4, y + h / 2], fill=bg)
    draw.text((x - w / 2, y - h / 2), text, font=ft, fill=fill)


# ---------------------------------------------------------------- architecture
def architecture():
    img = Image.new("RGB", (1600, 1020), (255, 255, 255))
    d = ImageDraw.Draw(img)
    d.text((60, 30), "校园活动预约与电子票核销平台 · 总体架构", font=font(46, True), fill=INK)
    d.text((60, 92), "4 个业务服务 + 网关 + 1 个监控服务，按业务边界独立建库；网关统一认证，服务内方法级鉴权",
           font=font(23), fill=MUTED)

    # 客户端
    rounded(d, (520, 140, 1080, 220), BLUE_BG, BLUE)
    center(d, (520, 146, 1080, 182), "微信小程序（10 个页面）", font(30, True), BLUE)
    center(d, (520, 182, 1080, 214),
           "活动 / 票夹 / 二维码 / 核销 / 诚信分", font(21), INK)
    arrow(d, (800, 220), (800, 272), BLUE)
    label(d, (950, 246), "HTTPS / JSON / Bearer JWT", font(19), fill=BLUE)

    # 网关
    rounded(d, (470, 272, 1130, 366), ORANGE_BG, ORANGE)
    center(d, (470, 280, 1130, 312), "API 网关 gateway :8080", font(31, True), ORANGE)
    center(d, (470, 312, 1130, 340),
           "Spring Security + JWT 认证 · 身份透传 · CORS", font(20), INK)
    center(d, (470, 338, 1130, 362), "Sentinel 一级路径限流", font(19), MUTED)

    # 服务层
    services = [
        ("user-service", "8081", BLUE_BG, BLUE, "登录 / 微信 mock\n实名认证 / 角色"),
        ("activity-service", "8082", GREEN_BG, GREEN, "发布审核\n名额 / 缓存"),
        ("credit-service", "8083", PURPLE_BG, PURPLE, "积分账户\n流水 / 上下限"),
        ("order-service", "8084", RED_BG, RED, "报名 / 取消 / 核销\nSeata TM"),
        ("admin-server", "8090", GRAY_BG, MUTED, "Spring Boot Admin\n健康 / JVM"),
    ]
    x = 50
    for name, port, fill, line, desc in services:
        rounded(d, (x, 405, x + 280, 570), fill, line)
        center(d, (x, 414, x + 280, 456), name, font(27, True), line)
        center(d, (x, 452, x + 280, 482), ":" + port, font(21), MUTED)
        paragraph(d, (x + 18, 494, x + 262, 562), desc, font(21), INK, spacing=7, align="center")
        x += 310

    # 网关到服务的总线
    bus_y = 388
    d.line([(800, 366), (800, bus_y)], fill=GRAY_LINE, width=2)
    d.line([(190, bus_y), (1430, bus_y)], fill=GRAY_LINE, width=2)
    for sx in (190, 500, 810, 1120, 1430):
        d.line([(sx, bus_y), (sx, 405)], fill=GRAY_LINE, width=2)

    # 数据库（直接位于对应服务下方，箭头不穿越中间件）
    dbs = [
        ("campus_user", "sys_user · sys_user_role", 50, BLUE),
        ("campus_activity", "activity · undo_log", 360, GREEN),
        ("campus_credit", "credit_account\ncredit_log · undo_log", 670, PURPLE),
        ("campus_order", "enrollment_order\nundo_log", 980, RED),
    ]
    for name, desc, x, line in dbs:
        rounded(d, (x, 660, x + 280, 775), (255, 255, 255), line, radius=12, width=2)
        center(d, (x, 668, x + 280, 706), name, font(27, True), line)
        paragraph(d, (x + 14, 712, x + 266, 768), desc, font(19), MUTED, spacing=4, align="center")

    for sx in (190, 500, 810, 1120):
        arrow(d, (sx, 570), (sx, 660), GRAY_LINE, width=2)

    # 基础设施层
    rounded(d, (40, 812, 1560, 952), (255, 255, 255), GRAY_LINE, radius=14, width=2)
    d.text((64, 824), "基础设施层（所有业务服务共用）", font=font(25, True), fill=INK)
    mids = [
        ("Nacos :8848", "服务注册发现"),
        ("Sentinel :8858", "限流 / 熔断"),
        ("Seata TC :8091", "AT 全局事务"),
        ("Redis :6379", "Lua / 锁 / 缓存"),
        ("RabbitMQ :5672", "延迟消息 / DLQ"),
    ]
    x = 64
    for name, desc in mids:
        rounded(d, (x, 866, x + 280, 932), (248, 250, 252), GRAY_LINE, radius=10, width=1)
        center(d, (x, 872, x + 280, 902), name, font(23, True), INK)
        center(d, (x, 900, x + 280, 928), desc, font(18), MUTED)
        x += 300

    d.text((64, 966), "说明：服务之间只通过 OpenFeign 调用内部接口 /inner/**，网关只路由 /api/**；"
                      "每个服务独占一个数据库，跨库一致性由 Seata AT 负责。",
           font=font(18), fill=MUTED)
    d.text((64, 994), "order-service 作为 TM 发起全局事务，activity / credit 作为 RM 参与，"
                      "XID 通过 Feign 请求头透传。",
           font=font(18), fill=MUTED)

    img.save(OUT / "architecture.png")


# ---------------------------------------------------------------- sequence
def sequence():
    img = Image.new("RGB", (1600, 1000), (255, 255, 255))
    d = ImageDraw.Draw(img)
    d.text((50, 30), "报名链路时序图（Seata AT 三分支）", font=font(36, True), fill=INK)
    d.text((50, 80), "关键点：Redis 预扣在全局事务之前快速失败；订单、名额、积分三个库由同一个 XID 串起来",
           font=font(18), fill=MUTED)

    actors = [
        ("小程序", 170, BLUE),
        ("gateway", 450, ORANGE),
        ("order-service", 730, RED),
        ("activity-service", 1010, GREEN),
        ("credit-service", 1270, PURPLE),
        ("MySQL / Redis", 1500, MUTED),
    ]
    top = 150
    for name, x, color in actors:
        rounded(d, (x - 95, top, x + 95, top + 52), (255, 255, 255), color, radius=10, width=2)
        center(d, (x - 95, top, x + 95, top + 52), name, font(17, True), color)
        for y in range(top + 52, 930, 16):
            d.line([(x, y), (x, y + 7)], fill=GRAY_LINE, width=2)

    steps = [
        (170, 450, "POST /api/order/enroll（Bearer JWT）", BLUE),
        (450, 730, "JWT 校验 → 注入 X-User-Id / X-User-Roles", ORANGE),
        (730, 1010, "GET /inner/activity/{id}  查活动状态与名额", RED),
        (730, 1500, "SETNX 报名锁；Lua 预扣名额", RED),
        (730, 730, "@GlobalTransactional 开启 campus-enroll-tx", RED),
        (730, 1500, "INSERT enrollment_order（分支 1，本地事务）", RED),
        (730, 1010, "PUT /inner/activity/{id}/stock/deduct（XID）", RED),
        (1010, 1500, "UPDATE activity SET remaining=remaining-1 WHERE remaining>0", GREEN),
        (730, 1270, "POST /inner/credit/deduct（XID）", RED),
        (1270, 1500, "UPDATE credit_account SET score=score-5", PURPLE),
        (1500, 730, "三个分支均成功 → 全局提交；任一失败 → undo_log 反向补偿", MUTED),
        (730, 730, "发送提醒 / 爽约延迟消息（失败降级为定时扫描）", RED),
        (730, 170, "返回 ticketCode + 订单状态", RED),
    ]
    y = 230
    for i, (x1, x2, text, color) in enumerate(steps):
        if x1 == x2:
            # 自调用
            d.arc([(x1 - 40, y - 22), (x1 + 40, y + 22)], 180, 360, fill=color, width=2)
            label(d, (x1 + 120, y), text, font(15), fill=color)
            y += 50
            continue
        arrow(d, (x1, y), (x2, y), color, width=2)
        mid = (x1 + x2) / 2
        label(d, (mid, y - 15), text, font(14), fill=color)
        y += 52
        if i == 4:
            y += 8

    d.text((50, 945), "注：取消报名为「改状态 → 回补名额 → 退 5 分」，核销为「改状态 → 退 5 分」，"
                      "均复用同一套 XID 透传与状态机。",
           font=font(15), fill=MUTED)
    img.save(OUT / "enroll-sequence.png")


# ---------------------------------------------------------------- er
def er():
    img = Image.new("RGB", (1600, 1000), (255, 255, 255))
    d = ImageDraw.Draw(img)
    d.text((50, 26), "数据库设计：按服务拆库（逻辑关联，无物理外键）", font=font(40, True), fill=INK)
    d.text((50, 80), "每个服务独占一个库，跨库一致性由 Seata AT 保证；undo_log 是 AT 模式回滚日志",
           font=font(21), fill=MUTED)

    def table(x, y, w, title, color, bg, rows):
        header_h, row_h = 56, 38
        h = header_h + len(rows) * row_h + 12
        rounded(d, (x, y, x + w, y + h), bg, color, radius=10, width=2)
        d.rectangle([x, y, x + w, y + header_h], fill=color)
        d.text((x + 14, y + 12), title, font=font(25, True), fill=(255, 255, 255))
        yy = y + header_h + 8
        for row in rows:
            d.text((x + 14, yy), row, font=font(24), fill=INK)
            yy += row_h
        return (x, y, x + w, y + h)

    table(60, 120, 360, "campus_user.sys_user", BLUE, BLUE_BG, [
        "id  BIGINT PK", "username  UK", "cert_status", "deleted",
    ])
    table(60, 430, 360, "campus_user.sys_user_role", BLUE, BLUE_BG, [
        "id  BIGINT PK", "user_id  BIGINT", "role_code  VARCHAR(32)",
    ])

    table(1140, 120, 400, "campus_activity.activity", GREEN, GREEN_BG, [
        "id  BIGINT PK", "remaining / capacity", "is_hot / min_credit", "status / deleted",
    ])

    table(600, 420, 440, "campus_order.enrollment_order", RED, RED_BG, [
        "id  BIGINT PK", "UK(activity_id, user_id)", "ticket_code  UK", "status / checked_at",
    ])

    table(1140, 520, 400, "campus_credit.credit_account", PURPLE, PURPLE_BG, [
        "user_id  BIGINT PK", "score  INT（0~200）",
    ])
    table(600, 720, 440, "campus_credit.credit_log", PURPLE, PURPLE_BG, [
        "id  BIGINT PK", "change_amount / balance", "biz_type / ref_order_id",
    ])

    # 关联线
    def link(points, text, anchor):
        for i in range(len(points) - 1):
            d.line([points[i], points[i + 1]], fill=MUTED, width=2)
        label(d, anchor, text, font(18), fill=MUTED)

    link([(240, 340), (240, 430)], "1 : N", (300, 386))
    link([(420, 300), (600, 450)], "user_id  1 : N", (500, 380))
    link([(1140, 320), (1040, 440)], "activity_id  1 : N", (1080, 390))
    link([(820, 640), (820, 720)], "ref_order_id  1 : N", (930, 680))
    link([(420, 250), (1080, 250), (1080, 580), (1140, 580)], "user_id  1 : 1", (1080, 470))

    d.text((60, 950), "注：跨库关联只用于业务查询与对账，不建外键；报名表对活动标题/时间/地点做快照，"
                      "避免活动变更影响已发出的电子票。",
           font=font(19), fill=MUTED)
    img.save(OUT / "er.png")


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    architecture()
    sequence()
    er()
    print("generated:", *(p.name for p in OUT.glob("*.png")))
