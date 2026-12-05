#!/usr/bin/env python3
"""R3 FINAL BOARD — two-token unmixing classification of the 512 / 48 / 144 px icons (independent of selfcheck.py).

Every pixel is explained as a pure token or a blend of two approved tokens (bg #0B5563, paper #FFFFFF,
ink #102A43, accent #E65100); the residual distance says whether a pixel is something else (3-way blend).
IC-5 / PC-1: an ink pixel that touches the teal background shows up as an ink+bg blend; count must be 0.
Writes reports/r3_final_board/board_icon_unmix.json.
"""
from __future__ import annotations

import json
from itertools import combinations
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage

REPO = Path(__file__).resolve().parents[2]
ART = REPO / "docs/fdroid/concepts/r3/direction_a_r2"
OUT = REPO / "reports/r3_final_board"
TOK = {"bg": (0x0B, 0x55, 0x63), "paper": (0xFF, 0xFF, 0xFF), "ink": (0x10, 0x2A, 0x43), "accent": (0xE6, 0x51, 0x00)}
NAMES = list(TOK); T = np.array([TOK[k] for k in NAMES], dtype=float)
PAIRS = list(combinations(range(4), 2))
res: dict = {}


def analyse(path: Path, label: str):
    a = np.asarray(Image.open(path).convert("RGB"))
    h, w, _ = a.shape
    p = a.reshape(-1, 3).astype(float)
    best_d = np.full(h * w, 1e9); best_t = np.zeros(h * w); pair_i = np.full(h * w, -1); pair_j = np.full(h * w, -1)
    for i, j in PAIRS:
        d = T[j] - T[i]
        t = np.clip(((p - T[i]) @ d) / (d @ d), 0, 1)
        proj = T[i] + t[:, None] * d
        dist = np.abs(p - proj).sum(axis=1)
        m = dist < best_d
        best_d[m] = dist[m]; best_t[m] = t[m]; pair_i[m] = i; pair_j[m] = j
    t = best_t.reshape(h, w); dist = best_d.reshape(h, w)
    pi = pair_i.reshape(h, w); pj = pair_j.reshape(h, w)
    other = dist > 14
    dom = np.where(t < 0.5, pi, pj)  # dominant token
    dom[other] = -1
    out = {"size": [w, h], "other_px": int(other.sum()), "max_residual_dist": round(float(dist.max()), 1),
           "dominant_px": {k: int((dom == i).sum()) for i, k in enumerate(NAMES)}}
    comp = {}
    for i, k in enumerate(NAMES):
        lab, n = ndimage.label(dom == i, structure=np.ones((3, 3)))
        sizes = np.bincount(lab.ravel())[1:]
        comp[k] = {"components_ge_4px": int((sizes >= 4).sum()), "components_total": int(n), "largest": int(sizes.max()) if n else 0}
    out["components_8conn"] = comp
    # blends with the background: ink+bg, accent+bg (any t): these exist only if ink/accent touches teal
    def pair_mask(i, j):
        return (pi == i) & (pj == j)
    ib = pair_mask(0, NAMES.index("ink")) & ~other & (t > 0.02) & (t < 0.98)
    ab = pair_mask(0, NAMES.index("accent")) & ~other & (t > 0.02) & (t < 0.98)
    pb = pair_mask(0, NAMES.index("paper")) & ~other & (t > 0.02) & (t < 0.98)
    out["blend_px_with_bg"] = {"paper_bg": int(pb.sum()), "ink_bg": int(ib.sum()), "accent_bg": int(ab.sum()),
                               "ink_bg_dominant_ink": int((ib & (t > 0.5)).sum()), "accent_bg_dominant_accent": int((ab & (t > 0.5)).sum())}
    # 4-neighbour adjacency of ink/accent-dominant pixels to bg-dominant pixels, considering only blends explained w/o ink/accent
    ink = dom == NAMES.index("ink"); acc = dom == NAMES.index("accent"); bgm = dom == 0
    er = ndimage.binary_dilation(ink, structure=np.array([[0, 1, 0], [1, 1, 1], [0, 1, 0]]))
    er2 = ndimage.binary_dilation(acc, structure=np.array([[0, 1, 0], [1, 1, 1], [0, 1, 0]]))
    out["ink_dominant_px_4adjacent_to_bg_dominant_px"] = int((er & bgm).sum())
    out["accent_dominant_px_4adjacent_to_bg_dominant_px"] = int((er2 & bgm).sum())
    # geometric: sheet silhouette = filled non-bg region; ink/accent outside it
    nonbg = np.abs(a.astype(float) - T[0]).sum(axis=2) > 40
    sheet = ndimage.binary_fill_holes(nonbg)
    # keep only the largest filled component (the sheet); the pen is inside the sheet so the silhouette is one blob
    lab, n = ndimage.label(sheet)
    if n:
        sizes = np.bincount(lab.ravel())[1:]; sheet = lab == (1 + int(sizes.argmax()))
    out["ink_or_accent_dominant_px_outside_sheet_silhouette"] = int(((ink | acc) & ~sheet).sum())
    out["sheet_silhouette_px"] = int(sheet.sum())
    if w == 512:
        yy, xx = np.mgrid[0:512, 0:512]; rr = np.hypot(xx - 255.5, yy - 255.5)
        out["ink_max_r"] = round(float(rr[ink].max()), 1); out["accent_max_r"] = round(float(rr[acc].max()), 1)
        ys, xs = np.nonzero(sheet)
        out["sheet_bbox"] = [int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1]
        out["sheet_margins_to_visible_square_85_427"] = [int(xs.min() - 85), int(427 - xs.max() - 1), int(ys.min() - 85), int(427 - ys.max() - 1)]
    res[label] = out


analyse(ART / "icon.png", "icon_512")
analyse(ART / "icon_144.png", "icon_144")
analyse(ART / "icon_48.png", "icon_48")
(OUT / "board_icon_unmix.json").write_text(json.dumps(res, indent=1))
print(json.dumps(res, indent=1))
