#!/usr/bin/env python3
"""R3 board evidence sheets: whole-image A|B side-by-sides at native sizes plus
display-size simulations. Reads only direction_a/ and direction_b/; writes only
into docs/fdroid/concepts/r3/board/.  Usage: python3 compose.py"""
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[5]
R3 = ROOT / "docs/fdroid/concepts/r3"
BOARD = R3 / "board"
FB = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
FR = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
BOARD_BG = (30, 31, 34)
FG = (255, 255, 255)
MUTED = (165, 172, 182)
HEX = {"A_bg": "#0B5563", "A_paper": "#FFFFFF", "A_amber": "#FFB300", "A_ink": "#102A43",
       "B_bg": "#12203E", "B_disc": "#00BFA5", "B_white": "#FFFFFF"}


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


def font(bold, s):
    return ImageFont.truetype(FB if bold else FR, s)


def load(d, n):
    return Image.open(R3 / d / n).convert("RGB")


def sheet(items, title, subtitle, vertical=False, gap=24, band=56):
    """items: list of (PIL image, label) placed at native size."""
    if vertical:
        w = max(i.size[0] for i, _ in items) + 2 * gap
        h = band + sum(i.size[1] + 22 for i, _ in items) + gap
    else:
        w = sum(i.size[0] for i, _ in items) + gap * (len(items) + 1)
        h = band + max(i.size[1] for i, _ in items) + 22 + gap
    c = Image.new("RGB", (w, h), BOARD_BG)
    d = ImageDraw.Draw(c)
    d.text((gap, 6), title, font=font(True, 18), fill=FG)
    d.text((gap, 30), subtitle, font=font(False, 13), fill=MUTED)
    if vertical:
        y = band
        for im, lab in items:
            d.text((gap, y), lab, font=font(True, 15), fill=FG)
            y += 22
            c.paste(im, (gap, y))
            y += im.size[1]
    else:
        x = gap
        for im, lab in items:
            d.text((x, band), lab, font=font(True, 15), fill=FG)
            c.paste(im, (x, band + 22))
            x += im.size[0] + gap
    return c


def adaptive(icon, size, shape):
    """Simulate the 512 artwork used as a full-bleed adaptive icon:
    central 72/108 visible area, masked, then scaled to the display size."""
    vis = round(512 * 72 / 108)
    off = (512 - vis) // 2
    crop = icon.crop((off, off, off + vis, off + vis))
    mask = Image.new("L", (vis, vis), 0)
    dm = ImageDraw.Draw(mask)
    if shape == "circle":
        dm.ellipse((0, 0, vis - 1, vis - 1), fill=255)
    else:
        dm.rounded_rectangle((0, 0, vis - 1, vis - 1), radius=int(vis * 0.27), fill=255)
    out = Image.new("RGBA", (vis, vis), (0, 0, 0, 0))
    out.paste(crop, (0, 0), mask)
    return out.resize((size, size), Image.LANCZOS)


def wallpaper(w, h, top, bottom):
    im = Image.new("RGB", (w, 1))
    for x in range(w):
        im.putpixel((x, 0), tuple(int(top[i] + (bottom[i] - top[i]) * x / (w - 1)) for i in range(3)))
    return im.resize((w, h), Image.BILINEAR)


def mask_simulation(icons):
    cols = [("A as-is", "A", "asis"), ("A circle mask", "A", "circle"), ("A rounded mask", "A", "rounded"),
            ("B as-is", "B", "B_asis"), ("B circle mask", "B", "circle"), ("B rounded mask", "B", "rounded")]
    cols = [(lab, k, sh if sh != "B_asis" else "asis") for lab, k, sh in cols]
    cw, pad, band = 180, 16, 60
    sizes = [48, 96, 144]
    rows_h = [s + 56 for s in sizes]
    w = 2 * pad + cw * len(cols)
    panel_h = 40 + sum(rows_h)
    c = Image.new("RGB", (w, band + 2 * (panel_h + 12)), BOARD_BG)
    d = ImageDraw.Draw(c)
    d.text((pad, 6), "Launcher-context simulation (illustrative masks, not a launcher claim)", font=font(True, 18), fill=FG)
    d.text((pad, 30), "as-is = 512 icon scaled to the display size; mask = central 72/108 of the artwork treated as adaptive icon, masked at 512 scale, then scaled",
           font=font(False, 13), fill=MUTED)
    y = band
    for name, top, bottom, lab_col in [("LIGHT wallpaper", (236, 238, 241), (213, 217, 222), (40, 42, 46)),
                                       ("DARK wallpaper", (18, 20, 24), (38, 41, 48), (235, 237, 240))]:
        c.paste(wallpaper(w, panel_h, top, bottom), (0, y))
        d.text((pad, y + 8), name, font=font(True, 15), fill=lab_col)
        yy = y + 40
        for s, rh in zip(sizes, rows_h):
            for ci, (lab, k, sh) in enumerate(cols):
                x = pad + ci * cw
                d.text((x + 4, yy), f"{s} px", font=font(False, 12), fill=lab_col)
                im = icons[k].resize((s, s), Image.LANCZOS) if sh == "asis" else adaptive(icons[k], s, sh)
                c.paste(im, (x + (cw - s) // 2, yy + 16), im if sh != "asis" else None)
                d.text((x + 4, yy + 16 + s + 4), lab, font=font(False, 12), fill=lab_col)
            yy += rh
        y += panel_h + 12
    return c


def safezone_overlay(icon, k):
    im = icon.copy()
    d = ImageDraw.Draw(im)
    c = 255.5
    # 72 dp visible viewport (square) and 66 dp safe circle
    v0, v1 = round(512 * 18 / 108), round(512 * 90 / 108)
    d.rectangle((v0, v0, v1, v1), outline=rgb("#FF3B30"), width=2)
    r = 512 * 66 / 108 / 2
    d.ellipse((c - r, c - r, c + r, c + r), outline=rgb("#FFCC00"), width=2)
    r2 = 512 * 72 / 108 / 2
    d.ellipse((c - r2, c - r2, c + r2, c + r2), outline=rgb("#FF3B30"), width=1)
    return im


def display_width(feature, px_w, bg):
    return feature.resize((px_w, round(500 * px_w / 1024)), Image.LANCZOS), bg


def main():
    ico = {k: load(f"direction_{k.lower()}", "icon.png") for k in "AB"}
    ico48 = {k: load(f"direction_{k.lower()}", "icon_48.png") for k in "AB"}
    feat = {k: load(f"direction_{k.lower()}", "featureGraphic.png") for k in "AB"}
    shot = {k: load(f"direction_{k.lower()}", "screenshot_styleframe.png") for k in "AB"}

    # 01 icons 512 native
    sheet([(ico["A"], "A - Signed Sheet + Pen (512x512, native)"), (ico["B"], "B - Signature-Check Medallion (512x512, native)")],
          "01 Icons at native 512 px, whole image, A | B", "source: direction_a/icon.png, direction_b/icon.png").save(BOARD / "01_icon512_A_B_native.png")

    # 02 icons 48 native, on light and dark
    w, h = 360, 2 * 96 + 60
    c = Image.new("RGB", (w, h), BOARD_BG)
    d = ImageDraw.Draw(c)
    d.text((16, 6), "02 Icons at native 48 px (no scaling), A | B", font=font(True, 16), fill=FG)
    d.text((16, 28), "top: light list background, bottom: dark list background", font=font(False, 12), fill=MUTED)
    for row, (bgc, lab) in enumerate([((255, 255, 255), "light"), ((17, 18, 21), "dark")]):
        y0 = 52 + row * 96
        c.paste(Image.new("RGB", (w, 96), bgc), (0, y0))
        for col, k in enumerate("AB"):
            x0 = 40 + col * 160
            c.paste(ico48[k], (x0, y0 + 30))
            d.text((x0 + 60, y0 + 42), f"{k} ({lab})", font=font(False, 14), fill=(20, 20, 20) if row == 0 else (225, 225, 225))
    c.save(BOARD / "02_icon48_A_B_native.png")

    # 03 48 px x8 nearest
    z = {k: ico48[k].resize((384, 384), Image.NEAREST) for k in "AB"}
    sheet([(z["A"], "A - 48 px shown x8 (pixels only)"), (z["B"], "B - 48 px shown x8 (pixels only)")],
          "03 Icons at 48 px, each pixel shown as an 8x8 block", "judge the reading on sheet 02 / 01; this sheet only shows which pixels exist").save(
        BOARD / "03_icon48_A_B_x8_nearest.png")

    # 04 / 05 feature graphic
    lab = {"A": "A - featureGraphic.png (1024x500, native)", "B": "B - featureGraphic.png (1024x500, native)"}
    sheet([(feat["A"], lab["A"]), (feat["B"], lab["B"])], "04 Feature graphics, whole image at native size, A | B",
          "identical layout/copy; only palette and icon differ").save(BOARD / "04_featureGraphic_A_B_native.png")
    sheet([(feat["A"], lab["A"]), (feat["B"], lab["B"])], "05 Feature graphics, native size, stacked", "same pixels as sheet 04, stacked for viewers that downscale wide images",
          vertical=True).save(BOARD / "05_featureGraphic_A_B_stacked_native.png")

    # 06 styleframes
    sheet([(shot["A"], "A - screenshot_styleframe.png (864x1920, native)"),
           (shot["B"], "B - screenshot_styleframe.png (864x1920, native)")],
          "06 Screenshot styleframes, whole image at native size, A | B", "raw app captures, no store framing; A = LANCZOS resize of e2e/s3_01_after_done.png, B = of e2e/s1_01_open.png (MAD 0.0 each)").save(
        BOARD / "06_styleframe_A_B_native.png")

    # 07 safe-zone overlay
    sheet([(safezone_overlay(ico["A"], "A"), "A - overlay (legend in title)"),
           (safezone_overlay(ico["B"], "B"), "B - overlay (legend in title)")],
          "07 Adaptive-icon geometry overlaid on the 512 artwork (108 dp canvas basis)", "red square / red circle = 72 dp visible viewport and its inscribed circle; yellow circle = 66 dp safe zone - meaningful content must sit inside it").save(
        BOARD / "07_icon_safezone_overlay_A_B.png")

    # 08 mask simulation
    mask_simulation(ico).save(BOARD / "08_icon_launcher_mask_simulation.png")

    # 09 feature at display width (360 dp @3x = 1080 px; and @1x = 360 px)
    ref_w = 1080
    a3x, bgA = display_width(feat["A"], ref_w, rgb(HEX["A_bg"]))
    b3x, bgB = display_width(feat["B"], ref_w, rgb(HEX["B_bg"]))
    a1x, _ = display_width(feat["A"], 360, bgA)
    b1x, _ = display_width(feat["B"], 360, bgB)
    h = 60 + a3x.size[1] + 16 + b3x.size[1] + 16 + 130
    c = Image.new("RGB", (ref_w, h), BOARD_BG)
    d = ImageDraw.Draw(c)
    d.text((16, 6), "09 Feature graphics as rendered on a 360 dp-wide view (top: 3x density = 1080 px, 1:1 pixels)", font=font(True, 17), fill=FG)
    d.text((16, 30), "bottom strip: same at 1x (360 px) and reference text set at 12 dp / 14 dp / 16 dp in the muted colour #B4C3CD", font=font(False, 13), fill=MUTED)
    y = 60
    c.paste(a3x, (0, y)); y += a3x.size[1] + 16
    c.paste(b3x, (0, y)); y += b3x.size[1] + 16
    c.paste(a1x, (0, y)); c.paste(b1x, (372, y))
    x = 744
    d.text((x, y + 4), "reference, 3x:", font=font(False, 12), fill=MUTED)
    for i, dpn in enumerate((12, 14, 16)):
        d.text((x, y + 24 + i * 34), f"{dpn} dp text", font=font(False, dpn * 3), fill=rgb("#B4C3CD"))
    c.save(BOARD / "09_feature_at_360dp_display_width.png")

    # pixel maps of the 48 px icons (text evidence)
    def hexrgb(h):
        return rgb(h)
    pal = {"t": HEX["A_bg"], "n": HEX["A_ink"], "W": "#FFFFFF", "a": HEX["A_amber"], "d": HEX["B_disc"], "N": HEX["B_bg"]}
    lines = []
    for k in "AB":
        a = np.asarray(ico48[k]).astype(int)
        lines.append(f"== direction_{k.lower()}/icon_48.png  (# = pixel within tol 40 of a palette colour, + = blended edge pixel)")
        for name, hcode in (("t", pal["t"]), ("n", pal["n"]), ("W", "#FFFFFF"), ("a", pal["a"]), ("d", pal["d"]), ("N", pal["N"])):
            lines.append(f"   {name} = {hcode}")
        bgc = np.array(rgb(pal["t" if k == "A" else "N"]))
        for y in range(48):
            row = ""
            for x in range(48):
                p = a[y, x]
                ch = " "
                for name, hcode in pal.items():
                    if np.abs(p - np.array(hexrgb(hcode))).max() <= 40 and (name not in ("t", "n") or k == "A") and (name not in ("d", "N") or k == "B"):
                        ch = name
                        break
                else:
                    ch = "." if np.abs(p - bgc).max() <= 24 else "+"
                row += ch
            lines.append(f"   {y:02d} |{row}|")
    (BOARD / "icon48_pixelmaps.txt").write_text("\n".join(lines) + "\n")
    print("written:", sorted(p.name for p in BOARD.iterdir()))


if __name__ == "__main__":
    main()
