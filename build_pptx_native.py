# -*- coding: utf-8 -*-
"""
Dựng bản PPTX *native chỉnh sửa được* cho bộ slide bảo vệ RentalHub.

Khác với build_presentation.py (mỗi slide 1 ảnh), script này tạo các đối tượng
PowerPoint thật: hộp chữ, hình khối bo góc, bảng, mũi tên; ảnh chỉ dùng cho
ảnh chụp giao diện và logo. Nhờ vậy có thể sửa chữ/màu/vị trí trực tiếp trong
PowerPoint.

Hệ quy chiếu: 1920 x 1080 px  ->  13,333 x 7,5 in  =>  1 px = 6350 EMU.
"""
from pathlib import Path
from PIL import Image

from pptx import Presentation
from pptx.util import Emu, Pt
from pptx.dml.color import RGBColor
from pptx.enum.text import PP_ALIGN, MSO_ANCHOR
from pptx.enum.shapes import MSO_SHAPE

ROOT = Path(__file__).resolve().parent
SLIDES = ROOT / "presentation_slides"
UI = SLIDES / "assets" / "ui"
BR = SLIDES / "assets" / "branding"
OUT = ROOT / "DATN_RentalHub_BaoVe_editable.pptx"

# ---------------- palette ----------------
INK = RGBColor(0x0B, 0x22, 0x39)
BODY = RGBColor(0x39, 0x49, 0x5B)
MUTED = RGBColor(0x6B, 0x7C, 0x8F)
TEAL = RGBColor(0x0F, 0x76, 0x6E)
TEALB = RGBColor(0x14, 0xB8, 0xA6)
TEALD = RGBColor(0x0B, 0x4F, 0x4A)
TINT = RGBColor(0xF0, 0xFD, 0xFA)
TINT2 = RGBColor(0xCC, 0xFB, 0xF1)
LINE = RGBColor(0xD9, 0xE5, 0xE9)
LINE2 = RGBColor(0x99, 0xF6, 0xE4)
RULE = RGBColor(0xCB, 0xD5, 0xE1)
WHITE = RGBColor(0xFF, 0xFF, 0xFF)
FOOT = RGBColor(0x5A, 0x6B, 0x7D)
RED = RGBColor(0xB9, 0x1C, 0x1C)
GREEN = RGBColor(0x15, 0x80, 0x3D)
NAVY = RGBColor(0x0B, 0x22, 0x39)
DARK = RGBColor(0x0B, 0x2E, 0x2C)
FONT = "Segoe UI"


def PX(v):
    return Emu(int(round(v * 6350)))


# ---------------- low level helpers ----------------
def solid(shape, fill=None, line=None, line_w=0.75, radius=None):
    if fill is None:
        shape.fill.background()
    else:
        shape.fill.solid()
        shape.fill.fore_color.rgb = fill
    if line is None:
        shape.line.fill.background()
    else:
        shape.line.color.rgb = line
        shape.line.width = Pt(line_w)
    shape.shadow.inherit = False
    if radius is not None and shape.adjustments:
        try:
            shape.adjustments[0] = radius
        except Exception:
            pass
    return shape


def box(slide, x, y, w, h, fill=None, line=None, line_w=0.75, radius=None, shape=MSO_SHAPE.ROUNDED_RECTANGLE):
    shp = slide.shapes.add_shape(shape, PX(x), PX(y), PX(w), PX(h))
    if radius is None and shape == MSO_SHAPE.ROUNDED_RECTANGLE:
        radius = 0.06
    solid(shp, fill, line, line_w, radius)
    return shp


def tb(slide, x, y, w, h, anchor=MSO_ANCHOR.TOP, align=PP_ALIGN.LEFT, wrap=True):
    t = slide.shapes.add_textbox(PX(x), PX(y), PX(w), PX(h))
    tf = t.text_frame
    tf.word_wrap = wrap
    tf.vertical_anchor = anchor
    tf.margin_left = 0
    tf.margin_right = 0
    tf.margin_top = 0
    tf.margin_bottom = 0
    tf.paragraphs[0].alignment = align
    return t, tf


def run(p, text, size=12.5, color=BODY, bold=False, italic=False, name=FONT):
    r = p.add_run()
    r.text = text
    r.font.size = Pt(size)
    r.font.bold = bold
    r.font.italic = italic
    r.font.color.rgb = color
    r.font.name = name
    return r


def para(tf, segs, size=12.5, color=BODY, bold=False, align=PP_ALIGN.LEFT,
         first=False, line=1.15, before=0, after=0, italic=False, name=FONT):
    """segs: str | (str) | list of (text, {opts})"""
    p = tf.paragraphs[0] if first else tf.add_paragraph()
    p.alignment = align
    p.line_spacing = line
    if before:
        p.space_before = Pt(before)
    if after:
        p.space_after = Pt(after)
    if isinstance(segs, str):
        segs = [segs]
    for seg in segs:
        if isinstance(seg, tuple):
            text, opts = seg
        else:
            text, opts = seg, {}
        run(p, text, size=opts.get("size", size), color=opts.get("color", color),
            bold=opts.get("bold", bold), italic=opts.get("italic", italic),
            name=opts.get("name", name))
    return p


def card_title(slide, x, y, w, text, size=15, color=TEALD):
    b = box(slide, x, y + 3, 6, 24, fill=TEALB, radius=0.5)
    _, tf = tb(slide, x + 18, y - 2, w - 18, 34)
    para(tf, text, size=size, color=color, bold=True, first=True)


def bullets(slide, x, y, w, h, items, size=12.5, color=BODY, gap=9,
            bullet=TEALB, anchor=MSO_ANCHOR.TOP):
    _, tf = tb(slide, x, y, w, h, anchor=anchor)
    for i, item in enumerate(items):
        p = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
        p.line_spacing = 1.16
        if i > 0:
            p.space_before = Pt(gap)
        run(p, "\u25c6  ", size=size * 0.78, color=bullet, bold=True)
        if isinstance(item, str):
            item = [item]
        for seg in item:
            if isinstance(seg, tuple):
                text, opts = seg
            else:
                text, opts = seg, {}
            run(p, text, size=opts.get("size", size), color=opts.get("color", color),
                bold=opts.get("bold", False), italic=opts.get("italic", False))
    return tf


def header(slide, eyebrow, title, title_size=34):
    box(slide, 96, 56, 8, 34, fill=TEALB, radius=0.5)
    _, tf = tb(slide, 122, 52, 1500, 40)
    para(tf, eyebrow, size=15, color=TEAL, bold=True, first=True)
    _, tf2 = tb(slide, 96, 90, 1728, 90)
    para(tf2, title, size=title_size, color=INK, bold=True, first=True, line=1.03)
    box(slide, 96, 178, 130, 6, fill=TEALB, radius=0.5)


def footer(slide, page):
    box(slide, 96, 1006, 1728, 1, fill=RULE, shape=MSO_SHAPE.RECTANGLE)
    _, tf = tb(slide, 96, 1014, 900, 34)
    para(tf, "Phạm Văn Tri \u00b7 KTPM K45", size=13, color=FOOT, first=True)
    _, tf2 = tb(slide, 1600, 1008, 224, 40, align=PP_ALIGN.RIGHT)
    para(tf2, page, size=17, color=TEAL, bold=True, first=True, align=PP_ALIGN.RIGHT)


def add_cover_pic(slide, path, x, y, w, h, anchor_top=True):
    iw, ih = Image.open(path).size
    ia, ta = iw / ih, w / h
    pic = slide.shapes.add_picture(str(path), PX(x), PX(y), PX(w), PX(h))
    if ia > ta:
        c = (1 - ta / ia) / 2
        pic.crop_left = c
        pic.crop_right = c
    else:
        c = 1 - ia / ta
        if anchor_top:
            pic.crop_bottom = c
        else:
            pic.crop_top = c
    return pic


def add_logo(slide, path, x, y, h):
    iw, ih = Image.open(path).size
    w = h * iw / ih
    slide.shapes.add_picture(str(path), PX(x), PX(y), PX(w), PX(h))
    return w


def numdot(slide, x, y, d, text, fill=TEAL, fg=WHITE, size=14):
    c = box(slide, x, y, d, d, fill=fill, shape=MSO_SHAPE.OVAL)
    tf = c.text_frame
    tf.margin_left = 0
    tf.margin_right = 0
    tf.margin_top = 0
    tf.margin_bottom = 0
    tf.vertical_anchor = MSO_ANCHOR.MIDDLE
    para(tf, text, size=size, color=fg, bold=True, first=True, align=PP_ALIGN.CENTER)
    return c


def bullets_chips(slide, x, y, w, items, size=12, gap=8, h=44):
    _, tf = tb(slide, x, y, w, h)
    para(tf, [(items[0], {}), ("   \u00b7   ", {}), (items[1], {})], size=size, first=True)


# ============================================================
def build():
    prs = Presentation()
    prs.slide_width = PX(1920)
    prs.slide_height = PX(1080)
    blank = prs.slide_layouts[6]

    def new():
        return prs.slides.add_slide(blank)

    # ---------------- 01 cover ----------------
    s = new()
    box(s, 1300, 640, 900, 900, fill=TINT2, shape=MSO_SHAPE.OVAL)
    box(s, -300, 700, 760, 760, fill=TINT, shape=MSO_SHAPE.OVAL)
    ring = box(s, 1180, -420, 900, 900, fill=None, line=LINE2, line_w=2, shape=MSO_SHAPE.OVAL)
    add_logo(s, BR / "logo-dh-quy-nhon.png", 80, 44, 110)
    lw = Image.open(BR / "logo-khoa-cntt.png").size
    rw = 110 * lw[0] / lw[1]
    add_logo(s, BR / "logo-khoa-cntt.png", 1920 - 80 - rw, 44, 110)

    _, tf = tb(s, 122, 226, 1560, 40)
    para(tf, "TRƯỜNG ĐẠI HỌC QUY NHƠN \u00b7 KHOA CÔNG NGHỆ THÔNG TIN", size=15, color=TEAL, bold=True, first=True)
    tag = box(s, 122, 278, 330, 46, fill=TEAL, radius=0.5)
    tft = tag.text_frame
    tft.vertical_anchor = MSO_ANCHOR.MIDDLE
    para(tft, "ĐỒ ÁN TỐT NGHIỆP", size=14, color=WHITE, bold=True, first=True, align=PP_ALIGN.CENTER)
    _, tf = tb(s, 122, 346, 1620, 190)
    para(tf, "Xây dựng hệ thống hỗ trợ kết nối đăng bài cho thuê và quản lý phòng trọ thông minh",
         size=34, color=INK, bold=True, first=True, line=1.1)
    _, tf = tb(s, 122, 560, 1200, 60)
    para(tf, "RENTALHUB", size=30, color=TEALB, bold=True, first=True)

    infos = [
        [("Sinh viên thực hiện", "k"), ("Phạm Văn Tri", "v"), ("Mã số sinh viên", "k"), ("4551190060", "v")],
        [("Lớp", "k"), ("KTPM K45", "v"), ("Chuyên ngành", "k"), ("Kỹ thuật phần mềm", "v")],
        [("Giảng viên hướng dẫn", "k"), ("TS. Hồ Văn Lâm", "v"), ("Thời gian & địa điểm", "k"), ("Gia Lai, tháng 9 / 2026", "v")],
    ]
    bx = 122
    for info in infos:
        bw = 540
        box(s, bx, 880, bw, 152, fill=WHITE, line=LINE, line_w=1, radius=0.1)
        _, tfc = tb(s, bx + 22, 896, bw - 44, 124)
        first = True
        for i in range(0, len(info), 2):
            k, v = info[i][0], info[i + 1][0]
            para(tfc, k, size=11.5, color=MUTED, first=first, line=1.0, before=0 if first else 6)
            first = False
            para(tfc, v, size=14, color=INK, bold=True, line=1.05)
        bx += bw + 22

    # ---------------- 02 toc ----------------
    s = new()
    header(s, "NỘI DUNG TRÌNH BÀY", "Mục lục")
    footer(s, "02")
    toc = [
        ("01", "Giới thiệu đề tài"), ("02", "Phân tích & thiết kế hệ thống"),
        ("03", "Cơ chế nghiệp vụ & tự động hóa"), ("04", "Tích hợp Trí tuệ nhân tạo (AI)"),
        ("05", "Kết quả giao diện sản phẩm"), ("06", "Kiểm thử & đánh giá hệ thống"),
        ("07", "Kết luận & đóng góp"), ("08", "Hạn chế & hướng phát triển"),
    ]
    colx = [96, 1010]
    y0 = 320
    for i, (num, txt) in enumerate(toc):
        col = i % 2
        row = i // 2
        x = colx[col]
        y = y0 + row * 150
        _, tfn = tb(s, x, y - 8, 150, 70)
        para(tfn, num, size=40, color=TEALB, bold=True, first=True)
        _, tft = tb(s, x + 160, y + 6, 780, 50)
        para(tft, txt, size=20, color=INK, bold=False, first=True)
        box(s, x, y + 70, 860, 1, fill=LINE, shape=MSO_SHAPE.RECTANGLE)

    # ---------------- 03 context ----------------
    s = new()
    header(s, "CHẶNG 01 \u00b7 GIỚI THIỆU ĐỀ TÀI", "Bối cảnh và đặt vấn đề")
    footer(s, "03")
    box(s, 96, 250, 838, 730, fill=TINT, line=LINE2, line_w=1, radius=0.05)
    card_title(s, 122, 276, 786, "Vì sao vấn đề đáng quan tâm?")
    stats = [
        ("+3,06 %/năm", "Tốc độ tăng dân số khu vực thành thị giai đoạn 2019–2024"),
        ("~4 triệu", "Người di cư trên cả nước theo Điều tra dân số và nhà ở 2024"),
        ("39,9 %", "Chuyển nơi ở để tìm việc hoặc bắt đầu công việc mới"),
    ]
    sy = 336
    for n, l in stats:
        box(s, 122, sy, 786, 190, fill=WHITE, line=LINE2, line_w=1, radius=0.08)
        _, tfn = tb(s, 150, sy + 26, 730, 60)
        para(tfn, n, size=30, color=TEAL, bold=True, first=True)
        _, tfl = tb(s, 150, sy + 108, 730, 60)
        para(tfl, l, size=13, color=BODY, first=True, line=1.2)
        sy += 208

    box(s, 966, 250, 858, 730, fill=WHITE, line=LINE, line_w=1, radius=0.05)
    card_title(s, 992, 276, 806, "Khó khăn hiện tại")
    bullets(s, 992, 322, 810, 520, [
        [("Thông tin cho thuê nằm ", {}), ("rải rác trên nhiều kênh", {"bold": True}),
         (", người thuê phải tự đối chiếu giá, vị trí và tiện ích.", {})],
        "Chủ trọ theo dõi tin đăng, phòng, người thuê bằng các phương thức rời rạc, dễ phân tán dữ liệu.",
        "Hợp đồng, hóa đơn và giao dịch chưa được quản lý tập trung, minh bạch.",
        "Nhu cầu tìm nơi ở gắn chặt với quá trình học tập, làm việc và dịch chuyển dân cư.",
    ], size=13.5, gap=14)
    numdot(s, 992, 862, 40, "!", fill=TEAL)
    _, tf = tb(s, 1046, 858, 756, 100)
    para(tf, [("Định hướng: ", {"bold": True, "color": INK}),
              ("xây dựng RentalHub — nền tảng tập trung hỗ trợ người thuê tra cứu và chủ trọ quản lý trọn vẹn nghiệp vụ cho thuê.", {})],
         size=13, color=BODY, first=True, line=1.25)

    # ---------------- 04 goals ----------------
    s = new()
    header(s, "CHẶNG 01 \u00b7 GIỚI THIỆU ĐỀ TÀI", "Mục tiêu và phạm vi nghiên cứu")
    footer(s, "04")
    box(s, 96, 250, 840, 452, fill=WHITE, line=LINE, line_w=1, radius=0.06)
    card_title(s, 122, 276, 788, "Mục tiêu của đồ án")
    bullets(s, 122, 322, 790, 320, [
        [("Xây dựng nền tảng trực tuyến hỗ trợ ", {}), ("kết nối đăng bài cho thuê", {"bold": True}), (" và ", {}), ("quản lý phòng trọ", {"bold": True}), (".", {})],
        "Tin học hóa trọn quy trình: tìm phòng → yêu cầu thuê → hợp đồng → hóa đơn → thanh toán.",
        "Tích hợp AI hỗ trợ tìm phòng bằng ngôn ngữ tự nhiên và tổng hợp đánh giá.",
        "Phân quyền rõ ràng theo ba vai trò người dùng.",
    ], size=13)
    _, tfn = tb(s, 122, 642, 790, 44)
    para(tfn, [("Kỳ vọng: ", {"bold": True, "color": INK}), ("sản phẩm web hoàn chỉnh, có kiểm thử theo từng nhóm chức năng.", {})], size=11.5, color=MUTED, first=True)
    box(s, 122, 630, 790, 1, fill=LINE, shape=MSO_SHAPE.RECTANGLE)

    box(s, 984, 250, 840, 452, fill=WHITE, line=LINE, line_w=1, radius=0.06)
    card_title(s, 1010, 276, 788, "Phạm vi nghiên cứu")
    bullets(s, 1010, 322, 790, 320, [
        [("Người thuê: ", {"bold": True}), ("tìm kiếm, lưu phòng, gửi yêu cầu, theo dõi hợp đồng — hóa đơn, nhắn tin, đánh giá.", {})],
        [("Chủ trọ: ", {"bold": True}), ("quản lý nhà trọ, phòng, tin đăng, người thuê, hợp đồng, hóa đơn và doanh thu.", {})],
        [("Quản trị viên: ", {"bold": True}), ("quản lý tài khoản, kiểm duyệt nội dung và giám sát toàn hệ thống.", {})],
    ], size=13)
    _, tfn = tb(s, 1010, 642, 790, 44)
    para(tfn, [("Ngoài phạm vi: ", {"bold": True, "color": INK}), ("ứng dụng di động chuyên biệt và thanh toán quốc tế.", {})], size=11.5, color=MUTED, first=True)
    box(s, 1010, 630, 790, 1, fill=LINE, shape=MSO_SHAPE.RECTANGLE)

    minis = [
        ("Tập trung & thống nhất", "Một nền tảng duy nhất cho toàn bộ vòng đời thuê phòng."),
        ("Tự động hóa", "Sinh hợp đồng, hóa đơn và nhắc nợ theo lịch, giảm thao tác thủ công."),
        ("Hỗ trợ bởi AI", "Tìm phòng bằng câu tiếng Việt; tóm tắt đánh giá theo khía cạnh."),
    ]
    mx = 96
    for t, d in minis:
        box(s, mx, 720, 552, 140, fill=TINT, line=LINE2, line_w=1, radius=0.09)
        _, tft = tb(s, mx + 22, 740, 508, 40)
        para(tft, t, size=14, color=TEALD, bold=True, first=True)
        _, tfd = tb(s, mx + 22, 780, 508, 70)
        para(tfd, d, size=12.5, color=BODY, first=True, line=1.25)
        mx += 552 + 36

    # ---------------- 05 tech ----------------
    s = new()
    header(s, "CHẶNG 02 \u00b7 PHÂN TÍCH & THIẾT KẾ", "Công nghệ và công cụ sử dụng")
    footer(s, "05")
    rows = [
        ("Backend", "Java · Spring Boot", "Phát triển RESTful API và xử lý nghiệp vụ phía máy chủ."),
        ("Frontend", "Angular · TypeScript", "Xây dựng giao diện và logic tương tác phía người dùng."),
        ("Cơ sở dữ liệu", "MySQL · JPA/Hibernate", "Lưu trữ và ánh xạ 28 thực thể nghiệp vụ."),
        ("Bảo mật", "Spring Security · JWT", "Xác thực phiên và phân quyền theo vai trò."),
        ("Trí tuệ nhân tạo", "LLM openai/gpt-oss-120b (Groq)", "Trích xuất tiêu chí và sinh câu trả lời RAG."),
        ("Thanh toán", "VietQR · SePay Webhook", "Sinh mã QR và đối soát giao dịch tự động."),
        ("Quản lý lược đồ", "Flyway", "Quản lý phiên bản và migration cơ sở dữ liệu."),
        ("Kiểm thử & mã nguồn", "JUnit · Swagger · GitHub", "Kiểm thử API, tài liệu hóa và quản lý phiên bản."),
    ]
    table(s, 96, 250, [420, 540, 768], ["Thành phần", "Công nghệ", "Vai trò trong hệ thống"], rows, tbl_h=620)
    _, tf = tb(s, 96, 900, 1728, 70)
    para(tf, "Ghi chú: hệ thống dùng mô hình ngôn ngữ tương thích OpenAI API qua Groq; embedding mặc định là Local Hash 256 chiều, kèm bộ luật tiếng Việt làm phương án dự phòng.",
         size=11.5, color=MUTED, italic=True, first=True)

    # ---------------- 06 functional hierarchy ----------------
    s = new()
    header(s, "CHẶNG 02 \u00b7 PHÂN TÍCH & THIẾT KẾ", "Sơ đồ phân cấp chức năng")
    footer(s, "06")
    box(s, 96, 250, 1728, 74, fill=TINT, line=LINE2, line_w=1, radius=0.14)
    _, tf = tb(s, 122, 268, 1700, 44)
    para(tf, [("Dùng chung:   ", {"bold": True, "color": TEALD}),
              ("Đăng ký & xác thực OTP   ·   Đăng nhập / quên mật khẩu   ·   Hồ sơ cá nhân & ảnh đại diện   ·   Thông báo trong ứng dụng", {})],
         size=13, color=BODY, first=True)

    roles = [
        ("Người thuê", "RENTER", [
            "Tìm kiếm & lọc bài đăng", "Tìm phòng bằng ngôn ngữ tự nhiên", "Phòng yêu thích",
            "Gửi yêu cầu thuê / trả phòng", "Theo dõi hợp đồng, hóa đơn", "Nhắn tin & đánh giá phòng",
        ], "Trọng tâm: trải nghiệm tìm phòng và theo dõi quá trình thuê minh bạch."),
        ("Chủ trọ", "OWNER", [
            "Quản lý nhà trọ & phòng", "Đăng tin cho thuê", "Duyệt yêu cầu thuê / trả phòng",
            "Quản lý hợp đồng & người thuê", "Chốt điện nước, phát hành hóa đơn", "Nhận thanh toán & thống kê doanh thu",
        ], "Trọng tâm: quản lý tài sản và dòng tiền cho thuê theo từng kỳ."),
        ("Quản trị viên", "ADMIN", [
            "Quản lý tài khoản người dùng", "Kiểm duyệt bài đăng cho thuê", "Kiểm duyệt đánh giá vi phạm",
            "Giám sát nhà trọ, chủ trọ", "Xem thống kê tổng quan hệ thống",
        ], "Trọng tâm: giữ nền tảng minh bạch, an toàn và ổn định."),
    ]
    rx = 96
    for name, en, items, pin in roles:
        w = 552
        box(s, rx, 350, w, 610, fill=WHITE, line=LINE, line_w=1, radius=0.05)
        hd = box(s, rx, 350, w, 84, fill=TEAL, radius=0.05)
        tfh = hd.text_frame
        tfh.vertical_anchor = MSO_ANCHOR.MIDDLE
        tfh.margin_left = PX(22)
        para(tfh, name, size=17, color=WHITE, bold=True, first=True)
        para(tfh, en, size=11, color=TINT2, bold=False, line=1.0)
        bullets(s, rx + 22, 450, w - 44, 380, items, size=13)
        box(s, rx + 22, 878, w - 44, 1, fill=LINE, shape=MSO_SHAPE.RECTANGLE)
        _, tfn = tb(s, rx + 22, 890, w - 44, 60)
        para(tfn, pin, size=11.5, color=MUTED, first=True, line=1.25)
        rx += w + 36

    # ---------------- 07 architecture ----------------
    s = new()
    header(s, "CHẶNG 02 \u00b7 PHÂN TÍCH & THIẾT KẾ", "Kiến trúc tổng thể hệ thống")
    footer(s, "07")
    tiers = [
        ("Presentation", "LỚP GIAO DIỆN", ["Angular", "TypeScript", "Components", "Services", "HttpService"]),
        ("Business Logic", "LỚP NGHIỆP VỤ", ["Spring Boot", "Controllers", "Services", "DTOs", "Entities", "Mappers", "Validation"]),
        ("Data Access", "LỚP DỮ LIỆU", ["Spring Data JPA", "Hibernate", "Repositories", "MySQL", "Flyway"]),
    ]
    ty = 250
    th = 220
    for name, sub, items in tiers:
        box(s, 96, ty, 1310, th, fill=WHITE, line=LINE, line_w=1, radius=0.06)
        box(s, 96, ty, 10, th, fill=TEAL, radius=0.5)
        _, tf = tb(s, 130, ty + 40, 320, 80)
        para(tf, name, size=17, color=INK, bold=True, first=True)
        para(tf, sub, size=11, color=TEAL, bold=True, line=1.2)
        _, tfi = tb(s, 470, ty + 24, 900, th - 48, anchor=MSO_ANCHOR.MIDDLE)
        para(tfi, "   ".join("\u25cf " + i for i in items), size=12.5, color=TEALD, first=True, line=1.5)
        ty += th + 24
    side = [
        ("Bảo mật", "Spring Security + JWT, phiên không trạng thái, phân quyền theo vai trò."),
        ("Dịch vụ AI", "Groq API (gpt-oss-120b), tìm kiếm lai và sinh câu trả lời RAG."),
        ("Thanh toán", "VietQR + SePay Webhook, đối soát và ghi nhận giao dịch."),
        ("Tác vụ định kỳ", "Scheduler phát hành hóa đơn tháng và gửi email nhắc nợ."),
    ]
    sy = 250
    step = (220 * 3 + 48 - 36) / 4
    for t, d in side:
        box(s, 1430, sy, 394, step, fill=TINT, line=LINE2, line_w=1, radius=0.09)
        _, tf = tb(s, 1452, sy + 20, 350, 40)
        para(tf, t, size=14, color=TEALD, bold=True, first=True)
        _, tfd = tb(s, 1452, sy + 58, 350, step - 70)
        para(tfd, d, size=11.5, color=BODY, first=True, line=1.25)
        sy += step + 12

    # ---------------- 08 database ----------------
    s = new()
    header(s, "CHẶNG 02 \u00b7 PHÂN TÍCH & THIẾT KẾ", "Thiết kế cơ sở dữ liệu — 28 thực thể")
    footer(s, "08")
    groups = [
        ("A \u00b7 Tài khoản & xác thực", "Hồ sơ, vai trò và phiên đăng nhập.", "Accounts, Users, RefreshTokens, LoginOtpTokens"),
        ("B \u00b7 Địa điểm & phòng", "Nhà trọ, phòng, ảnh, tiện ích và người ở.", "Hostels, Rooms, RoomImages, Amenities, RoomAmenities, FavoriteRooms, RoomTenantAssignments"),
        ("C \u00b7 Bài đăng", "Tin cho thuê gắn với một phòng.", "Posts"),
        ("D \u00b7 Yêu cầu thuê & hợp đồng", "Yêu cầu thuê/trả phòng và hợp đồng hiệu lực.", "RentalRequests, RentalContracts"),
        ("E \u00b7 Đánh giá & tổng hợp AI", "Đánh giá và bản tóm tắt AI theo phòng.", "Reviews, RoomReviewSummaryStates"),
        ("F \u00b7 Hóa đơn & thanh toán", "Điện nước, hóa đơn, giao dịch và nhắc nợ.", "RoomUtilityBills, UtilityBills, UtilityBillPayments, PaymentReminderEmailLogs, UserBankAccounts"),
        ("G \u00b7 Thông báo", "Sự kiện thông báo gửi tới người dùng.", "Notifications"),
        ("H \u00b7 Trò chuyện", "Hội thoại và tin nhắn giữa hai bên.", "ChatConversations, ChatMessages"),
        ("I \u00b7 Tìm kiếm AI", "Tài liệu embedding, phiên và lượt hỏi–đáp.", "PostSearchDocuments, GeocodingCache, AiSearchConversations, AiSearchMessages"),
    ]
    gw = (1728 - 2 * 16) / 3
    for i, (t, d, names) in enumerate(groups):
        gx = 96 + (i % 3) * (gw + 16)
        gy = 250 + (i // 3) * 184
        box(s, gx, gy, gw, 172, fill=WHITE, line=LINE, line_w=1, radius=0.08)
        box(s, gx + 18, gy + 18, 9, 24, fill=TEALB, radius=0.5)
        _, tf = tb(s, gx + 38, gy + 14, gw - 56, 32)
        para(tf, t, size=13.5, color=TEALD, bold=True, first=True)
        _, tfd = tb(s, gx + 38, gy + 50, gw - 56, 30)
        para(tfd, d, size=11, color=MUTED, first=True, line=1.2)
        _, tfn = tb(s, gx + 38, gy + 84, gw - 56, 82)
        para(tfn, names, size=10.5, color=TEALD, first=True, line=1.3, name="Consolas")
    box(s, 96, 804, 1728, 140, fill=TINT, line=LINE2, line_w=1, radius=0.05)
    _, tf = tb(s, 122, 828, 1676, 100)
    para(tf, [("Quan hệ tiêu biểu: ", {"bold": True, "color": INK}),
              ("Accounts 1–1 Users  ·  Users 1–N Hostels  ·  Rooms N–N Amenities (qua RoomAmenities)  ·  RentalContracts 1–1 Reviews  ·  Posts 1–1 PostSearchDocuments.  ", {}),
              ("Ràng buộc: ", {"bold": True, "color": INK}),
              ("mỗi phòng tối đa một tin đang hoạt động và một hợp đồng đang hiệu lực.", {})],
         size=13, color=BODY, first=True, line=1.4)

    # ---------------- 09 business flow ----------------
    s = new()
    header(s, "CHẶNG 03 \u00b7 CƠ CHẾ NGHIỆP VỤ", "Tin đăng, hợp đồng và thanh toán tự động")
    footer(s, "09")
    flow1 = [
        ("1", "Tạo nhà trọ & phòng", "Kèm ảnh, tiện nghi và vị trí trên bản đồ.", False),
        ("2", "Đăng tin cho thuê", "Vòng đời: dự thảo → chờ duyệt → đăng tải.", False),
        ("3", "Người thuê gửi yêu cầu", "Yêu cầu lưu ở trạng thái PENDING.", False),
        ("4", "Chủ trọ duyệt yêu cầu", "Phòng sang RENTED, từ chối yêu cầu cạnh tranh.", False),
        ("5", "Hợp đồng ACTIVE tự động", "Sinh từ mẫu chuẩn khi yêu cầu được chấp nhận.", True),
    ]
    flow2 = [
        ("1", "Chốt chỉ số điện nước", "Chủ trọ nhập chỉ số theo kỳ.", False),
        ("2", "Phát hành hóa đơn tháng", "Tính tiền phòng và tiện ích theo định mức.", False),
        ("3", "Email nhắc nợ theo lịch", "Cảnh báo khi sắp đến hạn hoặc quá hạn.", False),
        ("4", "Quét QR (VietQR) để trả", "Mã QR kèm đúng số tiền và nội dung chuyển khoản.", False),
        ("5", "Webhook SePay đối soát → PAID", "Polling dự phòng khi webhook đến chậm.", True),
    ]
    flow_head(s, 250, "Vòng đời tin đăng & hợp đồng thuê")
    flow_row(s, 290, flow1)
    flow_head(s, 552, "Hóa đơn & thanh toán qua mã QR")
    flow_row(s, 592, flow2)
    box(s, 96, 858, 1728, 108, fill=TINT, line=LINE2, line_w=1, radius=0.07)
    _, tf = tb(s, 122, 876, 1676, 80)
    para(tf, [("Trạng thái nghiệp vụ trọng tâm: ", {"bold": True, "color": INK}),
              ("bài đăng DRAFT → PENDING_REVIEW → PUBLISHED → RENTED → HIDDEN/ARCHIVED;  hóa đơn PENDING_UTILITY → UNPAID → PAID/OVERDUE/CANCELLED;  hợp đồng DRAFT → PENDING_SIGNATURE → ACTIVE → COMPLETED/TERMINATED.", {})],
         size=12, color=BODY, first=True, line=1.4)

    # ---------------- 10 AI search ----------------
    s = new()
    header(s, "CHẶNG 04 \u00b7 TÍCH HỢP AI", "Tìm kiếm phòng bằng ngôn ngữ tự nhiên (RAG)")
    footer(s, "10")
    steps = [
        ("1", "Tiếp nhận yêu cầu", "Nhận câu hỏi qua API POST /api/ai/room-search.", False),
        ("2", "Hiểu câu hỏi (NLU)", "LLM trích xuất địa điểm, giá, diện tích, tiện ích.", False),
        ("3", "Kiểm chứng tiêu chí", "Loại bỏ giá trị do LLM suy diễn, thiếu bằng chứng.", False),
        ("4", "Lọc & xếp hạng", "Lọc cứng MySQL + vector 256 chiều, hợp nhất RRF.", False),
        ("5", "Sinh câu trả lời (RAG)", "Trả lời bám sát dữ liệu và lưu lịch sử hội thoại.", True),
    ]
    step_row(s, 250, steps, h=200)
    box(s, 96, 470, 1728, 132, fill=TINT, line=LINE2, line_w=1, radius=0.07)
    _, tf = tb(s, 122, 490, 1676, 100)
    para(tf, [("Ví dụ: ", {"bold": True, "color": INK}),
              ("“Tìm phòng gần Đại học Quy Nhơn, giá dưới 4 triệu, có máy lạnh”  →  ", {}),
              ("Ý định: SEARCH_ROOM   ·   Địa điểm: Đại học Quy Nhơn   ·   Giá tối đa: 4.000.000 đ   ·   Tiện ích: Máy lạnh", {"color": TEALD, "bold": True})],
         size=12.5, color=BODY, first=True, line=1.35)
    minis = [
        ("Truy xuất lai", "HybridRetriever kết hợp lọc có cấu trúc và tìm kiếm vector, RrfFusion hợp nhất thứ hạng rồi Reranker chấm lại."),
        ("Chống suy diễn", "Câu trả lời bị đối chiếu với dữ liệu truy xuất; mã tin đăng, giá hoặc địa điểm sai sẽ bị loại bỏ."),
        ("Dự phòng khi LLM lỗi", "Chuyển sang bộ luật tiếng Việt và embedding cục bộ, hoặc mẫu câu trả lời có sẵn."),
    ]
    mx = 96
    for t, d in minis:
        box(s, mx, 626, 552, 176, fill=TINT, line=LINE2, line_w=1, radius=0.09)
        _, tft = tb(s, mx + 22, 648, 508, 40)
        para(tft, t, size=14, color=TEALD, bold=True, first=True)
        _, tfd = tb(s, mx + 22, 688, 508, 100)
        para(tfd, d, size=12, color=BODY, first=True, line=1.3)
        mx += 552 + 36

    # ---------------- 11 ABSA ----------------
    s = new()
    header(s, "CHẶNG 04 \u00b7 TÍCH HỢP AI", "Tổng hợp đánh giá phòng theo khía cạnh (ABSA)")
    footer(s, "11")
    steps = [
        ("1", "Đánh dấu DIRTY", "Khi đánh giá được thêm, sửa hoặc kiểm duyệt.", False),
        ("2", "Lấy đánh giá hợp lệ", "Đọc nội dung và số sao đang hiển thị.", False),
        ("3", "Phân tích khía cạnh", "Từ điển + luật trích xuất cảm xúc và dẫn chứng.", False),
        ("4", "Tổng hợp bằng chứng", "Chỉ ghi nhận khía cạnh có ≥ 2 dẫn chứng cùng chiều.", False),
        ("5", "Sinh & kiểm chứng tóm tắt", "Lưu READY / FAILED vào bảng trạng thái.", True),
    ]
    step_row(s, 250, steps, h=200)
    box(s, 96, 456, 840, 520, fill=WHITE, line=LINE, line_w=1, radius=0.06)
    card_title(s, 122, 482, 788, "Ví dụ phân tích một đánh giá")
    _, tf = tb(s, 122, 520, 790, 40)
    para(tf, "“Phòng sạch sẽ, vị trí thuận tiện nhưng wifi khá yếu.”", size=12.5, color=BODY, first=True)
    table(s, 122, 568, [250, 360, 180],
          ["Khía cạnh", "Nội dung dẫn chứng", "Cảm xúc"],
          [("Vệ sinh", "Phòng sạch sẽ", "POSITIVE"), ("Vị trí", "Vị trí thuận tiện", "POSITIVE"), ("Tiện ích", "Wifi khá yếu", "NEGATIVE")],
          emo_col=True, tbl_h=200)
    box(s, 122, 900, 790, 1, fill=LINE, shape=MSO_SHAPE.RECTANGLE)
    _, tf = tb(s, 122, 910, 790, 50)
    para(tf, "Kết quả phân tích lưu kèm dẫn chứng để đối chiếu với nội dung đánh giá gốc.", size=11.5, color=MUTED, first=True)

    box(s, 960, 456, 864, 520, fill=TINT, line=LINE2, line_w=1, radius=0.06)
    card_title(s, 986, 482, 812, "Đặc điểm phương pháp")
    bullets(s, 986, 528, 816, 340, [
        [("Phân tích ", {}), ("10 khía cạnh", {"bold": True}), (": vị trí, vệ sinh, không gian, giá, an ninh, tiếng ồn…", {})],
        [("Ưu điểm/hạn chế chỉ nêu khi có ", {}), ("tối thiểu 2 dẫn chứng", {"bold": True}), (" và một chiều cảm xúc chiếm ưu thế.", {})],
        [("Trạng thái tổng hợp: ", {}), ("DIRTY → READY / FAILED", {"bold": True}), (", tự làm mới khi đánh giá thay đổi.", {})],
        "Bản tóm tắt luôn bám theo dẫn chứng đã trích xuất, hạn chế thông tin không có căn cứ.",
    ], size=13)
    box(s, 986, 900, 812, 1, fill=LINE, shape=MSO_SHAPE.RECTANGLE)
    _, tf = tb(s, 986, 910, 812, 50)
    para(tf, "Giúp người thuê nắm nhanh chất lượng phòng mà không cần đọc toàn bộ bình luận.", size=11.5, color=MUTED, first=True)

    # ---------------- 12 renter UI ----------------
    s = new()
    header(s, "CHẶNG 05 \u00b7 KẾT QUẢ SẢN PHẨM", "Giao diện Người thuê & trợ lý AI")
    footer(s, "12")
    shots = [
        (UI / "renter-home.png", "Trang chủ & tìm kiếm phòng"),
        (UI / "room-detail.png", "Chi tiết phòng & tiện ích"),
        (UI / "renter-ai-search.png", "Trợ lý AI tìm phòng"),
    ]
    shot_row(s, 250, shots, 508)
    minis = [
        ("Tìm kiếm trực quan", "Lọc theo giá, diện tích, tiện nghi và vị trí trên bản đồ."),
        ("Thông tin đầy đủ", "Ảnh phòng, tiện nghi, đánh giá và vị trí trên cùng một trang."),
        ("Trợ lý AI", "Nhập câu tiếng Việt tự nhiên, nhận gợi ý kèm lý do phù hợp."),
    ]
    mini_row(s, 796, minis)

    # ---------------- 13 payment & admin ----------------
    s = new()
    header(s, "CHẶNG 05 \u00b7 KẾT QUẢ SẢN PHẨM", "Thanh toán QR & phân hệ Quản trị viên")
    footer(s, "13")
    shots = [
        (UI / "renter-invoice.png", "Hóa đơn & thanh toán VietQR"),
        (UI / "renter-contracts.png", "Quản lý hợp đồng thuê"),
        (UI / "admin-dashboard.png", "Bảng điều khiển quản trị"),
    ]
    shot_row(s, 250, shots, 508)
    minis = [
        ("Thanh toán tự động", "Mã VietQR kèm số tiền và nội dung; SePay đối soát và cập nhật PAID."),
        ("Nhắc nợ chủ động", "Email nhắc tự động theo lịch, giảm việc nhắc nhở thủ công."),
        ("Quản trị & kiểm duyệt", "Quản lý tài khoản, kiểm duyệt tin đăng và giám sát hoạt động."),
    ]
    mini_row(s, 796, minis)

    # ---------------- 14 testing ----------------
    s = new()
    header(s, "CHẶNG 06 \u00b7 KIỂM THỬ & ĐÁNH GIÁ", "Kết quả kiểm thử hệ thống")
    footer(s, "14")
    st = [("25/25", "Kịch bản kiểm thử chức năng theo vai trò đều đạt."),
          ("221", "Kiểm thử nhóm AI và tổng hợp đánh giá đạt (198 + 4 + 19)."),
          ("0", "Kiểm thử thất bại được ghi nhận trong các bộ đã chạy.")]
    sx = 96
    for n, l in st:
        box(s, sx, 250, 552, 180, fill=TINT, line=LINE2, line_w=1, radius=0.08)
        _, tfn = tb(s, sx + 30, 280, 492, 60)
        para(tfn, n, size=34, color=TEAL, bold=True, first=True)
        _, tfl = tb(s, sx + 30, 356, 492, 60)
        para(tfl, l, size=12.5, color=BODY, first=True, line=1.25)
        sx += 552 + 36

    box(s, 96, 470, 840, 500, fill=WHITE, line=LINE, line_w=1, radius=0.06)
    card_title(s, 122, 496, 788, "Nhóm nội dung đã kiểm thử")
    bullets(s, 122, 542, 790, 330, [
        "Đăng ký, đăng nhập và quản lý tài khoản (kể cả trường hợp trùng dữ liệu).",
        "Quản lý nhà trọ, phòng, tiện ích và phân quyền theo chủ sở hữu.",
        "Đăng tin, tìm kiếm phòng và gửi/duyệt yêu cầu thuê.",
        "Chốt điện nước, phát hành hóa đơn và webhook thanh toán SePay.",
        "Trích xuất tiêu chí AI, kiểm chứng dữ liệu và các phương án dự phòng.",
    ], size=13)
    box(s, 122, 900, 790, 1, fill=LINE, shape=MSO_SHAPE.RECTANGLE)
    _, tf = tb(s, 122, 910, 790, 50)
    para(tf, [("Kết quả: ", {"bold": True, "color": INK}), ("toàn bộ kịch bản đã xây dựng đều đạt; chưa đo chỉ số định lượng cho mô hình AI.", {})], size=11.5, color=MUTED, first=True)

    box(s, 960, 470, 864, 500, fill=TINT, line=LINE2, line_w=1, radius=0.06)
    donut(s, 1000, 546, 200, "100%")
    _, tf = tb(s, 1240, 566, 560, 60)
    para(tf, "Tỉ lệ đạt kiểm thử", size=15, color=TEALD, bold=True, first=True)
    _, tfd = tb(s, 1240, 606, 560, 80)
    para(tfd, "Toàn bộ kịch bản đã xây dựng vượt qua kiểm thử theo kết quả mong đợi.", size=12.5, color=BODY, first=True, line=1.25)
    numdot(s, 1000, 850, 40, "i", fill=TEAL)
    _, tf = tb(s, 1054, 846, 746, 110)
    para(tf, [("Đồ án ", {}), ("chưa đo Precision/Recall/F1", {"bold": True, "color": INK}),
              (" cho mô hình AI do chưa có tập dữ liệu gán nhãn độc lập; kết quả phản ánh đúng hành vi đã thiết kế.", {})],
         size=12, color=BODY, first=True, line=1.3)

    # ---------------- 15 conclusion ----------------
    s = new()
    header(s, "CHẶNG 07 & 08 \u00b7 KẾT LUẬN & HƯỚNG PHÁT TRIỂN", "Kết quả, hạn chế và hướng phát triển")
    footer(s, "15")
    cols = [
        ("Kết quả đạt được", False, [
            "Hoàn thiện nền tảng Client–Server: Angular – Spring Boot – MySQL.",
            "Quản lý trọn vẹn nhà trọ, phòng, tin đăng, yêu cầu thuê và hợp đồng.",
            "Tự động hóa hóa đơn, thanh toán VietQR và nhắc nợ qua email.",
            "Hai chức năng AI: tìm phòng ngôn ngữ tự nhiên và tổng hợp đánh giá.",
        ], "Điểm nhấn: nền tảng quản lý phòng trọ tích hợp AI trong khuôn khổ đồ án."),
        ("Hạn chế", True, [
            "Chưa đánh giá định lượng chất lượng các chức năng AI.",
            "Xử lý ngôn ngữ dự phòng còn phụ thuộc bộ quy tắc.",
            "Embedding Local Hash 256 chiều còn hạn chế về ngữ nghĩa sâu.",
            "Dữ liệu địa điểm, tiện ích chưa được chuẩn hóa đầy đủ.",
            "Hiệu năng và trải nghiệm người dùng chưa đo lường toàn diện.",
        ], "Phần lớn hạn chế xuất phát từ dữ liệu và cấu hình AI hiện tại."),
        ("Hướng phát triển", False, [
            "Xây dựng bộ dữ liệu gán nhãn để đo Precision / Recall / F1.",
            "Mở rộng từ điển và xử lý câu phủ định, nhiều điều kiện.",
            "Thử nghiệm embedding chuyên dụng cho tiếng Việt.",
            "Ứng dụng chỉ mục vector (ANN) để tối ưu truy xuất.",
            "Đo hiệu năng, chi phí LLM và đánh giá với người dùng thật.",
        ], "Ưu tiên: chuẩn hóa dữ liệu và đo lường chất lượng AI."),
    ]
    cx = 96
    for title, tint, items, pin in cols:
        w = 552
        fill = TINT if tint else WHITE
        line = LINE2 if tint else LINE
        box(s, cx, 250, w, 720, fill=fill, line=line, line_w=1, radius=0.05)
        card_title(s, cx + 26, 278, w - 52, title)
        bullets(s, cx + 26, 324, w - 52, 520, items, size=13)
        box(s, cx + 26, 878, w - 52, 1, fill=LINE, shape=MSO_SHAPE.RECTANGLE)
        _, tf = tb(s, cx + 26, 890, w - 52, 66)
        para(tf, pin, size=11.5, color=MUTED, first=True, line=1.25)
        cx += w + 36

    # ---------------- 16 thanks ----------------
    s = new()
    box(s, 0, 0, 1920, 1080, fill=DARK, shape=MSO_SHAPE.RECTANGLE)
    box(s, 1180, -300, 900, 900, fill=None, line=RGBColor(0x1B, 0x5A, 0x55), line_w=2, shape=MSO_SHAPE.OVAL)
    box(s, -200, 640, 620, 620, fill=None, line=RGBColor(0x16, 0x4A, 0x46), line_w=2, shape=MSO_SHAPE.OVAL)
    lw = Image.open(BR / "logo-dh-quy-nhon.png").size
    rw = Image.open(BR / "logo-khoa-cntt.png").size
    add_logo(s, BR / "logo-dh-quy-nhon.png", 70, 44, 92)
    w2 = 92 * rw[0] / rw[1]
    add_logo(s, BR / "logo-khoa-cntt.png", 1920 - 70 - w2, 44, 92)
    _, tf = tb(s, 0, 300, 1920, 50, align=PP_ALIGN.CENTER)
    para(tf, "RENTALHUB \u00b7 ĐỒ ÁN TỐT NGHIỆP", size=15, color=TEALB, bold=True, first=True, align=PP_ALIGN.CENTER)
    _, tf = tb(s, 220, 372, 1480, 200, align=PP_ALIGN.CENTER)
    para(tf, "Em xin chân thành cảm ơn Quý Thầy Cô và Hội đồng đã lắng nghe!", size=38, color=WHITE, bold=True, first=True, align=PP_ALIGN.CENTER, line=1.18)
    _, tf = tb(s, 0, 600, 1920, 60, align=PP_ALIGN.CENTER)
    para(tf, "Kính mong nhận được ý kiến đóng góp từ Quý Thầy Cô", size=22, color=TINT2, italic=True, first=True, align=PP_ALIGN.CENTER)
    _, tf = tb(s, 0, 960, 1920, 40, align=PP_ALIGN.CENTER)
    para(tf, "Phạm Văn Tri \u00b7 KTPM K45 \u00b7 Khoa Công nghệ thông tin", size=14, color=RGBColor(0xA7, 0xF3, 0xD0), first=True, align=PP_ALIGN.CENTER)

    prs.save(str(OUT))
    print("đã ghi", OUT, "-", len(prs.slides._sldIdLst), "slide")


# ---------------- composite builders ----------------
def table(slide, x, y, widths, headers, rows, emo_col=False, tbl_h=None):
    total = sum(widths)
    nrows = len(rows) + 1
    rowh = 46
    h = (tbl_h if tbl_h else nrows * rowh)
    gt = slide.shapes.add_table(nrows, len(headers), PX(x), PX(y), PX(total), PX(h))
    t = gt.table
    t.first_row = True
    t.horz_banding = False
    for i, w in enumerate(widths):
        t.columns[i].width = PX(w)
    for c, htxt in enumerate(headers):
        cell = t.cell(0, c)
        cell.fill.solid()
        cell.fill.fore_color.rgb = TEAL
        cell.margin_left = PX(14)
        cell.margin_right = PX(8)
        cell.margin_top = PX(6)
        cell.margin_bottom = PX(6)
        p = cell.text_frame.paragraphs[0]
        run(p, htxt, size=13, color=WHITE, bold=True)
    for r, row in enumerate(rows, start=1):
        for c, val in enumerate(row):
            cell = t.cell(r, c)
            cell.fill.solid()
            cell.fill.fore_color.rgb = TINT if r % 2 == 0 else WHITE
            cell.margin_left = PX(14)
            cell.margin_right = PX(8)
            cell.margin_top = PX(6)
            cell.margin_bottom = PX(6)
            cell.vertical_anchor = MSO_ANCHOR.MIDDLE
            p = cell.text_frame.paragraphs[0]
            if c == 0:
                run(p, val, size=12.5, color=INK, bold=True)
            elif emo_col and c == 2:
                run(p, val, size=12, color=GREEN if val == "POSITIVE" else RED, bold=True)
            else:
                run(p, val, size=12, color=BODY)
    return t


def flow_head(slide, y, text):
    box(slide, 96, y + 8, 14, 14, fill=TEALB, radius=0.25)
    _, tf = tb(slide, 122, y, 1600, 40)
    para(tf, text, size=15, color=TEALD, bold=True, first=True)


def flow_row(slide, y, nodes):
    n = len(nodes)
    gap = 40
    w = (1728 - (n - 1) * gap) / n
    x = 96
    for num, title, sub, end in nodes:
        fill = TEAL if end else WHITE
        line = TEAL if end else LINE
        box(slide, x, y, w, 244, fill=fill, line=line, line_w=1, radius=0.09)
        numdot(slide, x + 20, y + 16, 40, num, fill=WHITE if end else TEAL, fg=TEAL if end else WHITE)
        _, tf = tb(slide, x + 20, y + 66, w - 40, 72)
        para(tf, title, size=13.5, color=WHITE if end else INK, bold=True, first=True, line=1.2)
        _, tf = tb(slide, x + 20, y + 146, w - 40, 94)
        para(tf, sub, size=11.5, color=TINT2 if end else BODY, first=True, line=1.25)
        if x + w < 1824:
            _, tfa = tb(slide, x + w, y + 100, gap, 60, align=PP_ALIGN.CENTER)
            para(tfa, "\u2192", size=20, color=TEAL, bold=True, first=True, align=PP_ALIGN.CENTER)
        x += w + gap


def step_row(slide, y, steps, h=200):
    n = len(steps)
    gap = 16
    w = (1728 - (n - 1) * gap) / n
    x = 96
    for num, title, sub, end in steps:
        fill = TEAL if end else TINT
        line = TEAL if end else LINE2
        box(slide, x, y, w, h, fill=fill, line=line, line_w=1, radius=0.08)
        numdot(slide, x + 18, y + 14, 38, num, fill=WHITE if end else TEAL, fg=TEAL if end else WHITE, size=13)
        _, tf = tb(slide, x + 18, y + 56, w - 36, 68)
        para(tf, title, size=13, color=WHITE if end else INK, bold=True, first=True, line=1.2)
        _, tf = tb(slide, x + 18, y + 126, w - 36, h - 136)
        para(tf, sub, size=11, color=TINT2 if end else BODY, first=True, line=1.25)
        x += w + gap


def shot_row(slide, y, shots, h):
    n = len(shots)
    gap = 24
    w = (1728 - (n - 1) * gap) / n
    x = 96
    cap = 46
    for path, capt in shots:
        box(slide, x, y, w, h, fill=WHITE, line=LINE, line_w=1.25, radius=0.05)
        add_cover_pic(slide, path, x + 2, y + 2, w - 4, h - cap - 2)
        cbar = box(slide, x, y + h - cap, w, cap, fill=TEAL, radius=0.03)
        tfc = cbar.text_frame
        tfc.vertical_anchor = MSO_ANCHOR.MIDDLE
        para(tfc, capt, size=13.5, color=WHITE, bold=True, first=True, align=PP_ALIGN.CENTER)
        x += w + gap


def mini_row(slide, y, minis, h=150):
    n = len(minis)
    gap = 36
    w = (1728 - (n - 1) * gap) / n
    x = 96
    for t, d in minis:
        box(slide, x, y, w, h, fill=TINT, line=LINE2, line_w=1, radius=0.09)
        _, tf = tb(slide, x + 22, y + 20, w - 44, 40)
        para(tf, t, size=14, color=TEALD, bold=True, first=True)
        _, tf = tb(slide, x + 22, y + 60, w - 44, h - 70)
        para(tf, d, size=12.5, color=BODY, first=True, line=1.3)
        x += w + gap


def donut(slide, x, y, d, label):
    box(slide, x, y, d, d, fill=TINT2, shape=MSO_SHAPE.OVAL)
    box(slide, x + d * 0.14, y + d * 0.14, d * 0.72, d * 0.72, fill=WHITE, shape=MSO_SHAPE.OVAL)
    _, tf = tb(slide, x, y + d * 0.32, d, d * 0.36, align=PP_ALIGN.CENTER)
    para(tf, label, size=26, color=TEAL, bold=True, first=True, align=PP_ALIGN.CENTER)


if __name__ == "__main__":
    build()
