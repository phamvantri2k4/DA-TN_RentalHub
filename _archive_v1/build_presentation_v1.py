# -*- coding: utf-8 -*-
"""Render the RentalHub HTML deck to a 16:9 PDF and a high-resolution PPTX.

Pipeline:
  1. Open presentation_slides/index.html in Chrome (Playwright).
  2. For every slide: audit layout (overflow, broken images, console errors)
     and capture a 2x PNG screenshot at 1920x1080.
  3. Export the print stylesheet to PDF (one 16:9 page per slide).
  4. Build DATN_RentalHub_BaoVe.pptx, one full-bleed slide image per page.
"""
import asyncio
import sys
from pathlib import Path

from playwright.async_api import async_playwright
from pptx import Presentation
from pptx.util import Emu

ROOT = Path(__file__).resolve().parent
WEB = ROOT / "presentation_slides"
HTML = WEB / "index.html"
PREVIEW = ROOT / "_presentation_render"
PDF_OUT = ROOT / "DATN_RentalHub_BaoVe.pdf"
PPTX_OUT = ROOT / "DATN_RentalHub_BaoVe.pptx"

WIDTH, HEIGHT = 1920, 1080
EXPECTED = 16
SLIDE_W, SLIDE_H = 12_192_000, 6_858_000  # 13.333 x 7.5 in (16:9)

AUDIT_JS = """
() => {
  const slide = document.querySelector('.slide.is-active');
  const sr = slide.getBoundingClientRect();
  const issues = [];
  const seen = new Set();
  for (const el of slide.querySelectorAll('*')) {
    const r = el.getBoundingClientRect();
    if (r.width === 0 && r.height === 0) continue;
    const top = r.top - sr.top;
    const left = r.left - sr.left;
    const bottom = r.bottom - sr.top;
    const right = r.right - sr.left;
    if (bottom > 1082 || right > 1922 || top < -2 || left < -2) {
      const key = el.tagName + '.' + (el.className || '');
      if (!seen.has(key)) {
        seen.add(key);
        issues.push({
          tag: el.tagName,
          cls: (el.className || '').toString().slice(0, 60),
          text: (el.textContent || '').trim().slice(0, 50),
          box: [Math.round(left), Math.round(top), Math.round(right), Math.round(bottom)]
        });
      }
    }
  }
  const scrollers = [];
  for (const el of slide.querySelectorAll('*')) {
    const st = getComputedStyle(el);
    const clipsY = st.overflowY === 'hidden' || st.overflowY === 'clip';
    const clipsX = st.overflowX === 'hidden' || st.overflowX === 'clip';
    if (clipsY && el.clientHeight > 0 && el.scrollHeight > el.clientHeight + 3) {
      scrollers.push('Y:' + (el.className || el.tagName).toString().slice(0, 50));
    }
    if (clipsX && el.clientWidth > 0 && el.scrollWidth > el.clientWidth + 3) {
      scrollers.push('X:' + (el.className || el.tagName).toString().slice(0, 50));
    }
  }
  const broken = [...slide.querySelectorAll('img')]
    .filter(i => !i.complete || !i.naturalWidth).map(i => i.src);
  return { issues, scrollers, broken,
           slideOverflow: slide.scrollHeight > slide.clientHeight + 3 };
}
"""


async def render():
    PREVIEW.mkdir(parents=True, exist_ok=True)
    async with async_playwright() as pw:
        browser = await pw.chromium.launch(channel="chrome")
        page = await browser.new_page(
            viewport={"width": WIDTH, "height": HEIGHT}, device_scale_factor=2
        )
        console_errors, failed_requests = [], []
        page.on("console", lambda m: console_errors.append(m.text) if m.type == "error" else None)
        page.on("requestfailed", lambda r: failed_requests.append(r.url))
        await page.goto(HTML.as_uri(), wait_until="networkidle")
        await page.evaluate(
            """async () => {
                await document.fonts.ready;
                await Promise.all(Array.from(document.images).map(i => i.decode().catch(() => {})));
            }"""
        )
        await page.evaluate("() => document.body.classList.add('no-ui')")

        count = await page.evaluate("() => window.__deck.count")
        if count != EXPECTED:
            raise RuntimeError(f"Expected {EXPECTED} slides, found {count}")

        problems = []
        for i in range(count):
            await page.evaluate("i => window.__deck.show(i)", i)
            await page.wait_for_timeout(70)
            res = await page.evaluate(AUDIT_JS)
            if res["broken"]:
                problems.append(f"slide {i+1}: broken images {res['broken']}")
            if res["slideOverflow"]:
                problems.append(f"slide {i+1}: slide content overflows the canvas")
            if res["scrollers"]:
                problems.append(f"slide {i+1}: clipped content in {res['scrollers']}")
            if res["issues"]:
                for it in res["issues"]:
                    problems.append(
                        f"slide {i+1}: {it['tag']}.{it['cls']} '{it['text']}' box={it['box']}"
                    )
            await page.screenshot(
                path=PREVIEW / f"slide-{i+1:02d}.png",
                clip={"x": 0, "y": 0, "width": WIDTH, "height": HEIGHT},
            )

        if console_errors:
            problems.append("console errors: " + " | ".join(console_errors))
        if failed_requests:
            problems.append("failed requests: " + " | ".join(failed_requests))

        # Export exactly the print stylesheet: one 16:9 page per slide.
        await page.evaluate("() => window.__deck.show(0)")
        await page.emulate_media(media="print")
        await page.pdf(
            path=str(PDF_OUT),
            width=f"{WIDTH}px",
            height=f"{HEIGHT}px",
            print_background=True,
            prefer_css_page_size=True,
            scale=1,
        )
        await browser.close()

    if problems:
        print("LAYOUT PROBLEMS DETECTED:")
        for p in problems:
            print("  -", p)
    else:
        print("Layout audit: no overflow, broken images or console errors.")
    return count, problems


def export_pptx(count):
    prs = Presentation()
    prs.slide_width = Emu(SLIDE_W)
    prs.slide_height = Emu(SLIDE_H)
    blank = prs.slide_layouts[6]
    for i in range(1, count + 1):
        image = PREVIEW / f"slide-{i:02d}.png"
        if not image.is_file():
            raise FileNotFoundError(image)
        slide = prs.slides.add_slide(blank)
        pic = slide.shapes.add_picture(str(image), 0, 0, width=Emu(SLIDE_W), height=Emu(SLIDE_H))
        pic._element.nvPicPr.cNvPr.set("descr", f"RentalHub - slide {i:02d}/{count}")
    prs.core_properties.title = "RentalHub - Bao cao bao ve do an tot nghiep"
    prs.core_properties.author = "Pham Van Tri"
    prs.core_properties.subject = (
        "Xay dung he thong ho tro ket noi dang bai cho thue va quan ly phong tro thong minh"
    )
    prs.save(PPTX_OUT)
    print(f"PPTX: {PPTX_OUT} ({PPTX_OUT.stat().st_size:,} bytes)")


async def main():
    count, problems = await render()
    export_pptx(count)
    print(f"PDF:  {PDF_OUT} ({PDF_OUT.stat().st_size:,} bytes)")
    print(f"Slides rendered: {count}")
    if problems:
        sys.exit(1)


if __name__ == "__main__":
    asyncio.run(main())
