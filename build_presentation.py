# -*- coding: utf-8 -*-
"""
RentalHub — dựng bộ slide bảo vệ đồ án (phiên bản mới).

Quy trình:
  1. Mở presentation_slides/index.html bằng Playwright (Chrome).
  2. Kiểm tra bố cục: tràn khung, ảnh lỗi, lỗi console, request thất bại.
  3. Chụp từng slide ở 1920x1080 @2x -> _presentation_render/slide-NN.png
  4. Xuất PDF 16:9 (1920x1080).
  5. Xuất PPTX 16:9 (13,333 x 7,5 in), mỗi slide một ảnh full-bleed.
"""
from pathlib import Path
import json
import sys

ROOT = Path(__file__).resolve().parent
SLIDES = ROOT / "presentation_slides"
INDEX = SLIDES / "index.html"
OUT_DIR = ROOT / "_presentation_render"
PDF_OUT = ROOT / "DATN_RentalHub_BaoVe.pdf"
PPTX_OUT = ROOT / "DATN_RentalHub_BaoVe.pptx"

W, H, DSF = 1920, 1080, 2


def audit_and_capture():
    from playwright.sync_api import sync_playwright

    OUT_DIR.mkdir(exist_ok=True)

    console_errors, page_errors, failed_requests = [], [], []

    with sync_playwright() as p:
        browser = p.chromium.launch(channel="chrome")
        page = browser.new_page(viewport={"width": W, "height": H}, device_scale_factor=DSF)

        page.on("console", lambda m: console_errors.append(m.text) if m.type == "error" else None)
        page.on("pageerror", lambda e: page_errors.append(str(e)))
        page.on("requestfailed", lambda r: failed_requests.append(r.url))

        page.goto(INDEX.as_uri(), wait_until="load")
        page.evaluate("document.fonts && document.fonts.ready")
        page.wait_for_timeout(400)
        page.evaluate("document.body.classList.add('no-ui')")

        total = page.evaluate("window.__deck.total")
        print(f"[i] tổng số slide = {total}")

        issues = []
        for i in range(total):
            page.evaluate(f"window.__deck.goTo({i})")
            page.wait_for_timeout(180)

            info = page.evaluate(
                """() => {
                  const s = document.querySelector('.slide.is-active');
                  const r = s.getBoundingClientRect();
                  const out = [];
                  s.querySelectorAll('.card,.mini,.node,.step,.ent,.tier,.shot,.stat,table,.role,.toc-item')
                    .forEach(el => {
                      const b = el.getBoundingClientRect();
                      if (b.bottom > r.bottom + 2 || b.right > r.right + 2 ||
                          b.top < r.top - 2 || b.left < r.left - 2) {
                        out.push(el.className);
                      }
                    });
                  return {
                    slide: s.dataset.slide,
                    overflow: (() => {
                      const kids = Array.from(s.children).filter(el => {
                        const pos = getComputedStyle(el).position;
                        return pos !== 'absolute' && pos !== 'fixed';
                      });
                      return kids.some(el => {
                        const b = el.getBoundingClientRect();
                        return b.bottom > r.bottom + 2 || b.right > r.right + 2;
                      });
                    })(),
                    out: out
                  };
                }"""
            )
            if info["overflow"] or info["out"]:
                issues.append(info)

            page.screenshot(path=str(OUT_DIR / f"slide-{i + 1:02d}.png"))

        broken = page.evaluate(
            "() => Array.from(document.images).filter(im => !im.complete || im.naturalWidth === 0).map(im => im.src)"
        )

        print("[i] ảnh lỗi:", broken or "không có")
        print("[i] lỗi bố cục:", json.dumps(issues, ensure_ascii=False) if issues else "không có")
        print("[i] lỗi console:", console_errors or "không có")
        print("[i] lỗi JS:", page_errors or "không có")
        print("[i] request thất bại:", failed_requests or "không có")

        # ---- PDF 16:9 ----
        pdf_page = browser.new_page()
        pdf_page.goto(INDEX.as_uri(), wait_until="load")
        pdf_page.evaluate("document.fonts && document.fonts.ready")
        pdf_page.wait_for_timeout(400)
        pdf_page.pdf(
            path=str(PDF_OUT),
            width=f"{W}px",
            height=f"{H}px",
            print_background=True,
            margin={"top": "0", "bottom": "0", "left": "0", "right": "0"},
        )
        print("[i] đã ghi", PDF_OUT)

        browser.close()

    ok = not (issues or broken or console_errors or page_errors or failed_requests)
    return ok


def build_pptx():
    from pptx import Presentation
    from pptx.util import Inches

    prs = Presentation()
    prs.slide_width = Inches(13.333)
    prs.slide_height = Inches(7.5)
    blank = prs.slide_layouts[6]

    pngs = sorted(OUT_DIR.glob("slide-*.png"))
    for png in pngs:
        slide = prs.slides.add_slide(blank)
        slide.shapes.add_picture(
            str(png), 0, 0, width=prs.slide_width, height=prs.slide_height
        )
    prs.save(str(PPTX_OUT))
    print(f"[i] đã ghi {PPTX_OUT} ({len(pngs)} slide)")


if __name__ == "__main__":
    ok = audit_and_capture()
    build_pptx()
    print("[=] HOÀN TẤT" if ok else "[!] CÓ CẢNH BÁO BỐ CỤC — xem log phía trên")
    sys.exit(0)
