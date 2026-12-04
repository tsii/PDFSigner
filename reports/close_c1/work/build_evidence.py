#!/usr/bin/env python3
"""C1 board evidence builder (read-only on product code; writes under reports/close_c1/).

Renders the frozen dark masters at device scale (412x916 dp @3x = 1236x2748, i.e. 1 dp = 3 px, the
exact geometry of reports/t14fr17/e2e/s4_01_dark.png) and composes whole-screen side-by-side sheets:
  01  S02_fullwidth_dark master      | current dark frame      (matching state)
  02  S02_document_surface_dark      | current dark frame      (colour roles only; inset layout not built)
  03  current                        | TARGET simulation       (loaded state; board criteria applied to the
                                                              measured frame - a simulation, NOT a render)
  04  TARGET placeholder simulation  | custody B0 initial dark (pre-first-tile / placeholder state)
plus facts.txt (own measurements) and SHA256SUMS.
"""
import hashlib
import os
import subprocess
import textwrap
import sys

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))
os.chdir(ROOT)
OUT = "reports/close_c1"
WORK = f"{OUT}/work"
os.makedirs(WORK, exist_ok=True)

CUR = "reports/t14fr17/e2e/s4_01_dark.png"
MASTERS = ["docs/design/S02_fullwidth_dark.svg", "docs/design/S02_document_surface_dark.svg"]
CUSTODY_B0 = "artifacts/acc_fr16_iter2/renders/B0_initial_fit_dark.png"
CUSTODY_B2 = "artifacts/acc_fr16_iter2/renders/B2_fit_dark_jump_p6_last.png"
W, H, S = 1236, 2748, 3  # device px, density 3x


def hx(p):
    return "#%02X%02X%02X" % tuple(p[:3])


def lum(hexcol):
    r, g, b = [int(hexcol[i:i + 2], 16) / 255 for i in (1, 3, 5)]
    f = lambda c: c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
    y = 0.2126 * f(r) + 0.7152 * f(g) + 0.0722 * f(b)
    return 116 * y ** (1 / 3) - 16 if y > 0.008856 else 903.3 * y


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def font(size, bold=False):
    for cand in (["/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"] if bold else []) + [
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
        "/usr/share/fonts/truetype/roboto/unhinted/RobotoTTF/Roboto-Regular.ttf",
    ]:
        if os.path.exists(cand):
            return ImageFont.truetype(cand, size)
    return ImageFont.load_default()


def runs(im, x, y0, y1):
    """Vertical colour runs (>=1 px) down column x between rows y0..y1 inclusive."""
    out, prev, start = [], None, y0
    for y in range(y0, y1 + 1):
        c = im.getpixel((x, y))
        if c != prev:
            if prev is not None:
                out.append((start, y - 1, prev))
            prev, start = c, y
    out.append((start, y1, prev))
    return out


# ---------------------------------------------------------------- 1. render masters at 3x
master_png = {}
for m in MASTERS:
    dst = f"{WORK}/{os.path.basename(m).replace('.svg', '')}@3x.png"
    subprocess.run(["rsvg-convert", "-w", str(W), "-h", str(H), m, "-o", dst], check=True)
    master_png[m] = dst

cur = Image.open(CUR).convert("RGB")
assert cur.size == (W, H), cur.size
mf = Image.open(master_png[MASTERS[0]]).convert("RGB")
md = Image.open(master_png[MASTERS[1]]).convert("RGB")

facts = []
F = facts.append
F(f"C1 board evidence facts - own measurements (PIL pixel sampling), 1 dp = 3 px, frame {W}x{H} = 412x916 dp")
F(f"inputs: {CUR} sha256={sha256(CUR)}")
for m in MASTERS:
    F(f"master: {m} sha256={sha256(m)} -> {master_png[m]} ({W}x{H})")
F("")
F("== A. CURRENT dark frame s4_01_dark.png (centre column x=618 px = 206 dp; row runs >= 2 px) ==")
for s, e, c in runs(cur, 618, 228, 2200):
    if e - s >= 1:
        F(f"  y {s:4d}-{e:4d} dp {s/S:6.1f}-{(e+1)/S:6.1f} h={((e+1-s)/S):5.1f}dp {hx(c)}")
F("-- page edges (current): left/right edge columns and top/bottom edge rows --")
for ydp in (120, 400, 660):
    y = ydp * S
    F(f"  dp y={ydp}: left x0..x5=" + " ".join(hx(cur.getpixel((x, y))) for x in range(0, 6))
      + " | right x1230..x1235=" + " ".join(hx(cur.getpixel((x, y))) for x in range(1230, 1236)))
for y in range(262, 270):
    F(f"  top edge y={y} (dp {y/S:.1f}) centre={hx(cur.getpixel((618, y)))} left={hx(cur.getpixel((0, y)))}")
for y in range(2006, 2082):
    F(f"  bottom edge y={y} (dp {y/S:.1f}) centre={hx(cur.getpixel((618, y)))} left={hx(cur.getpixel((0, y)))}")
F("-- content fidelity samples (current): page paper / body text / ink / chrome --")
for label, xdp, ydp in [("paper (206,200)", 206, 200), ("paper (100,600)", 100, 600),
                        ("title glyph (38,90)", 38, 90), ("ink stroke (206,308)", 206, 308),
                        ("top bar (206,40)", 206, 40), ("window strip (206,84)", 206, 84),
                        ("dock (206,730)", 206, 730), ("pen pill (60,826)", 60, 826),
                        ("nav bar (206,905)", 206, 905)]:
    F(f"  {label:22s} {hx(cur.getpixel((xdp*S, ydp*S)))}")
F("")
F("== B. MASTER S02_fullwidth_dark.svg @3x (same sampling grid) ==")
for s, e, c in runs(mf, 618, 228, 2200):
    if e - s >= 1:
        F(f"  y {s:4d}-{e:4d} dp {s/S:6.1f}-{(e+1)/S:6.1f} h={((e+1-s)/S):5.1f}dp {hx(c)}")
for y in range(260, 270):
    F(f"  top edge y={y} (dp {y/S:.1f}) centre={hx(mf.getpixel((618, y)))} left={hx(mf.getpixel((0, y)))}")
for y in range(2004, 2040):
    F(f"  bottom edge y={y} (dp {y/S:.1f}) centre={hx(mf.getpixel((618, y)))} left={hx(mf.getpixel((0, y)))}")
for label, xdp, ydp in [("page fill (206,300)", 206, 300), ("page fill (4,300)", 4, 300),
                        ("gap (206,675)", 206, 675), ("gap (4,675)", 4, 675), ("peep (206,700)", 206, 700),
                        ("window strip (206,84)", 206, 84), ("top bar (206,40)", 206, 40), ("dock (206,730)", 206, 730)]:
    F(f"  {label:22s} {hx(mf.getpixel((xdp*S, ydp*S)))}")
F("== B'. MASTER S02_document_surface_dark.svg @3x ==")
for label, xdp, ydp in [("gutter left (18,400)", 18, 400), ("page fill (206,400)", 206, 400),
                        ("gutter right (394,400)", 394, 400), ("below page (206,628)", 206, 628),
                        ("page strip (206,106)", 206, 106), ("dock (206,700)", 206, 700)]:
    F(f"  {label:22s} {hx(md.getpixel((xdp*S, ydp*S)))}")
F("")
F("== C. Colour-role arithmetic ==")
for name, c in [("window #141218", "#141218"), ("page/placeholder #2B2930", "#2B2930"), ("outline #49454F", "#49454F"),
                ("current light window #FEF7FF", "#FEF7FF"), ("current light outline #CAC4D0", "#CAC4D0"),
                ("hardcoded placeholder #E8E8E8", "#E8E8E8")]:
    F(f"  {name:32s} L*={lum(c):5.1f}")
mix = lambda bg, fg, a: "#%02X%02X%02X" % tuple(round(a * int(fg[i:i + 2], 16) + (1 - a) * int(bg[i:i + 2], 16)) for i in (1, 3, 5))
F(f"  white paper @40% over window #141218 (app peep)      = {mix('#141218', '#FFFFFF', 0.4)}")
F(f"  page #2B2930 @40% over window #141218 (master peep)  = {mix('#141218', '#2B2930', 0.4)}")
F(f"  black @45% over window #141218 (master page shadow)  = {mix('#141218', '#000000', 0.45)}")
F(f"  white paper @40% over light window #FEF7FF (current)  = {mix('#FEF7FF', '#FFFFFF', 0.4)}")
F("")
F("== D. Custody dark renders (ACC FR-16 iter 2), same sampling grid ==")
for p in (CUSTODY_B0, CUSTODY_B2):
    if os.path.exists(p):
        im = Image.open(p).convert("RGB")
        F(f"  {p} {im.size[0]}x{im.size[1]} sha256={sha256(p)[:16]}")
        if im.size == (W, H):
            # find page-bottom transition down the centre column: last white run then what follows
            col = [im.getpixel((618, y)) for y in range(H)]
            whites = [y for y, c in enumerate(col) if c == (255, 255, 255)]
            last_w = whites[-1] if whites else -1
            F(f"    last pure-white centre row y={last_w} (dp {last_w/S:.1f}); following rows: "
              + " ".join(f"{y}:{hx(col[y])}" for y in range(last_w + 1, min(last_w + 30, H))))
            F(f"    left edge x0..x2 @dp300: " + " ".join(hx(im.getpixel((x, 900))) for x in range(0, 3)))
            F(f"    top edge centre y=262..270: " + " ".join(hx(im.getpixel((618, y))) for y in range(262, 271)))
    else:
        F(f"  {p}: MISSING")

# ---------------------------------------------------------------- 2. TARGET simulation (loaded state)
sim = cur.copy()
d = ImageDraw.Draw(sim)
PAGE_TOP, PAGE_BOT = 88 * S, 670 * S  # page rect rows 264..2009 (dp 88..670), as in master/current
# outline 1 dp (#49454F) inside the page rect on all four edges
d.rectangle([0, PAGE_TOP, W - 1, PAGE_TOP + 2], fill="#49454F")
d.rectangle([0, PAGE_BOT - 3, W - 1, PAGE_BOT - 1], fill="#49454F")
d.rectangle([0, PAGE_TOP, 2, PAGE_BOT - 1], fill="#49454F")
d.rectangle([W - 3, PAGE_TOP, W - 1, PAGE_BOT - 1], fill="#49454F")
# below the page: 2 dp drop shadow (black 45% over #141218), window #141218 to the peep, peep top outline, peep body
# (geometry per master: page 88..670, shadow visible 670..672, window 672..678, peep 678.. (clipped by dock at 692 here))
SHADOW = mix("#141218", "#000000", 0.45)
d.rectangle([0, PAGE_BOT, W - 1, PAGE_BOT + 5], fill=SHADOW)          # dp 670..672
PEEP_TOP = 678 * S
d.rectangle([0, PAGE_BOT + 6, W - 1, PEEP_TOP - 1], fill="#141218")   # dp 672..678 window
d.rectangle([0, PEEP_TOP - 3, W - 1, PEEP_TOP - 1], fill="#49454F")   # peep top outline (1 dp)
PEEP_BODY = mix("#141218", "#FFFFFF", 0.4)
d.rectangle([0, PEEP_TOP, W - 1, 2075], fill=PEEP_BODY)               # white paper @40% over window
sim.save(f"{WORK}/target_simulation_loaded.png")

# TARGET placeholder simulation: master page rect (fill #2B2930, outline, skeleton bars, field) composited
# into the measured dark chrome = the pre-first-tile state the masters depict.
ph = cur.copy()
ph.paste(mf.crop((0, PAGE_TOP, W, PAGE_BOT + 6 + 6)), (0, PAGE_TOP))  # page rect + shadow + window gap rows
ImageDraw.Draw(ph).rectangle([0, PAGE_BOT + 12, W - 1, PEEP_TOP - 1], fill="#141218")  # dp 674..678 window gap
# peep band in placeholder state: master peep (#2B2930 @40%) clipped to the app's shorter window (dock at 692)
peep_rows = mf.crop((0, PEEP_TOP, W, 716 * S))
ph.paste(peep_rows.resize((W, 2075 - PEEP_TOP + 1)), (0, PEEP_TOP))
ph.save(f"{WORK}/target_simulation_placeholder.png")

# ---------------------------------------------------------------- 3. sheets
BG, FG, MUTED, ACC = "#141218", "#E6E0E9", "#CAC4D0", "#D0BCFF"
SEP = 48
COLW = 990
fT, fS, fM = font(40, True), font(28), font(26)
WRAP = 66


def band(w, h, title, sub):
    im = Image.new("RGB", (w, h), "#1D1B20")
    dr = ImageDraw.Draw(im)
    dr.rectangle([0, h - 2, w, h - 1], fill="#49454F")
    t1, t2 = (title[:118], title[118:]) if len(title) > 118 else (title, "")
    dr.text((40, 18), t1, fill=FG, font=fT)
    if t2:
        dr.text((40, 62), t2, fill=FG, font=fT)
    dr.text((40, 104), sub, fill=MUTED, font=fS)
    return im


def sheet(name, left, lcap, right, rcap, notes, title, sub, strips=None, strip_caps=None):
    """strips: list of (y0, y1) row windows magnified x4 shown for both panels under the whole screens."""
    strip_h = 0
    if strips:
        strip_h = sum((y1 - y0) * 4 + 70 for y0, y1 in strips)
    head = band(W * 2 + SEP + COLW, 160, title, sub)
    capL = band(W, 96, lcap.split("\n")[0], lcap.split("\n")[1] if "\n" in lcap else "")
    capR = band(W, 96, rcap.split("\n")[0], rcap.split("\n")[1] if "\n" in rcap else "")
    total_h = 160 + H + 96 + (24 + strip_h if strips else 0) + 40
    out = Image.new("RGB", (head.width, total_h), BG)
    out.paste(head, (0, 0))
    out.paste(left, (0, 160))
    out.paste(right, (W + SEP, 160))
    out.paste(capL, (0, 160 + H))
    out.paste(capR, (W + SEP, 160 + H))
    dr = ImageDraw.Draw(out)
    dr.rectangle([W + 4, 160, W + SEP - 5, 160 + H], fill="#49454F")
    x0 = W * 2 + SEP * 2
    dr.rectangle([x0 - 2, 160, x0 - 1, 160 + H], fill="#49454F")
    y = 160 + 20
    wrapped = []
    for i, line in enumerate(notes):
        parts = textwrap.wrap(line, WRAP, subsequent_indent="  ", break_long_words=False) or [line]
        for j, part in enumerate(parts):
            wrapped.append((i, j, part))
    for k, (i, j, line) in enumerate(wrapped):
        fnt = fT if (i == 0 and j == 0) else fM
        col = ACC if (i == 0 and j == 0) else (FG if (line.startswith("-") or j > 0 and notes[i].startswith("-")) else MUTED)
        dr.text((x0 + 24, y), line, fill=col, font=fnt)
        y += (54 if i == 0 else 38)
    if strips:
        yy = 150 + H + 96 + 24
        dr.text((40, yy - 4), "DETAIL x4 (1 dp = 12 px) - same rows from both whole-screen panels above, no resampling of content",
                fill=ACC, font=fM)
        yy += 46
        for (y0, y1), cl, cr in zip(strips, strip_caps, strip_caps[1:]):
            hgt = (y1 - y0) * 4
            out.paste(left.crop((0, y0, W, y1)).resize((W, hgt), Image.NEAREST), (0, yy))
            out.paste(right.crop((0, y0, W, y1)).resize((W, hgt), Image.NEAREST), (W + SEP, yy))
            dr.rectangle([0, yy, W - 1, yy + hgt - 1], outline="#49454F", width=3)
            dr.rectangle([W + SEP, yy, W + SEP + W - 1, yy + hgt - 1], outline="#49454F", width=3)
            dr.text((40, yy + hgt + 6), cl, fill=MUTED, font=fM)
            dr.text((W + SEP + 40, yy + hgt + 6), cr, fill=MUTED, font=fM)
            yy += hgt + 70
    path = f"{OUT}/{name}"
    out.save(path, optimize=True)
    return path


def rgb(p):
    return Image.open(p).convert("RGB")


common_hdr = ("C1 OWED-DARK-PAGE - UI/UX acceptance board (GLM 5.4, fresh; author != reviewer) - attempt C1-BOARD-ATTEMPT2 "
              "- whole-screen side-by-side, 412x916 dp @3x (1 dp = 3 px), panels not resampled")
curcap = "CURRENT reports/t14fr17/e2e/s4_01_dark.png (multipage.pdf p1, 100 %, system night ON per run_log l.141)\nmeasured: window gap #FEF7FF, outline #CAC4D0 - light tokens under dark chrome"

notes1 = [
    "FINDINGS (whole screen)",
    "- composition/hierarchy/action shapes: conform (top bar, pager, slider, go-to row, Pen/Text/Sign)",
    "- page rect geometry conforms: dp 88..670 full-bleed, gap 8 dp, dock separator #49454F",
    "- MISMATCH window/gap: current #FEF7FF vs master #141218 (L* 97 vs 6.8)",
    "- MISMATCH outline: current #CAC4D0 hairline vs master #49454F 1 dp",
    "- page interior: current white bitmap (true PDF paper) vs master",
    "  #2B2930 skeleton = placeholder state; board maps page colour to",
    "  placeholder (AC-2), paper stays white (AC-4) - no tint",
    "- environment, non-gating: 3-button nav bar (dp 868..916) vs master",
    "  gesture inset; dock shifted up, peep clipped to dp 682..692",
    "- no Pen mode selected in frame (state), master shows Pen active",
]
notes2 = [
    "COLOUR ROLES (document-surface variant)",
    "- inset layout (page strip, rx4 page 36..376 x 140..620,",
    "  dock at 636) is NOT the built state; built = fullwidth",
    "- judged only for page-window colour roles:",
    "  window around page = #141218 (gutters, below page)",
    "  page rect = #2B2930 + #49454F outline + #49454F bars",
    "- confirms: #2B2930 is the PAGE colour in both masters,",
    "  #141218 is the WINDOW colour in both masters",
    "- proposal §3.1 assigns #2B2930 to gutters/gap/overscroll:",
    "  contradicts both masters -> corrected by board AC-1",
]
notes3 = [
    "TARGET (board criteria AC-1/4/5/6 applied to the",
    "measured frame; SIMULATION, not a render)",
    "- loaded page: paper #FFFFFF untouched; ink/text untouched",
    "- outline #49454F, 1 dp, four edges",
    "- 2 dp drop shadow black 45 % (#0B0A0D), then window",
    "  #141218 to the peep",
    "- peep = next page's white paper @40 % over #141218",
    "  = #727074 (ACC custody B2 shows the same value)",
    "- nothing else changes vs the current frame",
    "- placeholder state (AC-2/3) is on sheet 04",
]
notes4 = [
    "PLACEHOLDER STATE (dark, pre-first-tile)",
    "- left: master page rect (#2B2930, #49454F outline,",
    "  #49454F skeleton bars, field chip) composited into",
    "  the measured dark chrome = AC-2 target (SIMULATION)",
    "- right: custody B0 initial dark frame (real render,",
    "  ACC FR-16 iter 2) - see facts.txt D for what it shows",
    "- AC-3: from first frame to first tile no light slab",
    "  (#FFFFFF / #E8E8E8 / #FEF7FF / #CAC4D0) may appear",
    "  inside the page window in dark theme",
    "- today's hardcoded placeholderPaint #E8E8E8 (l.256)",
    "  is light in every theme -> must become a token",
]
p1 = sheet("01_S02_fullwidth_dark_master_vs_current_whole.png", mf,
           "MASTER docs/design/S02_fullwidth_dark.svg (rsvg-convert @3x, 1236x2748)\nmatching state: page 3 of 12 fullwidth, Pen active, next-page peep 40 %",
           cur, curcap, notes1, "SHEET 01 - " + common_hdr,
           "left = frozen master (design standard) | right = current dark frame. Judge composition, colour roles, hierarchy, action shapes.",
           strips=[(1988, 2096), (252, 300)],
           strip_caps=["LEFT master rows y1988-2096 (dp 662.7-698.7): outline, 2 dp shadow, window gap #141218, peep",
                       "RIGHT current rows y1988-2096: outline #CAC4D0, gap #FEF7FF, peep #FEFAFF, dock rule #49454F",
                       "LEFT master rows y252-300 (dp 84-100): window strip #141218, page top outline, #2B2930 page",
                       "RIGHT current rows y252-300: window strip #141218 (correct), outline #CAC4D0, white paper"])
p2 = sheet("02_S02_document_surface_dark_master_vs_current_whole.png", md,
           "MASTER docs/design/S02_document_surface_dark.svg (rsvg-convert @3x, 1236x916 dp)\nNOT the built layout (inset page) - colour roles only",
           cur, curcap, notes2, "SHEET 02 - " + common_hdr,
           "left = document-surface master variant | right = current dark frame (fullwidth state). Colour roles of page vs window only.",
           strips=[(400, 500)],
           strip_caps=["LEFT master rows y400-500 (dp 133-167): window #141218 gutter, outline, #2B2930 page, skeleton bars",
                       "RIGHT current rows y400-500: outline #CAC4D0, white paper, text - no gutter in fullwidth"])
p3 = sheet("03_current_vs_target_simulation_loaded_whole.png", cur, curcap,
           rgb(f"{WORK}/target_simulation_loaded.png"),
           "TARGET (simulation) = current frame with AC-1/4/5/6 applied: outline #49454F, shadow, window #141218, peep #727074\nNOT a render - for the implementation lane's orientation only; acceptance needs a real render beside sheet 01",
           notes3, "SHEET 03 - " + common_hdr,
           "left = current | right = target simulation (loaded state). The whole-screen difference is confined to the page outline and the 22 dp band above the dock.",
           strips=[(1988, 2096), (252, 300)],
           strip_caps=["LEFT current rows y1988-2096", "RIGHT target rows y1988-2096 (outline, shadow, window, peep)",
                       "LEFT current rows y252-300", "RIGHT target rows y252-300 (outline #49454F 1 dp)"])
b0 = rgb(CUSTODY_B0) if os.path.exists(CUSTODY_B0) else cur
p4 = sheet("04_target_placeholder_simulation_vs_custody_B0_whole.png", rgb(f"{WORK}/target_simulation_placeholder.png"),
           "TARGET placeholder (SIMULATION) = master page rect composited into the measured dark chrome = AC-2\npre-first-tile / empty / error state; peep = master peep clipped to the app window",
           b0, f"CUSTODY RENDER {CUSTODY_B0} (real initial dark frame, ACC FR-16 iter 2, 1236x2748)\nwhat it shows is measured in facts.txt section D",
           notes4, "SHEET 04 - " + common_hdr,
           "left = target placeholder state (simulation from master) | right = real initial dark custody render.",
           strips=[(252, 400), (1900, 2096)],
           strip_caps=["LEFT target rows y252-400 (dp 84-133): window #141218, #49454F outline, #2B2930 page, first skeleton bar",
                       "RIGHT custody B0 rows y252-400", "LEFT target rows y1900-2096", "RIGHT custody B0 rows y1900-2096"])

# downscaled viewing copies (for quick sight-check only; judgement is on the full-res sheets)
for p in (p1, p2, p3, p4):
    im = Image.open(p)
    im.thumbnail((1800, 4000))
    im.save(f"{WORK}/view_{os.path.basename(p)}")

with open(f"{OUT}/facts.txt", "w") as fh:
    fh.write("\n".join(facts) + "\n")
with open(f"{OUT}/SHA256SUMS", "w") as fh:
    for p in [CUR] + MASTERS + [p1, p2, p3, p4, f"{OUT}/facts.txt", f"{WORK}/build_evidence.py"]:
        fh.write(f"{sha256(p)}  {p}\n")
print("\n".join(facts))
print("\nSHEETS:")
for p in (p1, p2, p3, p4):
    print(" ", p, Image.open(p).size, sha256(p)[:16])
