#!/usr/bin/env python3
"""R3 FINAL BOARD — independent icon / feature-graphic spot checks (no import of selfcheck.py / measure_r2.py).

Writes reports/r3_final_board/board_icon_checks.json. Read-only on inputs.
Geometry basis (108 dp canvas): safe circle r = 156.4 px, visible square 85..427 px, visible circle r = 170.7 px.
"""
from __future__ import annotations

import hashlib
import json
import re
import subprocess
from pathlib import Path

import cairosvg
import numpy as np
from PIL import Image
from scipy import ndimage

REPO = Path(__file__).resolve().parents[2]
ART = REPO / "docs/fdroid/concepts/r3/direction_a_r2"
OUT = REPO / "reports/r3_final_board"
TOK = {"bg": (0x0B, 0x55, 0x63), "paper": (0xFF, 0xFF, 0xFF), "ink": (0x10, 0x2A, 0x43), "accent": (0xE6, 0x51, 0x00)}
RULE = (0xFF, 0xB3, 0x00)
TXT = {"headline": (0xFF, 0xFF, 0xFF), "line2": (0xDC, 0xE6, 0xEB), "line3": (0xB4, 0xC3, 0xCD)}
R: dict = {}


def lum(c):
    v = [x / 255 for x in c]
    v = [x / 12.92 if x <= 0.03928 else ((x + 0.055) / 1.055) ** 2.4 for x in v]
    return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2]


def cr(a, b):
    la, lb = lum(a), lum(b)
    return round((max(la, lb) + 0.05) / (min(la, lb) + 0.05), 2)


def classify(a: np.ndarray) -> np.ndarray:
    names = list(TOK)
    d = np.stack([np.abs(a.astype(np.int16) - np.array(TOK[k], dtype=np.int16)).sum(axis=2) for k in names], axis=0)
    return np.argmin(d, axis=0)


icon = np.asarray(Image.open(ART / "icon.png").convert("RGB"))
cl = classify(icon)
names = list(TOK)
R["icon"] = {"size": list(Image.open(ART / "icon.png").size), "mode": Image.open(ART / "icon.png").mode}
# IC-1 components (8-connected) per token, >= 4 px
comp = {}
for i, k in enumerate(names):
    lab, n = ndimage.label(cl == i, structure=np.ones((3, 3)))
    sizes = np.bincount(lab.ravel())[1:]
    comp[k] = int((sizes >= 4).sum())
# enclosed background regions: bg components not touching the border
lab, n = ndimage.label(cl == 0)
border = set(np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]]))) - {0}
holes = [int((lab == i).sum()) for i in range(1, n + 1) if i not in border]
comp["enclosed_bg_regions"] = holes
R["IC1_components"] = comp
R["IC1_token_px"] = {k: int((cl == i).sum()) for i, k in enumerate(names)}

# IC-2 SVG
svg = (ART / "icon.svg").read_text()
cmds = re.findall(r"<(path|polyline|line|rect|circle|polygon|clipPath)\b", svg)
pathd = re.search(r'<path[^>]*\bd="([^"]+)"', svg)
R["IC2_svg"] = {"elements": cmds, "path_commands": sorted(set(re.findall(r"[A-Za-z]", pathd.group(1)))) if pathd else None,
                "has_polyline_or_line": ("polyline" in svg) or ("<line" in svg), "stroke_width": re.search(r'stroke-width="([\d.]+)"', svg).group(1) if re.search(r'stroke-width="([\d.]+)"', svg) else None}
ink = cl == names.index("ink"); paper = cl == names.index("paper"); acc = cl == names.index("accent"); bg = cl == 0
ys, xs = np.nonzero(ink)
R["IC2_ink_bbox"] = [int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1]

# IC-3 pen geometry via PCA on accent pixels
ys, xs = np.nonzero(acc)
pts = np.stack([xs, ys], axis=1).astype(float)
c = pts.mean(axis=0); u, s, vt = np.linalg.svd(pts - c, full_matrices=False)
axis = vt[0]; ang = np.degrees(np.arctan2(axis[1], axis[0]))
# rotate the accent mask about its centroid so the pen axis is horizontal (pad first so nothing is cut off)
pad = 600
padded = np.pad(acc.astype(float), pad)
rot = ndimage.rotate(padded, ang, reshape=False, order=0, prefilter=False) > 0.5
cols = np.nonzero(rot.any(axis=0))[0]
widths = rot.sum(axis=0)
R["IC3_pen"] = {"axis_angle_deg": round(float(ang), 1), "length_px": int(cols.max() - cols.min() + 1), "max_width_px": int(widths.max()),
                "width_profile_every_10pct": [int(widths[cols.min() + int((cols.max() - cols.min()) * p)]) for p in np.arange(0.05, 1.0, 0.1)]}
ay, ax = np.nonzero(acc)
R["IC3_pen"]["bbox"] = [int(ax.min()), int(ay.min()), int(ax.max()) + 1, int(ay.max()) + 1]

# IC-4 radii & sheet margins
yy, xx = np.mgrid[0:512, 0:512]
rr = np.hypot(xx - 255.5, yy - 255.5)
R["IC4"] = {"ink_max_r": round(float(rr[ink].max()), 1), "accent_max_r": round(float(rr[acc].max()), 1), "safe_circle_r": 156.4,
            "ink_px_outside_safe_circle": int((ink & (rr > 156.4)).sum()), "accent_px_outside_safe_circle": int((acc & (rr > 156.4)).sum()),
            "ink_px_outside_visible_circle": int((ink & (rr > 170.7)).sum())}
py, px = np.nonzero(paper)
R["IC4"]["sheet_margins_to_visible_square"] = {"left": round(float(px.min() - 85), 1), "right": round(float(427 - px.max() - 1), 1), "top": round(float(py.min() - 85), 1), "bottom": round(float(427 - py.max() - 1), 1)}
# masks: circle r=256 and rounded square (r=52) on 512, and at 48 px
def clipped(size):
    im = Image.fromarray(icon).resize((size, size), Image.Resampling.LANCZOS)
    a = np.asarray(im).astype(int)
    d = np.stack([np.abs(a - np.array(TOK[k])).sum(axis=2) for k in ("ink", "accent")], axis=0)
    fg = d.min(axis=0) < 60   # ink or accent-ish pixels (incl. AA)
    y, x = np.mgrid[0:size, 0:size]
    inside = np.hypot(x - (size - 1) / 2, y - (size - 1) / 2) <= size / 2
    rad = size * 0.2
    dx = np.maximum(np.abs(x - (size - 1) / 2) - (size / 2 - rad), 0); dy = np.maximum(np.abs(y - (size - 1) / 2) - (size / 2 - rad), 0)
    rounded = np.hypot(dx, dy) <= rad
    return {"circle_fg_px_clipped": int((fg & ~inside).sum()), "rounded_fg_px_clipped": int((fg & ~rounded).sum()), "fg_px": int(fg.sum())}
R["PC3_masks"] = {str(s): clipped(s) for s in (48, 96, 144)}

# IC-5 / PC-1 contrast & adjacency
R["IC5_contrast"] = {"paper_bg": cr(TOK["paper"], TOK["bg"]), "ink_paper": cr(TOK["ink"], TOK["paper"]), "accent_paper": cr(TOK["accent"], TOK["paper"]), "ink_bg": cr(TOK["ink"], TOK["bg"]), "ink_accent": cr(TOK["ink"], TOK["accent"])}
def adj(mask, other):
    er = ndimage.binary_dilation(mask, structure=np.array([[0, 1, 0], [1, 1, 1], [0, 1, 0]]))
    return int((er & other & ~mask).sum())
R["PC1"] = {"ink_px_outside_paper": int((ink & ~paper).sum()), "accent_px_outside_paper": int((acc & ~paper).sum()),
            "ink_px_adjacent_to_bg": adj(ink, bg), "accent_px_adjacent_to_bg": adj(acc, bg),
            "ink_margin_to_safe_circle_px": round(156.4 - float(rr[ink].max()), 1), "accent_margin_to_safe_circle_px": round(156.4 - float(rr[acc].max()), 1)}
# at 48 px: ink/accent pixels off the paper (on teal)
i48 = np.asarray(Image.open(ART / "icon_48.png").convert("RGB"))
c48 = classify(i48); n48 = names
ink48 = c48 == n48.index("ink"); acc48 = c48 == n48.index("accent"); paper48 = c48 == n48.index("paper"); bg48 = c48 == 0
R["at48"] = {"bg": int(bg48.sum()), "paper": int(paper48.sum()), "ink": int(ink48.sum()), "accent": int(acc48.sum()),
             "ink_or_accent_px_adjacent_to_bg": adj(ink48 | acc48, bg48), "ink_or_accent_px_outside_paper_dilated1": int(((ink48 | acc48) & ~ndimage.binary_dilation(paper48)).sum())}

# IC-6 tokens in SVG
R["IC6_svg_colours"] = sorted(set(x.upper() for x in re.findall(r"#[0-9A-Fa-f]{6}\b", svg)))

# IC-8 / PC-2: files, LANCZOS, SVG render
files = {}
for f in ("icon.png", "icon_48.png", "icon_144.png", "featureGraphic.png"):
    im = Image.open(ART / f)
    files[f] = {"size": list(im.size), "mode": im.mode, "sha256": hashlib.sha256((ART / f).read_bytes()).hexdigest()}
R["files"] = files
ref = np.asarray(Image.open(ART / "icon.png").convert("RGB")).astype(np.int16)
R["PC2_lanczos"] = {}
for f, s in (("icon_48.png", 48), ("icon_144.png", 144)):
    re_ = np.asarray(Image.open(ART / "icon.png").convert("RGB").resize((s, s), Image.Resampling.LANCZOS)).astype(np.int16)
    got = np.asarray(Image.open(ART / f).convert("RGB")).astype(np.int16)
    R["PC2_lanczos"][f] = {"mad": round(float(np.abs(re_ - got).mean()), 4), "max": int(np.abs(re_ - got).max())}
svg_png = cairosvg.svg2png(url=str(ART / "icon.svg"), output_width=512, output_height=512)
sv = np.asarray(Image.open(__import__("io").BytesIO(svg_png)).convert("RGB")).astype(np.int16)
R["PC2_svg_vs_png"] = {"mad": round(float(np.abs(sv - ref).mean()), 4), "max": int(np.abs(sv - ref).max())}
rsvg_png = subprocess.run(["rsvg-convert", "-w", "512", "-h", "512", str(ART / "icon.svg")], capture_output=True, check=True).stdout
rv = np.asarray(Image.open(__import__("io").BytesIO(rsvg_png)).convert("RGB")).astype(np.int16)
R["PC2_rsvg_vs_png"] = {"mad": round(float(np.abs(rv - ref).mean()), 4), "max": int(np.abs(rv - ref).max())}
def fg_bbox(a):
    m = np.abs(a.astype(np.int16) - np.array(TOK["bg"])).sum(axis=2) > 30
    y, x = np.nonzero(m); return [int(x.min()), int(y.min()), int(x.max()) + 1, int(y.max()) + 1]
R["PC2_fg_bbox"] = {"icon_png": fg_bbox(np.asarray(Image.open(ART / "icon.png").convert("RGB"))), "cairosvg": fg_bbox(sv), "rsvg": fg_bbox(rv)}

# concept.md numbers (PC-2: equal to re-measured values)
cm = (ART / "concept.md").read_text()
R["concept_md_claims_present"] = {k: (k in cm) for k in ("8878b602", "8.7", "145.3", "158.0", "44.0", "40", "180", "cairosvg")}

# ------------------------------------------------------------- feature graphic
fgim = Image.open(ART / "featureGraphic.png").convert("RGB"); fg = np.asarray(fgim)
R["FG1"] = {"size": list(fgim.size), "mode": fgim.mode, "corner_px": fg[0, 0].tolist(), "bg_is_token": bool((fg[0, 0] == np.array(TOK["bg"])).all())}
tile = fg[101:401, 71:371].astype(np.int16)
tref = np.asarray(Image.open(ART / "icon.png").convert("RGB").resize((300, 300), Image.Resampling.LANCZOS)).astype(np.int16)
diff = np.abs(tile - tref).sum(axis=2)
R["FG2_icon_square"] = {"max_abs_diff_excluding_rule_rows_291_303": int(np.delete(diff, slice(291, 304), axis=0).max()), "rows_with_any_diff": [int(r) for r in np.nonzero((diff > 0).any(axis=1))[0][:3]] + ["..."] if (diff > 0).any() else []}
rule = (fg[..., 0] == RULE[0]) & (fg[..., 1] == RULE[1]) & (fg[..., 2] == RULE[2])
ry, rx = np.nonzero(rule)
R["FG2_rule"] = {"bbox": [int(rx.min()), int(ry.min()), int(rx.max()) + 1, int(ry.max()) + 1], "px": int(rule.sum())}
nonbg = np.abs(fg.astype(np.int16) - np.array(TOK["bg"])).sum(axis=2) > 30
outside = nonbg.copy(); outside[101:401, 71:371] = False; outside[392:405, 70:371] = False
text = outside.copy(); text[:, :422] = False
ty, tx = np.nonzero(text)
R["FG2_text"] = {"bbox": [int(tx.min()), int(ty.min()), int(tx.max()) + 1, int(ty.max()) + 1], "right_margin_px": int(1024 - tx.max() - 1), "left_margin_px": int(tx.min())}
other = outside.copy(); other[:, 422:] = False
R["FG2_other_graphics_px_outside_tile_rule_text"] = int(other.sum())
R["FG2_rule_colour_elsewhere"] = int((rule & ~np.zeros_like(rule)).sum() - int(rule[392:405, 70:371].sum()))
for k, c in TXT.items():
    m = (fg[..., 0] == c[0]) & (fg[..., 1] == c[1]) & (fg[..., 2] == c[2])
    m[:, :422] = False
    y, x = np.nonzero(m)
    R.setdefault("FG3_text_lines", {})[k] = {"core_px": int(m.sum()), "bbox": [int(x.min()), int(y.min()), int(x.max()) + 1, int(y.max()) + 1], "contrast_native": cr(c, TOK["bg"])}
# FG-4: after downscale to 1080 px width, the brightest (max-contrast) text pixel per line vs bg
fg1080 = np.asarray(fgim.resize((1080, 527), Image.Resampling.LANCZOS)).astype(int)
def contrast_at(x0, y0, x1, y1):
    sub = fg1080[int(y0 * 527 / 500):int(np.ceil(y1 * 527 / 500)), int(x0 * 1080 / 1024):int(np.ceil(x1 * 1080 / 1024))].reshape(-1, 3).astype(float)
    l = np.array([lum(p) for p in sub])
    return round(float((l.max() + 0.05) / (lum(TOK["bg"]) + 0.05)), 2)
for k in TXT:
    b = R["FG3_text_lines"][k]["bbox"]
    R.setdefault("FG4_contrast_at_1080", {})[k] = contrast_at(*b)
R["FG3_licence_note_present"] = (ART / "DejaVu_LICENSE_note.txt").exists() and "DejaVu" in (ART / "DejaVu_LICENSE_note.txt").read_text()
R["FG5_copy_in_svg_or_gen"] = [s for s in ("PDF Signer", "Fill forms. Sign offline.", "No account. No cloud.") if s in (ART / "gen.py").read_text() or s in (ART / "featureGraphic.png").read_bytes().decode("latin1")]

OUT.mkdir(parents=True, exist_ok=True)
(OUT / "board_icon_checks.json").write_text(json.dumps(R, indent=1))
print(json.dumps(R, indent=1))
