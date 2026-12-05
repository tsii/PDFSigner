#!/usr/bin/env python3
"""R3 resubmission board (pass 2): evidence sheets for direction_a_r2.

Reuses the pass-1 sheet builders from docs/fdroid/concepts/r3/board/compose.py (imported
unchanged; its main() is not called) so that sheets 01-09 are built by the same method as
pass 1. Pass-1 Direction A (direction_a/) is shown beside A2 where the comparison matters.
Writes only into docs/fdroid/concepts/r3/board_r2/.
Usage: python3 docs/fdroid/concepts/r3/board_r2/compose_r2.py
"""
import importlib.util
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[5]
R3 = ROOT / "docs/fdroid/concepts/r3"
B2 = R3 / "board_r2"
spec = importlib.util.spec_from_file_location("compose_pass1", R3 / "board/compose.py")
c1 = importlib.util.module_from_spec(spec)
sys.modules["compose_pass1"] = c1
spec.loader.exec_module(c1)

A1 = R3 / "direction_a"
A2 = R3 / "direction_a_r2"


def load(d, n):
    return Image.open(d / n).convert("RGB")


def main():
    ico1, ico2 = load(A1, "icon.png"), load(A2, "icon.png")
    i481, i482 = load(A1, "icon_48.png"), load(A2, "icon_48.png")
    i144 = load(A2, "icon_144.png")
    fe1, fe2 = load(A1, "featureGraphic.png"), load(A2, "featureGraphic.png")
    sh2 = load(A2, "screenshot_styleframe.png")
    svg = load(B2, "svg_render_cairosvg_512.png")

    # 01 icons 512 native: pass-1 A | A2 | SVG render of A2
    c1.sheet([(ico1, "A1 - pass-1 Signed Sheet + Pen (512x512, native)"),
              (ico2, "A2 - rework icon.png (512x512, native)"),
              (svg, "A2 - icon.svg rendered by cairosvg (512x512)")],
             "01 Icons at native 512 px, whole image: pass-1 A | A2 icon.png | A2 icon.svg rendered",
             "IC-8 check column: icon.png must reproduce icon.svg; see sheet 10 for the difference map").save(B2 / "01_icon512_A1_A2_svg_native.png")

    # 02 icons 48 native on light and dark
    w, h = 360, 2 * 96 + 60
    c = Image.new("RGB", (w, h), c1.BOARD_BG)
    d = ImageDraw.Draw(c)
    d.text((16, 6), "02 Icons at native 48 px (no scaling): pass-1 A | A2 rework", font=c1.font(True, 16), fill=c1.FG)
    d.text((16, 28), "top: light list background, bottom: dark list background", font=c1.font(False, 12), fill=c1.MUTED)
    for row, (bgc, lab) in enumerate([((255, 255, 255), "light"), ((17, 18, 21), "dark")]):
        y0 = 52 + row * 96
        c.paste(Image.new("RGB", (w, 96), bgc), (0, y0))
        for col, (im, k) in enumerate([(i481, "A1"), (i482, "A2")]):
            x0 = 40 + col * 160
            c.paste(im, (x0, y0 + 30))
            d.text((x0 + 60, y0 + 42), f"{k} ({lab})", font=c1.font(False, 14), fill=(20, 20, 20) if row == 0 else (225, 225, 225))
    c.save(B2 / "02_icon48_A1_A2_native.png")

    # 03 48 px x8 nearest
    c1.sheet([(i481.resize((384, 384), Image.NEAREST), "A1 - 48 px shown x8 (pixels only)"),
              (i482.resize((384, 384), Image.NEAREST), "A2 - 48 px shown x8 (pixels only)")],
             "03 Icons at 48 px, each pixel shown as an 8x8 block: A1 | A2",
             "judge the reading on sheet 02 / 01; this sheet only shows which pixels exist").save(B2 / "03_icon48_A1_A2_x8_nearest.png")

    # 04 / 05 feature graphic
    c1.sheet([(fe2, "A2 - featureGraphic.png (1024x500, native)")],
             "04 Feature graphic A2, whole image at native size", "FG-1..5: background token, icon 300 px at (71,101), rule 301x13 at (70,392), text column from x=422").save(B2 / "04_featureGraphic_A2_native.png")
    c1.sheet([(fe1, "A1 - featureGraphic.png (1024x500, native)"), (fe2, "A2 - featureGraphic.png (1024x500, native)")],
             "05 Feature graphics, native size, stacked: pass-1 A | A2", "same pinned layout; A2 shortens line 3 to 'No account. No cloud.' at 34 px",
             vertical=True).save(B2 / "05_featureGraphic_A1_A2_stacked_native.png")

    # 06 styleframe
    c1.sheet([(sh2, "A2 - screenshot_styleframe.png (864x1920, native)")],
             "06 Screenshot styleframe A2, whole image at native size", "exact LANCZOS resize of reports/t14fr17/e2e/s3_01_after_done.png (MAD 0.0); raw capture, no store framing").save(B2 / "06_styleframe_A2_native.png")

    # 07 safe-zone overlay
    c1.sheet([(c1.safezone_overlay(ico2, "A"), "A2 - overlay")],
             "07 Adaptive-icon geometry overlaid on the A2 512 artwork (108 dp canvas basis)",
             "red square / red circle = 72 dp visible viewport and its inscribed circle; yellow circle = 66 dp safe zone (r 156.4 px) - stroke and pen must sit inside it; sheet must keep >= 8 px from the red square").save(B2 / "07_icon_safezone_overlay_A2.png")

    # 08 mask simulation (A2 only columns)
    cols = [("A2 as-is", "asis"), ("A2 circle mask", "circle"), ("A2 rounded mask", "rounded")]
    cw, pad, band = 180, 16, 60
    sizes = [48, 96, 144]
    rows_h = [s + 56 for s in sizes]
    w = 2 * pad + cw * len(cols)
    panel_h = 40 + sum(rows_h)
    c = Image.new("RGB", (w, band + 2 * (panel_h + 12)), c1.BOARD_BG)
    d = ImageDraw.Draw(c)
    d.text((pad, 6), "08 Launcher-context simulation A2 (illustrative masks, not a launcher claim)", font=c1.font(True, 18), fill=c1.FG)
    d.text((pad, 30), "as-is = 512 icon scaled to the display size; mask = central 72/108 of the artwork treated as adaptive icon, masked at 512 scale, then scaled (pass-1 method)",
           font=c1.font(False, 13), fill=c1.MUTED)
    y = band
    for name, top, bottom, lab_col in [("LIGHT wallpaper", (236, 238, 241), (213, 217, 222), (40, 42, 46)),
                                       ("DARK wallpaper", (18, 20, 24), (38, 41, 48), (235, 237, 240))]:
        c.paste(c1.wallpaper(w, panel_h, top, bottom), (0, y))
        d.text((pad, y + 8), name, font=c1.font(True, 15), fill=lab_col)
        yy = y + 40
        for s, rh in zip(sizes, rows_h):
            for ci, (lab, sh) in enumerate(cols):
                x = pad + ci * cw
                d.text((x + 4, yy), f"{s} px", font=c1.font(False, 12), fill=lab_col)
                im = ico2.resize((s, s), Image.LANCZOS) if sh == "asis" else c1.adaptive(ico2, s, sh)
                c.paste(im, (x + (cw - s) // 2, yy + 16), im if sh != "asis" else None)
                d.text((x + 4, yy + 16 + s + 4), lab, font=c1.font(False, 12), fill=lab_col)
            yy += rh
        y += panel_h + 12
    c.save(B2 / "08_icon_launcher_mask_simulation_A2.png")

    # 09 feature at display width
    ref_w = 1080
    a3x = fe2.resize((ref_w, round(500 * ref_w / 1024)), Image.LANCZOS)
    a1x = fe2.resize((360, round(500 * 360 / 1024)), Image.LANCZOS)
    h = 60 + a3x.size[1] + 16 + 130
    c = Image.new("RGB", (ref_w, h), c1.BOARD_BG)
    d = ImageDraw.Draw(c)
    d.text((16, 6), "09 A2 feature graphic as rendered on a 360 dp-wide view (top: 3x density = 1080 px, 1:1 pixels)", font=c1.font(True, 17), fill=c1.FG)
    d.text((16, 30), "bottom strip: same at 1x (360 px) and reference text set at 12 dp / 14 dp / 16 dp in #B4C3CD", font=c1.font(False, 13), fill=c1.MUTED)
    y = 60
    c.paste(a3x, (0, y)); y += a3x.size[1] + 16
    c.paste(a1x, (0, y))
    x = 744
    d.text((x, y + 4), "reference, 3x:", font=c1.font(False, 12), fill=c1.MUTED)
    for i, dpn in enumerate((12, 14, 16)):
        d.text((x, y + 24 + i * 34), f"{dpn} dp text", font=c1.font(False, dpn * 3), fill=c1.rgb("#B4C3CD"))
    c.save(B2 / "09_feature_at_360dp_display_width.png")

    # 10 SVG render vs icon.png: whole images + amplified difference map + zoom on the stroke tail
    s = np.asarray(svg).astype(int)
    p = np.asarray(ico2).astype(int)
    diff = np.abs(s - p).max(axis=2)
    dm = Image.fromarray(np.clip(diff * 8, 0, 255).astype(np.uint8)).convert("RGB")
    c1.sheet([(svg, "A2 icon.svg -> cairosvg"), (ico2, "A2 icon.png"), (dm, "|svg render - icon.png| x8 (max channel)")],
             "10 IC-8: icon.svg render vs icon.png, whole 512 images, and the amplified difference",
             "pass-1 method: foreground geometry of icon.png must equal the SVG; engine tolerance cairosvg vs rsvg MAD 0.019").save(B2 / "10_svg_vs_png_A2.png")
    box = (330, 160, 440, 330)
    z = 4
    crops = [im.crop(box).resize(((box[2] - box[0]) * z, (box[3] - box[1]) * z), Image.NEAREST) for im in (svg, ico2, dm)]
    c1.sheet([(crops[0], "svg render: stroke tail, x4 nearest"), (crops[1], "icon.png: stroke tail, x4 nearest"), (crops[2], "difference x8 then x4")],
             "10b IC-8 / IC-5 zoom: stroke exit flick at the right sheet edge (crop 330..440 x 160..330)",
             "sheet right edge x=381; svg tail ends at (390,220), gen.py tail ends at (385,221); stroke width 34").save(B2 / "10b_svg_vs_png_tail_zoom.png")

    # 11 icon 144 native + x4 nearest, and the 512 crop of the tail on teal at x4
    c1.sheet([(i144, "A2 icon_144.png (144x144, native)"), (i144.resize((576, 576), Image.NEAREST), "A2 icon_144.png x4 (pixels only)")],
             "11 A2 icon_144.png: native and x4 nearest", "IC-5 check: navy stroke beyond the sheet's right edge lies on teal (1.74:1)").save(B2 / "11_icon144_A2_native_x4.png")

    # pixel map text for A2 at 48 px (palette letters, pass-1 style)
    pal = {"t": "#0B5563", "W": "#FFFFFF", "n": "#102A43", "a": "#E65100"}
    a = np.asarray(i482).astype(int)
    lines = ["== direction_a_r2/icon_48.png  (t = teal bg #0B5563, W = paper #FFFFFF, n = ink #102A43, a = accent #E65100, + = blended edge pixel, tol 40)"]
    bgc = np.array(c1.rgb(pal["t"]))
    for y in range(48):
        row = ""
        for x in range(48):
            px = a[y, x]
            ch = "+"
            for name, hcode in pal.items():
                if np.abs(px - np.array(c1.rgb(hcode))).max() <= 40:
                    ch = name if name != "t" else "."
                    break
            else:
                ch = "." if np.abs(px - bgc).max() <= 24 else "+"
            row += ch
        lines.append(f"   {y:02d} |{row}|")
    (B2 / "icon48_pixelmap_A2.txt").write_text("\n".join(lines) + "\n")
    print("written:", sorted(p.name for p in B2.iterdir()))


if __name__ == "__main__":
    main()
