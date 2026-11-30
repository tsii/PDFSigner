#!/usr/bin/env python3
"""ACC T13a geometry check: master raster (rsvg, Roboto) vs :ui-preview software render (1236x2748 = 3 px/dp).
Prints measured dp values side by side; tolerance for pass is +/-2 dp (anti-aliasing, font raster).
Usage: measure_acc.py <master_dir> <render_dir>   (files master_<S>_<theme>.png / render_<S>_<theme>.png)"""
import sys
import numpy as np
from PIL import Image

PX = 3  # 480 dpi
M_DIR, R_DIR = sys.argv[1], sys.argv[2]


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


def dark_ink(img, x0, y0, x1, y1):
    """Pixels clearly darker than the page fill (ink), inside a region."""
    full = np.zeros(img.shape[:2], bool)
    full[y0:y1, x0:x1] = img[y0:y1, x0:x1].sum(axis=2) < 600 if img[1296, 900].sum() > 600 else img[y0:y1, x0:x1].sum(axis=2) > 330
    return full


def dp(b):
    return "none" if b is None else f"x{b[0]/PX:.0f}-{b[2]/PX:.0f} y{b[1]/PX:.0f}-{b[3]/PX:.0f} ({(b[2]-b[0])/PX:.0f}x{(b[3]-b[1])/PX:.0f})"


def rows_with_colour(img, rgb, x, y0=0, y1=None, tol=3):
    """Vertical extent (dp) of the colour run(s) at column x (px)."""
    y1 = img.shape[0] if y1 is None else y1
    col = mask(img, rgb, tol)[y1 and slice(y0, y1), x]
    ys = np.nonzero(col)[0]
    if len(ys) == 0:
        return "none"
    # split into runs
    runs, s = [], ys[0]
    for a, b in zip(ys, ys[1:]):
        if b != a + 1:
            runs.append((s, a + 1)); s = b
    runs.append((s, ys[-1] + 1))
    return " ".join(f"{a+y0/PX*PX/PX+ y0/PX:.0f}-{(b+y0)/PX:.0f}" for a, b in runs) if False else \
        " ".join(f"{(a+y0)/PX:.0f}-{(b+y0)/PX:.0f}" for a, b in runs)


def corner_radius(img, rgb, x0, y0, max_r=60):
    """Estimate the top-left corner radius (dp) of a filled rounded rect whose bbox starts at (x0,y0) px."""
    m = mask(img, rgb, 4)
    r_px = 0
    for dy in range(0, max_r * PX):
        row = m[y0 + dy]
        xs = np.nonzero(row[x0:x0 + max_r * PX + 4])[0]
        if len(xs) == 0:
            return None
        # for a circle radius r: x(d) = r - sqrt(r^2 - (r-d)^2)  -> solve r from the top row offset
        if dy == 1:
            off = xs.min()
            # off = r - sqrt(r^2-(r-1)^2) = r - sqrt(2r-1); iterate
            for r in range(1, max_r * PX + 1):
                if r - ((max(r * r - (r - 1) ** 2, 0)) ** 0.5) >= off:
                    r_px = r
                    break
            return r_px / PX
    return r_px / PX


THEME = {
    "light": dict(surface=(254, 247, 255), bar=(247, 242, 250), onSurface=(29, 27, 32), onSurfaceVariant=(73, 69, 79),
                  primary=(103, 80, 164), primaryContainer=(234, 221, 255), highest=(230, 224, 233), outline=(121, 116, 126),
                  outlineVariant=(202, 196, 208), page=(255, 255, 255), high=(236, 230, 240)),
    "dark": dict(surface=(20, 18, 24), bar=(29, 27, 32), onSurface=(230, 224, 233), onSurfaceVariant=(202, 196, 208),
                 primary=(208, 188, 255), primaryContainer=(79, 55, 139), highest=(55, 52, 62), outline=(147, 143, 153),
                 outlineVariant=(73, 69, 79), page=(43, 41, 48), high=(43, 41, 48)),
}
INK = {"light": (29, 27, 32), "dark": (230, 224, 233)}


def pair(s, t, fn):
    m = load(f"{M_DIR}/master_{s}_{t}.png"); r = load(f"{R_DIR}/render_{s}_{t}.png")
    c = THEME[t]
    for name, f in fn:
        print(f"  {name:<34} master {f(m, c):<48} render {f(r, c)}")


def main():
    for t in ("light", "dark"):
        c = THEME[t]
        print(f"== S02 {t}")
        pair("S02", t, [
            ("app bar rows @x2dp", lambda i, c: rows_with_colour(i, c["bar"], 6, 0, 400)),
            ("band rows @x2dp (bar colour)", lambda i, c: rows_with_colour(i, c["bar"], 6, 264, 420)),
            ("bottom bar rows @x2dp", lambda i, c: rows_with_colour(i, c["bar"], 6, 1800, 2748)),
            ("gesture inset rows @x2dp (surface)", lambda i, c: rows_with_colour(i, c["surface"], 6, 2600, 2748)),
            ("page frame (page colour)", lambda i, c: dp(bbox(mask(i, c["page"]), 0, 372, 1236, 1900))),
            ("back glyph ink", lambda i, c: dp(bbox(mask(i, c["onSurface"], 40), 24, 72, 168, 264))),
            ("title ink", lambda i, c: dp(bbox(mask(i, c["onSurface"], 40), 168, 72, 900, 264))),
            ("share glyph ink", lambda i, c: dp(bbox(mask(i, c["onSurface"], 40), 912, 72, 1056, 264))),
            ("overflow glyph ink", lambda i, c: dp(bbox(mask(i, c["onSurface"], 40), 1068, 72, 1212, 264))),
            ("band text ink", lambda i, c: dp(bbox(mask(i, c["onSurfaceVariant"], 40), 0, 264, 1236, 372))),
            ("prev pager glyph ink", lambda i, c: dp(bbox(mask(i, c["onSurface"], 40), 72, 1956, 216, 2100))),
            ("next pager glyph ink", lambda i, c: dp(bbox(mask(i, c["onSurface"], 40), 1020, 1956, 1164, 2100))),
            ("slider active track (primary)", lambda i, c: dp(bbox(mask(i, c["primary"]), 240, 1956, 1000, 2100))),
            ("slider inactive (highest)", lambda i, c: dp(bbox(mask(i, c["highest"]), 240, 1956, 1000, 2100))),
            ("slider thumb rows (primary @cx)", lambda i, c: rows_with_colour(i, c["primary"], 441, 1940, 2100)),
            ("jump field (outline)", lambda i, c: dp(bbox(mask(i, c["outline"], 10), 560, 2100, 760, 2260))),
            ("Go button (primary)", lambda i, c: dp(bbox(mask(i, c["primary"]), 600, 2100, 1236, 2260))),
            ("Pen pill (primaryContainer)", lambda i, c: dp(bbox(mask(i, c["primaryContainer"]), 0, 2280, 450, 2440))),
            ("Text pill (highest)", lambda i, c: dp(bbox(mask(i, c["highest"]), 440, 2280, 780, 2440))),
            ("Sign pill (highest)", lambda i, c: dp(bbox(mask(i, c["highest"]), 790, 2280, 1140, 2440))),
        ])
        print(f"== S07 {t}")
        pair("S07", t, [
            ("dialog box (high)", lambda i, c: dp(bbox(mask(i, c["high"]), 0, 300, 1236, 2748))),
            ("dialog corner radius", lambda i, c: f"{corner_radius(i, c['high'], 108, 720)} dp"),
            ("radio 1 disc (primary)", lambda i, c: dp(bbox(mask(i, c["primary"]), 150, 840, 240, 900))),
            ("radio 2 ring (outline)", lambda i, c: dp(bbox(mask(i, c["outline"], 10), 150, 1090, 240, 1150))),
            ("filename field (page colour)", lambda i, c: dp(bbox(mask(i, c["page"]), 150, 1280, 1080, 1440))),
            ("edit glyph ink (x>=300dp)", lambda i, c: dp(bbox(dark_ink(i, 900, 1296, 1050, 1430), 900, 1296, 1050, 1430))),
            ("filename text ink", lambda i, c: dp(bbox(mask(i, c["onSurfaceVariant"], 40), 160, 1290, 700, 1430))),
            ("Cancel ring (outline)", lambda i, c: dp(bbox(mask(i, c["outline"], 10), 150, 1490, 620, 1660))),
            ("Cancel fill @centre (page/transparent)", lambda i, c: str(tuple(i[1575, 390]))),
            ("Share button (primary)", lambda i, c: dp(bbox(mask(i, c["primary"]), 620, 1490, 1080, 1660))),
            ("caption ink (variant)", lambda i, c: dp(bbox(mask(i, c["onSurfaceVariant"], 40), 108, 1690, 1128, 1800))),
            ("title ink 'Export'", lambda i, c: dp(bbox(mask(i, c["onSurface"], 40), 150, 840, 500, 900))),
        ])
        sheet_tops = {"S03": 480, "S04": 300, "S04b": 640, "S05": 430, "S06": 640}
        sw = [(0, 0, 0), (29, 78, 216), (220, 38, 38), (4, 120, 87), (124, 58, 237)]
        for s in ("S03", "S04", "S04b", "S05", "S06"):
            m = load(f"{M_DIR}/master_{s}_{t}.png"); r = load(f"{R_DIR}/render_{s}_{t}.png")
            mt = sheet_tops[s] * PX
            # render sheet top: the 28 dp corner arc reaches x=2 dp at y = top + 28 - sqrt(28^2-26^2) = top + 17.6 dp
            col = mask(r, c["bar"])[:, 6]
            ys = np.nonzero(col[:900])[0]
            rt = int(ys[0] - 17.6 * PX) if len(ys) else None
            colm = mask(m, c["bar"])[:, 6]
            ysm = np.nonzero(colm[mt - 20:mt + 200])[0]
            print(f"== {s} {t}")
            print(f"  sheet top (dp, corner arc @x2dp)    master {mt/PX:.0f} (arc row {(ysm[0]+mt-20)/PX if len(ysm) else 'none'}){'':<24} render {rt/PX if rt is not None else 'none'} (arc row {ys[0]/PX if len(ys) else 'none'})")
            def rel(b, top):
                return "none" if b is None else f"x{b[0]/PX:.0f}-{b[2]/PX:.0f} y{(b[1]-top)/PX:.0f}-{(b[3]-top)/PX:.0f}"
            if rt is None:
                continue
            items = []
            if s == "S03":
                for k, rgb in enumerate(sw):
                    items.append((f"swatch {k} d=44 @+114", lambda i, top, rgb=rgb: rel(bbox(mask(i, rgb, 6), 0, top, 1236, top + 700), top)))
                items.append(("slider active+thumb", lambda i, top: rel(bbox(mask(i, c["primary"]), 0, top + 500, 900, top + 600), top)))
                items.append(("velocity stroke ink", lambda i, top: rel(bbox(dark_ink(i, 0, top + 600, 1236, top + 800), 0, top + 600, 1236, top + 800), top)))
            if s in ("S03", "S04", "S04b"):
                items.append(("secondary button ring (outline)", lambda i, top: rel(bbox(mask(i, c["outline"], 10), 0, top + 650, 600, top + 900), top)))
                items.append(("primary button (primary)", lambda i, top: rel(bbox(mask(i, c["primary"]), 600, top + 650, 1236, top + 900), top)))
            if s == "S04":
                items.append(("capture box border (primary)", lambda i, top: rel(bbox(mask(i, c["primary"], 30), 0, top + 150, 1236, top + 560), top)))
            if s == "S05":
                items.append(("Done button (primary)", lambda i, top: rel(bbox(mask(i, c["primary"]), 0, top + 850, 1236, top + 1100), top)))
            if s == "S06":
                items.append(("Done button (primary)", lambda i, top: rel(bbox(mask(i, c["primary"]), 900, top + 300, 1236, top + 480), top)))
            for name, f in items:
                print(f"  {name:<36} master {f(m, mt):<36} render {f(r, rt)}")


main()
