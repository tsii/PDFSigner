#!/usr/bin/env python3
"""C4 board measurement: s4_01_dark.png vs S02_fullwidth_dark.svg ledger (412x916 dp @ density 3)."""
import sys, hashlib
import numpy as np
from PIL import Image

frame = sys.argv[1] if len(sys.argv) > 1 else "reports/t14fr17/e2e/s4_01_dark.png"
im = Image.open(frame).convert("RGBA")
a = np.asarray(im).astype(int)
H, W = a.shape[:2]
print(f"frame {frame} {W}x{H} sha256={hashlib.sha256(open(frame,'rb').read()).hexdigest()[:16]}")
D = 3.0
rgb = a[..., :3]
opq = a[..., 3].min()
print("alpha min/max:", a[...,3].min(), a[...,3].max())

def dp(v): return round(v / D, 1)

def rows_profile(x_px, y0, y1):
    prev = None; start = y0
    out = []
    for y in range(y0, y1):
        c = tuple(rgb[y, x_px])
        if c != prev:
            if prev is not None: out.append((start, y-1, prev))
            prev = c; start = y
    out.append((start, y1-1, prev))
    return out

print("\n== column profiles (px rows -> dp) ==")
for x in (10, 618, 1100):
    print(f"-- x={x}px ({dp(x)} dp)")
    for s, e, c in rows_profile(x, 0, H):
        if e - s >= 2:
            print(f"   rows {s:4d}-{e:4d} ({dp(s):6.1f}-{dp(e+1):6.1f} dp) h={e-s+1:4d} rgb={c}")

# dock top outline #49454F (73,69,79)
print("\n== dock top outline rows (#49454F = 73,69,79) ==")
for y in range(1900, 2400):
    row = rgb[y]
    m = np.all(np.abs(row - np.array([73, 69, 79])) <= 3, axis=1).sum()
    if m > 300: print("   candidate row", y, dp(y), "count", m)

# arrow ink: exactly #E6E0E9
target = np.array([230, 224, 233])
exact = np.all(rgb == target, axis=2)
ys, xs = np.nonzero(exact)
print("\n== exact #E6E0E9 px: total", exact.sum(), " y-range px", ys.min(), ys.max(), f"({dp(ys.min())}-{dp(ys.max()+1)} dp)")
# restrict to dock region (below page window: use y >= 2050 px = 683 dp)
dock = exact.copy(); dock[:2050, :] = False
ys, xs = np.nonzero(dock)
print("   dock-region (>=2050px) exact #E6E0E9 px:", dock.sum(), " y px", ys.min(), ys.max(), " x px", xs.min(), xs.max())
# split left/right arrow by x < 618
for name, sel in (("prev", xs < 618), ("next", xs >= 618)):
    if sel.any():
        print(f"   {name}: exact-ink px={sel.sum()} bbox px x {xs[sel].min()}-{xs[sel].max()} y {ys[sel].min()}-{ys[sel].max()} -> dp x {dp(xs[sel].min())}-{dp(xs[sel].max()+1)} y {dp(ys[sel].min())}-{dp(ys[sel].max()+1)}")
# any light ink (>= 150 in all channels) in dock rows to find all glyph bboxes incl. AA
light = np.all(rgb >= 140, axis=2)
light[:2050, :] = False
# label connected components by column bands
from collections import OrderedDict
cols = np.nonzero(light.any(axis=0))[0]
bands = []
s = cols[0]; p = cols[0]
for c in cols[1:]:
    if c - p > 30:
        bands.append((s, p)); s = c
    p = c
bands.append((s, p))
print("\n== light-ink column bands in dock region (>=140 all channels), per band y-extent ==")
for s, e in bands:
    sub = light[:, s:e+1]
    yy = np.nonzero(sub.any(axis=1))[0]
    print(f"   x {s}-{e} dp {dp(s)}-{dp(e+1)} | y {yy.min()}-{yy.max()} dp {dp(yy.min())}-{dp(yy.max()+1)} px={sub.sum()}")

# pure-black scan in the arrow regions: ledger boxes and measured boxes
def box(name, x0, y0, x1, y1):
    sub = rgb[y0:y1, x0:x1]
    black = np.all(sub < 20, axis=2).sum()
    uniq, cnt = np.unique(sub.reshape(-1, 3), axis=0, return_counts=True)
    order = np.argsort(-cnt)[:6]
    print(f"   {name}: px={sub.shape[0]*sub.shape[1]} pure-black(<20)={black} top colours=" + ", ".join(f"#{u[0]:02X}{u[1]:02X}{u[2]:02X}x{c}" for u, c in zip(uniq[order], cnt[order])))
print("\n== ledger boxes (master geometry y 742-754 dp) ==")
box("prev 81-105 x 2226-2262", 81, 2226, 106, 2263)
box("next 255-279 x 2226-2262", 255, 2226, 280, 2263)
print("== measured boxes (frame glyph y 718-729 dp) ==")
box("prev 81-105 x 2154-2190", 81, 2154, 106, 2190)
box("next 255-279 x 2154-2190", 255, 2154, 280, 2190)
print("== arrow touch targets (xml nodes (20,712)-(44,736)/(76,712)-(100,736) dp) ==")
box("prev TT 60-132 x 2136-2208", 60, 2136, 133, 2209)
box("next TT 228-300 x 2136-2208", 228, 2136, 301, 2209)

# contrast
def lum(c):
    r, g, b = [v / 255 for v in c]
    f = lambda v: v / 12.92 if v <= 0.03928 else ((v + 0.055) / 1.055) ** 2.4
    return 0.2126 * f(r) + 0.7152 * f(g) + 0.0722 * f(b)
ink = (230, 224, 233)
for nm, bg in (("dock #1D1B20", (29, 27, 32)),):
    l1, l2 = lum(ink), lum(bg)
    print(f"\ncontrast ink #E6E0E9 on {nm}: {(max(l1,l2)+0.05)/(min(l1,l2)+0.05):.2f}:1")

# bottom region: rows 2600-2748 summary
print("\n== bottom region rows 2600-2748 (866.7-916 dp): dominant colour per 6-row band ==")
for y0 in range(2600, H, 6):
    band = rgb[y0:y0+6].reshape(-1, 3)
    uniq, cnt = np.unique(band, axis=0, return_counts=True)
    u = uniq[np.argmax(cnt)]
    print(f"   rows {y0:4d}-{min(y0+5,H-1):4d} ({dp(y0):6.1f} dp) dominant #{u[0]:02X}{u[1]:02X}{u[2]:02X} ({tuple(u)}) x{cnt.max()}  distinct={len(uniq)}")
