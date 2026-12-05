#!/usr/bin/env python3
"""Builds candidates_rejected_vs_selected.png: the stroke classes tried for A2-4, next to the selected artwork.

Every candidate runs through the production code path (direction_a_r2/gen.py: centripetal Catmull-Rom ->
cubic Bezier path, pen polygons, SVG template, cairosvg render) on the production sheet. The classes were
rejected by the author on sight at 512 and 48 px (author's judgement, NOT a blind test):
  B1 "lower the arch only"                   -> two equal humps read as the letter w/M (forbidden IC-7 reading)
  B2 "add a loop"                            -> a 34 px stroke turns the loop into a ring: sigma / alpha / magnifier gestalt
  B3 "nib collinear with the stroke end"     -> valley + straight 45 deg rise reads as a tick (task cue) after an M
  B4 "decaying humps"                        -> restores a dominant leading arch and puts the stroke end onto the nib
  A2 = committed pass-2 artwork (b8b41cf), SE = selected production artwork.
Usage: python3 make_candidates.py   (writes candidates_rejected_vs_selected.png next to this file)
"""
import io
import math
import sys
from pathlib import Path

sys.dont_write_bytecode = True                     # no __pycache__ in the concept folders

import numpy as np
from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
R3 = HERE.parents[1] / "docs/fdroid/concepts/r3"
sys.path.insert(0, str(R3 / "direction_a_r2"))
import gen  # production generator

SHEET = gen.GEOMETRY["sheet"]
PEN_UNDER = {"tip": (364, 302), "angle_deg": 15, "body_len": 155, "width": 34, "nib_len": 36, "overlap": 8}
PEN_DIAG = {"tip": (338, 214), "angle_deg": 45, "body_len": 155, "width": 34, "nib_len": 36, "overlap": 8}


def svg_for(d, pen):
    body, nib = gen.pen_polygons(pen)
    s = SHEET
    pt = lambda p: f"{p[0]:.1f},{p[1]:.1f}"
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512">'
            f'<rect width="512" height="512" fill="{gen.BG}"/>'
            f'<rect x="{s["x"]}" y="{s["y"]}" width="{s["w"]}" height="{s["h"]}" rx="{s["rx"]}" fill="{gen.PAPER}"/>'
            f'<path d="{d}" stroke="{gen.INK}" stroke-width="34" fill="none" stroke-linecap="round" stroke-linejoin="round"/>'
            f'<polygon points="{" ".join(pt(p) for p in body)}" fill="{gen.ACC}"/>'
            f'<polygon points="{" ".join(pt(p) for p in nib)}" fill="{gen.ACC}"/></svg>')


def render(svg):
    import cairosvg
    png = cairosvg.svg2png(bytestring=svg.encode(), output_width=512, output_height=512)
    return Image.open(io.BytesIO(png)).convert("RGB")


def loop_path():
    """B2: ellipse (a 48, b 38, tilt 12 deg) from the right side counter-clockwise to the bottom, exit rising through
    the lower right into a low wave (tail as Catmull-Rom from the ellipse's end point)."""
    th = math.radians(12)
    R = np.array([[math.cos(th), -math.sin(th)], [math.sin(th), math.cos(th)]])
    C = np.array([222.0, 238.0])
    P = lambda t: C + R @ np.array([48 * math.cos(math.radians(t)), 38 * math.sin(math.radians(t))])
    D = lambda t: R @ np.array([-48 * math.sin(math.radians(t)), 38 * math.cos(math.radians(t))])
    h = 4 / 3 * math.tan(math.radians(90) / 4)
    f = lambda p: f"{p[0]:.1f},{p[1]:.1f}"
    parts, t = [f"M {f(P(-15))}"], -15.0
    while t > -270:
        tn = max(t - 90, -270)
        parts.append(f"C {f(P(t) - h * D(t))} {f(P(tn) + h * D(tn))} {f(P(tn))}")
        t = tn
    tail, _ = gen.catmull_rom_path([tuple(P(-270)), (262, 244), (294, 226), (324, 264), (350, 238)])
    return " ".join(parts) + " " + tail.split(" ", 2)[2]          # drop the tail's "M x,y"


CANDS = [
    ("A2 committed b8b41cf (before)", None, None),
    ("B1 'lower the arch only': reads w/M", [(166, 258), (198, 210), (234, 266), (266, 216), (300, 258), (350, 228)], PEN_UNDER),
    ("B2 'add a loop': reads as a ring", "loop", PEN_UNDER),
    ("B3 nib collinear with exit: tick", [(158, 236), (184, 172), (210, 236), (236, 186), (258, 232), (276, 208), (304, 180)], PEN_DIAG),
    ("B4 decaying humps: leading arch dominant", [(166, 224), (190, 168), (212, 222), (236, 176), (258, 226), (282, 186), (302, 226), (322, 194)], gen.GEOMETRY["pen"]),
    ("SE selected (production)", gen.GEOMETRY["stroke"]["waypoints"], gen.GEOMETRY["pen"]),
]


def main():
    before = Image.open(HERE / "before/icon_A2_b8b41cf.png").convert("RGB")
    pw, top = 300, 64
    c = Image.new("RGB", (pw * len(CANDS), top + 256 + 12 + 192 + 8), (30, 32, 36))
    d = ImageDraw.Draw(c)
    for i, (label, pts, pen) in enumerate(CANDS):
        if pts is None:
            im512 = before
        elif pts == "loop":
            im512 = render(svg_for(loop_path(), pen))
        else:
            im512 = render(svg_for(gen.catmull_rom_path(pts)[0], pen))
        i48 = im512.resize((48, 48), Image.LANCZOS)
        x = i * pw
        d.text((x + 8, 6), f"{label[:44]}", fill=(255, 255, 0))
        d.text((x + 8, 20), f"{label[44:88]}", fill=(255, 255, 0))
        d.text((x + 8, 40), "512 -> 256 | 48 px x4 | 48 px x2 nearest", fill=(200, 200, 200))
        c.paste(im512.resize((256, 256), Image.LANCZOS), (x + 8, top))
        c.paste(i48.resize((192, 192), Image.LANCZOS), (x + 8, top + 256 + 12))
        c.paste(i48.resize((96, 96), Image.NEAREST), (x + 204, top + 256 + 12))
    c.save(HERE / "candidates_rejected_vs_selected.png")
    print("written", HERE / "candidates_rejected_vs_selected.png", c.size)


if __name__ == "__main__":
    main()
