#!/usr/bin/env python3
"""ACC #3 (whole-app design acceptance, 2026-11-30) — measurements on the WIRED renders.

Reuses the helper set of reports/reviews/renders_t13a_r1/measure_r1.py (masks, bbox, ink rows,
the whole-column sheet-top search below the band — the round-1 "first 300 dp only" blind spot is
NOT reproduced here; S05's content-sized sheet is found wherever it starts) and adds the wired-state
probes: velocity stroke profile (real ink pipeline), capture-box fill/border, placement frame +
handles, S05 sheet vs IME, S06 frame box vs master, S07 filename field, notice dialog container.
Every line: tag, master value, render value, PASS/FAIL/NOTE at the ACC tolerance (±2 dp; colours
±8 levels for scrim quantisation). Masters = rsvg rasters (Roboto); renders = lossless console
screenshots 1236x2748 (private AVD acc3_a37, 3 px/dp).
Usage: measure_acc3.py   (paths fixed to this evidence directory)"""
import os
import numpy as np
from PIL import Image

PX = 3
R = os.path.dirname(os.path.abspath(__file__))
TOL = 2.0
FAILS, NOTES = [], []

C = {  # theme colours (brief) — rgb
    "light": dict(surface=(254, 247, 255), sheet=(247, 242, 250), bar=(247, 242, 250), page=(255, 255, 255),
                  primary=(103, 80, 164), onprimary=(255, 255, 255), pc=(234, 221, 255), opc=(33, 0, 93),
                  dialog=(236, 230, 240), sch=(230, 224, 233), ink=(0, 0, 0), outline=(121, 116, 126)),
    "dark": dict(surface=(20, 18, 24), sheet=(29, 27, 32), bar=(29, 27, 32), page=(43, 41, 48),
                 primary=(208, 188, 255), onprimary=(56, 30, 114), pc=(79, 55, 139), opc=(234, 221, 255),
                 dialog=(43, 41, 48), sch=(55, 52, 62), ink=(0, 0, 0), outline=(147, 143, 153)),
}


def load(path):
    return np.asarray(Image.open(path).convert("RGB")).astype(int)


def scrim(rgb, a=0.32):
    return tuple(int(round(v * (1 - a))) for v in rgb)


def mask(img, rgb, tol=3):
    return (np.abs(img - np.array(rgb)).max(axis=2) <= tol)


def bbox(m, x0=0, y0=0, x1=None, y1=None):
    x1 = m.shape[1] if x1 is None else x1
    y1 = m.shape[0] if y1 is None else y1
    sub = m[y0:y1, x0:x1]
    ys, xs = np.nonzero(sub)
    if len(xs) == 0:
        return None
    return (xs.min() + x0, ys.min() + y0, xs.max() + x0 + 1, ys.max() + y0 + 1)


def dp(b):
    return None if b is None else tuple(round(v / PX, 1) for v in b)


def rows_with_colour(img, rgb, x, y0=0, y1=None, tol=3):
    y1 = img.shape[0] if y1 is None else y1
    col = img[y0:y1, x]
    return [y0 + i for i in range(y1 - y0) if abs(col[i] - np.array(rgb)).max() <= tol]


def check(tag, name, expected, actual, tol=TOL):
    ok = actual is not None and abs(expected - actual) <= tol
    print(f"  {'PASS' if ok else 'FAIL':<4} {tag} {name:<46} expected {expected}  render {actual}")
    if not ok:
        FAILS.append(f"{tag} {name}")
    return ok


def note(tag, name, text):
    print(f"  NOTE {tag} {name:<46} {text}")
    NOTES.append(f"{tag} {name}: {text}")


def sheet_top(img, theme, x=96):
    """First row of unscrimmed sheet colour in column x = 32 dp (past the 28 dp corner, left of the 36 dp page; the dark scrimmed page #2B2930 == sheet colour) below the band (whole column — the round-1 "first 300 dp" blind spot is not reproduced)."""
    ys = rows_with_colour(img, C[theme]["sheet"], x, 372, None, tol=2)
    return None if not ys else min(ys) / PX


def master(s, t):
    return load(f"{R}/masters/master_{s}_{t}.png")


def render(name):
    p = f"{R}/raw/render_{name}.png"
    return load(p) if os.path.exists(p) else None


def top_bar_glyphs(img):
    """ink bbox of the back glyph window (x 40–110 dp, y 36–70 dp) -> centre y."""
    b = bbox((img.sum(axis=2) < 200), 120, 108, 330, 210)
    return None if b is None else round((b[1] + b[3]) / 6, 1)


def ink_rows(m, x0=0, y0=0, x1=None, y1=None):
    b = bbox(m, x0, y0, x1, y1)
    if b is None:
        return 0, None
    sub = m[b[1]:b[3], b[0]:b[2]]
    return int((sub.any(axis=1)).sum() and np.diff(np.nonzero(sub.any(axis=1))[0]).max() > 1) + 1, b


def line_count(m, x0, y0, x1, y1):
    """number of separate ink row-runs in a window."""
    sub = m[y0:y1, x0:x1].any(axis=1)
    n, prev = 0, False
    for v in sub:
        if v and not prev:
            n += 1
        prev = v
    return n


def s01(t):
    print(f"== S01 {t}")
    m, r = master("S01", t), render(f"S01_{t}")
    def ink(img):  # onSurface ink: dark-on-light or light-on-dark
        return (img.sum(axis=2) < 200) if t == "light" else (img.sum(axis=2) > 350)
    check("S01", "title ink top (dp)", bbox(ink(m), 150, 100, 800, 230)[1] / PX, bbox(ink(r), 150, 100, 800, 230)[1] / PX)
    pm = mask(m, C[t]["primary"], 4); pr = mask(r, C[t]["primary"], 4)
    check("S01", "Open PDF pill x0 (dp)", bbox(pm, 0, 1500, 1236, 1900)[0] / PX, bbox(pr, 0, 1500, 1236, 1900)[0] / PX)
    check("S01", "Open PDF pill y0 (dp)", bbox(pm, 0, 1500, 1236, 1900)[1] / PX, bbox(pr, 0, 1500, 1236, 1900)[1] / PX)
    check("S01", "Open PDF pill y1 (dp)", bbox(pm, 0, 1500, 1236, 1900)[3] / PX, bbox(pr, 0, 1500, 1236, 1900)[3] / PX)
    check("S01", "illustration y0 (dp)", bbox(np.abs(m - np.array(C[t]["surface"])).max(axis=2) > 40, 400, 780, 830, 1300)[1] / PX, bbox(np.abs(r - np.array(C[t]["surface"])).max(axis=2) > 40, 400, 780, 830, 1300)[1] / PX)


def s02(t, name):
    print(f"== S02 {t} ({name})")
    m, r = master("S02", t), render(name)
    check("S02", "back glyph centre y (dp)", top_bar_glyphs(m), top_bar_glyphs(r))
    def band_bottom(img):  # left margin column (x 10 dp): last bar-colour row = band bottom
        return max(rows_with_colour(img, C[t]["bar"], 30, 264, 450, tol=2)) / PX
    check("S02", "band bottom (dp)", band_bottom(m), band_bottom(r))
    bi = (lambda img: img.sum(axis=2) < 300) if t == "light" else (lambda img: img.sum(axis=2) > 450)
    check("S02", "band text ink top (dp)", bbox(bi(m), 513, 285, 726, 372)[1] / PX, bbox(bi(r), 513, 285, 726, 372)[1] / PX)
    # page: the page rect (light master: white; dark master: #2B2930; the REAL page is white in both themes) via the column x=300px
    def page_box(img):
        pm_ = mask(img, (255, 255, 255), 2) if (t == "light" or img is r) else mask(img, (43, 41, 48), 2)
        ys = rows_with_colour(img, (255, 255, 255), 300, 400, 1900, tol=2) if (t == "light" or img is r) else rows_with_colour(img, (43, 41, 48), 300, 400, 1900, tol=2)
        b = bbox(pm_, 0, 400, 1236, 1900)
        return (b[0], ys[0], b[2], ys[-1] + 1)
    page, pager = page_box(m), page_box(r)
    # bottom bar: slider track y, pills y, jump field/Go x
    tr = C[t]["primary"]
    track_m = bbox(mask(m, tr, 4), 200, 1950, 1000, 2100); track_r = bbox(mask(r, tr, 4), 200, 1950, 1000, 2100)
    check("S02", "active track x0 (dp)", track_m[0] / PX, track_r[0] / PX)
    check("S02", "active track centre y (dp)", (track_m[1] + track_m[3]) / 6, (track_r[1] + track_r[3]) / 6)
    go_m = bbox(mask(m, tr, 4), 600, 2100, 1200, 2260); go_r = bbox(mask(r, tr, 4), 600, 2100, 1200, 2260)
    check("S02", "Go pill x0 (dp)", go_m[0] / PX, go_r[0] / PX); check("S02", "Go pill x1 (dp)", go_m[2] / PX, go_r[2] / PX)
    check("S02", "Go pill y0 (dp)", go_m[1] / PX, go_r[1] / PX)
    pills_m = bbox(mask(m, C[t]["sch"], 3), 0, 2250, 1236, 2470); pills_r = bbox(mask(r, C[t]["sch"], 3), 0, 2250, 1236, 2470)
    check("S02", "pill row y0 (dp)", pills_m[1] / PX, pills_r[1] / PX); check("S02", "pill row y1 (dp)", pills_m[3] / PX, pills_r[3] / PX)
    check("S02", "pill row x1 (dp)", pills_m[2] / PX, pills_r[2] / PX)
    note("S02", "surfaceContainerHighest pills x0 (dp)", f"master {pills_m[0]/PX} (Text pill; Pen is primaryContainer)  render {pills_r[0]/PX} (all three pills)")
    sel_m = bbox(mask(m, C[t]["pc"], 4), 0, 2250, 1236, 2470); sel_r = bbox(mask(r, C[t]["pc"], 4), 0, 2250, 1236, 2470)
    print(f"  {'FAIL' if sel_r is None else 'PASS':<4} S02 selected pill (primaryContainer) present    master {dp(sel_m)}  render {dp(sel_r)}")
    if sel_r is None:
        FAILS.append("S02 selected Pen pill state")
    print(f"  NOTE S02 surface behind the page (dp 2,380)         master {tuple(int(v) for v in m[1140, 6])}  render {tuple(int(v) for v in r[1140, 6])}")


def s03(t):
    print(f"== S03 {t}")
    m, r = master("S03", t), render(f"S03_{t}")
    check("S03", "sheet top (dp)", 480, sheet_top(m, t)); check("S03", "sheet top (dp)", 480, sheet_top(r, t))
    surf = scrim(C[t]["surface"])
    check("S03", "scrimmed surface px (380,400) R", surf[0], int(r[1200, 1140, 0]), tol=8)
    check("S03", "scrimmed bar px (380,60) R", int(C[t]["bar"][0]*0.68), int(r[180, 900, 0]), tol=8)
    # velocity stroke: black ink in the window y 655-740 dp, x 30-400
    def stroke(img):
        blk = (np.abs(img - np.array(C[t]["sheet"])).max(axis=2) > 25)
        b = bbox(blk, 90, 1998, 1236, 2200)
        thick = {}
        for xd in (45, 206, 368):
            col = blk[1998:2200, xd * PX]
            ys = np.nonzero(col)[0]
            thick[xd] = (round((ys.max() - ys.min() + 1) / PX, 1), round((ys.min() + 1998) / PX, 1)) if len(ys) else None
        return dp(b), thick
    (bm, tm), (br, tr_) = stroke(m), stroke(r)
    print(f"  NOTE S03 velocity stroke extents x0,y0,x1,y1 (dp)  master {bm}  render {br}")
    for xd in (45, 206, 368):
        print(f"  {'PASS' if tm[xd] and tr_[xd] and abs(tm[xd][0]-tr_[xd][0])<=1.5 else 'FAIL':<4} S03 stroke thickness @x{xd} (dp)                 master {tm[xd]}  render {tr_[xd]}")
        if not (tm[xd] and tr_[xd] and abs(tm[xd][0] - tr_[xd][0]) <= 1.5):
            FAILS.append(f"S03 stroke thickness @x{xd}")
    # selected swatch ring + thickness slider thumb
    ring_m = bbox(mask(m, C[t]["primary"], 12), 60, 1700, 330, 1880); ring = bbox(mask(r, C[t]["primary"], 12), 60, 1700, 330, 1880)
    note("S03", "selected swatch ring bbox (dp)", f"master {dp(ring_m)}  render {dp(ring)}")
    thumb_m = bbox(mask(m, C[t]["primary"], 4), 200, 1900, 1236, 1990); thumb = bbox(mask(r, C[t]["primary"], 4), 200, 1900, 1236, 1990)
    note("S03", "thickness slider active track+thumb bbox (dp)", f"master {dp(thumb_m)}  render {dp(thumb)}")
    cy = int((tr_[206][1] + tr_[206][0] / 2) * PX) if tr_[206] else 2100
    st = tuple(int(v) for v in r[cy, 618]); note("S03", "velocity stroke colour (px at x206, stroke centre)", f"render {st} (master fill = onSurface {(29,27,32) if t=='light' else (230,224,233)})")


def s04(t):
    print(f"== S04 {t}")
    m, r = master("S04", t), render(f"S04_{t}")
    check("S04", "sheet top (dp)", 300, sheet_top(m, t)); check("S04", "sheet top (dp)", 300, sheet_top(r, t))
    # capture box: non-sheet bbox in y 1070-1650
    def box(img):
        non = ~mask(img, C[t]["sheet"], 2)
        return dp(bbox(non, 40, 1070, 1200, 1650))
    bm, br = box(m), box(r)
    print(f"  {'PASS' if bm and br and all(abs(a-b)<=TOL for a,b in zip(bm,br)) else 'FAIL':<4} S04 capture box extents (dp)                  master {bm}  render {br}")
    if not (bm and br and all(abs(a - b) <= TOL for a, b in zip(bm, br))):
        FAILS.append("S04 capture box extents")
    def border(img):
        prim = mask(img, C[t]["primary"], 14)
        x0, y0, x1, y1 = 72, 1092, 1164, 1634
        n = 0
        for (a, b, c, d) in ((x0 - 6, y0 - 6, x1 + 6, y0 + 6), (x0 - 6, y1 - 6, x1 + 6, y1 + 6), (x0 - 6, y0 - 6, x0 + 6, y1 + 6), (x1 - 6, y0 - 6, x1 + 6, y1 + 6)):
            n += int(prim[c:d, a:b].sum())
        return n
    nbm, nbr = border(m), border(r)
    print(f"  {'PASS' if nbr > 300 else 'FAIL':<4} S04 dotted primary border (px on perimeter)  master {nbm}  render {nbr}")
    if nbr <= 300:
        FAILS.append("S04 dotted primary border")
    fm = tuple(int(v) for v in m[1360, 618]); fr = tuple(int(v) for v in r[1360, 618])
    note("S04", "capture box fill (centre px)", f"master {fm}  render {fr}")
    if fm != fr:
        FAILS.append("S04 capture box fill colour")
    # buttons: Clear outlined (transparent), Place filled
    check("S04", "Place pill y0 (dp)", bbox(mask(m, C[t]["primary"], 4), 600, 1700, 1200, 1930)[1] / PX, bbox(mask(r, C[t]["primary"], 4), 600, 1700, 1200, 1930)[1] / PX)


def s04b(t):
    print(f"== S04b {t}")
    r = render(f"S04b_{t}"); m = master("S04b", t)
    check("S04b", "sheet top (dp)", 640, sheet_top(m, t)); check("S04b", "sheet top (dp)", 640, sheet_top(r, t))
    surf = tuple(int(v) for v in r[1500, 1140])
    note("S04b", "scrim-free page px (380,500)", f"render {surf} (page white = no scrim)")
    prim = mask(r, C[t]["primary"], 10)
    fb = bbox(prim, 380, 880, 900, 1140)  # the inserted frame region (page overlays excluded)
    note("S04b", "placement frame + handles extents (dp)", f"render {dp(fb)} (size is signature data; master 80-300 x 290-390 for a 200x80 frame)")
    # handles: on the row through the top disc centres, the onPrimary inner dots (r 4 dp -> >= 18 px) one per disc
    if fb:
        rowy = fb[1] + 30
        row = mask(r, C[t]["onprimary"], 6)[rowy, :]
        cols = np.nonzero(row)[0]
        runs, st = [], None
        for i in range(len(cols)):
            if st is None:
                st = cols[i]
            if i == len(cols) - 1 or cols[i + 1] - cols[i] > 2:
                runs.append((st, cols[i])); st = None
        dots = [round((a + b) / 6, 1) for a, b in runs if b - a + 1 >= 18]
        note("S04b", "handle discs on the top row (inner-dot centres, dp)", f"{len(dots)} discs at x {dots} (master: 2 per row at the frame corners x 90/290 -> 4 handles; frame x {fb[0]/PX}-{fb[2]/PX})")
    ink = mask(r, (29, 78, 216), 40)
    note("S04b", "placed ink (blue) thickness (dp)", f"render {dp(bbox(ink, 380, 880, 900, 1140))} -> thinnest column run {min([int(x) for x in (ink[880:1140, c].sum() for c in range(400, 900, 25)) if x] or [0])/PX:.1f} dp (master stroke 3.5 dp)")


def s05(t):
    print(f"== S05 {t}")
    m, r = master("S05", t), render(f"S05_{t}")
    check("S05", "sheet top (dp)", 430, sheet_top(m, t))
    rt = sheet_top(r, t)
    print(f"  {'PASS' if rt is not None and abs(rt-430)<=TOL else 'FAIL':<4} S05 sheet top (dp)                            430  render {rt}")
    if rt is None or abs(rt - 430) > TOL:
        FAILS.append("S05 sheet top")
    dark_ink = (lambda img: img.sum(axis=2) < 350) if t == "light" else (lambda img: img.sum(axis=2) > 400)
    # editor groups: ink row-runs in the sheet body between title and Done
    def groups(img, top):
        y0 = int((top + 40) * PX); y1 = 2748
        return line_count(dark_ink(img)[y0:y1, 60:1180], 0, 0, 0, 0) if False else line_count(dark_ink(img), 60, y0, 1180, y1)
    note("S05", "sheet ink row-runs (title..Done)", f"master {groups(m, 430)}  render {groups(r, rt or 0)} (master: title, field text, Country, Germany, Delivery, Home/Work, Done)")
    ime = render(f"S05_{t}_ime") if render(f"S05_{t}_ime") is not None else render(f"S05_{t}_focus_t1")
    if ime is not None:
        # IME top: first row (from the sheet top downwards) where the column x=618 is no longer sheet/surface/white-ish but keyboard background
        ys = [y for y in range(int((rt or 700) * PX), 2748) if abs(ime[y, 618] - np.array(C[t]["sheet"])).max() > 6 and ime[y, 618].sum() > 600]
        imetop = ys[0] / PX if ys else None
        note("S05", "IME top (dp) in the focused state", f"render {imetop} (master IME stand-in 776-916)")
        pm_ = mask(ime, C[t]["primary"], 6)[int((rt or 700) * PX):2748, 100:1136]
        wide = np.nonzero((pm_.sum(axis=1) > 300))[0]  # a Done pill is >= 456 px wide; handles/IME accents are not
        done = (100, wide[0] + int((rt or 700) * PX), 1136, wide[-1] + int((rt or 700) * PX) + 1) if len(wide) else None
        print(f"  {'PASS' if done is not None else 'FAIL':<4} S05 Done pill visible with the IME open           master yes  render {'yes '+str(dp(done)) if done else 'NO (covered by the IME)'}")
        if done is None:
            FAILS.append("S05 Done hidden under IME")
    # caret: primary ink right of the field text (x 80-130 dp, y 770-812 dp; the field's own stroke sits at x 24/388) per burst frame
    hits = []
    for n in sorted(os.listdir(f"{R}/raw")):
        if n.startswith(f"render_S05_{t}_caret_") or n == f"render_S05_{t}_after_back.png":
            img = load(f"{R}/raw/{n}")
            hits.append((n.replace(f"render_S05_{t}_", "").replace(".png", ""), int(mask(img, C[t]["primary"], 10)[2310:2436, 240:390].sum())))
    present = [h for h in hits if h[1] > 150]
    print(f"  {'PASS' if present else 'FAIL':<4} S05 caret renders in a burst frame (primary px)     master yes  render {hits}")
    if not present:
        FAILS.append("S05 caret")
    note("S05", "master 'caret' is the literal '|' of 'Apt 5|' (text ink); primary px in the same window", f"{int(mask(m, C[t]['primary'], 10)[1482:1638, 240:390].sum())}")
    # focused stroke
    f = bbox(mask(r, C[t]["primary"], 10), 40, int((rt or 700) * PX), 1200, int((rt or 700) * PX) + 400)
    note("S05", "focused field frame (primary) bbox (dp)", f"render {dp(f)}")


def s06(t):
    print(f"== S06 {t}")
    m, r = master("S06", t), render(f"S06_{t}")
    check("S06", "sheet top (dp)", 640, sheet_top(m, t)); check("S06", "sheet top (dp)", 640, sheet_top(r, t))
    pcs = scrim(C[t]["pc"]); opcs = scrim(C[t]["opc"])
    bm, br = bbox(mask(m, pcs, 6), 150, 500, 1100, 1300), bbox(mask(r, pcs, 6), 150, 500, 1100, 1300)
    print(f"  {'PASS' if bm and br and all(abs(a-b)<=TOL for a,b in zip(bm,br)) else 'FAIL':<4} S06 item box extents (dp)                     master {dp(bm)}  render {dp(br)}")
    if not (bm and br and all(abs(a - b) <= TOL for a, b in zip(bm, br))):
        FAILS.append("S06 item box extents")
    if br:
        tm = int(mask(m, opcs, 20)[bm[1]:bm[3], bm[0]:bm[2]].sum()); tr = int(mask(r, opcs, 20)[br[1]:br[3], br[0]:br[2]].sum())
        print(f"  {'PASS' if tr > 500 else 'FAIL':<4} S06 item text + caption ink inside the box (px)   master {tm}  render {tr}")
        if tr <= 500:
            FAILS.append("S06 item text/caption")
    # handle: primary disc on the scrimmed page
    hb = bbox(mask(r, scrim(C[t]["primary"]), 8), 150, 560, 1100, 1300)
    note("S06", "handle + dash (primary) extents (dp)", f"render {dp(hb)}")
    # sheet content: text field ink (caret?) and the size label ink
    field = bbox((r.sum(axis=2) < 350) if t == "light" else (r.sum(axis=2) > 400), 100, 2110, 1140, 2270)
    note("S06", "sheet text field ink bbox (dp)", f"render {dp(field)} (master text x 36-230, y 725-740; no caret)")
    lab = bbox((r.sum(axis=2) < 350) if t == "light" else (r.sum(axis=2) > 400), 300, 2370, 450, 2480)
    note("S06", "size label ink bbox (dp)", f"render {dp(lab)} (master '18 pt' x 105-147, y 815-828; wired shows '11 pt')")


def s07(t):
    print(f"== S07 {t}")
    m, r = master("S07", t), render(f"S07_{t}")
    ml = master("S07", "light")  # geometry reference: the dark master is structurally identical (brief) but its page colour == dialog colour
    dm, dr = bbox(mask(ml, C["light"]["dialog"], 3), 0, 500, 1236, 2100), bbox(mask(r, C[t]["dialog"], 3), 0, 500, 1236, 2100)
    for i, nm in enumerate(("x0", "y0", "x1", "y1")):
        check("S07", f"dialog container {nm} (dp)", dm[i] / PX, dr[i] / PX)
    ink = (lambda img: img.sum(axis=2) < 350) if t == "light" else (lambda img: img.sum(axis=2) > 400)
    fm = int(ink(m)[1293:1431, 183:900].sum()); fr = int(ink(r)[1293:1431, 183:900].sum())
    print(f"  {'PASS' if fr > 100 else 'FAIL':<4} S07 filename field ink (px inside the field)    master {fm}  render {fr}")
    if fr <= 100:
        FAILS.append("S07 filename field empty")
    check("S07", "band text present under scrim (ink px)", int((m.sum(axis=2) < 400)[280:372, 600:1236].sum()) > 50, int((r.sum(axis=2) < 400)[280:372, 600:1236].sum()) > 50 if t == "light" else int((r.sum(axis=2) > 400)[280:372, 600:1236].sum()) > 50)
    check("S07", "primary pill (Share) y0 (dp)", bbox(mask(m, C[t]["primary"], 4), 600, 1400, 1200, 1650)[1] / PX, bbox(mask(r, C[t]["primary"], 4), 600, 1400, 1200, 1650)[1] / PX)


def notice(t):
    print(f"== S01 session notice {t}")
    r = render(f"S01_{t}_session_notice")
    if r is None:
        r = render(f"S01_{t}_session_notice_b")
    d = bbox(mask(r, C[t]["dialog"], 3), 0, 600, 1236, 2000)
    m = master("S07", t)
    dm = bbox(mask(m, C[t]["dialog"], 3), 0, 500, 1236, 2100)
    note("NOTICE", "container x0/x1 (dp) vs the S07 dialog idiom", f"master S07 {dm[0]/PX}/{dm[2]/PX}  notice {d[0]/PX}/{d[2]/PX} (M3 AlertDialog inset 46 vs 36)")
    # corner radius: first row of the top edge where the container reaches x0+2dp
    col = mask(r, C[t]["dialog"], 3)
    y_edge = d[1]
    ys = np.nonzero(col[d[1]:d[1] + 120, d[0] + 6])[0]
    note("NOTICE", "corner drop at x0+2dp (dp) ~ radius", f"render {round(ys[0]/PX,1) if len(ys) else None} (a 28 dp corner gives 17.6 at x 2 dp; the S07 dialog is rx 28)")
    note("NOTICE", "container extents (dp)", f"render {dp(d)} (master S07 dialog x 36-376; height is content)")
    note("NOTICE", "scrim behind (page px 380,500)", f"render {tuple(int(v) for v in r[1500, 1140])}")


def main():
    for t in ("light", "dark"):
        s01(t)
        s02(t, f"S02_{t}_multipage_p3")
        s03(t); s04(t); s04b(t); s05(t); s06(t); s07(t); notice(t)
    print(f"\n== RESULT: {'ALL PASS' if not FAILS else 'FAIL x%d' % len(FAILS)}")
    for f in FAILS:
        print("   FAIL", f)


if __name__ == "__main__":
    main()
