#!/usr/bin/env python3
"""ACC #4 (whole-app design acceptance, iteration 2/3, 2026-11-30) — measurements on the WIRED renders of a72d574.

Same helper set, windows and tolerances as reports/reviews/renders_acc3/measure_acc3.py (±2 dp geometry; colours
±8 levels) so the numbers are comparable line by line with ACC #3. New probes for this round's claims: S05 unified
sheet (structure, sheet-bottom = IME-top, Done above the IME, IME-normalised top), S06 content-measured frame,
F1 pen pill, F2 radio disc / baked values, F10 filename prefill, F11 label, N1 notice inset, N2 caret-without-IME,
the cold-restore overlay displacement, and the control render (preview APK, unchanged since 05:01).
Usage: measure_acc4.py  (paths fixed to this evidence directory)"""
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
                  dialog=(236, 230, 240), sch=(230, 224, 233), outline=(121, 116, 126), onsurface=(29, 27, 32)),
    "dark": dict(surface=(20, 18, 24), sheet=(29, 27, 32), bar=(29, 27, 32), page=(43, 41, 48),
                 primary=(208, 188, 255), onprimary=(56, 30, 114), pc=(79, 55, 139), opc=(234, 221, 255),
                 dialog=(43, 41, 48), sch=(55, 52, 62), outline=(147, 143, 153), onsurface=(230, 224, 233)),
}
INK = {t: ((lambda img: img.sum(axis=2) < 350) if t == "light" else (lambda img: img.sum(axis=2) > 400)) for t in C}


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
    return None if b is None else tuple(round(int(v) / PX, 1) for v in b)


def rows_with_colour(img, rgb, x, y0=0, y1=None, tol=3):
    y1 = img.shape[0] if y1 is None else y1
    col = img[y0:y1, x]
    return [y0 + i for i in range(y1 - y0) if abs(col[i] - np.array(rgb)).max() <= tol]


def verdict(ok, tag, name, text):
    print(f"  {'PASS' if ok else 'FAIL':<4} {tag} {name:<48} {text}")
    if not ok:
        FAILS.append(f"{tag} {name}")
    return ok


def check(tag, name, expected, actual, tol=TOL):
    return verdict(actual is not None and abs(expected - actual) <= tol, tag, name, f"expected {expected}  render {actual}")


def note(tag, name, text):
    print(f"  NOTE {tag} {name:<48} {text}")
    NOTES.append(f"{tag} {name}: {text}")


def sheet_top(img, theme, x=96):
    ys = rows_with_colour(img, C[theme]["sheet"], x, 372, None, tol=2)
    return None if not ys else min(ys) / PX


def sheet_bottom(img, theme, x=96):
    ys = rows_with_colour(img, C[theme]["sheet"], x, 372, None, tol=2)
    return None if not ys else (max(ys) + 1) / PX


def master(s, t):
    return load(f"{R}/masters/master_{s}_{t}.png")


def render(name):
    p = f"{R}/raw/render_{name}.png"
    return load(p) if os.path.exists(p) else None


def top_bar_glyphs(img):
    b = bbox(img.sum(axis=2) < 200, 120, 108, 330, 210)
    return None if b is None else round((b[1] + b[3]) / 6, 1)


def frame_bbox(pm, x_hint=290):
    """The S06 frame: contiguous scrimmed-primaryContainer run down a column near the left edge, then across its middle row."""
    ys = np.nonzero(pm[500:1300, x_hint])[0]
    if len(ys) == 0:
        return bbox(pm, 150, 500, 1100, 1300)
    top = ys[0] + 500
    y = top
    while pm[y + 1, x_hint]:
        y += 1
    ymid = (top + y) // 2
    row = pm[ymid, :]
    xl = x_hint
    while row[xl - 1]:
        xl -= 1
    xr = x_hint
    while row[xr + 1]:
        xr += 1
    return (int(xl), int(top), int(xr) + 1, int(y) + 1)


def line_count(m, x0, y0, x1, y1):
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

    def ink(img):
        return (img.sum(axis=2) < 200) if t == "light" else (img.sum(axis=2) > 350)
    check("S01", "title ink top (dp)", bbox(ink(m), 150, 100, 800, 230)[1] / PX, bbox(ink(r), 150, 100, 800, 230)[1] / PX)
    pm, pr = mask(m, C[t]["primary"], 4), mask(r, C[t]["primary"], 4)
    check("S01", "Open PDF pill x0 (dp)", bbox(pm, 0, 1500, 1236, 1900)[0] / PX, bbox(pr, 0, 1500, 1236, 1900)[0] / PX)
    check("S01", "Open PDF pill y0 (dp)", bbox(pm, 0, 1500, 1236, 1900)[1] / PX, bbox(pr, 0, 1500, 1236, 1900)[1] / PX)
    check("S01", "Open PDF pill y1 (dp)", bbox(pm, 0, 1500, 1236, 1900)[3] / PX, bbox(pr, 0, 1500, 1236, 1900)[3] / PX)


def s02(t, name):
    print(f"== S02 {t} ({name})")
    m, r = master("S02", t), render(name)
    check("S02", "back glyph centre y (dp)", top_bar_glyphs(m), top_bar_glyphs(r))

    def band_bottom(img):
        return max(rows_with_colour(img, C[t]["bar"], 30, 264, 450, tol=2)) / PX
    check("S02", "band bottom (dp)", band_bottom(m), band_bottom(r))
    bi = (lambda img: img.sum(axis=2) < 300) if t == "light" else (lambda img: img.sum(axis=2) > 450)
    check("S02", "band text ink top (dp)", bbox(bi(m), 513, 285, 726, 372)[1] / PX, bbox(bi(r), 513, 285, 726, 372)[1] / PX)

    def page_box(img):
        col = (255, 255, 255) if (t == "light" or img is r) else (43, 41, 48)   # the REAL page is white in both themes
        ys = rows_with_colour(img, col, 300, 400, 1900, tol=2)
        b = bbox(mask(img, col, 2), 0, 400, 1236, 1900)
        return (b[0], ys[0], b[2], ys[-1] + 1)
    page, pager = page_box(m), page_box(r)
    for i, nm in enumerate(("x0", "y0", "x1", "y1")):
        check("S02", f"page {nm} (dp)", page[i] / PX, pager[i] / PX)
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
    sel_m = bbox(mask(m, C[t]["pc"], 4), 0, 2250, 1236, 2470)
    # F1 (pen armed capture)
    ra = render(f"S02_{t}_pen_armed")
    sel_r = bbox(mask(ra, C[t]["pc"], 4), 0, 2250, 1236, 2470) if ra is not None else None
    verdict(sel_r is not None and all(abs(a - b) <= TOL for a, b in zip(sel_m, sel_r)), "F1", "selected Pen pill (primaryContainer) bbox", f"master {dp(sel_m)}  pen-armed render {dp(sel_r)}")
    # F11: "PDF page" label window
    lab = bbox(INK[t](r), 510, 370, 735, 418)
    note("F11", "'PDF page' label ink above the page edge (x170-245, y123-139dp)", f"render {'0 px (absent)' if lab is None else dp(lab)}")
    return r


def s03(t):
    print(f"== S03 {t}")
    m, r = master("S03", t), render(f"S03_{t}")
    check("S03", "sheet top (dp)", 480, sheet_top(m, t)); check("S03", "sheet top (dp)", 480, sheet_top(r, t))
    surf = scrim(C[t]["surface"])
    check("S03", "scrimmed surface px (380,400) R", surf[0], int(r[1200, 1140, 0]), tol=8)
    check("S03", "scrimmed bar px (380,60) R", int(C[t]["bar"][0] * 0.68), int(r[180, 900, 0]), tol=8)

    def stroke(img):
        blk = (np.abs(img - np.array(C[t]["sheet"])).max(axis=2) > 25)
        b = bbox(blk, 90, 1998, 1236, 2200)
        thick = {}
        for xd in (45, 206, 368):
            col = blk[1998:2200, xd * PX]
            ys = np.nonzero(col)[0]
            thick[xd] = (round((ys.max() - ys.min() + 1) / PX, 1), round((ys.min() + 1998) / PX, 1)) if len(ys) else None
        return dp(b), thick, int(blk[1998:2200, 90:1236].sum())
    (bm, tm, nm), (br, tr_, nr) = stroke(m), stroke(r)
    note("S03", "velocity stroke extents x0,y0,x1,y1 (dp) + ink px", f"master {bm} {nm} px  render {br} {nr} px")
    for xd in (45, 206, 368):
        verdict(tm[xd] and tr_[xd] and abs(tm[xd][0] - tr_[xd][0]) <= 1.5, "F3", f"stroke thickness @x{xd} (dp)", f"master {tm[xd]}  render {tr_[xd]}")
    cy = int((tr_[206][1] + tr_[206][0] / 2) * PX) if tr_[206] else 2100
    note("S03", "velocity stroke colour (px at x206, stroke centre)", f"render {tuple(int(v) for v in r[cy, 618])} (master fill = onSurface {C[t]['onsurface']})")
    ring_m = bbox(mask(m, C[t]["primary"], 12), 60, 1700, 330, 1880); ring = bbox(mask(r, C[t]["primary"], 12), 60, 1700, 330, 1880)
    note("S03", "selected swatch ring bbox (dp)", f"master {dp(ring_m)}  render {dp(ring)}")
    thumb_m = bbox(mask(m, C[t]["primary"], 4), 200, 1900, 1236, 1990); thumb = bbox(mask(r, C[t]["primary"], 4), 200, 1900, 1236, 1990)
    note("S03", "thickness slider active track+thumb bbox (dp)", f"master {dp(thumb_m)}  render {dp(thumb)}")


def s04(t):
    print(f"== S04 {t}")
    m, r = master("S04", t), render(f"S04_{t}")
    check("S04", "sheet top (dp)", 300, sheet_top(m, t)); check("S04", "sheet top (dp)", 300, sheet_top(r, t))

    def box(img):
        return dp(bbox(~mask(img, C[t]["sheet"], 2), 40, 1070, 1200, 1650))
    bm, br = box(m), box(r)
    verdict(bm and br and all(abs(a - b) <= TOL for a, b in zip(bm, br)), "S04", "capture box extents (dp)", f"master {bm}  render {br}")

    def border(img):
        prim = mask(img, C[t]["primary"], 14)
        x0, y0, x1, y1 = 72, 1092, 1164, 1634
        n = 0
        for (a, b, c, d) in ((x0 - 6, y0 - 6, x1 + 6, y0 + 6), (x0 - 6, y1 - 6, x1 + 6, y1 + 6), (x0 - 6, y0 - 6, x0 + 6, y1 + 6), (x1 - 6, y0 - 6, x1 + 6, y1 + 6)):
            n += int(prim[c:d, a:b].sum())
        return n
    nbm, nbr = border(m), border(r)
    verdict(nbr > 300, "F4", "dotted primary border (px on perimeter)", f"master {nbm}  render {nbr}  (acc3 render: 0)")
    re_ = render(f"S04_{t}_empty") if render(f"S04_{t}_empty") is not None else r
    fm = tuple(int(v) for v in m[1360, 618]); fr = tuple(int(v) for v in re_[1360, 618])
    verdict(fm == fr, "F5", "capture box fill (centre px)", f"master {fm}  render {fr}  (acc3 render: (238,238,238) light / (16,16,16) dark)")
    check("S04", "Place pill y0 (dp)", bbox(mask(m, C[t]["primary"], 4), 600, 1700, 1200, 1930)[1] / PX, bbox(mask(r, C[t]["primary"], 4), 600, 1700, 1200, 1930)[1] / PX)


def s04b(t):
    print(f"== S04b {t}")
    r = render(f"S04b_{t}"); m = master("S04b", t)
    check("S04b", "sheet top (dp)", 640, sheet_top(m, t)); check("S04b", "sheet top (dp)", 640, sheet_top(r, t))
    prim = mask(r, C[t]["primary"], 10)
    fb = bbox(prim, 380, 880, 900, 1140)
    note("S04b", "placement frame + handles extents (dp)", f"render {dp(fb)} (size is signature data; N3 note stands)")


def s05(t):
    print(f"== S05 {t}")
    m, r = master("S05", t), render(f"S05_{t}_ime_open")
    mt = sheet_top(m, t); rt = sheet_top(r, t); rb = sheet_bottom(r, t)
    check("S05", "master sheet top (dp)", 430, mt)
    # IME top: first row (from the sheet top down) where column x=618 is no longer sheet colour and is keyboard-ish
    col = np.abs(r[:, 618] - np.array(C[t]["sheet"])).max(axis=1) > 3
    y = 2747
    while y > 0 and not col[y]:
        y -= 1                      # skip the gesture-nav strip under the keyboard if it is sheet-coloured
    yend = y
    while y > 0 and col[y - 1]:
        y -= 1
    imetop = y / PX if (yend - y) > 600 else None   # the keyboard is >= 200 dp tall
    verdict(rb is not None and imetop is not None and abs(rb - imetop) <= TOL, "F7", "sheet bottom sits ON the IME top (dp)", f"sheet bottom {rb}  IME top {imetop}  (VRI ime inset 1030 px = 343.3 dp → 916−343.3 = 572.7)")
    # Done pill: a >= 456 px wide primary run inside the sheet
    pm_ = mask(r, C[t]["primary"], 6)[int(rt * PX):int((imetop or 916) * PX), 100:1136]
    wide = np.nonzero(pm_.sum(axis=1) > 300)[0]
    done = dp((100, wide[0] + int(rt * PX), 1136, wide[-1] + int(rt * PX) + 1)) if len(wide) else None
    verdict(done is not None, "F7", "Done pill visible above the IME", f"render {done}")
    # structure: ink row-runs between title and Done
    y0 = int((rt + 24) * PX); y1 = int((imetop or 916) * PX)
    runs_r = line_count(INK[t](r), 60, y0, 1180, y1); runs_m = line_count(INK[t](m), 60, int((mt + 40) * PX), 1180, int(776 * PX))
    note("F6", "sheet ink row-runs (title..Done)", f"master {runs_m}  render {runs_r}  (acc3 render: 4 / 3)")
    # normalised top: the master's IME stand-in is 140 dp (776..916)
    height = (imetop - rt) if (imetop is not None) else None
    norm = round(776 - height, 1) if height is not None else None
    check("F6", "sheet top normalised to a 140 dp IME (dp)", 430, norm)
    note("F6", "sheet content height (dp)", f"render {round(height, 1) if height else None}  master {round(776 - mt, 1)}")
    # IME closed: bottom = 892 (24 dp nav inset inside the sheet)
    rc = render(f"S05_{t}_ime_closed")
    if rc is not None:
        note("F7", "IME-closed sheet top/bottom (dp)", f"render {sheet_top(rc, t)} / {sheet_bottom(rc, t)} (nav inset 24 → 892)")
    # field frame + caret on entry
    f = bbox(mask(r, C[t]["primary"], 10), 40, int(rt * PX), 1200, int(rt * PX) + 400)
    note("S05", "focused field frame (primary) bbox (dp)", f"render {dp(f)}")


def s06(t):
    print(f"== S06 {t}")
    m, r = master("S06", t), render(f"S06_{t}_18pt")
    check("S06", "sheet top (dp)", 640, sheet_top(m, t)); check("S06", "sheet top (dp)", 640, sheet_top(r, t))
    pcs = scrim(C[t]["pc"]); opcs = scrim(C[t]["opc"])
    bm, br = bbox(mask(m, pcs, 6), 150, 500, 1100, 1300), frame_bbox(mask(r, pcs, 6))
    note("F8", "item box extents (dp)  master 220x64 for a 17 sp item", f"master {dp(bm)}  render {dp(br)}  (acc3 render: 83-146 x 210-222 = 62x12, 0 text px)")
    if br:
        tm = int(mask(m, opcs, 20)[bm[1]:bm[3], bm[0]:bm[2]].sum()); tr = int(mask(r, opcs, 20)[br[1]:br[3], br[0]:br[2]].sum())
        verdict(tr > 500, "F8", "item text + caption ink inside the box (px)", f"master {tm}  render {tr}")
        rows = line_count(mask(r, opcs, 20)[br[1]:br[3], br[0]:br[2]], 0, 0, 0, 0) if False else line_count(mask(r, opcs, 20), br[0], br[1], br[2], br[3])
        note("F8", "ink row-runs inside the box (text, caption)", f"render {rows} (master 2)")
        w, h = (br[2] - br[0]) / PX, (br[3] - br[1]) / PX
        note("F8", "box size (dp) + pads (leading 20 / top 14 expected)", f"render {round(w, 1)}x{round(h, 1)}")
        txt = bbox(mask(r, opcs, 20), br[0], br[1], br[2], br[1] + int(34 * PX))
        if txt:
            note("F8", "text ink start inside the box (dp from box left/top)", f"render x +{round((txt[0] - br[0]) / PX, 1)}  y +{round((txt[1] - br[1]) / PX, 1)}  text height {round((txt[3] - txt[1]) / PX, 1)} (master +20 / +~17, 17 sp)")
    hb = bbox(mask(r, scrim(C[t]["primary"]), 8), 150, 560, 1100, 1300)
    note("S06", "handle + dash (primary) extents (dp)", f"render {dp(hb)}")
    field = bbox(INK[t](r), 100, 2110, 1140, 2270)
    note("S06", "sheet text field ink bbox (dp)", f"render {dp(field)} (master text x 36-230, y 725-740; no caret)")
    lab = bbox(INK[t](r), 300, 2370, 450, 2480)
    note("S06", "size label ink bbox (dp)", f"render {dp(lab)} (master '18 pt' x 105-147, y 815-828)")
    # N2: caret without the IME (IME-closed capture)
    rc = render(f"S06_{t}_typed_ime_closed") if t == "light" else r
    if rc is not None:
        caret = int(mask(rc, C[t]["primary"], 10)[2110:2270, 100:1140].sum())
        note("N2", "caret (primary px) in the field with the IME hidden", f"render {caret} px (>150 = caret present; brief: caret iff IME visible)")
    # re-selection: frame at the same anchor after Done + Browse tap
    rad = render(f"S06_{t}_after_drag")
    ref = br
    if rad is not None:
        bad = frame_bbox(mask(rad, pcs, 6))
        note("OW-84", "drag witness: frame before → after a +60 dp finger delta (dp)", f"{dp(br)} → {dp(bad)}  (dx {round((bad[0] - br[0]) / PX, 1)} dp)" if bad else "no frame")
        ref = bad
    rs = render(f"S06_{t}_reselected")
    if rs is not None:
        brs = frame_bbox(mask(rs, pcs, 6))
        verdict(brs is not None and all(abs(a - b) <= 3 for a, b in zip(ref, brs)), "OW-88", "re-selected frame = last placed frame anchor (dp)", f"placed {dp(ref)}  re-selected {dp(brs)}")


def s07(t):
    print(f"== S07 {t}")
    m, r = master("S07", t), render(f"S07_{t}")
    ml = master("S07", "light")
    dm, dr = bbox(mask(ml, C["light"]["dialog"], 3), 0, 500, 1236, 2100), bbox(mask(r, C[t]["dialog"], 3), 0, 500, 1236, 2100)
    for i, nm in enumerate(("x0", "y0", "x1", "y1")):
        check("S07", f"dialog container {nm} (dp)", dm[i] / PX, dr[i] / PX)
    fm = int(INK[t](m)[1293:1431, 183:900].sum()); fr = int(INK[t](r)[1293:1431, 183:900].sum())
    verdict(fr > 100, "F10", "filename field ink (px inside the field)", f"master {fm}  render {fr}  (acc3 render: 0)")
    check("S07", "band text present under scrim (ink px)", int((m.sum(axis=2) < 400)[280:372, 600:1236].sum()) > 50, int((r.sum(axis=2) < 400)[280:372, 600:1236].sum()) > 50 if t == "light" else int((r.sum(axis=2) > 400)[280:372, 600:1236].sum()) > 50)
    check("S07", "primary pill (Share) y0 (dp)", bbox(mask(m, C[t]["primary"], 4), 600, 1400, 1200, 1650)[1] / PX, bbox(mask(r, C[t]["primary"], 4), 600, 1400, 1200, 1650)[1] / PX)


def notice(t):
    print(f"== S01 session notice {t}")
    r = render(f"S01_{t}_session_notice")
    d = bbox(mask(r, C[t]["dialog"], 3), 0, 600, 1236, 2000)
    dm = bbox(mask(master("S07", t), C[t]["dialog"], 3), 0, 500, 1236, 2100)
    verdict(d is not None and abs(d[0] / PX - 36) <= TOL and abs(d[2] / PX - 376) <= TOL, "N1", "notice container x0/x1 (dp) vs the masters' 36/376", f"render {round(d[0] / PX, 1)}/{round(d[2] / PX, 1)}  width {round((d[2] - d[0]) / PX, 1)}  (S07 master {dm[0] / PX}/{dm[2] / PX}; acc3 render: 46/366)")
    note("N1", "container y0/y1 (dp)", f"render {round(d[1] / PX, 1)}/{round(d[3] / PX, 1)}")


OVERLAYS = (("fresh open (cold ACTION_VIEW)", "S02_light_form_p1"), ("after S03 Done (mode change)", "S02_light_pen_armed"),
            ("after S05 Done (mode change)", "S02_light_after_s05_done_b"), ("cold restart, WIP restored", "S02_light_restored_cold"),
            ("warm re-open (ACTION_VIEW, running)", "S02_light_after_actionview_running"))


def f2_probes():
    print("== F2 / overlay placement probes (S02 light)")
    ref = dp(bbox(mask(render("S02_light_after_s05_done_b"), C["light"]["primary"], 12), 0, 500, 1236, 1000))  # widget position (recomposed overlay)
    for label, n in OVERLAYS:
        r = render(n)
        if r is None:
            continue
        b = dp(bbox(mask(r, C["light"]["primary"], 12), 0, 500, 1236, 1000))
        ok = b == ref
        flag = "" if ok else f"  ← DISPLACED by ({round(b[0] - ref[0], 1)}, {round(b[1] - ref[1], 1)}) dp" if b else ""
        if not ok:
            FAILS.append(f"NEW overlay placement at {label}")
        print(f"  {'PASS' if ok else 'FAIL':<4} NEW  checkbox mark + radio disc overlay bbox: {label:<42} {b}{flag}")
    r, r0 = render("S02_light_after_dropdown_done"), render("S02_light_form_p1")
    ink, ink0 = bbox(INK["light"](r), 440, 600, 760, 680), bbox(INK["light"](r0), 440, 600, 760, 680)
    verdict(ink != ink0, "F2", "committed text value reaches the page (full_name ink bbox changes)", f"fresh {dp(ink0)}  after Done with WIP full_name='Apt s5 Jane Doe', country='France': {dp(ink)}")
    dd, dd0 = bbox(INK["light"](r), 440, 900, 900, 960), bbox(INK["light"](r0), 440, 900, 900, 960)
    note("F2", "country row ink bbox before → after Done", f"{dp(dd0)} → {dp(dd)}")
    note("F2", "filled text field: primaryContainer px on the widget row (master: box + 2 dp primary stroke)", f"render {int(mask(r, C['light']['pc'], 4)[600, 440:640].sum())} px")
    m = master("S02", "light")
    note("F2", "master's filled text field box (primaryContainer fill) bbox (dp)", f"{dp(bbox(mask(m, C['light']['pc'], 6), 100, 850, 1000, 1100))}")
    note("F2", "master's box stroke (primary) bbox (dp)", f"{dp(bbox(mask(m, C['light']['primary'], 20), 100, 850, 1000, 1100))}")


def control():
    print("== control render (preview APK de.ii.pdfsigner.uipreview, installed 05:01:53 — unchanged by the repair)")
    r = load(f"{R}/raw/control_preview_S05_light.png")
    note("CTRL", "S05 matching sheet top (dp): preview now", f"{sheet_top(r, 'light')}  (T13a-R1 measurements: 428.7; master 430; lane's control: 421)")


def main():
    for t in ("light", "dark"):
        s01(t)
        s02(t, f"S02_{t}_multipage_p3")
        s03(t); s04(t); s04b(t); s05(t); s06(t); s07(t); notice(t)
    f2_probes(); control()
    print(f"\n== RESULT: {'ALL PASS' if not FAILS else 'FAIL x%d' % len(FAILS)}")
    for f in FAILS:
        print("   FAIL", f)


if __name__ == "__main__":
    main()
