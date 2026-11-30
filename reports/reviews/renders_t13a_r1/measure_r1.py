#!/usr/bin/env python3
"""T13a-R1 geometry self-check (author seat, design iteration 2/3) — the ACC's measure_acc.py
(reports/reviews/renders_t13a/) extended for the repaired renders:
  * sheet-top detection searches the whole column below the page-indicator band (the round-1 script
    looked at the first 300 dp only, which only worked for the full-height sheet of round 1);
  * every ACC finding F1–F8 gets an explicit PASS/FAIL line at the ACC's ±2 dp tolerance
    (colour checks: exact within the 8-bit scrim quantisation);
  * the ACC's PASS list (bar, band, page, pager, slider, pills, dialog, sheet-relative content,
    scrim) is re-measured unchanged so regressions show up.
Helpers are copied from measure_acc.py (same masks, windows and theme colours).
Usage: measure_r1.py <master_dir> <render_dir>   (master_<S>_<theme>.png / render_<S>_<theme>.png)"""
import sys
import numpy as np
from PIL import Image

PX = 3  # 480 dpi
M_DIR, R_DIR = sys.argv[1], sys.argv[2]
TOL = 2.0  # dp, ACC tolerance
FAILS = []


def load(path):
    return np.asarray(Image.open(path).convert("RGB")).astype(int)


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


def ink(img, t, x0, y0, x1, y1):
    """Ink pixels inside a region: dark ink on the light theme (sum < 300), light ink on the dark theme
    (sum > 300) — valid on sheets and under the scrim alike (the ACC's dark_ink guessed the theme from a page
    pixel, which the scrim darkens)."""
    full = np.zeros(img.shape[:2], bool)
    sub = img[y0:y1, x0:x1].sum(axis=2)
    full[y0:y1, x0:x1] = (sub < 300) if t == "light" else (sub > 300)
    return full


def dp(b):
    return "none" if b is None else f"x{b[0]/PX:.0f}-{b[2]/PX:.0f} y{b[1]/PX:.0f}-{b[3]/PX:.0f} ({(b[2]-b[0])/PX:.1f}x{(b[3]-b[1])/PX:.1f})"


def rows_with_colour(img, rgb, x, y0=0, y1=None, tol=3):
    y1 = img.shape[0] if y1 is None else y1
    col = mask(img, rgb, tol)[slice(y0, y1), x]
    ys = np.nonzero(col)[0]
    if len(ys) == 0:
        return "none"
    runs, s = [], ys[0]
    for a, b in zip(ys, ys[1:]):
        if b != a + 1:
            runs.append((s, a + 1)); s = b
    runs.append((s, ys[-1] + 1))
    return " ".join(f"{(a+y0)/PX:.0f}-{(b+y0)/PX:.0f}" for a, b in runs)


def nums(b):
    return None if b is None else [v / PX for v in b]


def check(tag, name, expected, actual, tol=TOL):
    """expected/actual: dp scalars, (x0,y0,x1,y1) tuples in px, or RGB tuples (exact)."""
    if isinstance(expected, (tuple, list)) and expected and isinstance(expected[0], (int, float, np.integer, np.floating)) and len(expected) == 4:
        e, a = nums(expected), nums(actual)
        if a is None:
            ok = False
        else:
            ok = all(abs(p - q) <= tol for p, q in zip(e, a))
    elif isinstance(expected, (int, float, np.integer, np.floating)):
        ok = actual is not None and abs(float(expected) - float(actual)) <= tol
    else:  # colour
        ok = actual is not None and max(abs(int(p) - int(q)) for p, q in zip(expected, actual)) <= 2
    status = "PASS" if ok else "FAIL"
    if not ok:
        FAILS.append(f"{tag} {name}")
    return f"{status:<4} {name:<44} master {str(expected):<26} render {str(actual)}"


THEME = {
    "light": dict(surface=(254, 247, 255), bar=(247, 242, 250), onSurface=(29, 27, 32), onSurfaceVariant=(73, 69, 79),
                  primary=(103, 80, 164), primaryContainer=(234, 221, 255), highest=(230, 224, 233), outline=(121, 116, 126),
                  outlineVariant=(202, 196, 208), page=(255, 255, 255), high=(236, 230, 240)),
    "dark": dict(surface=(20, 18, 24), bar=(29, 27, 32), onSurface=(230, 224, 233), onSurfaceVariant=(202, 196, 208),
                 primary=(208, 188, 255), primaryContainer=(79, 55, 139), highest=(55, 52, 62), outline=(147, 143, 153),
                 outlineVariant=(73, 69, 79), page=(43, 41, 48), high=(43, 41, 48)),
}
SHEET_TOPS = {"S03": 480, "S04": 300, "S04b": 640, "S05": 430, "S06": 640}
SCRIM = {"S03", "S04", "S05", "S06", "S07"}
SWATCHES = [(0, 0, 0), (29, 78, 216), (220, 38, 38), (4, 120, 87), (124, 58, 237)]


def sheet_top(img, bar_rgb):
    """First bar-coloured row at x = 2 dp below the page-indicator band (130 dp): the 28 dp corner arc
    reaches x = 2 dp at y = top + 28 - sqrt(28^2 - 26^2) = top + 17.6 dp."""
    col = mask(img, bar_rgb)[:, 6]
    ys = np.nonzero(col[130 * PX:])[0]
    return None if len(ys) == 0 else (ys[0] + 130 * PX) / PX - 17.6


def px(img, xdp, ydp):
    return tuple(int(v) for v in img[int(ydp * PX), int(xdp * PX)])


def ink_lines(m, x0, y0, x1, y1):
    sub = m[y0:y1, x0:x1]
    rows = np.nonzero(sub.any(axis=1))[0]
    if len(rows) == 0:
        return 0
    n = 1
    for a, b in zip(rows, rows[1:]):
        if b != a + 1:
            n += 1
    return n


def pair(s, t, fn):
    m = load(f"{M_DIR}/master_{s}_{t}.png"); r = load(f"{R_DIR}/render_{s}_{t}.png")
    c = THEME[t]
    for name, f in fn:
        print(f"  {'':<4} {name:<44} master {f(m, c):<26} render {f(r, c)}")


def s02(t):
    c = THEME[t]
    m = load(f"{M_DIR}/master_S02_{t}.png"); r = load(f"{R_DIR}/render_S02_{t}.png")
    print(f"== S02 {t}")
    pair("S02", t, [
        ("app bar rows @x2dp", lambda i, c: rows_with_colour(i, c["bar"], 6, 0, 400)),
        ("band rows @x2dp (bar colour)", lambda i, c: rows_with_colour(i, c["bar"], 6, 264, 420)),
        ("bottom bar rows @x2dp", lambda i, c: rows_with_colour(i, c["bar"], 6, 1800, 2748)),
        ("gesture inset rows @x2dp (surface)", lambda i, c: rows_with_colour(i, c["surface"], 6, 2600, 2748)),
        ("page frame (page colour)", lambda i, c: dp(bbox(mask(i, c["page"]), 0, 372, 1236, 1900))),
        ("band text ink", lambda i, c: dp(bbox(mask(i, c["onSurfaceVariant"], 40), 0, 264, 1236, 372))),
        ("prev pager glyph ink", lambda i, c: dp(bbox(mask(i, c["onSurface"], 40), 72, 1956, 216, 2100))),
        ("next pager glyph ink", lambda i, c: dp(bbox(mask(i, c["onSurface"], 40), 1020, 1956, 1164, 2100))),
        ("slider active track (primary)", lambda i, c: dp(bbox(mask(i, c["primary"]), 240, 1956, 1000, 2100))),
        ("slider inactive (highest)", lambda i, c: dp(bbox(mask(i, c["highest"]), 240, 1956, 1000, 2100))),
        ("slider thumb rows (primary @cx)", lambda i, c: rows_with_colour(i, c["primary"], 441, 1940, 2100)),
    ])
    def glyph(i, x0, x1):
        return bbox(ink(i, t, x0, 72, x1, 264), x0, 72, x1, 264)
    checks = [
        ("F4 back glyph ink y44-60", glyph(m, 24, 168), glyph(r, 24, 168)),
        ("F4 share glyph ink y42-62", glyph(m, 912, 1056), glyph(r, 912, 1056)),
        ("F4 overflow glyph ink y44-60", glyph(m, 1068, 1212), glyph(r, 1068, 1212)),
        ("F3 jump field (outline) x196-252", bbox(mask(m, c["outline"], 10), 560, 2100, 760, 2260), bbox(mask(r, c["outline"], 10), 560, 2100, 760, 2260)),
        ("F3 Go button (primary) x260-324", bbox(mask(m, c["primary"]), 600, 2100, 1236, 2260), bbox(mask(r, c["primary"]), 600, 2100, 1236, 2260)),
        ("F8 Pen pill (primaryContainer) x36-140", bbox(mask(m, c["primaryContainer"]), 0, 2280, 450, 2440), bbox(mask(r, c["primaryContainer"]), 0, 2280, 450, 2440)),
        ("F8 Text pill (highest) x152-256", bbox(mask(m, c["highest"]), 440, 2280, 780, 2440), bbox(mask(r, c["highest"]), 440, 2280, 780, 2440)),
        ("F8 Sign pill (highest) x268-372", bbox(mask(m, c["highest"]), 790, 2280, 1140, 2440), bbox(mask(r, c["highest"]), 790, 2280, 1140, 2440)),
    ]
    for name, e, a in checks:
        print("  " + check("S02 " + t, name, e, a, tol=1.0 if "F4" in name or "F8" in name else TOL))
    # F8 widths explicitly (104 each)
def s07(t):
    c = THEME[t]
    m = load(f"{M_DIR}/master_S07_{t}.png"); r = load(f"{R_DIR}/render_S07_{t}.png")
    print(f"== S07 {t}")
    pair("S07", t, [
        ("dialog box (high)", lambda i, c: dp(bbox(mask(i, c["high"]), 0, 300, 1236, 2748))),
        ("title ink 'Export'", lambda i, c: dp(bbox(mask(i, c["onSurface"], 40), 150, 840, 500, 900))),
        ("radio 2 ring (outline)", lambda i, c: dp(bbox(mask(i, c["outline"], 10), 150, 1090, 240, 1150))),
        ("filename field (page colour)", lambda i, c: dp(bbox(mask(i, c["page"]), 150, 1280, 1080, 1440))),
        ("filename text ink", lambda i, c: dp(bbox(mask(i, c["onSurfaceVariant"], 40), 160, 1290, 700, 1430))),
        ("Cancel ring (outline)", lambda i, c: dp(bbox(mask(i, c["outline"], 10), 150, 1490, 620, 1660))),
        ("Share button (primary)", lambda i, c: dp(bbox(mask(i, c["primary"]), 620, 1490, 1080, 1660))),
    ])
    checks = [
        ("F6 edit glyph ink x319-337 y441-459", bbox(ink(m, t, 900, 1296, 1050, 1430), 900, 1296, 1050, 1430), bbox(ink(r, t, 900, 1296, 1050, 1430), 900, 1296, 1050, 1430)),
        ("F7 caption ink x60-352 one line", bbox(mask(m, c["onSurfaceVariant"], 40), 108, 1690, 1128, 1800), bbox(mask(r, c["onSurfaceVariant"], 40), 108, 1690, 1128, 1800)),
        ("F4 back glyph ink y44-60 (under scrim)", bbox(ink(m, t, 24, 72, 168, 264), 24, 72, 168, 264), bbox(ink(r, t, 24, 72, 168, 264), 24, 72, 168, 264)),
        ("F4 overflow glyph ink y44-60 (under scrim)", bbox(ink(m, t, 1068, 72, 1212, 264), 1068, 72, 1212, 264), bbox(ink(r, t, 1068, 72, 1212, 264), 1068, 72, 1212, 264)),
    ]
    for name, e, a in checks:
        print("  " + check("S07 " + t, name, e, a, tol=1.0 if "F6" in name or "F4" in name else TOL))
    cap = mask(r, c["onSurfaceVariant"], 40)[1690:1800, 108:1128]
    print(f"  {'PASS' if ink_lines(cap, 0, 0, cap.shape[1], cap.shape[0]) == 1 else 'FAIL':<4} {'F7 caption line count':<44} master 1  render {ink_lines(cap, 0, 0, cap.shape[1], cap.shape[0])}")
    # F2: outlined Cancel shows the dialog container through (sample the ring centre, away from the label)
    e, a = px(m, 70, 530), px(r, 70, 530)
    print("  " + check("S07 " + t, "F2 Cancel fill @ (70,530) = container", e, a))


def sheet(s, t):
    c = THEME[t]
    m = load(f"{M_DIR}/master_{s}_{t}.png"); r = load(f"{R_DIR}/render_{s}_{t}.png")
    mt = SHEET_TOPS[s]
    rt = sheet_top(r, c["bar"])
    print(f"== {s} {t}")
    print("  " + check(s + " " + t, "F1 sheet top (corner arc @x2dp)", float(mt), rt))
    # F1: what the full-height sheet hid — bar, band, page, scrim behind the sheet top
    print("  " + check(s + " " + t, "F1 scrim: surface @(2,200)", px(m, 2, 200), px(r, 2, 200)))
    print("  " + check(s + " " + t, "F1 scrim: top bar @(10,86)", px(m, 10, 86), px(r, 10, 86)))
    probe = (206, 250) if s in ("S04b", "S06") else (206, 380)  # S04b/S06: above the item frame
    print("  " + check(s + " " + t, f"F1 scrim: page @(206,{probe[1]})", px(m, *probe), px(r, *probe)))
    print("  " + check(s + " " + t, "F1 sheet runs to the bottom edge @(2,915)", px(m, 2, 915), px(r, 2, 915)))
    if rt is None:
        return
    rt_px = int(round(rt * PX))

    def rel(b, top):
        return "none" if b is None else f"x{b[0]/PX:.0f}-{b[2]/PX:.0f} y{(b[1]-top)/PX:.0f}-{(b[3]-top)/PX:.0f}"

    def relpx(b, top):
        return None if b is None else (b[0], b[1] - top, b[2], b[3] - top)

    items = []
    lo = hi = None
    if s == "S03":
        for k, rgb in enumerate(SWATCHES):
            items.append((f"swatch {k} d=44", lambda i, top, rgb=rgb: bbox(mask(i, rgb, 6), 0, top, 1236, top + 700)))
        # rings (SVG strokes centred on the r 22 edge): selected 3 dp primary reaches r 23.5, unselected 1 dp outlineVariant r 22.5
        items.append(("swatch 0 selected ring (primary, 3 dp)", lambda i, top: bbox(mask(i, c["primary"], 6), 0, top + 80 * PX, 250, top + 160 * PX)))
        items.append(("swatch 1 ring (outlineVariant, 1 dp)", lambda i, top: bbox(mask(i, c["outlineVariant"], 6), 250, top + 80 * PX, 400, top + 160 * PX)))
        items.append(("slider active+thumb", lambda i, top: bbox(mask(i, c["primary"]), 0, top + 500, 900, top + 600)))
    # windows in dp relative to the sheet top (the round-1 windows clipped S04b/S06 buttons and the box)
    if s in ("S03", "S04", "S04b"):
        lo, hi = (60, 200) if s == "S04b" else (60, 345)  # S04: the 12 sp note follows the buttons (its AA pixels match `outline` in dark)
        items.append(("secondary button ring (outline)", lambda i, top, lo=lo, hi=hi: bbox(mask(i, c["outline"], 10), 0, top + lo * PX, 600, top + hi * PX)))
        items.append(("primary button (primary)", lambda i, top, lo=lo, hi=hi: bbox(mask(i, c["primary"]), 600, top + lo * PX, 1236, top + hi * PX)))
    if s == "S04":
        items.append(("capture box dotted border (primary)", lambda i, top: bbox(mask(i, c["primary"], 10), 0, top + 56 * PX, 1236, top + 260 * PX)))
    if s == "S05":
        items.append(("Done button (primary)", lambda i, top: bbox(mask(i, c["primary"]), 0, top + 850, 1236, top + 1100)))
    if s == "S06":
        items.append(("Done button (primary)", lambda i, top: bbox(mask(i, c["primary"]), 900, top + 100 * PX, 1236, top + 220 * PX)))
    for name, f in items:
        mb, rb = f(m, mt * PX), f(r, rt_px)
        print("  " + check(f"{s} {t}", f"content {name} (sheet-relative)", relpx(mb, mt * PX), relpx(rb, rt_px)))
        print(f"  {'':<4} {'':<44} master {rel(mb, mt * PX):<26} render {rel(rb, rt_px)}")
    # F2: outlined secondary shows the sheet container through (ring centre x 40 dp, y = ring centre)
    ring = None if lo is None else bbox(mask(m, c["outline"], 10), 0, mt * PX + lo * PX, 600, mt * PX + hi * PX)
    if ring is not None:
        cy = (ring[1] + ring[3]) // 2
        print("  " + check(s + " " + t, f"F2 secondary fill @(40,{cy/PX:.0f}) = sheet", tuple(int(v) for v in m[cy, 120]), tuple(int(v) for v in r[cy, 120])))
    if s == "S03":
        # F5: velocity stroke — x extent and thickness at the ends / middle, ink inside the preview band
        def stroke(i, top):
            reg = ink(i, t, 0, int(top + 186 * PX), 1236, int(top + 250 * PX))
            b = bbox(reg)
            if b is None:
                return None, None, None, None
            th = []
            for xd in (45, 206, 368):
                ys = np.nonzero(reg[:, xd * PX])[0]
                th.append(len(ys) / PX if len(ys) else 0.0)
            return b, th[0], th[1], th[2]
        mb, mt0, mt1, mt2 = stroke(m, mt * PX)
        rb, rt0, rt1, rt2 = stroke(r, rt_px)
        print(f"  {'':<4} {'velocity stroke ink (sheet-relative)':<44} master {rel(mb, mt*PX):<26} render {rel(rb, rt_px)}")
        print("  " + check("S03 " + t, "F5 stroke x extent 40-372", (mb[0], 0, mb[2], 0), None if rb is None else (rb[0], 0, rb[2], 0)))
        print("  " + check("S03 " + t, "F5 stroke y extent 190-244 (rel.)", (0, mb[1] - mt * PX, 0, mb[3] - mt * PX), None if rb is None else (0, rb[1] - rt_px, 0, rb[3] - rt_px)))
        for xd, e, a in ((45, mt0, rt0), (206, mt1, rt1), (368, mt2, rt2)):
            print("  " + check("S03 " + t, f"F5 stroke thickness @x{xd} (dp)", round(e, 1), None if a is None else round(a, 1), tol=1.0))


def frame(s, t):
    """S04b/S06 page overlay behind the sheet (hidden by the full-height sheet in round 1): handle discs,
    frame + handles extent, and the S06 item fill and text."""
    m = load(f"{M_DIR}/master_{s}_{t}.png"); r = load(f"{R_DIR}/render_{s}_{t}.png")
    pts = [(83, 300), (297, 300), (83, 380), (297, 380)] if s == "S04b" else [(83, 300)]  # r 7: inside the r 10 disc, outside the r 4 dot
    for x, y in pts:
        print("  " + check(f"{s} {t}", f"frame handle disc @({x},{y})", px(m, x, y), px(r, x, y)))
    page = px(m, 206, 270)

    def ext(img):
        full = np.zeros(img.shape[:2], bool)
        full[270 * PX:400 * PX, 40 * PX:372 * PX] = np.abs(img[270 * PX:400 * PX, 40 * PX:372 * PX] - np.array(page)).max(axis=2) > 12
        return bbox(full, 40 * PX, 270 * PX, 372 * PX, 400 * PX)
    print("  " + check(f"{s} {t}", "frame + handles extent (x80-300, y290-390)", ext(m), ext(r)))
    if s == "S06":
        fill = px(m, 200, 335)

        def box(img):
            row = img[335 * PX, 40 * PX:372 * PX]
            xs = np.nonzero(np.abs(row - np.array(fill)).max(axis=1) <= 6)[0]
            return None if not len(xs) else (xs.min() + 40 * PX, 335 * PX, xs.max() + 1 + 40 * PX, 336 * PX)
        print("  " + check(f"{s} {t}", "item fill extent @y335 (x90-310)", box(m), box(r)))

        def text(img):
            return bbox(ink(img, t, 100 * PX, 305 * PX, 300 * PX, 342 * PX), 100 * PX, 305 * PX, 300 * PX, 342 * PX)
        print("  " + check(f"{s} {t}", "item text ink (17 sp)", text(m), text(r)))


def other(s, t):
    """Top-bar glyphs (F4) on the sheet screens: the ink mask is theme-based, so it works under the scrim."""
    m = load(f"{M_DIR}/master_{s}_{t}.png"); r = load(f"{R_DIR}/render_{s}_{t}.png")
    windows = [("back", 24, 72, 168, 264), ("share", 912, 72, 1056, 264), ("overflow", 1068, 72, 1212, 264)]
    for name, x0, y0, x1, y1 in windows:
        mb = bbox(ink(m, t, x0, y0, x1, y1), x0, y0, x1, y1)
        if mb is None:
            continue  # this screen's chrome has no such action (e.g. share on S03/S04/S05)
        rb = bbox(ink(r, t, x0, y0, x1, y1), x0, y0, x1, y1)
        print("  " + check(f"{s} {t}", f"F4 {name} glyph ink (under scrim)", mb, rb, tol=1.0))
    if s in ("S04b", "S06"):
        frame(s, t)


def s01(t):
    """S01 (title-only bar) is untouched by the repairs, but the top bar's Row alignment changed: pin its ink."""
    m = load(f"{M_DIR}/master_S01_{t}.png"); r = load(f"{R_DIR}/render_S01_{t}.png")
    print(f"== S01 {t}")
    for name, w in (("title ink 'PDF Signer' (bar-centred)", (0, 72, 900, 264)), ("headline + body ink", (0, 900, 1236, 1700))):
        print("  " + check(f"S01 {t}", name, bbox(ink(m, t, *w), *w), bbox(ink(r, t, *w), *w), tol=1.0))
    diff = float((np.abs(m - r).max(axis=2) > 24).mean())
    print(f"  {'':<4} {'pixels differing > 24 (text AA only)':<44} master —                           render {diff:.4%}")


def main():
    for t in ("light", "dark"):
        s01(t)
        s02(t)
        s07(t)
        for s in ("S03", "S04", "S04b", "S05", "S06"):
            sheet(s, t)
            other(s, t)
    print()
    print(f"== RESULT: {'ALL PASS' if not FAILS else 'FAIL x%d' % len(FAILS)}")
    for f in FAILS:
        print("   FAIL", f)


main()
