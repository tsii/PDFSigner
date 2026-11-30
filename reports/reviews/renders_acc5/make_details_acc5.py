#!/usr/bin/env python3
"""ACC #5 evidence builder: master|render side-by-sides (whole screen, 50 %) and the R1–R4 detail strips from raw/render_*.png.
Usage: make_details_acc5.py  (paths fixed to this evidence directory)."""
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFont

R = os.path.dirname(os.path.abspath(__file__))
RAW = f"{R}/raw"
PX = 3
FONT = ImageFont.load_default(size=15) if hasattr(ImageFont, "load_default") else ImageFont.load_default()


def img(name):
    return Image.open(f"{RAW}/render_{name}.png").convert("RGB")


def side(s, t, name):
    m = Image.open(f"{R}/masters/master_{s}_{t}.png").convert("RGB")
    r = img(name)
    out = Image.new("RGB", (m.width + r.width + 8, max(m.height, r.height)), (0, 0, 0))
    out.paste(m, (0, 0))
    out.paste(r, (m.width + 8, 0))
    out = out.resize((out.width // 2, out.height // 2), Image.LANCZOS)
    out.save(f"{R}/side_{s}_{t}.png")
    print("side", s, t, name, out.size)


def strip(tiles, path, scale=1.0, cols=None, gap=10, bg=(32, 32, 32)):
    """tiles: list of (PIL image, caption). Laid out in a row (or grid with cols), scaled."""
    w = max(t.width for t, _ in tiles)
    h = max(t.height for t, _ in tiles)
    n = len(tiles)
    cols = cols or n
    rows = (n + cols - 1) // cols
    W, H = int(w * scale), int(h * scale)
    out = Image.new("RGB", (cols * (W + gap) + gap, rows * (H + gap + 22) + gap), bg)
    d = ImageDraw.Draw(out)
    for i, (t, cap) in enumerate(tiles):
        c, r_ = i % cols, i // cols
        x, y = gap + c * (W + gap), gap + r_ * (H + gap + 22)
        out.paste(t.resize((int(t.width * scale), int(t.height * scale)), Image.NEAREST), (x, y))
        d.text((x, y + H + 3), cap, fill=(240, 240, 240), font=FONT)
    out.save(path)
    print("detail", os.path.basename(path), out.size)


def crop(name, box):
    return img(name).crop(box)


def main():
    # ---- whole-screen side-by-sides (masters are the ACC #3/#4 masters, sha-identical)
    side("S02", "light", "S02_light_after_done_gnav")
    side("S02", "dark", "S02_dark_after_done_gnav")
    side("S05", "light", "S05_light_ime_open_gnav")
    side("S05", "dark", "S05_dark_ime_open_gnav")
    side("S01", "light", "S01_light_gnav"); side("S01", "dark", "S01_dark")
    side("S03", "light", "S03_light_gnav"); side("S03", "dark", "S03_dark")
    side("S04", "light", "S04_light"); side("S04b", "light", "S04b_light")
    side("S06", "light", "S06_light_18pt"); side("S07", "light", "S07_light")
    side("S04b", "dark", "S04b_dark_default_placement"); side("S07", "dark", "S07_dark")

    # ---- R1: rendered box vs the real widget rect (annotated 3x crop, light after Done)
    t = "S02_light_after_done_gnav"
    box = (380, 580, 1130, 960)                       # full_name row … country row
    c = crop(t, box).resize(((box[2] - box[0]) * 3, (box[3] - box[1]) * 3), Image.NEAREST)
    d = ImageDraw.Draw(c)

    def dp_rect(x0, y0, x1, y1, col, w=3):
        X0, Y0 = (x0 - box[0]) * 3, (y0 - box[1]) * 3
        d.rectangle([X0, Y0, (x1 - box[0]) * 3, (y1 - box[1]) * 3], outline=col, width=w)

    dp_rect(451, 625, 861, 663, (0, 150, 0))           # true widget full_name 200–440 pt → 136.3 dp
    dp_rect(451, 900, 724, 938, (0, 150, 0))           # true widget country 200–360 pt → 90.8 dp
    d.text((10, 8), "green = real widget rect (form.pdf /Rect)  -  the purple box is what 4c92187 draws: 45.7 dp wide for BOTH (width = |screenY − screenX|)", fill=(0, 110, 0), font=FONT)
    c.save(f"{R}/detail_R1_box_vs_widget_light.png")
    print("detail detail_R1_box_vs_widget_light.png", c.size)

    # ---- R1: value truncation tiles (4x): master box, light fresh open, light after Done, dark after Done
    fb = (400, 590, 900, 700)
    tiles = [(Image.open(f"{R}/masters/master_S02_light.png").convert("RGB").crop((190, 880, 780, 1030)), "MASTER S02: 'Jane Appleseed' legible in a 178x34 dp box"),
             (crop("S02_light_fresh_open", fb), "light, fresh open: file value 'Jane Doe' -> 'Jane'"),
             (crop("S02_light_after_done_gnav", fb), "light, after Done: committed 'Jane Appleseed' -> 'Jane'"),
             (crop("S02_dark_after_done_gnav", fb), "dark, after Done: committed 'Jane Appleseed' -> 'Jane'")]
    strip(tiles, f"{R}/detail_R1_value_truncation.png", scale=2.0, cols=2)

    # ---- R2: mark + disc tiles (3x) across states
    wz = (270, 680, 680, 840)
    tiles = [(crop(n, wz), f"{lab}") for n, lab in (("S02_light_fresh_open", "light fresh open (cold)"), ("S02_light_fresh_open_gnav", "light fresh open, gesture nav"),
                                                      ("S02_light_pen_armed_gnav", "light after S03 Done"), ("S02_light_after_done_gnav", "light after S05 Done"),
                                                      ("S02_light_cold_restore", "light cold restore"), ("S02_light_restored_cold_gnav", "light cold restore (gesture nav)"),
                                                      ("S02_dark_fresh_open_nowip", "dark fresh open, no WIP"), ("S02_dark_after_done_gnav", "dark after Done (red)"),
                                                      ("S02_dark_cold_restore_gnav", "dark cold restore (red)"))]
    strip(tiles, f"{R}/detail_R2_mark_disc_states.png", scale=2.0, cols=3)

    # ---- R3: master sheet beside the render sheet (aligned at the sheet top, 50 %)
    for t_, name in (("light", "S05_light_ime_open_gnav"), ("dark", "S05_dark_ime_open_gnav")):
        m = Image.open(f"{R}/masters/master_S05_{t_}.png").convert("RGB").crop((0, 1280, 1236, 2330))
        r = img(name).crop((0, 676, 1236, 1724))
        strip([(m, "MASTER S05 (sheet 430–775.7 dp, 345.7 tall)"), (r, f"RENDER {t_}, IME open (sheet 225.3–570.7/572.7 dp, 345.3/347.4 tall)")], f"{R}/detail_R3_S05_{t_}_sheet.png", scale=0.5)

    # ---- R4: dead-area taps keep the sheet; scrim tap dismisses
    tiles = [(img("S05_light_ime_open"), "entry (IME open)"), (img("S05_light_deadtap_13dp_below_dropdown"), "after tap (206,450) dp"),
             (img("S05_light_deadtap_gap_radio_done_right"), "after tap (300,497) dp"), (img("S05_light_deadtap_title_row_right"), "after tap (333,268) dp"),
             (img("S05_light_deadtap_gap_field_country_caption"), "after tap (300,357) dp"), (img("S05_light_deadtap_gap_dropdown_colour_caption"), "after tap (67,447) dp")]
    strip(tiles, f"{R}/detail_R4_deadtap_keeps_sheet.png", scale=0.25, cols=3)
    strip([(img("S05_dark_reopened"), "dark S05 reopened (IME lifted)"), (img("S02_dark_after_scrimtap"), "after scrim tap (206,150) dp -> S02"),
           (img("S05_light_reopened"), "light S05 reopened"), (img("S02_light_after_scrimtap"), "after scrim tap (206,150) dp -> S02")], f"{R}/detail_R4_scrimtap_dismisses.png", scale=0.25, cols=4)

    # ---- environment: navigation-mode delta (3-button vs gesture) on the S02 bottom chrome
    b = (0, 1748, 1236, 2748)
    acc4 = Image.open(f"{os.path.dirname(R)}/renders_acc4/raw/render_S02_light_form_p1.png").convert("RGB")
    strip([(acc4.crop(b), "ACC #4 frame (a72d574): gesture nav"), (crop("S02_light_fresh_open", b), "ACC #5 first pass: 3-button nav (AVD delta)"),
           (crop("S02_light_fresh_open_gnav", b), "ACC #5 after restoring gesture nav = ACC #4 layout")], f"{R}/detail_env_nav_mode_delta.png", scale=0.5, cols=3)


if __name__ == "__main__":
    main()
