#!/usr/bin/env python3
"""Compare dock position (top outline row) + bottom inset across frames: is the y-row delta device-inset driven?"""
import sys, glob, os, hashlib
import numpy as np
from PIL import Image
files = sys.argv[1:]
for f in files:
    try:
        a = np.asarray(Image.open(f).convert("RGB")).astype(int)
    except Exception as e:
        print(f, "ERR", e); continue
    H, W = a.shape[:2]
    out = []
    # full-width outline rows #49454F (73,69,79) or light master outline #79747E (121,116,126)
    for name, col in (("dark#49454F", (73, 69, 79)), ("light#79747E", (121, 116, 126))):
        rows = [y for y in range(1500, H) if np.all(np.abs(a[y] - np.array(col)) <= 3, axis=1).sum() > 0.9 * W]
        if rows: out.append(f"{name} full-width rows {rows[0]}-{rows[-1]} ({rows[0]/3:.1f}-{(rows[-1]+1)/3:.1f} dp)")
    # dock fill extents: #1D1B20 (dark) / #F7F2FA (light) at x=10
    for name, col in (("dock#1D1B20", (29, 27, 32)), ("dock#F7F2FA", (247, 242, 250))):
        colm = np.all(a[:, 10] - np.array(col) <= 2, axis=1) & np.all(a[:, 10] - np.array(col) >= -2, axis=1)
        # last contiguous run
        ys = np.nonzero(colm)[0]
        if len(ys):
            # find the last run
            runs = np.split(ys, np.nonzero(np.diff(ys) > 1)[0] + 1)
            r = runs[-1]
            if len(r) > 100: out.append(f"{name} last run {r[0]}-{r[-1]} ({r[0]/3:.1f}-{(r[-1]+1)/3:.1f} dp)")
    # bottom 24dp vs 48dp: dominant colour in last 144 rows and whether light glyph px (nav icons) exist in rows H-144..H-72
    bot = a[H-144:H-72]
    uniq, cnt = np.unique(bot.reshape(-1, 3), axis=0, return_counts=True)
    u = uniq[np.argmax(cnt)]
    light = np.all(bot >= 140, axis=2).sum()
    out.append(f"rows {H-144}-{H-72} ({(H-144)/3:.0f}-{(H-72)/3:.0f} dp) dominant #{u[0]:02X}{u[1]:02X}{u[2]:02X} light-px={light}")
    print(os.path.relpath(f), hashlib.sha256(open(f,'rb').read()).hexdigest()[:12], f"{W}x{H}")
    for o in out: print("   ", o)
