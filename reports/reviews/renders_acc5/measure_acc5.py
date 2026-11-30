#!/usr/bin/env python3
"""ACC #5 (final whole-app design acceptance, iteration 3/3, 2026-11-30) — measurements on the renders of 4c92187.

Same helper set, windows and tolerances as measure_acc4.py (±2 dp geometry; colours ±8 levels) for the regression screens; new
probes for the four repair claims R1–R4. Geometry model for the R1/R2 predictions (all three verified against the render):
page tile origin on screen (x0, y0) px, fit scale s = tile width / 595.276 pt; the overlay's coordinate origin is the surface
view's top-left = the tile's top-left (scroll 0); form.pdf widget rects from the file (/Rect, pt, y-up).
Usage: measure_acc5.py  (paths fixed to this evidence directory) → measurements_acc5.txt"""
import importlib.util
import os
import sys

sys.dont_write_bytecode = True   # never leave a __pycache__ in the ACC #4 evidence dir when importing its helper set
import numpy as np
from PIL import Image
from scipy import ndimage

PX = 3
R = os.path.dirname(os.path.abspath(__file__))
TOL = 2.0
FAILS, NOTES = [], []

C = {  # theme colours (brief) — rgb
    "light": dict(surface=(254, 247, 255), sheet=(247, 242, 250), bar=(247, 242, 250), page=(255, 255, 255),
                  primary=(103, 80, 164), onprimary=(255, 255, 255), pc=(234, 221, 255), opc=(33, 0, 93),
                  dialog=(236, 230, 240), sch=(230, 224, 233), outline=(121, 116, 126), onsurface=(29, 27, 32)),
    "dark": dict(surface=(20, 18, 24), sheet=(29, 27, 32), bar=(29, 27, 32), page=(255, 255, 255),
                 primary=(208, 188, 255), onprimary=(56, 30, 114), pc=(79, 55, 139), opc=(234, 221, 255),
                 dialog=(43, 41, 48), sch=(55, 52, 62), outline=(147, 143, 153), onsurface=(230, 224, 233)),
}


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
    return (int(xs.min() + x0), int(ys.min() + y0), int(xs.max() + x0 + 1), int(ys.max() + y0 + 1))


def dp(b):
    return None if b is None else tuple(round(int(v) / PX, 1) for v in b)


def comps(m, min_px=1):
    lab, n = ndimage.label(m)
    out = []
    for i, sl in enumerate(ndimage.find_objects(lab), start=1):
        cnt = int((lab[sl] == i).sum())
        if cnt >= min_px:
            out.append(((sl[1].start, sl[0].start, sl[1].stop, sl[0].stop), cnt))
    return sorted(out)


def rows_with_colour(img, rgb, x, y0=0, y1=None, tol=3):
    y1 = img.shape[0] if y1 is None else y1
    col = img[y0:y1, x]
    return [y0 + i for i in range(y1 - y0) if abs(col[i] - np.array(rgb)).max() <= tol]


def verdict(ok, tag, name, text):
    print(f"  {'PASS' if ok else 'FAIL':<4} {tag} {name:<52} {text}")
    if not ok:
        FAILS.append(f"{tag} {name}")
    return ok


def check(tag, name, expected, actual, tol=TOL):
    return verdict(actual is not None and abs(expected - actual) <= tol, tag, name, f"expected {expected}  render {actual}")


def note(tag, name, text):
    print(f"  NOTE {tag} {name:<52} {text}")
    NOTES.append(f"{tag} {name}: {text}")


def sheet_top(img, theme, x=96):
    ys = rows_with_colour(img, C[theme]["sheet"], x, 372, None, tol=2)
    return None if not ys else min(ys) / PX


def sheet_bottom(img, theme, x=96):
    ys = rows_with_colour(img, C[theme]["sheet"], x, 372, None, tol=2)
    return None if not ys else (max(ys) + 1) / PX


def master(s, t):
    return load(f"{R}/masters/master_{s}_{t}.png")


ALIAS = {"S04b_dark": "S04b_dark_default_placement", "S02_light_pen_armed": "S02_light_pen_armed_gnav"}  # capture names that differ from the acc4 helper's defaults (gesture-nav frames where noted)


def render(name):
    p = f"{R}/raw/render_{ALIAS.get(name, name)}.png"
    return load(p) if os.path.exists(p) else None


# ---------------------------------------------------------------- geometry model (form.pdf, page window)

W, H = 595.276, 841.89          # MediaBox pt
RECTS = {"full_name": (200, 700, 440, 722), "subscribe": (200, 650, 220, 670), "colour_red": (115, 630, 133, 648),
         "colour_blue": (215, 630, 233, 648), "country": (200, 540, 360, 562)}


def page_model(img, t):
    """Tile origin (px) + fit scale (px/pt) from the white page tile under the band (the real page is white in both themes)."""
    m = mask(img, (255, 255, 255), 2)
    ys = np.nonzero(m[:, 300])[0]
    ys = ys[ys >= 372]
    top = ys.min()
    y = top
    while m[y + 1, 300]:
        y += 1
    xs = np.nonzero(m[(top + y) // 2, :])[0]
    x0, x1 = xs.min(), xs.max() + 1
    return x0, top, (x1 - x0) / W


def user_to_surface(rect_pt, s):
    """PDF user space → surface-relative px (y-down, scroll 0) — the overlay's coordinate space."""
    x0, y0, x1, y1 = rect_pt
    return x0 * s, (H - y1) * s, x1 * s, (H - y0) * s     # left, top, right, bottom


# ---------------------------------------------------------------- R1 — committed value boxes

R1_STATES = (("light", "S02_light_fresh_open", "fresh open, file values"),
             ("light", "S02_light_after_done", "after S05 Done (committed)"),
             ("light", "S02_light_cold_restore", "cold restore (committed)"),
             ("light", "S02_light_warm_reopen", "warm re-open (initial values)"),
             ("dark", "S02_dark_fresh_open", "fresh open, file values"),
             ("dark", "S02_dark_after_done", "after S05 Done (committed)"),
             ("dark", "S02_dark_cold_restore", "cold restore (committed)"),
             ("dark", "S02_dark_fresh_open_nowip", "fresh open, no WIP"),
             ("light", "S02_light_after_done_gnav", "after Done, GESTURE nav (ACC #3/#4 env)"),
             ("dark", "S02_dark_after_done_gnav", "after Done, GESTURE nav (dark)"),
             ("dark", "S02_dark_cold_restore_gnav", "cold restore, GESTURE nav (dark)"))


def r1():
    print("== R1 — committed text/dropdown value boxes (CommittedValueBox): geometry vs the widget rects")
    for t, name, label in R1_STATES:
        r = render(name)
        if r is None:
            continue
        x0, y0, s = page_model(r, t)
        pc = mask(r, C[t]["pc"], 4)
        prim = mask(r, C[t]["primary"], 14)
        pc[:372] = False
        pc[2280:] = False
        boxes = comps(pc, min_px=120)
        print(f"  -- {label:<30} [{name}]  tile origin ({x0},{y0}) px, fit scale {s:.4f} px/pt ({s / PX:.4f} dp/pt)")
        for field in ("full_name", "country"):
            left, top, right, bottom = user_to_surface(RECTS[field], s)
            true_w = (right - left) / PX
            bug_w = abs(top - left) / PX                                   # `val (_, right) = userToScreen(right, top)` binds screenY
            hgt = (bottom - top) / PX
            sx0, sy0 = int(x0 + left) - 8, int(y0 + top) - 8
            sb = bbox(pc, sx0, sy0, int(x0 + left) + int(true_w * PX) + 30, int(y0 + bottom) + 9)
            if sb is None:
                print(f"     {field:<10} NO primaryContainer fill found at the widget position")
                continue
            # outer stroke = primary run around the fill on the fill's middle row
            ymid = (sb[1] + sb[3]) // 2
            row = prim[ymid]
            xl = sb[0]
            while row[xl - 1]:
                xl -= 1
            xr = sb[2]
            while row[xr]:
                xr += 1
            xc = (sb[0] + sb[2]) // 2
            colm = prim[:, xc]
            yt = sb[1]
            while colm[yt - 1]:
                yt -= 1
            yb = sb[3]
            while colm[yb]:
                yb += 1
            outer = (xl, yt, xr, yb)                                    # stroke outer bounds on all four sides
            # glyph px: closer to onPrimaryContainer than to fill / stroke / page white (>=50 % glyph blends count)
            ref = np.array([C[t]["opc"], C[t]["pc"], C[t]["primary"], (255, 255, 255)], dtype=float)
            win = r[yt - 9:yb + 9, xl:xr].astype(float)
            dist = ((win[:, :, None, :] - ref[None, None, :, :]) ** 2).sum(axis=3)
            tb0 = bbox(dist.argmin(axis=2) == 0)
            tb = None if tb0 is None else (tb0[0] + xl, tb0[1] + yt - 9, tb0[2] + xl, tb0[3] + yt - 9)
            if t == "dark":
                print(f"     {'':<10}   (ink metrics reported for the light theme only — in dark the stroke (208,188,255) and the text (234,221,255) are 33 levels apart)")
            w_meas = (outer[2] - outer[0]) / PX
            h_meas = (outer[3] - outer[1]) / PX
            ok_bug = abs(w_meas - max(bug_w, 8)) <= 0.7
            print(f"     {field:<10} widget {RECTS[field]} pt → true box {true_w:.1f}×{hgt:.1f} dp at x {left / PX:.1f} y {top / PX:.1f}; "
                  f"RENDERED box (outer stroke) x {outer[0] / PX:.1f}–{outer[2] / PX:.1f} y {outer[1] / PX:.1f}–{outer[3] / PX:.1f} = {w_meas:.1f}×{h_meas:.1f} dp")
            print(f"     {'':<10}   width = |screenY(top) − screenX(left)| = |{top:.1f} − {left:.1f}| px = {bug_w:.1f} dp  →  {'MATCHES the buggy expression' if ok_bug else 'does not match'}; "
                  f"true width {true_w:.1f} dp ({w_meas / true_w * 100:.0f}% of the widget)")
            if tb and t == "light":
                print(f"     {'':<10}   value ink x {tb[0] / PX:.1f}–{tb[2] / PX:.1f} (right edge − box outer right: {(outer[2] - tb[2]) / PX:.1f} dp)  "
                      f"ink {(tb[3] - tb[1]) / PX:.1f} dp tall in a {(sb[3] - sb[1]) / PX:.1f} dp fill (master: 13.0 dp ink, 34 dp box, 9.3 dp left inset); "
                      f"into the top stroke {max(0, sb[1] - tb[1]) / PX:.1f} dp, into the bottom stroke {max(0, tb[3] - sb[3]) / PX:.1f} dp, beyond the stroke's outer edge top {max(0, yt - tb[1]) / PX:.1f} / bottom {max(0, tb[3] - yb) / PX:.1f} dp")
    m = master("S02", "light")
    pc_m = mask(m, C["light"]["pc"], 6)
    fb = bbox(pc_m, 100, 850, 1000, 1100)
    ink_m = mask(m, C["light"]["opc"], 40)
    tb = bbox(ink_m, fb[0], fb[1], fb[2], fb[3])
    print(f"  -- master S02 light: filled-field box (primaryContainer fill) {dp(fb)} = {(fb[2] - fb[0]) / PX:.0f}×{(fb[3] - fb[1]) / PX:.0f} dp; "
          f"value ink {dp(tb)}: {(tb[2] - tb[0]) / PX:.1f}×{(tb[3] - tb[1]) / PX:.1f} dp, margins left {(tb[0] - fb[0]) / PX:.1f} / top {(tb[1] - fb[1]) / PX:.1f} / "
          f"bottom {(fb[3] - tb[3]) / PX:.1f} dp (text inside the fill, clear of the 2 dp stroke)")


# ---------------------------------------------------------------- R2 — checkbox mark + radio disc

R2_STATES = (("light", "S02_light_fresh_open", "fresh open (cold ACTION_VIEW)", "blue"),
             ("light", "S02_light_pen_armed", "after S03 Done (mode change)", "blue"),
             ("light", "S02_light_after_done", "after S05 Done", "blue"),
             ("light", "S02_light_cold_restore", "cold restore", "blue"),
             ("light", "S02_light_warm_reopen", "warm re-open (X1 path)", "blue"),
             ("dark", "S02_dark_fresh_open", "fresh open (cold ACTION_VIEW)", "blue"),
             ("dark", "S02_dark_after_done", "after S05 Done", "red"),
             ("dark", "S02_dark_cold_restore", "cold restore", "red"),
             ("dark", "S02_dark_fresh_open_nowip", "fresh open, no WIP", "blue"),
             ("light", "S02_light_fresh_open_gnav", "fresh open, GESTURE nav", "blue"),
             ("light", "S02_light_restored_cold_gnav", "cold restore, GESTURE nav", "blue"),
             ("dark", "S02_dark_cold_restore_gnav", "cold restore, GESTURE nav (dark)", "red"),
             ("dark", "S02_dark_after_done_gnav", "after Done, GESTURE nav (dark)", "red"))


def r2():
    print("== R2 — checkbox mark + radio disc at the widgets (offsets derived in DocumentStateOverlay)")
    for t, name, label, kid in R2_STATES:
        r = render(name)
        if r is None:
            continue
        x0, y0, s = page_model(r, t)
        prim = mask(r, C[t]["primary"], 16)
        # widget zone on screen: x 250..1000 px, y between the full_name box and the country box
        zone = np.zeros_like(prim)
        zone[int(y0 + (H - 700) * s) + 20:int(y0 + (H - 562) * s) - 12, 250:1000] = True
        b = bbox(prim & zone)
        l_, tp, r_, bt = user_to_surface(RECTS["subscribe"], s)
        size = max((bt - tp) / PX, 18) * PX
        exp_mark = (x0 + l_, y0 + tp, x0 + l_ + size, y0 + tp + size)
        l_, tp, r_, bt = user_to_surface(RECTS["colour_" + kid], s)
        dsize = max((bt - tp) / PX, 20) * PX
        exp_disc = (x0 + l_, y0 + tp, x0 + l_ + dsize, y0 + tp + dsize)
        exp = (min(exp_mark[0], exp_disc[0]), min(exp_mark[1], exp_disc[1]), max(exp_mark[2], exp_disc[2]), max(exp_mark[3], exp_disc[3]))
        got = b
        d = tuple(round((g - e) / PX, 1) for g, e in zip(got, exp)) if got else None
        ok = got is not None and all(abs(v) <= 0.7 for v in d)
        verdict(ok, "R2", f"mark+disc bbox (dp) — {label}", f"render {dp(got)}  model {dp(exp)}  Δ {d}  (ACC #4 displaced: 102.7–127.7 × 197.3–224.7)")
    r = render("S02_light_after_pan")
    if r is not None:
        r0 = render("S02_light_after_scrimtap")
        b0 = bbox(mask(r0, C["light"]["primary"], 16)[600:1000, 250:1000]); b1 = bbox(mask(r, C["light"]["primary"], 16)[600:1100, 250:1000])
        t0 = bbox(mask(r0, (255, 255, 255), 2), 300, 301, 1236, 1900); t1 = bbox(mask(r, (255, 255, 255), 2), 300, 301, 1236, 2300)
        note("R2", "pan probe (uninformative: a single page at fit has no scroll range — the swipe panned nothing)", f"tile top {t0[1]}→{t1[1]} px, overlay {b0}→{b1}")


# ---------------------------------------------------------------- R3 — S05 sheet height / gaps

def ink_rows(img, t, x0=60, x1=1180, y0=0, y1=None):
    ink = (img.sum(axis=2) < 350) if t == "light" else (img.sum(axis=2) > 400)
    sub = ink[y0:(y1 or img.shape[0]), x0:x1].any(axis=1)
    runs, start = [], None
    for i, v in enumerate(sub):
        if v and start is None:
            start = i
        if not v and start is not None:
            runs.append((start + y0, i + y0))
            start = None
    if start is not None:
        runs.append((start + y0, y1 or img.shape[0]))
    return runs


def s05(t, name=None):
    name = name or f"S05_{t}_ime_open"
    print(f"== S05 {t} ({name}) — R3")
    m = master("S05", t)
    r = render(name)
    mt = sheet_top(m, t)
    rt = sheet_top(r, t)
    col = np.abs(r[:, 618] - np.array(C[t]["sheet"])).max(axis=1) > 3
    y = 2747
    while y > 0 and not col[y]:
        y -= 1
    yend = y
    while y > 0 and col[y - 1]:
        y -= 1
    imetop = y / PX if (yend - y) > 600 else None
    height = imetop - rt
    norm = round(776 - height, 1)
    check("R3", "sheet top normalised to a 140 dp IME (dp)", 430, norm)
    note("R3", "sheet top / IME top / content height (dp)", f"render {rt} / {imetop} / {round(height, 1)}   master top {mt} content {round(776 - mt, 1)}")
    runs_r = ink_rows(r, t, 60, 1180, int((rt + 22) * PX), int(imetop * PX))
    runs_m = ink_rows(m, t, 60, 1180, int((mt + 22) * PX), int(776 * PX))
    print(f"     master ink rows (dp, rel. to sheet top): {[ (round((a / PX) - mt, 1), round((b / PX) - mt, 1)) for a, b in runs_m]}")
    print(f"     render ink rows (dp, rel. to sheet top): {[ (round((a / PX) - rt, 1), round((b / PX) - rt, 1)) for a, b in runs_r]}")
    gaps_m = [round(runs_m[i + 1][0] / PX - runs_m[i][1] / PX, 1) for i in range(len(runs_m) - 1)]
    gaps_r = [round(runs_r[i + 1][0] / PX - runs_r[i][1] / PX, 1) for i in range(len(runs_r) - 1)]
    print(f"     master ink gaps row→row (dp): {gaps_m}")
    print(f"     render ink gaps row→row (dp): {gaps_r}")
    # the dropdown row → next caption gap (the R3 line: Germany/France → "Delivery preference"/radio caption)
    if len(gaps_m) >= 2 and len(gaps_r) >= 2:
        check("R3", "dropdown row → next caption ink gap (dp)", gaps_m[2] if len(gaps_m) > 2 else gaps_m[1], gaps_r[2] if len(gaps_r) > 2 else gaps_r[1], tol=2.5)
    f = bbox(mask(r, C[t]["primary"], 10), 40, int(rt * PX), 1200, int(rt * PX) + 400)
    note("S05", "focused field frame (primary) bbox (dp)", f"render {dp(f)}")
    return rt


# ---------------------------------------------------------------- R4 — in-sheet taps

def r4():
    print("== R4 — in-sheet dead-area taps keep the sheet; scrim tap dismisses")
    g = render("S05_light_ime_open_gnav"); gc = render("S05_light_ime_closed_gnav")
    if g is not None and gc is not None:
        note("F7", "GESTURE-nav S05 sheet top IME-open / IME-closed top / bottom (dp)", f"{sheet_top(g, 'light')} / {sheet_top(gc, 'light')} / {sheet_bottom(gc, 'light')}  (ACC #4: 225.3 / 536.7 / 916)")
    for t, base, taps, scrim in (("light", "S05_light_ime_open", ["13dp_below_dropdown", "gap_radio_done_right", "title_row_right", "gap_field_country_caption", "gap_dropdown_colour_caption"], "S02_light_after_scrimtap"),
                                 ("dark", "S05_dark_ime_open", [], "S02_dark_after_scrimtap")):
        b = render(base)
        bt = sheet_top(b, t)
        kb = np.abs(b[1500:2748, 30] - np.array(C[t]["sheet"])).max(axis=1) > 3
        for tap in taps:
            r = render(f"S05_light_deadtap_{tap}")
            rt = sheet_top(r, t)
            kb2 = np.abs(r[1500:2748, 30] - np.array(C[t]["sheet"])).max(axis=1) > 3
            same = int((np.abs(r - b).max(axis=2) > 0).sum())
            verdict(rt == bt and bool(kb2[-1]), "R4", f"sheet stays after in-sheet tap [{tap}] (top dp, IME visible)", f"{rt} (before {bt}); px changed vs entry frame {same}")
        if t == "dark":
            r = render("S05_dark_after_deadtap")
            rt = sheet_top(r, t)
            verdict(rt == bt, "R4", "sheet stays after in-sheet tap [dark 13dp below dropdown]", f"{rt} (before {bt})")
        a = render("S02_light_after_done_settled") if t == "light" else render("S02_dark_after_done")
        s = render(scrim)
        d = (np.abs(a - s).max(axis=2) > 0)
        d[:70] = False      # status clock
        verdict(s is not None and int(d.sum()) < 50, "R4", "scrim tap outside the sheet dismisses it (→ S02)", f"px differing from the pre-open S02 frame (status bar excluded): {int(d.sum())} of {s.size // 3 if s is not None else 0}")


# ---------------------------------------------------------------- regression screens (acc4 helper set)

def regress():
    spec = importlib.util.spec_from_file_location("m4", os.path.join(os.path.dirname(R), "renders_acc4", "measure_acc4.py"))
    m4 = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m4)
    m4.R = R
    m4.render = render
    m4.master = master
    m4.FAILS = FAILS
    m4.NOTES = NOTES
    for t, fns in (("light", (m4.s01, lambda t: m4.s02(t, "S02_light_multipage_p3_gnav"), m4.s03, m4.s04, m4.s04b, m4.s06, m4.s07)),
                   ("dark", (m4.s01, m4.s03, m4.s04b, m4.s07))):
        for fn in fns:
            fn(t)


def main():
    r1(); r2()
    s05("light", "S05_light_ime_open_gnav"); s05("dark", "S05_dark_ime_open_gnav")
    r4()
    regress()
    print(f"\n== RESULT: {'ALL PASS' if not FAILS else 'FAIL x%d' % len(FAILS)}  ({len(NOTES)} notes)")
    for f in FAILS:
        print("   FAIL", f)


if __name__ == "__main__":
    main()
