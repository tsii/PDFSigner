#!/usr/bin/env python3
"""ACC #6 regression spot-check (light, one pass): fresh renders of S01/S03/S04/S04b/S05/S06/S07 (and S02 fresh open)
vs the ACC #5 raw frames of the SAME states on the SAME AVD/environment. The ACC3-R3 micro-repair touches only S02's
committed-value boxes, so every other screen must be pixel-stable.

Diff = pixels with any channel |delta| > 16; status bar (top 130 px: clock/icons) always excluded. Differences are
then classified: (a) nav-mode band y >= 2604 (48 dp 3-button inset vs 24 dp gesture) for the pairs ACC #5 captured under 3-button navigation (48 dp inset
vs our gesture nav 24 dp); (b) the repaired value boxes themselves where the page shows (S02/S04b/S06); (c) the
focused field's caret blink state (S05, carried P3 R5); (d) my own signature strokes on S04b. The RESIDUAL must be 0.
NB: renders_acc5/raw/render_S01_light_gnav.png is NOT an S01 (it shows a restored form.pdf = S02 with the pre-repair
clipped boxes); the valid S01 partner is the 3-button frame captured right after pm clear + launcher start.
"""
import numpy as np
from PIL import Image

A5 = "/home/dev/PDFSigner/wt/wiring/reports/reviews/renders_acc5/raw/render_"
A6 = "/home/dev/PDFSigner/wt/wiring/reports/reviews/renders_acc6_s02/raw/render_"
PAIRS = [  # (screen, acc5 frame, acc6 frame, acc5 frame was 3-button nav)
    ("S01", "S01_light", "S01_light", True),
    ("S03", "S03_light_gnav", "S03_light", False),
    ("S04", "S04_light_empty", "S04_light_empty", True),
    ("S04b", "S04b_light", "S04b_light", True),
    ("S05", "S05_light_ime_open_gnav", "S05_light", False),
    ("S06", "S06_light_typed_ime", "S06_light", True),
    ("S07", "S07_light", "S07_light", True),
    ("S02", "S02_light_fresh_open_gnav", "S02_light_fresh_open", False),
]
BOXES = [(451, 625, 862, 663), (451, 900, 725, 938)]   # the two committed-value boxes (measured, px)
SHOWS_PAGE = {"S02", "S04b", "S06"}


def load(p):
    return np.asarray(Image.open(p).convert("RGB")).astype(int)


def rect_mask(shape, x0, y0, x1, y1):
    m = np.zeros(shape[:2], bool)
    m[max(y0, 0):y1, max(x0, 0):x1] = True
    return m


rows, fails = [], []
for name, f5, f6, three_btn in PAIRS:
    a, b = load(A5 + f5 + ".png"), load(A6 + f6 + ".png")
    if a.shape != b.shape:
        rows.append(f"{name:<5} SHAPE MISMATCH {a.shape} vs {b.shape}"); fails.append(name); continue
    d = (np.abs(a - b) > 16).any(2)
    d[:130] = False
    total = int(d.sum())
    regions = []
    if three_btn:
        regions.append(("nav-mode band y>=2604 (48 dp 3-button inset)", d & rect_mask(d.shape, 0, 2604, 1236, 2748)))
    if name in SHOWS_PAGE:
        regions.append(("the repaired value boxes", d & (rect_mask(d.shape, 447, 621, 866, 667) | rect_mask(d.shape, 447, 896, 729, 942))))
    if name == "S04b":
        regions.append(("own signature strokes + the placement frame sized by them", d & rect_mask(d.shape, 436, 940, 900, 1140)))
    if name == "S05":
        regions.append(("caret blink state", d & rect_mask(d.shape, 100, 900, 124, 1000)))
    covered = np.zeros_like(d)
    parts = []
    for label, m in regions:
        covered |= m
        c = int(m.sum())
        if c:
            parts.append(f"{label}={c}")
    resid = d & ~covered
    n = int(resid.sum())
    desc = f"{total} px differ" + ("; explained: " + ", ".join(parts) if parts else "") + f"; RESIDUAL {n} px"
    if n:
        ys, xs = np.where(resid)
        desc += f" at bbox ({int(xs.min())},{int(ys.min())},{int(xs.max()) + 1},{int(ys.max()) + 1})"
    rows.append(f"{name:<5} vs {f5:<24}{' [3-button]' if three_btn else '':<11} {desc}")
    if n:
        fails.append(name)
print("\n".join(rows))
print("\nREGRESSION: " + ("PASS — every compared screen is pixel-stable vs ACC #5 outside the explained regions"
                          if not fails else "UNEXPLAINED DIFFERENCES in " + ", ".join(fails)))
