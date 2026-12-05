#!/usr/bin/env python3
"""R3 Direction A — final production set (lane R3-ART2): store icon + feature graphic.

ONE geometry source
-------------------
GEOMETRY below is the only place where the icon coordinates live. It is the geometry of the selected candidate
`icon_candidates/cand_b` (`CANDS["cand_b"]` in icon_candidates/gen.py; second neutral blind reading passed IC-7,
exec-a7d47ff1), promoted unchanged — not redesigned. From it this script
  1. writes icon.svg            (source of truth for the artwork),
  2. renders icon.png           FROM icon.svg with cairosvg (512 x 512 RGB), then re-encodes it with Pillow (pixels
                                identical to the cairo output; only the container differs, no bKGD chunk). selfcheck.py
                                verifies MAD 0.0 / max 0 against a fresh render,
  3. derives icon_48.png and icon_144.png as exact LANCZOS downscales of icon.png,
  4. composes featureGraphic.png from icon.png and the pinned FG-1..5 layout (BOARD_SELECTION.md §5.2):
                                icon 300 x 300 at (71,101)-(370,400), accent rule 301 x 13 at (70,392), text column
                                x = 422, DejaVu Sans (see DejaVu_LICENSE_note.txt).
Nothing is drawn twice: the icon PNG is never painted from Python coordinates; the banner embeds icon.png.

Usage:  python3 gen.py                 # icon set + feature graphic (default)
        python3 gen.py --icon-only     # icon set only
        python3 gen.py --styleframe    # legacy styleframe code (PC-7 lane; NOT run by default)
Requires: cairosvg 2.9.1, Pillow 12.3.0, numpy, fonts-dejavu-core 2.37.
"""
from __future__ import annotations

import argparse
import math
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = Path(__file__).resolve().parent
CANVAS = 512

# Approved colour tokens (IC-6)
BG, PAPER, INK, ACC = "#0B5563", "#FFFFFF", "#102A43", "#E65100"
BG_RGB = (0x0B, 0x55, 0x63)
RULE = "#FFB300"                                       # accent on background only (4.69:1 on teal; 1.79:1 on paper)

# Adaptive-icon geometry on the 512 render: visible square 85.33-426.67 px, safe circle r = 156.4 px.
VISIBLE_SQUARE = (512 * 18 / 108, 512 * 90 / 108)
VISIBLE_SQUARE_INSET_PX = 8          # PC-3: the sheet stays >= 8 px inside the visible square

# Selected candidate cand_b, "compose pose on a dog-eared page" (icon_candidates/cand_b/concept.md). Same values as
# CANDS["cand_b"] in icon_candidates/gen.py; the SVG emitted below is byte-identical to icon_candidates/cand_b/icon.svg.
GEOMETRY = {
    # Sheet: white rounded rectangle, x 131-380 / y 94-418 (= 8.67 px inside the visible square top and bottom), with
    # the top-right corner cut by `corner_cut` px (dog-eared page = the document cue). The cut is a clip-path on the
    # rect, so the sheet is still ONE shape; nothing else is painted.
    "sheet": {"x": 131, "y": 94, "w": 250, "h": 325, "rx": 12, "corner_cut": 62},
    # Signature: ONE ink stroke, width 40. Centripetal Catmull-Rom spline (alpha 0.5) through 4 waypoints = 3
    # tangent-continuous cubic Bezier segments: one open S-turn (trough -> crest) that trails right from the nib.
    # No closed loop, no letter-like arch. Entirely on the paper.
    "stroke": {"width": 40, "alpha": 0.5, "waypoints": [(210, 335), (252, 360), (298, 304), (350, 340)]},
    # Pen: defined by its nib tip and axis. `body_angle_deg` is the screen direction from the tip to the tail
    # (45 deg = tail upper right, the "compose" pose through the page centre). Body 158 x 44 px, nib 50 px; the nib
    # sides continue the body sides, so body + nib read as one pointed shape (PC-5: nib base 44 px at the junction).
    # The nib polygon's base sits `overlap` px inside the body: two abutting same-colour polygons would leave an
    # anti-aliasing seam. Tip (203, 328) = the stroke's start: the pen sits in the ink (gap 1.0 px).
    "pen": {"tip": (203, 328), "body_angle_deg": 45, "body_len": 158, "width": 44, "nib_len": 50, "overlap": 8},
}

# Feature graphic — FG-2 / FG-3 layout as pinned in BOARD_SELECTION.md §5.2 (measured on the pass-1 banner).
FEATURE = {
    "size": (1024, 500),                             # FG-1
    "icon_square": (71, 101, 300),                   # FG-2: icon.png at 300 x 300, square (71,101)-(370,400)
    "rule": (70, 392, 370, 404),                     # FG-2: inclusive Pillow box -> 301 x 13 px at (70,392)
    "rule_colour": RULE,
    "text_x": 422,                                   # FG-2: text column from x = 422 (glyph left edges 425-429)
    "font_dir": "/usr/share/fonts/truetype/dejavu",
    "lines": [                                       # (text, font file, size px, colour, y, anchor)
        ("PDF Signer", "DejaVuSans-Bold.ttf", 82, "#FFFFFF", 164, "lt"),    # FG-3: 82 px white, ink top at y = 164
        ("Fill forms. Sign offline.", "DejaVuSans.ttf", 38, "#DCE6EB", 270, "la"),
        ("No account. No cloud.", "DejaVuSans.ttf", 34, "#B4C3CD", 325, "la"),
    ],
}


# ----------------------------------------------------------------------------- geometry -> SVG

def catmull_rom_path(points, alpha: float = 0.5, decimals: int = 1):
    """Centripetal (alpha = 0.5) Catmull-Rom spline through `points` as cubic Bezier segments.

    Barry-Goldman parametrisation: d_i = |P_{i+1} - P_i|^alpha and the tangent at P1
    C'(t1) = [d1 (P1 - P0) / d0 + d0 (P2 - P1) / d1] / (d0 + d1)  (at P2 symmetrically).
    Bezier handles: c1 = P1 + d1 C'(t1) / 3, c2 = P2 - d1 C'(t2) / 3. Open ends: reflected phantom points.
    Returns (path d string, number of cubic segments).
    """
    P = [np.array(p, dtype=float) for p in points]
    ext = [2 * P[0] - P[1]] + P + [2 * P[-1] - P[-2]]

    def segment(p0, p1, p2, p3):
        d0 = float(np.linalg.norm(p1 - p0)) ** alpha
        d1 = float(np.linalg.norm(p2 - p1)) ** alpha
        d2 = float(np.linalg.norm(p3 - p2)) ** alpha
        m1 = (d1 * (p1 - p0) / d0 + d0 * (p2 - p1) / d1) / (d0 + d1)
        m2 = (d2 * (p2 - p1) / d1 + d1 * (p3 - p2) / d2) / (d1 + d2)
        return p1, p1 + m1 * d1 / 3.0, p2 - m2 * d1 / 3.0, p2

    fmt = lambda p: f"{p[0]:.{decimals}f},{p[1]:.{decimals}f}"
    parts = [f"M {fmt(P[0])}"]
    for i in range(1, len(ext) - 2):
        _, c1, c2, b = segment(ext[i - 1], ext[i], ext[i + 1], ext[i + 2])
        parts.append(f"C {fmt(c1)} {fmt(c2)} {fmt(b)}")
    return " ".join(parts), len(P) - 1


def pen_polygons(pen):
    """Body (4 points: tail+n, body_end+n, body_end-n, tail-n) and nib (base1, base2, tip); the nib sides continue
    the body sides, so the silhouette is one pentagon."""
    th = math.radians(pen["body_angle_deg"])
    d = np.array([math.cos(th), -math.sin(th)])           # screen coordinates (y down): from the tip toward the tail
    n = np.array([-d[1], d[0]])
    tip = np.array(pen["tip"], dtype=float)
    body_end = tip + d * pen["nib_len"]
    tail = tip + d * (pen["nib_len"] + pen["body_len"])
    hw = pen["width"] / 2.0
    body = [tail + n * hw, body_end + n * hw, body_end - n * hw, tail - n * hw]
    s_base = pen["nib_len"] + pen["overlap"]
    hw_base = hw * s_base / pen["nib_len"]                 # keeps the nib sides collinear with the body sides
    nib = [tip + d * s_base + n * hw_base, tip + d * s_base - n * hw_base, tip]
    return body, nib


def clip_path_d(sheet) -> str | None:
    """Pentagon that cuts the sheet's top-right corner by `corner_cut` px (None if there is no cut)."""
    cut = sheet.get("corner_cut", 0)
    if not cut:
        return None
    x0, y0, x1, y1 = sheet["x"], sheet["y"], sheet["x"] + sheet["w"], sheet["y"] + sheet["h"]
    return f"M {x0},{y0} L {x1 - cut},{y0} L {x1},{y0 + cut} L {x1},{y1} L {x0},{y1} Z"


def build_svg(geo=GEOMETRY) -> str:
    """Element order and attribute order are the ones the board scripts parse (board/measure.py, board_r2/measure_r2.py):
    bg rect, sheet rect, stroke path (first <path d=), body and nib polygons, then the clipPath (no fill)."""
    s, st, pen = geo["sheet"], geo["stroke"], geo["pen"]
    d, _ = catmull_rom_path(st["waypoints"], st["alpha"])
    body, nib = pen_polygons(pen)
    pt = lambda p: f"{p[0]:.1f},{p[1]:.1f}"
    cp = clip_path_d(s)
    sheet_attr = ' clip-path="url(#sheetclip)"' if cp else ""
    clip = f'<defs><clipPath id="sheetclip"><path d="{cp}"/></clipPath></defs>' if cp else ""
    return (
        '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512">'
        f'<rect width="512" height="512" fill="{BG}"/>'
        f'<rect x="{s["x"]}" y="{s["y"]}" width="{s["w"]}" height="{s["h"]}" rx="{s["rx"]}"{sheet_attr} fill="{PAPER}"/>'
        f'<path d="{d}" stroke="{INK}" stroke-width="{st["width"]}" fill="none" '
        'stroke-linecap="round" stroke-linejoin="round"/>'
        f'<polygon points="{" ".join(pt(p) for p in body)}" fill="{ACC}"/>'
        f'<polygon points="{" ".join(pt(p) for p in nib)}" fill="{ACC}"/>'
        f'{clip}</svg>'
    )


# ----------------------------------------------------------------------------- SVG -> PNG set

def render_icon(svg_path: Path, png_path: Path) -> Image.Image:
    """icon.png := cairosvg render of icon.svg (RGB, 512). Pillow only re-encodes (drops cairo's bKGD chunk)."""
    import cairosvg
    tmp = png_path.with_suffix(".cairo.tmp.png")
    cairosvg.svg2png(url=str(svg_path), write_to=str(tmp), output_width=CANVAS, output_height=CANVAS)
    im = Image.open(tmp)
    if im.mode == "RGBA":
        assert np.asarray(im)[..., 3].min() == 255, "render is not opaque"
    im = im.convert("RGB")
    im.save(png_path)
    tmp.unlink()
    return Image.open(png_path).convert("RGB")


def sheet_margins_to_visible_square(geo=GEOMETRY) -> dict:
    s = geo["sheet"]
    x0, x1 = VISIBLE_SQUARE
    return {"left": s["x"] - x0, "right": x1 - (s["x"] + s["w"] - 1), "top": s["y"] - x0, "bottom": x1 - (s["y"] + s["h"] - 1)}


def generate_icon_set(folder: Path = HERE) -> dict:
    margins = sheet_margins_to_visible_square()
    assert min(margins.values()) >= VISIBLE_SQUARE_INSET_PX, f"sheet leaves the {VISIBLE_SQUARE_INSET_PX} px inset: {margins}"
    svg = build_svg()
    (folder / "icon.svg").write_text(svg)
    icon = render_icon(folder / "icon.svg", folder / "icon.png")
    assert icon.size == (CANVAS, CANVAS) and icon.mode == "RGB"
    icon.resize((48, 48), Image.LANCZOS).save(folder / "icon_48.png")
    icon.resize((144, 144), Image.LANCZOS).save(folder / "icon_144.png")
    d, n = catmull_rom_path(GEOMETRY["stroke"]["waypoints"], GEOMETRY["stroke"]["alpha"])
    body, nib = pen_polygons(GEOMETRY["pen"])
    s = GEOMETRY["sheet"]
    print(f"icon.svg  {n} cubic segments, stroke width {GEOMETRY['stroke']['width']}, "
          f"sheet x {s['x']}..{s['x'] + s['w'] - 1} y {s['y']}..{s['y'] + s['h'] - 1} rx {s['rx']} corner cut {s['corner_cut']}")
    print("path d:", d)
    print(f"pen body {GEOMETRY['pen']['body_len']} x {GEOMETRY['pen']['width']} px, nib {GEOMETRY['pen']['nib_len']} px, "
          f"tip {[round(float(v), 1) for v in nib[2]]}, tail centre {[round(float(v), 1) for v in (body[0] + body[3]) / 2]}")
    print("written:", ", ".join(p.name for p in (folder / n for n in ("icon.svg", "icon.png", "icon_48.png", "icon_144.png"))))
    return {"svg": svg, "path_d": d, "segments": n, "body": body, "nib": nib, "icon": icon}


# ----------------------------------------------------------------------------- feature graphic (FG-1..5)

def hex_rgb(h: str) -> tuple:
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


def font(fn: str, size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(str(Path(FEATURE["font_dir"]) / fn), size)


def draw_text(fd: ImageDraw.ImageDraw, text: str, fn: str, size: int, colour: str, y: int, anchor: str, x=None):
    """One approved line at the text column. Anchor 'lt' puts the glyph's ink top at y (headline); 'la' the ascender."""
    fd.text((FEATURE["text_x"] if x is None else x, y), text, font=font(fn, size), fill=hex_rgb(colour), anchor=anchor)


def compose_feature_graphic(icon: Image.Image, folder: Path = HERE) -> Image.Image:
    """featureGraphic.png := bg + icon.png at 300 x 300 in (71,101)-(370,400) + accent rule 301 x 13 at (70,392)
    + the three approved lines. No other graphics. Order: icon, rule, text (the rule covers the icon tile's lower
    9 rows, which are plain background colour — identical to the pass-1 banner the pin was measured on)."""
    fg = Image.new("RGB", FEATURE["size"], BG_RGB)
    x, y, s = FEATURE["icon_square"]
    fg.paste(icon.resize((s, s), Image.LANCZOS), (x, y))
    fd = ImageDraw.Draw(fg)
    fd.rectangle(FEATURE["rule"], fill=hex_rgb(FEATURE["rule_colour"]))
    for text, fn, size, colour, ty, anchor in FEATURE["lines"]:
        draw_text(fd, text, fn, size, colour, ty, anchor)
    fg.save(folder / "featureGraphic.png")
    print("written:", "featureGraphic.png", FEATURE["size"], "icon", FEATURE["icon_square"], "rule", FEATURE["rule"],
          "text x", FEATURE["text_x"], [(t, fn, sz, c, ty, a) for t, fn, sz, c, ty, a in FEATURE["lines"]])
    return Image.open(folder / "featureGraphic.png").convert("RGB")


# ----------------------------------------------------------------------------- legacy: other lane

def legacy_styleframe(folder: Path = HERE, source: Path | None = None):
    """PC-7 lane: LANCZOS resize of a custody capture. Unchanged code; the capture path is now an argument."""
    src_path = source or Path(__file__).resolve().parents[5] / "reports/t14fr17/e2e/s3_01_after_done.png"
    src = Image.open(src_path).convert("RGB")
    assert src.size == (1236, 2748), src.size
    src.resize((864, 1920), Image.LANCZOS).save(folder / "screenshot_styleframe.png")


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--icon-only", action="store_true", help="icon set only (no featureGraphic.png)")
    ap.add_argument("--styleframe", action="store_true", help="run the legacy styleframe code (PC-7 lane)")
    ap.add_argument("--styleframe-source", type=Path, default=None)
    args = ap.parse_args(argv)
    res = generate_icon_set()
    if not args.icon_only:
        compose_feature_graphic(res["icon"])
    if args.styleframe:
        legacy_styleframe(source=args.styleframe_source)


if __name__ == "__main__":
    main()
