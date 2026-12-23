"""Stitches the 20 isolated Front-3/4 and Rear-3/4 thumbnails into two labeled 5x4 contact sheets."""
from __future__ import annotations

import json
import os
from PIL import Image, ImageDraw, ImageFont

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
OUT_DIR = os.path.join(SCRIPT_DIR, "output")
MANIFEST_PATH = os.path.join(OUT_DIR, "pack_manifest.json")
RENDERS_DIR = os.path.join(OUT_DIR, "renders")
THUMBS_DIR = os.path.join(RENDERS_DIR, "thumbs")


def _load_font(size: int):
    for path in (
        r"C:\Windows\Fonts\segoeui.ttf",
        r"C:\Windows\Fonts\arial.ttf",
        r"C:\Windows\Fonts\consola.ttf",
    ):
        if os.path.isfile(path):
            try:
                return ImageFont.truetype(path, size)
            except Exception:
                pass
    return ImageFont.load_default()


def make_sheet(houses: list, suffix: str, out_name: str, banner_title: str) -> str:
    cols, rows = 5, 4
    tw, th = 560, 420
    pad = 12
    banner_h = 56
    label_h = 44
    cell_w = tw
    cell_h = th + label_h
    W = pad + cols * (cell_w + pad)
    H = banner_h + pad + rows * (cell_h + pad)

    canvas = Image.new("RGB", (W, H), (22, 26, 33))
    draw = ImageDraw.Draw(canvas)
    f_banner = _load_font(26)
    f_title = _load_font(17)
    f_sub = _load_font(13)

    draw.rectangle([0, 0, W, banner_h], fill=(30, 36, 46))
    draw.text((18, 13), banner_title, fill=(240, 244, 248), font=f_banner)

    for idx, h in enumerate(houses):
        c = idx % cols
        r = idx // cols
        x0 = pad + c * (cell_w + pad)
        y0 = banner_h + pad + r * (cell_h + pad)

        img_path = os.path.join(THUMBS_DIR, f"{h['slug']}_{suffix}.png")
        if os.path.isfile(img_path):
            im = Image.open(img_path).convert("RGB").resize((tw, th), Image.Resampling.LANCZOS)
            canvas.paste(im, (x0, y0))

        draw.rectangle([x0, y0 + th, x0 + cell_w, y0 + cell_h], fill=(32, 38, 48))
        badge_color = (82, 160, 118) if h["stories"] == "1-story" else (86, 132, 198)
        draw.rectangle([x0, y0 + th, x0 + 6, y0 + cell_h], fill=badge_color)

        dims = "x".join(str(d) for d in h["dimensions_whd"])
        line1 = f"{h['index']:02d}. {h['title']}"
        line2 = f"{h['stories']} | {h['shape']} | {dims} | {h['blocks']} blks"
        draw.text((x0 + 12, y0 + th + 4), line1, fill=(244, 246, 250), font=f_title)
        draw.text((x0 + 12, y0 + th + 24), line2, fill=(176, 188, 204), font=f_sub)

    out_path = os.path.join(RENDERS_DIR, out_name)
    canvas.save(out_path, optimize=True)
    print(f"[SHEET] Saved {out_path} ({W}x{H})")
    return out_path


def main() -> int:
    with open(MANIFEST_PATH, "r", encoding="utf-8") as mf:
        houses = json.load(mf)["houses"]
    make_sheet(
        houses,
        "front",
        "contact_sheet_front.png",
        "Medieval Slate House Asset Pack (20 Houses) — Front 3/4 Views",
    )
    make_sheet(
        houses,
        "rear",
        "contact_sheet_rear.png",
        "Medieval Slate House Asset Pack (20 Houses) — Rear 3/4 Views",
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
