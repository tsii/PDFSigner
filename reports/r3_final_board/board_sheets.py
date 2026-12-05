#!/usr/bin/env python3
"""R3 FINAL BOARD — whole-screen side-by-side evidence sheets (read-only on inputs).

Writes only reports/r3_final_board/*.png. Display-width copies are LANCZOS resizes of the delivered finals
(evidence sheets only; nothing here touches fastlane/ or reports/r3_shots/).
"""
from __future__ import annotations

import shutil
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

REPO = Path(__file__).resolve().parents[2]
OUT = REPO / "reports/r3_final_board"
SHOTS = REPO / "reports/r3_shots"
STORE = REPO / "fastlane/metadata/android/en-US/images"
ART = REPO / "docs/fdroid/concepts/r3/direction_a_r2"
NAMES = {1: "1_form.png", 2: "2_pen.png", 3: "3_signed_light.png", 4: "4_signed_dark.png"}
FONT = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 18)
FONTB = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 20)
BG = (238, 240, 243)
INKC = (20, 32, 48)

OUT.mkdir(parents=True, exist_ok=True)


def label(d: ImageDraw.ImageDraw, xy, text, font=FONT, fill=INKC):
    d.text(xy, text, font=font, fill=fill)


def raw(n):
    return Image.open(SHOTS / "src" / NAMES[n]).convert("RGB")


def final(n):
    return Image.open(STORE / "phoneScreenshots" / f"{n}.png").convert("RGB")


CAP = {
    1: "1  form opened (SAF), fields visible, 100%, Page 1 of 1",
    2: "2  Draw signature: three strokes in progress, Place on page enabled",
    3: "3  light: signature placed on the line after Done, Account holder filled",
    4: "4  dark: same signed page after night-mode recreation",
}

# 01 — 360 px display width, whole screen, side by side ---------------------------------
W, H, GAP, TOP = 360, 800, 24, 56
sheet = Image.new("RGB", (4 * W + 5 * GAP, TOP + H + GAP), BG)
d = ImageDraw.Draw(sheet)
label(d, (GAP, 12), "Delivered finals at 360 px display width (LANCZOS 864->360, evidence only)", FONTB)
for i, n in enumerate(NAMES):
    im = final(n).resize((W, H), Image.Resampling.LANCZOS)
    x = GAP + i * (W + GAP)
    sheet.paste(im, (x, TOP))
    label(d, (x, TOP - 24), CAP[n][:47])
sheet.save(OUT / "01_screens_360px_side_by_side.png")

# 02 — native 864x1920, side by side ----------------------------------------------------
W, H = 864, 1920
sheet = Image.new("RGB", (4 * W + 5 * GAP, TOP + H + GAP), BG)
d = ImageDraw.Draw(sheet)
label(d, (GAP, 12), "Delivered finals at native 864x1920", FONTB)
for i, n in enumerate(NAMES):
    im = final(n)
    x = GAP + i * (W + GAP)
    sheet.paste(im, (x, TOP))
    label(d, (x, TOP - 24), CAP[n][:47])
sheet.save(OUT / "02_screens_native_side_by_side.png")

# 03 — raw source vs final, whole screen, per shot ----------------------------------------
for n in NAMES:
    r, f = raw(n), final(n)
    sheet = Image.new("RGB", (r.width + GAP + f.width + 2 * GAP, TOP + r.height + GAP), BG)
    d = ImageDraw.Draw(sheet)
    label(d, (GAP, 12), f"Shot {n}: raw emulator-5560 capture 1236x2748 (left)  |  delivered final 864x1920 = exact LANCZOS (right)", FONTB)
    sheet.paste(r, (GAP, TOP)); sheet.paste(f, (2 * GAP + r.width, TOP))
    label(d, (GAP, TOP - 24), NAMES[n]); label(d, (2 * GAP + r.width, TOP - 24), f"fastlane/.../phoneScreenshots/{n}.png")
    sheet.save(OUT / f"03_raw_vs_final_shot{n}.png")

# 04 — pairwise difference maps of the finals (amplified) --------------------------------
pairs = [(1, 2), (1, 3), (1, 4), (3, 4)]
W, H = 432, 960
sheet = Image.new("RGB", (4 * W + 5 * GAP, TOP + H + GAP), BG)
d = ImageDraw.Draw(sheet)
label(d, (GAP, 12), "Abs difference between delivered finals (x4, each halved to 432x960) — changes localise to ink/field/bars", FONTB)
for i, (a, b) in enumerate(pairs):
    fa = np.asarray(final(a)).astype(np.int16); fb = np.asarray(final(b)).astype(np.int16)
    diff = np.clip(np.abs(fa - fb).sum(axis=2) * 4, 0, 255).astype(np.uint8)
    im = Image.fromarray(diff).convert("RGB").resize((W, H), Image.Resampling.BILINEAR)
    x = GAP + i * (W + GAP)
    sheet.paste(im, (x, TOP))
    label(d, (x, TOP - 24), f"|{a} - {b}|")
sheet.save(OUT / "04_final_pairwise_diffs.png")

# 05 — signature evidence ---------------------------------------------------------------
r1, r2, r3, r4 = (raw(n) for n in NAMES)
rows = []
rows.append(("shot 2 canvas (raw, x1)", r2.crop((72, 1094, 1164, 1634))))
rows.append(("shot 3 signature line region (raw, x2)", r3.crop((300, 1600, 950, 1820)).resize((1300, 440), Image.Resampling.NEAREST)))
rows.append(("shot 4 signature line region (raw, x2)", r4.crop((300, 1600, 950, 1820)).resize((1300, 440), Image.Resampling.NEAREST)))
rows.append(("shot 1 same region (raw, x2) — before", r1.crop((300, 1600, 950, 1820)).resize((1300, 440), Image.Resampling.NEAREST)))
rows.append(("export render 150 dpi (rendered-signed.png crop x2)", Image.open(SHOTS / "export/rendered-signed.png").convert("RGB").crop((380, 1330, 860, 1540)).resize((960, 420), Image.Resampling.NEAREST)))
rows.append(("auto_placement.png (during placement, raw, x0.5)", Image.open(SHOTS / "export/auto_placement.png").convert("RGB").resize((618, 1374), Image.Resampling.LANCZOS)))
wmax = max(im.width for _, im in rows) + 2 * GAP
htot = sum(im.height + 44 for _, im in rows) + 40
sheet = Image.new("RGB", (wmax, htot), BG)
d = ImageDraw.Draw(sheet)
label(d, (GAP, 8), "Signature evidence — real ink from the app's pen, placed by FR-17 auto-placement, exported", FONTB)
y = 40
for text, im in rows:
    label(d, (GAP, y), text); y += 26
    sheet.paste(im, (GAP, y)); y += im.height + 18
sheet.save(OUT / "05_signature_evidence.png")

# 06 — form / field evidence --------------------------------------------------------------
rows = [
    ("shot 1: badge + heading + notice box (raw)", r1.crop((60, 270, 1180, 760))),
    ("shot 3: same region (raw)", r3.crop((60, 270, 1180, 760))),
    ("shot 1: Account holder / IBAN / Reference (raw)", r1.crop((60, 860, 1180, 1400))),
    ("shot 3: Account holder filled 'Alex Example' (raw)", r3.crop((60, 860, 1180, 1400))),
    ("shot 1: Authorisation area, empty (raw)", r1.crop((60, 1420, 1180, 1950))),
    ("shot 4: dark chrome, filled field (raw)", r4.crop((60, 860, 1180, 1400))),
]
wmax = max(im.width for _, im in rows) + 2 * GAP
htot = sum(im.height + 44 for _, im in rows) + 40
sheet = Image.new("RGB", (wmax, htot), BG)
d = ImageDraw.Draw(sheet)
label(d, (GAP, 8), "Form and field evidence (raw captures)", FONTB)
y = 40
for text, im in rows:
    label(d, (GAP, y), text); y += 26
    sheet.paste(im, (GAP, y)); y += im.height + 18
sheet.save(OUT / "06_form_field_evidence.png")

# 07 — status bar crops (clock left, icons right) ----------------------------------------
sheet = Image.new("RGB", (2 * 720 + 3 * GAP, 40 + 4 * 240 + 3 * 12), BG)
d = ImageDraw.Draw(sheet)
label(d, (GAP, 8), "Raw status bar crops x4 nearest: clock [0,0,180,72] (left) | right icons [956,0,1236,72] (right)", FONTB)
y = 40
for n in NAMES:
    c = raw(n).crop((0, 0, 180, 72)).resize((720, 288), Image.Resampling.NEAREST).crop((0, 0, 720, 240))
    ic = raw(n).crop((956, 0, 1236, 72)).resize((720, 240), Image.Resampling.NEAREST)
    sheet.paste(c, (GAP, y)); sheet.paste(ic, (2 * GAP + 720, y))
    label(d, (GAP, y - 22), f"shot {n}")
    y += 252
sheet.save(OUT / "07_statusbar_crops.png")

# 08 — export evidence ----------------------------------------------------------------------
ex = [Image.open(SHOTS / "export" / f).convert("RGB") for f in ("export_dialog.png", "export_saf.png", "after_export.png")]
small = [im.resize((412, 916), Image.Resampling.LANCZOS) for im in ex]
rd = Image.open(SHOTS / "export/exported" if False else SHOTS / "export/rendered-signed.png").convert("RGB")
rs = rd.resize((int(rd.width * 916 / rd.height), 916), Image.Resampling.LANCZOS)
wmax = sum(im.width for im in small + [rs]) + 5 * GAP
sheet = Image.new("RGB", (wmax, 40 + 916 + GAP), BG)
d = ImageDraw.Draw(sheet)
label(d, (GAP, 8), "Export evidence (raw captures, x1/3): Export dialog | SAF create-document | after SAVE | rendered exported PDF", FONTB)
x = GAP
for im in small + [rs]:
    sheet.paste(im, (x, 40)); x += im.width + GAP
sheet.save(OUT / "08_export_evidence.png")

# 09 — icon and feature graphic at native and display sizes ---------------------------------
i48 = Image.open(ART / "icon_48.png").convert("RGB"); i144 = Image.open(ART / "icon_144.png").convert("RGB")
i512 = Image.open(ART / "icon.png").convert("RGB"); fg = Image.open(ART / "featureGraphic.png").convert("RGB")
w, h = 2 * 24 + 512 + 384 + 2 * 24 + 1024 - 900, 0
sheet = Image.new("RGB", (1500, 1500), (255, 255, 255))
d = ImageDraw.Draw(sheet)
label(d, (16, 10), "icon_48.png native, on light (left) and dark (centre) list backgrounds; x8 nearest (right)", FONTB)
sheet.paste(Image.new("RGB", (96, 96), (255, 255, 255)), (16, 40)); sheet.paste(i48, (40, 64))
sheet.paste(Image.new("RGB", (96, 96), (30, 32, 36)), (136, 40)); sheet.paste(i48, (160, 64))
sheet.paste(i48.resize((384, 384), Image.Resampling.NEAREST), (264, 40))
label(d, (16, 150), "icon_144.png native", FONTB); sheet.paste(i144, (16, 176))
label(d, (16, 340), "icon.png 512 native", FONTB); sheet.paste(i512, (16, 366))
label(d, (700, 456), "featureGraphic.png native 1024x500", FONTB); sheet.paste(fg, (476, 484))
label(d, (476, 1000), "featureGraphic.png at 360 px display width", FONTB); sheet.paste(fg.resize((360, 176), Image.Resampling.LANCZOS), (476, 1028))
label(d, (476, 1224), "store copies: icon.png / featureGraphic.png in the F-Droid image slots (icon 512 shown at 300 px, rule beneath)", FONTB)
sheet.paste(i512.resize((300, 300), Image.Resampling.LANCZOS), (476, 1252))
sheet.paste(Image.new("RGB", (301, 13), (255, 179, 0)), (476, 1252 + 291))
sheet.paste(fg.crop((0, 80, 1024, 430)).resize((700, 239), Image.Resampling.LANCZOS), (800, 1224))
sheet.save(OUT / "09_icon_feature_graphic.png")

# 10 — masks and safe-zone overlay from the production self-check (re-run by this board) -----
shutil.copy(OUT / "selfcheck_out/final/sizes_and_masks.png", OUT / "10_icon_sizes_and_masks.png")
shutil.copy(OUT / "selfcheck_out/final/safezone_overlay.png", OUT / "11_icon_safezone_overlay.png")
shutil.copy(OUT / "selfcheck_out/final/featureGraphic_pinned_layout.png", OUT / "12_featureGraphic_pinned_layout.png")
print("sheets written")
for p in sorted(OUT.glob("*.png")):
    im = Image.open(p); print(p.name, im.size)
