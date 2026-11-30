#!/usr/bin/env python3
"""ACC3-R3 (bounded micro-repair, 2026-11-30) — measurements on the S02 renders of 97acfe9 (APK af42c224…).

Adapted from the ACC #5 helper set (same geometry model, colours, ±2 dp tolerance). The R1' repair claims:
(1) the committed-value box spans the WIDGET's screen X-extents (136.3 dp full_name / 90.8 dp country at the
fit — the pre-repair Y-mix gave 45.7 dp for both); (2) the drawn value FITS the box untruncated at the
box-height font rule (master idiom: 13.0 dp cap ink in the 34 dp master box -> ~0.54 x height in sp = 6.7 sp
at the 12.5 dp fit -> "Jane Appleseed" ~41 dp ink in a 124 dp interior; a truncated prefix would be ~4x
narrower). States: fresh open (file values), after Done (committed), cold restore (committed), light + dark.
Dark ink uses a tight text-colour mask (the ACC #5 helper's 4-ref classifier reads the dark stroke (208,188,255)
as text — 33 levels apart). Usage: measure_r3.py → measurements_r3.txt"""
import contextlib
import os
import sys

sys.dont_write_bytecode = True   # no __pycache__ in the evidence dir
import numpy as np
from PIL import Image

PX = 3
R = os.path.dirname(os.path.abspath(__file__))
TOL = 2.0
FAILS = []

W, H = 595.276, 841.89          # MediaBox pt
RECTS = {"full_name": (200, 700, 440, 722), "country": (200, 540, 360, 562)}
VALUES = {  # the drawn value per state → full-string ink-width floor (dp), scaled to the 6.7 sp rule
    "S02_light_fresh_open":   {"full_name": ("Jane Doe", 20.0), "country": ("Germany", 19.0)},
    "S02_light_after_done":   {"full_name": ("Jane Appleseed", 32.0), "country": ("France", 14.0)},
    "S02_light_cold_restore": {"full_name": ("Jane Appleseed", 32.0), "country": ("France", 14.0)},
    "S02_dark_cold_restore":  {"full_name": ("Jane Appleseed", 32.0), "country": ("France", 14.0)},
}

C = {  # theme colours (ACC #5 helper set) — rgb
    "light": dict(primary=(103, 80, 164), pc=(234, 221, 255), opc=(33, 0, 93)),
    "dark": dict(primary=(208, 188, 255), pc=(79, 55, 139), opc=(234, 221, 255)),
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


def page_model(img):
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
    x0, y0, x1, y1 = rect_pt
    return x0 * s, (H - y1) * s, x1 * s, (H - y0) * s     # left, top, right, bottom (px)


def verdict(ok, tag, name, text):
    print(f"  {'PASS' if ok else 'FAIL':<4} {tag} {name:<44} {text}")
    if not ok:
        FAILS.append(f"{tag} {name}")
    return ok


def ink_bbox(r, t, outer):
    """Value glyph bbox. Light: nearest-of-4 refs (value/fill/stroke/page). Dark: tight text mask
    (the stroke is only 33 levels from the text colour — excluded at tol 12)."""
    yt, yb, xl, xr = outer[1], outer[3], outer[0], outer[2]
    if t == "light":
        ref = np.array([C[t]["opc"], C[t]["pc"], C[t]["primary"], (255, 255, 255)], dtype=float)
        win = r[yt - 9:yb + 9, xl:xr].astype(float)
        dist = ((win[:, :, None, :] - ref[None, None, :, :]) ** 2).sum(axis=3)
        tb0 = bbox(dist.argmin(axis=2) == 0)
        return None if tb0 is None else (tb0[0] + xl, tb0[1] + yt - 9, tb0[2] + xl, tb0[3] + yt - 9)
    win = r[yt - 9:yb + 9, xl:xr]
    m = (np.abs(win - np.array(C[t]["opc"])).max(axis=2) <= 12)
    tb0 = bbox(m)
    return None if tb0 is None else (tb0[0] + xl, tb0[1] + yt - 9, tb0[2] + xl, tb0[3] + yt - 9)


def r1():
    print("== R1' — committed-value box geometry + text fit (ACC3-R3 claim: box spans the widget, value untruncated)")
    for name, per_field in VALUES.items():
        t = "dark" if name.startswith("S02_dark") else "light"
        r = load(f"{R}/raw/render_{name}.png")
        x0, y0, s = page_model(r)
        pc = mask(r, C[t]["pc"], 4)
        prim = mask(r, C[t]["primary"], 14)
        pc[:372] = False
        pc[2280:] = False
        print(f"  -- {name}  tile origin ({x0},{y0}) px, fit scale {s:.4f} px/pt ({s / PX:.4f} dp/pt), theme {t}")
        for field in ("full_name", "country"):
            left, top, right, bottom = user_to_surface(RECTS[field], s)
            true_w = (right - left) / PX
            bug_w = abs(top - left) / PX                       # the pre-repair |screenY − screenX| width
            hgt = (bottom - top) / PX
            sb = bbox(pc, int(x0 + left) - 8, int(y0 + top) - 8,
                      int(x0 + left) + int(true_w * PX) + 30, int(y0 + bottom) + 9)
            if sb is None:
                verdict(False, "BOX", f"{name}/{field}", "no primaryContainer fill at the widget position")
                continue
            ymid = (sb[1] + sb[3]) // 2                        # stroke outer bounds on all four sides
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
            outer = (xl, yt, xr, yb)
            w_meas = (outer[2] - outer[0]) / PX
            h_meas = (outer[3] - outer[1]) / PX
            print(f"     {field:<10} widget {RECTS[field]} pt → expected box {true_w:.1f}×{hgt:.1f} dp at "
                  f"x {left / PX:.1f} y {top / PX:.1f}; RENDERED (outer stroke) "
                  f"x {outer[0] / PX:.1f}–{outer[2] / PX:.1f} y {outer[1] / PX:.1f}–{outer[3] / PX:.1f} = {w_meas:.1f}×{h_meas:.1f} dp"
                  f"  (pre-repair buggy width here: {max(bug_w, 8):.1f} dp)")
            verdict(abs(w_meas - true_w) <= TOL, "BOX", f"{name}/{field} width",
                    f"expected {true_w:.1f} dp, render {w_meas:.1f} dp")
            verdict(abs(h_meas - hgt) <= TOL, "BOX", f"{name}/{field} height",
                    f"expected {hgt:.1f} dp, render {h_meas:.1f} dp")
            tb = ink_bbox(r, t, outer)
            if tb is None:
                verdict(False, "INK", f"{name}/{field} value drawn", "no glyph pixels in the box")
                continue
            ink_w = (tb[2] - tb[0]) / PX
            ink_h = (tb[3] - tb[1]) / PX
            inner_l, inner_r = outer[0] / PX + 2 + 4, outer[2] / PX - 2 - 4     # stroke 2 dp + padding 4 dp
            inset = (tb[0] / PX) - (outer[0] / PX)
            margin = inner_r - (tb[2] / PX)
            value, floor = per_field[field]
            exp_ink = hgt * 13 / 34                             # the master cap ink/box ratio at our box height
            fill_h = h_meas - 4                                # inner fill (between the two 2 dp strokes)
            print(f"     {'':<10}   ink '{value}' x {tb[0] / PX:.1f}–{tb[2] / PX:.1f} (w {ink_w:.1f} dp, h {ink_h:.1f} dp, "
                  f"inset {inset:.1f} dp, inner right margin {margin:.1f} dp; master-ratio cap ink ≈ {exp_ink:.1f} dp, "
                  f"cap+descender ≈ {exp_ink * 0.921 / 0.711:.1f} dp, inner fill {fill_h:.1f} dp)")
            verdict(margin >= 0.5, "INK", f"{name}/{field} fits the box",
                    f"ink right {tb[2] / PX:.1f} ≤ inner right {inner_r:.1f} dp (margin {margin:.1f} dp)")
            verdict(ink_w >= floor, "INK", f"{name}/{field} untruncated",
                    f"'{value}' ink {ink_w:.1f} dp ≥ full-string floor {floor:.1f} dp")
            # The ACC#5 criticism was glyphs filling the 8.7 dp fill edge-to-edge (7.3–7.7 dp
            # ink at 14 sp); the master idiom clears the strokes — ≥0.5 dp average per side here.
            verdict(ink_h <= fill_h - 1.0, "INK", f"{name}/{field} clears the strokes",
                    f"ink {ink_h:.1f} dp ≤ inner fill {fill_h:.1f} − 1.0 dp clearance")


def details():
    print("== detail crops (2x the widget band: both value boxes)")
    for src, out in (("S02_light_after_done", "detail_R1_light_value_boxes.png"),
                     ("S02_dark_cold_restore", "detail_R1_dark_value_boxes.png"),
                     ("S02_light_fresh_open", "detail_R1_light_fresh_open.png")):
        img = Image.open(f"{R}/raw/render_{src}.png")
        crop = img.crop((300, 190, 900, 540)).resize((1200, 700), Image.LANCZOS)
        crop.save(f"{R}/{out}")
        print(f"  {out} ← render_{src}.png crop (300,190)-(900,540) x2")


if __name__ == "__main__":
    with open(f"{R}/measurements_r3.txt", "w") as f, contextlib.redirect_stdout(f):
        r1()
        details()
        print()
        print(f"RESULT: {len(FAILS)} FAIL" + (f" — {FAILS}" if FAILS else
              " — all R1' witnesses PASS (box spans the widget, value untruncated, master ink ratio)"))
    sys.stdout.write(open(f"{R}/measurements_r3.txt").read())
