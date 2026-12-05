#!/usr/bin/env python3
"""R3 icon candidates (lane R3-ICON-CANDIDATES): three genuinely different compositions of the selected
Direction A metaphor (sheet + one handwritten signature stroke + pen).

ONE geometry source per candidate
---------------------------------
Each entry in CANDS holds the only coordinates of its candidate. From it this script
  1. writes <cand>/icon.svg            (source of truth for the artwork; element order and attribute order are
                                        the ones the board scripts parse: board/measure.py, board_r2/measure_r2.py),
  2. renders <cand>/icon.png           FROM icon.svg with cairosvg (512 x 512 RGB), re-encoded with Pillow
                                        (pixels identical to the cairo output; no bKGD chunk),
  3. derives <cand>/icon_48.png and <cand>/icon_144.png as exact LANCZOS downscales of icon.png,
  4. writes <cand>/preview.png         (512 native | 48 x8 lanczos | 48 x8 nearest | launcher masks) and
     overview.png                      (the three candidates beside the previous corrected icon, 0c336c0).
Nothing is drawn twice: no PNG is painted from Python coordinates.

Stroke: cubic Bezier path (M + C only). Either centripetal Catmull-Rom through `waypoints` (tangent-continuous,
as direction_a_r2/gen.py) or explicit `segments` [(c1, c2, end), ...] starting at `start`.
Pen: body quadrilateral + nib triangle in accent; the nib sides continue the body sides (one pentagon silhouette);
the nib base sits `overlap` px inside the body (two abutting same-colour polygons leave an anti-aliasing seam).
`body_angle_deg` is the screen direction from the tip to the tail (degrees above the horizontal; positive = tail
is to the right of the tip).

Usage: python3 gen.py [--only cand_a,cand_b]
Requires: cairosvg 2.9.1, rsvg-convert 2.54.7, Pillow 12.3.0, numpy.
"""
from __future__ import annotations

import argparse
import math
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
CANVAS = 512

BG, PAPER, INK, ACC = "#0B5563", "#FFFFFF", "#102A43", "#E65100"
BG_RGB = (0x0B, 0x55, 0x63)
VISIBLE_SQUARE = (512 * 18 / 108, 512 * 90 / 108)       # 85.33 .. 426.67 px on the 512 render
SAFE_R = (66 / 108) / 2 * 512                             # 156.4 px

CANDS = {
    # A - "Signature at the bottom, pen in writing position": tall single S-flourish (crest, trough, rising tail) in the
    # lower third of a wide sheet; a steep pen (73 deg) stands at the right with its nib on the stroke's END.
    "cand_a": {
        "sheet": {"x": 121, "y": 94, "w": 270, "h": 325, "rx": 12},
        "stroke": {"width": 40, "waypoints": [(154, 320), (194, 272), (238, 350), (292, 336)]},
        "pen": {"tip": (292, 346), "body_angle_deg": 73, "body_len": 152, "width": 42, "nib_len": 46, "overlap": 8},
    },
    # B - "Compose pose, dog-eared page": 45 deg pen through the centre of the sheet (tail upper right, tip lower
    # left); the nib sits on the START of a wave (trough, crest) that trails away to the lower right. The sheet is
    # clipped by a top-right corner cut (the document cue of file icons): a clip-path on the sheet rect, i.e. still
    # ONE shape - the board's rect / polygon / path regexes keep matching (the clip path is the last element).
    "cand_b": {
        "sheet": {"x": 131, "y": 94, "w": 250, "h": 325, "rx": 12, "corner_cut": 62},
        "stroke": {"width": 40, "waypoints": [(210, 335), (252, 360), (298, 304), (350, 340)]},
        "pen": {"tip": (203, 328), "body_angle_deg": 45, "body_len": 158, "width": 44, "nib_len": 50, "overlap": 8},
    },
    # C - "Mirror compose pose, pen arriving": pen diagonal from the upper left (55 deg) with the nib on the END of a
    # tall single S-flourish that arrives from the lower left.
    "cand_c": {
        "sheet": {"x": 121, "y": 94, "w": 270, "h": 325, "rx": 12},
        "stroke": {"width": 40, "waypoints": [(154, 336), (192, 294), (240, 360), (290, 336)]},
        "pen": {"tip": (300, 348), "body_angle_deg": 125, "body_len": 158, "width": 44, "nib_len": 50, "overlap": 8},
    },
}


# ----------------------------------------------------------------------------- geometry -> SVG

def catmull_rom_path(points, alpha: float = 0.5, decimals: int = 1):
    """Centripetal (alpha = 0.5) Catmull-Rom spline through `points` as cubic Bezier segments (Barry-Goldman)."""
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


def stroke_path(stroke):
    if "segments" in stroke:
        fmt = lambda p: f"{p[0]:.1f},{p[1]:.1f}"
        parts = [f"M {fmt(stroke['start'])}"]
        for c1, c2, e in stroke["segments"]:
            parts.append(f"C {fmt(c1)} {fmt(c2)} {fmt(e)}")
        return " ".join(parts), len(stroke["segments"])
    return catmull_rom_path(stroke["waypoints"], stroke.get("alpha", 0.5))


def pen_polygons(pen):
    """Body [tail+n, body_end+n, body_end-n, tail-n] and nib [base1, base2, tip]; the nib sides continue the body sides."""
    th = math.radians(pen["body_angle_deg"])
    d = np.array([math.cos(th), -math.sin(th)])           # screen coordinates (y down): from the tip toward the tail
    n = np.array([-d[1], d[0]])
    tip = np.array(pen["tip"], dtype=float)
    body_end = tip + d * pen["nib_len"]
    tail = tip + d * (pen["nib_len"] + pen["body_len"])
    hw = pen["width"] / 2.0
    body = [tail + n * hw, body_end + n * hw, body_end - n * hw, tail - n * hw]
    s_base = pen["nib_len"] + pen["overlap"]
    hw_base = hw * s_base / pen["nib_len"]
    nib = [tip + d * s_base + n * hw_base, tip + d * s_base - n * hw_base, tip]
    return body, nib


def build_svg(geo) -> str:
    s, st, pen = geo["sheet"], geo["stroke"], geo["pen"]
    d, n = stroke_path(st)
    body, nib = pen_polygons(pen)
    pt = lambda p: f"{p[0]:.1f},{p[1]:.1f}"
    cut = s.get("corner_cut", 0)
    sheet_attr = ' clip-path="url(#sheetclip)"' if cut else ""
    clip = ""
    if cut:
        x0, y0, x1, y1 = s["x"], s["y"], s["x"] + s["w"], s["y"] + s["h"]
        clip = (f'<defs><clipPath id="sheetclip"><path d="M {x0},{y0} L {x1 - cut},{y0} L {x1},{y0 + cut} '
                f'L {x1},{y1} L {x0},{y1} Z"/></clipPath></defs>')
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


def sheet_margins(s):
    x0, x1 = VISIBLE_SQUARE
    return {"left": s["x"] - x0, "right": x1 - (s["x"] + s["w"] - 1), "top": s["y"] - x0, "bottom": x1 - (s["y"] + s["h"] - 1)}


def generate(name: str, geo: dict) -> dict:
    folder = HERE / name
    folder.mkdir(parents=True, exist_ok=True)
    margins = sheet_margins(geo["sheet"])
    assert min(margins.values()) >= 8, f"{name}: sheet leaves the 8 px inset: {margins}"
    svg = build_svg(geo)
    (folder / "icon.svg").write_text(svg)
    icon = render_icon(folder / "icon.svg", folder / "icon.png")
    assert icon.size == (CANVAS, CANVAS) and icon.mode == "RGB"
    icon.resize((48, 48), Image.LANCZOS).save(folder / "icon_48.png")
    icon.resize((144, 144), Image.LANCZOS).save(folder / "icon_144.png")
    return {"folder": folder, "svg": svg, "icon": icon}


def adaptive_mask(shape):
    vis = round(512 * 72 / 108)
    off = (512 - vis) // 2
    mask = Image.new("L", (vis, vis), 0)
    dm = ImageDraw.Draw(mask)
    if shape == "circle":
        dm.ellipse((0, 0, vis - 1, vis - 1), fill=255)
    else:
        dm.rounded_rectangle((0, 0, vis - 1, vis - 1), radius=int(vis * 0.27), fill=255)
    full = Image.new("L", (512, 512), 0)
    full.paste(mask, (off, off))
    return off, vis, Image.fromarray((np.asarray(full)[off:off + vis, off:off + vis]))


def preview(name: str, icon: Image.Image, path: Path):
    i48 = icon.resize((48, 48), Image.LANCZOS)
    c = Image.new("RGB", (512 + 24 + 384 + 24 + 384 + 24 + 3 * 150, 600), (30, 32, 36))
    d = ImageDraw.Draw(c)
    c.paste(icon, (0, 24)); d.text((4, 4), f"{name}: icon.png 512 native", fill=(255, 255, 255))
    c.paste(i48.resize((384, 384), Image.LANCZOS), (536, 24)); d.text((540, 4), "icon_48 x8 lanczos", fill=(255, 255, 255))
    c.paste(i48.resize((384, 384), Image.NEAREST), (944, 24)); d.text((948, 4), "icon_48 x8 nearest", fill=(255, 255, 255))
    off, vis, mask = adaptive_mask("circle")
    _, _, rmask = adaptive_mask("rounded")
    x = 1352
    for k, s in enumerate((48, 96, 144)):
        y = 24 + k * 190
        for j, sh in enumerate(("as-is", "circle", "rounded")):
            if sh == "as-is":
                c.paste(i48.resize((s, s), Image.LANCZOS), (x + j * 150, y))
            else:
                rgba = Image.new("RGBA", (vis, vis), (0, 0, 0, 0))
                rgba.paste(icon.crop((off, off, off + vis, off + vis)), (0, 0), mask if sh == "circle" else rmask)
                im = rgba.resize((s, s), Image.LANCZOS)
                c.paste(im, (x + j * 150, y), im)
            d.text((x + j * 150, y + s + 2), f"{s}px {sh}", fill=(255, 255, 255))
    c.save(path)


def overview(results: dict, path: Path, previous: Path | None):
    """Row per candidate: 48 px native (light / dark list), 48 px x6 nearest, 144 px native, 512 native shrunk to 192."""
    names = list(results) + (["previous 0c336c0"] if previous else [])
    rows = []
    W, H = 2 * 72 + 24 + 48 * 6 + 24 + 150 + 24 + 200, 0
    for n in names:
        folder = results[n]["folder"] if n in results else previous
        icon = Image.open(folder / "icon.png").convert("RGB")
        i48 = icon.resize((48, 48), Image.LANCZOS)
        i144 = icon.resize((144, 144), Image.LANCZOS)
        row = Image.new("RGB", (W, 200), (255, 255, 255))
        d = ImageDraw.Draw(row)
        d.rectangle((0, 80, W, 200), fill=(24, 26, 30))
        row.paste(i48, (12, 16)); row.paste(i48, (84, 16))
        row.paste(i48, (12, 100)); row.paste(i48, (84, 100))
        row.paste(i48.resize((288, 288), Image.NEAREST).crop((0, 44, 288, 244)), (168, 0))
        row.paste(i144, (168 + 288 + 24, 28))
        row.paste(icon.resize((200, 200), Image.LANCZOS), (168 + 288 + 24 + 150 + 24, 0))
        d.text((12, 150), n, fill=(255, 255, 255))
        rows.append(row)
    sheet = Image.new("RGB", (W, sum(r.height for r in rows) + 20), (30, 32, 36))
    dd = ImageDraw.Draw(sheet)
    dd.text((8, 4), "48 px light (top) / dark list | 48 px x6 nearest | 144 px | 512 px -> 200", fill=(255, 255, 255))
    y = 20
    for r in rows:
        sheet.paste(r, (0, y)); y += r.height
    sheet.save(path)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--only", default="", help="comma separated candidate names (default: all)")
    ap.add_argument("--previous", type=Path, default=HERE.parent / "direction_a_r2")
    args = ap.parse_args(argv)
    wanted = [w for w in args.only.split(",") if w] or list(CANDS)
    results = {}
    for name in wanted:
        geo = CANDS[name]
        res = generate(name, geo)
        results[name] = res
        d, n = stroke_path(geo["stroke"])
        body, nib = pen_polygons(geo["pen"])
        preview(name, res["icon"], res["folder"] / "preview.png")
        print(f"{name}: {n} cubic segments, stroke width {geo['stroke']['width']}, sheet {geo['sheet']}, "
              f"pen tip {nib[2].round(1).tolist()} tail centre {((body[0] + body[3]) / 2).round(1).tolist()}")
        print("  d:", d)
    overview(results, HERE / "overview.png", args.previous if args.previous.exists() else None)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
