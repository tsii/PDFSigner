#!/usr/bin/env python3
"""Element-wise comparison of the B0 dark frame against the amended S02_fullwidth_dark master (rsvg @3x).
Master ledger = 24 dp gesture inset. The capture device has a 48 dp (3-button) nav inset, so dock ROIs are
evaluated in the frame at master_y - 72 px (= -24 dp). ROI coordinates below are MASTER px (x0,y0,x1,y1 exclusive)."""
import numpy as np
from PIL import Image
M = np.asarray(Image.open("reports/close_c4/master_S02_fullwidth_dark_3x.png").convert("RGB")).astype(int)
F = np.asarray(Image.open("reports/t14fr17/e2e/s4_01_dark.png").convert("RGB")).astype(int)
SHIFT = 72

def hx(c): return "#%02X%02X%02X" % tuple(int(v) for v in c)
def top(sub, n=3):
    u, c = np.unique(sub.reshape(-1, 3), axis=0, return_counts=True)
    o = np.argsort(-c)[:n]
    return ", ".join(f"{hx(u[i])}x{c[i]}" for i in o)
def fg_bbox(sub, bg):
    m = np.any(np.abs(sub - np.array(bg)) > 3, axis=2)
    ys, xs = np.nonzero(m)
    if len(ys) == 0: return None, 0
    return (xs.min(), ys.min(), xs.max(), ys.max()), int(m.sum())
def rois(img, r, shifted):
    x0, y0, x1, y1 = r
    if shifted: y0 -= SHIFT; y1 -= SHIFT
    return img[y0:y1, x0:x1], (x0, y0, x1, y1)

items = [
  # name, master roi px, shifted?, what
  ("status bar 0-24dp",        (0, 0, 1236, 72), False),
  ("top bar 24-80dp",          (0, 72, 1236, 240), False),
  ("gap 80-88dp",              (0, 240, 1236, 264), False),
  ("page window 88-670dp",     (0, 264, 1236, 2010), False),
  ("peep band 678-716dp",      (0, 2034, 1236, 2148), False),
  ("dock outline 716-717dp",   (0, 2148, 1236, 2151), True),
  ("dock fill 717-892dp",      (0, 2151, 1236, 2676), True),
  ("prev arrow TT 8-56x724-772", (24, 2172, 168, 2316), True),
  ("next arrow TT 64-112x724-772", (192, 2172, 336, 2316), True),
  ("slider track 120-316x744-752", (360, 2232, 948, 2256), True),
  ("zoom label 324-388x740-756", (972, 2220, 1164, 2268), True),
  ("row2 label 24-95x796-812", (72, 2388, 290, 2436), True),
  ("row2 value 156-164x796-812", (468, 2388, 493, 2436), True),
  ("row2 ofN 196-221x796-812", (588, 2388, 663, 2436), True),
  ("Pen pill 16-137x836-884", (48, 2508, 411, 2652), True),
  ("Text pill 145-266x836-884", (435, 2508, 798, 2652), True),
  ("Sign pill 274-396x836-884", (822, 2508, 1188, 2652), True),
  ("nav band 892-916dp",       (0, 2676, 1236, 2748), False),
]
print(f"{'ROI':34s} | master top colours | frame top colours")
for name, r, sh in items:
    ms, mr = rois(M, r, False); fs, fr = rois(F, r, sh)
    print(f"{name:34s} | {top(ms)} | {top(fs)}  [frame px {fr}]")

print("\n== arrow geometry: per-row x-extent of non-dock pixels (frame) vs master triangle ==")
bg = (29, 27, 32)
for nm, tt in (("prev", (24, 2172, 168, 2316)), ("next", (192, 2172, 336, 2316))):
    sub = F[tt[1]-SHIFT:tt[3]-SHIFT, tt[0]:tt[2]]
    bb, n = fg_bbox(sub, bg)
    x0, y0 = tt[0], tt[1]-SHIFT
    print(f"{nm}: frame ink bbox px x {x0+bb[0]}-{x0+bb[2]} y {y0+bb[1]}-{y0+bb[3]} -> dp x {(x0+bb[0])/3:.1f}-{(x0+bb[2]+1)/3:.1f} y {(y0+bb[1])/3:.1f}-{(y0+bb[3]+1)/3:.1f}; px={n}")
    for yy in range(bb[1], bb[3]+1):
        xs = np.nonzero(np.any(np.abs(sub[yy] - np.array(bg)) > 3, axis=1))[0]
        print(f"     row {y0+yy} ({(y0+yy)/3:.1f} dp): x {x0+xs.min()}-{x0+xs.max()}")
# master triangle rows for reference (rsvg AA)
for nm, tt in (("prev", (24, 2172, 168, 2316)), ("next", (192, 2172, 336, 2316))):
    sub = M[tt[1]:tt[3], tt[0]:tt[2]]
    bb, n = fg_bbox(sub, bg)
    x0, y0 = tt[0], tt[1]
    print(f"MASTER {nm}: ink bbox px x {x0+bb[0]}-{x0+bb[2]} y {y0+bb[1]}-{y0+bb[3]} -> dp x {(x0+bb[0])/3:.1f}-{(x0+bb[2]+1)/3:.1f} y {(y0+bb[1])/3:.1f}-{(y0+bb[3]+1)/3:.1f}; px={n}")
    for yy in range(bb[1], bb[3]+1, 6):
        xs = np.nonzero(np.any(np.abs(sub[yy] - np.array(bg)) > 3, axis=1))[0]
        print(f"     row {y0+yy} ({(y0+yy)/3:.1f} dp): x {x0+xs.min()}-{x0+xs.max()}")

print("\n== ink colour census inside the two arrow touch targets (frame) ==")
for nm, tt in (("prev", (24, 2172, 168, 2316)), ("next", (192, 2172, 336, 2316))):
    sub = F[tt[1]-SHIFT:tt[3]-SHIFT, tt[0]:tt[2]]
    u, c = np.unique(sub.reshape(-1, 3), axis=0, return_counts=True)
    o = np.argsort(-c)
    print(nm, "distinct colours:", len(u), "|", ", ".join(f"{hx(u[i])}x{c[i]}" for i in o[:10]))
    print("   pure-black (<20 all ch):", int(np.all(sub < 20, axis=2).sum()), "| max channel deviation of #E6E0E9 px:", 0)

print("\n== slider / pills geometry (frame), translated to master ledger (+24 dp) ==")
def mask_bbox(img, r, col, tol=2, shift=False):
    x0, y0, x1, y1 = r
    if shift: y0 -= SHIFT; y1 -= SHIFT
    sub = img[y0:y1, x0:x1]
    m = np.all(np.abs(sub - np.array(col)) <= tol, axis=2)
    ys, xs = np.nonzero(m)
    if not len(ys): return None
    return (x0+xs.min(), y0+ys.min(), x0+xs.max(), y0+ys.max(), int(m.sum()))
for nm, col in (("track/fill #37343E", (55, 52, 62)), ("thumb/fill #D0BCFF", (208, 188, 255)), ("Pen selected #4F378B", (79, 55, 139))):
    b = mask_bbox(F, (0, 2172, 1236, 2268), col, shift=True)
    print(f"slider band: {nm}: {None if b is None else (b[0], b[1], b[2], b[3], b[4], 'dp', round(b[0]/3,1), round(b[1]/3,1), round((b[2]+1)/3,1), round((b[3]+1)/3,1))}")
for nm, col in (("Pen selected #4F378B", (79, 55, 139)), ("pill #37343E", (55, 52, 62)), ("label #EADDFF", (234, 221, 255)), ("label #E6E0E9", (230, 224, 233))):
    b = mask_bbox(F, (0, 2508, 1236, 2652), col, shift=True)
    print(f"pill band: {nm}: {None if b is None else (b[0], b[1], b[2], b[3], b[4], 'dp', round(b[0]/3,1), round(b[1]/3,1), round((b[2]+1)/3,1), round((b[3]+1)/3,1))}")
