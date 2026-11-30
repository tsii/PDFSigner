#!/usr/bin/env python3
"""ACC #6 (S02-only re-verification) — INDEPENDENT measurement of the committed-value box (ACC#5 R1').

Written by the review seat; shares no code with the lane's measure_r3.py.

RULER (per frame, from BAKED content — not from the lane's or ACC#5's page-white model):
  * form.pdf's content stream puts five labels at x = 72 pt with baselines y = 705/655/605/545/455 pt
    (Helvetica 11 pt; parsed from fixtures/out/form.pdf). Their ink rows/cols in the frame give the
    PDF->screen fit (x0, y0, s) by least squares; s is cross-checked against the layout code
    (ui/theme/Dimensions.kt PageHorizontalInset = 36 dp -> surface viewport = W - 216 px -> s = (W-216)/595.27563).
  * the widgets: full_name /Rect [200 700 440 722] pt, country [200 540 360 562] pt (parsed independently).
  * the Compose box is offset(round(left_px), round(top_px)) with size round(w_px) x round(h_px) and a 2 dp
    border drawn inside -> the stroke's OUTER edge is the layout rect; expected = the rounded widget rect.

Per field and frame:
  BOX    measured stroke bbox (pixels within tol 14 of the stroke colour) vs the expected rounded rect (exact px)
         plus the unrounded float extents (dp) for the record.
  FILL   primaryContainer bbox must sit 2 dp (6 px) inside the box on all four sides.
  INK    value glyphs = pixels inside the box whose nearest reference is the text colour (refs: text, fill,
         stroke, page); ink bbox, left inset, right margin to the inner text edge (box - 2 dp - 4 dp padding).
  FIT    ink inside the fill; no ellipsis possible when the right margin exceeds ~1 em of the value's size.
Usage: measure_acc6.py <render_*.png ...>   (theme from '_dark_' in the file name; default light)
"""
import re
import sys
import zlib

import numpy as np
from PIL import Image

PX = 3.0
PAGE_W, PAGE_H = 595.27563, 841.8898
RECTS = {"full_name": (200.0, 700.0, 440.0, 722.0), "country": (200.0, 540.0, 360.0, 562.0)}
LABELS = [("Full name", 705.0, 61), ("Subscribe", 655.0, 20), ("Colour", 605.0, 52), ("Country", 545.0, 52), ("Sign here", 455.0, 20)]
C = {
    "light": dict(stroke=(103, 80, 164), fill=(234, 221, 255), text=(33, 0, 93), page=(255, 255, 255)),
    "dark": dict(stroke=(208, 188, 255), fill=(79, 55, 139), text=(234, 221, 255), page=(255, 255, 255)),
}
RESULTS = []


def near(a, rgb, tol):
    return (np.abs(a - np.array(rgb, dtype=int)) <= tol).all(axis=2)


def bbox(m, x0=0, y0=0):
    ys = np.where(m.any(1))[0]
    xs = np.where(m.any(0))[0]
    if len(ys) == 0 or len(xs) == 0:
        return None
    return (int(x0 + xs.min()), int(y0 + ys.min()), int(x0 + xs.max() + 1), int(y0 + ys.max() + 1))


def fixture_geometry(pdf):
    """Parse /Rect + the label Td baselines straight from the fixture (evidence, not memory)."""
    d = open(pdf, "rb").read()
    rects = {}
    for m in re.finditer(rb"/T\s*\(([^)]*)\).{0,300}?/Rect\s*\[([^\]]*)\]", d, re.S):
        rects[m.group(1).decode()] = [float(v) for v in m.group(2).split()]
    labels = []
    for m in re.finditer(rb"stream\r?\n(.*?)\r?\nendstream", d, re.S):
        try:
            t = zlib.decompress(m.group(1)).decode("latin1")
        except Exception:
            continue
        for lm in re.finditer(r"BT\s*/F2 11 Tf\s*([\d.]+) ([\d.]+) Td\s*\(([^)]*)\)", t):
            labels.append((lm.group(3), float(lm.group(2))))
    return rects, labels


def calibrate(a, s_code):
    """Fit (x0, y0, s) from the baked labels' first-letter cap top / baseline / left edge."""
    dark = a.sum(2) < 384
    rows_b, rows_t, cols_l, ys = [], [], [], []
    for name, yb, lsb in LABELS:
        pred = 420 + (PAGE_H - yb) * s_code  # search window only (S02 page window top ~420 px)
        x0w, y0w, x1w, y1w = 215, int(pred) - 26, 449, int(pred) + 10
        bb = bbox(dark[y0w:y1w, x0w:x1w], x0w, y0w)
        if bb is None or bb[1] < y0w + 2 or bb[3] > y1w - 2:
            continue  # not fully inside the window (covered / scrolled)
        fb = bbox(dark[y0w:y1w, bb[0]:bb[0] + 14], bb[0], y0w)  # first letter band
        rows_b.append(fb[3] - 1)  # last ink row of the cap = baseline row
        rows_t.append(fb[1])  # cap top row
        cols_l.append(bb[0])
        ys.append(yb)
    if len(ys) < 2:
        return None
    ys = np.array(ys)
    # baseline_px = y0 + (PAGE_H - yb) * s  -> linear in (PAGE_H - yb)
    A = np.vstack([PAGE_H - ys, np.ones_like(ys)]).T
    (s_fit, y0_fit), res, *_ = np.linalg.lstsq(A, np.array(rows_b, dtype=float) + 0.6, rcond=None)
    x0_fit = float(np.mean([c - (72 + lsb * 11 / 1000) * s_fit for c, (_, _, lsb) in zip(cols_l, [l for l in LABELS if l[1] in ys])]))
    resid = [rows_b[i] + 0.6 - (y0_fit + (PAGE_H - ys[i]) * s_fit) for i in range(len(ys))]
    return dict(s=s_fit, y0=y0_fit, x0=x0_fit, n=len(ys), resid=resid, baselines=rows_b)


def measure(path, pdf):
    t = "dark" if "dark" in path else "light"
    a = np.asarray(Image.open(path).convert("RGB")).astype(int)
    H, W, _ = a.shape
    label = path.split("/")[-1].replace("render_", "").replace(".png", "")
    s_code = (W - 216) / PAGE_W
    cal = calibrate(a, s_code)
    head = f"[{label}] {t} {W}x{H}; s_code={(s_code):.5f} px/pt (viewport {W-216} px)"
    if cal:
        head += (f"; baked-label fit: s={cal['s']:.5f} x0={cal['x0']:.1f} y0={cal['y0']:.1f} px "
                 f"(n={cal['n']}, baseline residuals {' '.join(f'{r:+.1f}' for r in cal['resid'])} px)")
        s, x0, y0 = cal["s"], cal["x0"], cal["y0"]
    else:
        head += "; baked-label fit: NOT FOUND (page covered/scrolled) -> code model x0=108, y0=420"
        s, x0, y0 = s_code, 108.0, 420.0
    out = [head]
    if cal:
        RESULTS.append((label, "ruler", "SCALE s_fit vs s_code (<=0.3 %)", abs(cal["s"] / s_code - 1) <= 0.003, f"{cal['s']:.5f} vs {s_code:.5f}"))
    for field, (rx0, ry0, rx1, ry1) in RECTS.items():
        fl, fr = x0 + rx0 * s, x0 + rx1 * s
        ft, fb_ = y0 + (PAGE_H - ry1) * s, y0 + (PAGE_H - ry0) * s
        exp = (round(fl), round(ft), round(round(fl) + round(fr - fl)), round(round(ft) + round(fb_ - ft)))  # Compose: offset + size rounding
        win = a[max(exp[1] - 12, 0):exp[3] + 12, max(exp[0] - 12, 0):exp[2] + 12]
        ox, oy = max(exp[0] - 12, 0), max(exp[1] - 12, 0)
        core = bbox(near(win, C[t]["stroke"], 14), ox, oy)
        name = f"{label}/{field}"
        if core is None:
            out.append(f"  {field:<10} NO STROKE at the widget position (expected px {exp})")
            RESULTS.append((name, "BOX", "stroke present", False, "none"))
            continue
        w_dp, h_dp = (core[2] - core[0]) / PX, (core[3] - core[1]) / PX
        float_w, float_h = (fr - fl) / PX, (fb_ - ft) / PX
        exact = tuple(core) == exp
        dl, dr_, dt, db = core[0] - exp[0], core[2] - exp[2], core[1] - exp[1], core[3] - exp[3]
        # code model: exact fit scale from the layout (viewport W-216 px, origin 36 dp inset / page-window top 420 px)
        sc, xc, yc = s_code, 108.0, 420.0
        flc, frc = xc + rx0 * sc, xc + rx1 * sc
        ftc, fbc = yc + (PAGE_H - ry1) * sc, yc + (PAGE_H - ry0) * sc
        exp_code = (round(flc), round(ftc), round(round(flc) + round(frc - flc)), round(round(ftc) + round(fbc - ftc)))
        exact_code = tuple(core) == exp_code
        # criterion (brief): the box spans the WIDGET X-EXTENTS -> X edges exact under the baked fit; Y within the
        # ruler's quantisation (+-1 px); an exact match under the code model is reported alongside.
        spans = (dl == 0 and dr_ == 0 and abs(dt) <= 1 and abs(db) <= 1)
        out.append(
            f"  {field:<10} widget {rx1-rx0:.0f}x{ry1-ry0:.0f} pt -> float {float_w:.1f}x{float_h:.1f} dp at ({fl/PX:.1f},{ft/PX:.1f}); "
            f"expected rounded px {exp}; MEASURED box px {core} = {w_dp:.1f}x{h_dp:.1f} dp at ({core[0]/PX:.1f},{core[1]/PX:.1f}) "
            f"-> edges d(l,r,t,b)=({dl},{dr_},{dt},{db}) px {'EXACT' if exact else 'delta'}; code model {exp_code} {'EXACT' if exact_code else 'delta'}"
        )
        RESULTS.append((name, "BOX", "spans widget X-extents (X d=0, Y +-1 px under the baked fit)", spans, f"{core} vs {exp}"))
        RESULTS.append((name, "BOX", "equals code-model rounded rect (record)", True, f"{core} vs {exp_code} exact={exact_code}"))
        fill = bbox(near(win, C[t]["fill"], 6), ox, oy)
        if fill:
            fi = (fill[0] - core[0], core[2] - fill[2], fill[1] - core[1], core[3] - fill[3])
            out.append(f"             fill px {fill}; stroke thickness (l,r,t,b) {fi} px")
            RESULTS.append((name, "FILL", "fill inset ~2 dp (5-7 px) on all sides", all(5 <= v <= 7 for v in fi), str(fi)))
        inner = a[fill[1]:fill[3], fill[0]:fill[2]] if fill else a[core[1]:core[3], core[0]:core[2]]
        ox, oy = (fill[0], fill[1]) if fill else (core[0], core[1])
        refs = [C[t]["text"], C[t]["fill"], C[t]["stroke"], C[t]["page"]]
        d = np.stack([((inner - np.array(r)) ** 2).sum(2) for r in refs])
        ink = bbox(d.argmin(0) == 0, ox, oy)
        if ink is None:
            out.append("             ink: NONE")
            RESULTS.append((name, "INK", "value drawn", False, "no ink"))
            continue
        ink_w, ink_h = (ink[2] - ink[0]) / PX, (ink[3] - ink[1]) / PX
        inset_l = (ink[0] - core[0]) / PX
        margin_r = (core[2] - 6 - 12 - ink[2]) / PX
        inside = fill is not None and ink[0] >= fill[0] and ink[2] <= fill[2] and ink[1] >= fill[1] and ink[3] <= fill[3]
        out.append(
            f"             ink {ink_w:.1f}x{ink_h:.1f} dp (px x {ink[0]}-{ink[2]}, y {ink[1]}-{ink[3]}); left inset {inset_l:.1f} dp; "
            f"right margin {margin_r:.1f} dp; inside the fill: {'yes' if inside else 'NO'}"
        )
        RESULTS.append((name, "INK", "ink inside the fill", inside, ""))
        # halo: nothing but page white / the stroke's own AA within 3 px outside the box (right, top, bottom for
        # both fields; left only for full_name — the 'Country (dropdown / choice):' label tail underlaps that box)
        halo = near(a, C[t]["page"], 3) | near(a, C[t]["stroke"], 110)
        sides = [(core[2], core[2] + 3, core[1], core[3]), (core[0], core[2], core[1] - 3, core[1]), (core[0], core[2], core[3], core[3] + 3)]
        if field == "full_name":
            sides.append((core[0] - 3, core[0], core[1], core[3]))
        clean = all(halo[y0:y1, x0:x1].all() for x0, x1, y0, y1 in sides)
        out.append(f"             halo (3 px outside the box) clean: {'yes' if clean else 'NO'}")
        RESULTS.append((name, "BLEED", "no ink outside the box (3 px halo clean)", clean, ""))
        RESULTS.append((name, "INK", "ink width (record)", True, f"{ink_w:.1f}x{ink_h:.1f} dp, margin_r {margin_r:.1f} dp"))
    return "\n".join(out)


if __name__ == "__main__":
    pdf = sys.argv[1]
    rects, labels = fixture_geometry(pdf)
    print(f"# fixture {pdf}: /Rect {rects} ; labels (text, baseline y pt) {labels}")
    for p in sys.argv[2:]:
        try:
            print(measure(p, pdf))
        except Exception as e:  # never hide
            print(f"[{p}] ERROR {type(e).__name__}: {e}")
            RESULTS.append((p, "*", "script error", False, str(e)))
    n_ok = sum(1 for r in RESULTS if r[3])
    print(f"\nCHECKS: {n_ok} PASS / {len(RESULTS) - n_ok} FAIL")
    for r in RESULTS:
        if not r[3]:
            print("  FAIL", *r)
