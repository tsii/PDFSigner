#!/usr/bin/env python3
"""Production self-check for the R3 icon set and feature graphic (lanes R3-ICON-FIX, R3-ART2).

Measures a folder holding icon.svg / icon.png / icon_48.png / icon_144.png against IC-1..8 (BOARD_SELECTION.md
§5.1) and PC-1 / PC-2 / PC-3 / PC-5 (BOARD_SELECTION_R2.md §5), with the board's own functions:
board/measure.py and board_r2/measure_r2.py are imported unchanged and their main() is never called, so
nothing is written into board/ or board_r2/. IC-7 (blind 48 px reading) is not measured here.
If the folder also holds featureGraphic.png, FG-1..5 (BOARD_SELECTION.md §5.2) are checked with the board's
pass-1 function (analyse_feature) and the pass-2 1080 px contrast method, plus an exact reproduction of the
banner from icon.png and the generator's declared layout (gen.py FEATURE).

Usage: python3 selfcheck.py [--folder DIR] [--out DIR] [--label NAME] [--no-evidence] [--no-feature]
Output: <out>/measure_<label>.json, evidence PNGs in <out>/<label>/, pass/fail summary on stdout (exit 1 on any fail).
"""
from __future__ import annotations

import argparse
import datetime as dt
import importlib.util
import json
import re
import subprocess
import sys
from pathlib import Path

sys.dont_write_bytecode = True                     # keep board/ and board_r2/ read-only (no __pycache__)

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage as ndi

HERE = Path(__file__).resolve().parent
R3 = HERE.parent                                   # docs/fdroid/concepts/r3
REPO = HERE.parents[4]                             # worktree root


def _load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    mod = importlib.util.module_from_spec(spec)
    sys.modules[name] = mod
    spec.loader.exec_module(mod)
    return mod


m2 = _load("measure_pass2", R3 / "board_r2" / "measure_r2.py")
m1 = m2.m1                                         # pass-1 module, loaded by measure_r2.py (unchanged)
PAPER, INK, ACC, BG = m2.PAPER, m2.INK, m2.ACC, m2.BG
VIS0, VIS1, SAFE_R, VIS_R = m2.VIS0, m2.VIS1, m2.SAFE_R, m2.VIS_R
PENALTY_MARGIN = 4.0                               # PC-1 / A2-6: >= 4 px inside the safe circle
TOKENS = ["#0B5563", "#FFFFFF", "#102A43", "#E65100", "#E65100"]   # bg, sheet, stroke (stroke attr), body, nib (IC-6)
FILES = ("icon.svg", "icon.png", "icon_48.png", "icon_144.png")


def tol(a, c):
    """Board tolerance mask: every channel within 24 of colour c."""
    return np.abs(a - np.array(c)).max(axis=2) <= 24


def exact(a, c):
    return (a == np.array(c)).all(axis=2)


def components_min_area(mask, min_area=4):
    lab, num = ndi.label(mask)
    return int(sum(1 for k in range(1, num + 1) if (lab == k).sum() >= min_area))


def components_ge4_all_colours(png) -> int:
    """IC-1 on an arbitrary render (board definition, measure.py colour_components): connected components >= 4 px
    (4-connectivity) per exact colour, summed over every colour except the background."""
    a = np.asarray(Image.open(png).convert("RGB"))
    cols, counts = np.unique(a.reshape(-1, 3), axis=0, return_counts=True)
    total = 0
    for c, n in zip(cols, counts):
        if n < 4 or m1.hexc(c) == "#0B5563":
            continue
        total += components_min_area((a == c).all(axis=2), 4)
    return total


def adaptive_mask(shape):
    """Board method (board/compose.py adaptive()): central 72/108 of the 512 artwork, mask built at 512 scale."""
    vis = round(512 * 72 / 108)
    off = (512 - vis) // 2
    mask = Image.new("L", (vis, vis), 0)
    dm = ImageDraw.Draw(mask)
    if shape == "circle":
        dm.ellipse((0, 0, vis - 1, vis - 1), fill=255)
    else:
        dm.rounded_rectangle((0, 0, vis - 1, vis - 1), radius=int(vis * 0.27), fill=255)
    full = Image.new("L", (512, 512), 0)
    full.paste(mask, (off, off))
    return np.asarray(full) > 0


def blend_line_distance(a):
    """Max-channel distance of every pixel from the background<->paper blend line (the sheet's anti-aliased edge
    lies on it; ink, accent and their blends do not)."""
    v = np.array(PAPER, dtype=float) - np.array(BG, dtype=float)
    t = ((a - np.array(BG, dtype=float)) * v).sum(axis=2) / (v * v).sum()
    t = np.clip(t, 0.0, 1.0)[..., None]
    return np.abs(a - (np.array(BG, dtype=float) + t * v)).max(axis=2)


def clip_polygon(svg_text):
    """Points of the sheet's clip-path polygon (cand_b: top-right corner cut), or None when the SVG has none."""
    m = re.search(r"<clipPath[^>]*>\s*<path d=\"([^\"]+)\"", svg_text)
    if not m:
        return None
    return [tuple(float(v) for v in p.split(",")) for p in re.findall(r"(-?\d+\.?\d*,-?\d+\.?\d*)", m.group(1))]


def sheet_region_mask(rect, clip=None):
    """Boolean mask of the sheet as the SVG paints it: the rounded rectangle (pixel columns x..x+w-1), intersected
    with the clip-path polygon when the corner is cut."""
    x, y, w, h, rx = rect["x"], rect["y"], rect["w"], rect["h"], rect["rx"]
    m = Image.new("L", (512, 512), 0)
    ImageDraw.Draw(m).rounded_rectangle((x, y, x + w - 1, y + h - 1), radius=rx, fill=255)
    if clip:
        c = Image.new("L", (512, 512), 0)
        ImageDraw.Draw(c).polygon(clip, fill=255)
        m = Image.fromarray(np.asarray(m) & np.asarray(c))
    return np.asarray(m) > 0


def sheet_inside_mask(rect, inset=2.0, clip=None):
    """Sheet region with the `inset` px edge band excluded (PC-1: ink and accent must stay inside this)."""
    m = sheet_region_mask(rect, clip)
    return ndi.binary_erosion(m, iterations=max(1, int(inset))) if inset else m


def arch_profile(ink_mask):
    """Top profile of the stroke (topmost ink row per column): arches = local minima, valleys = local maxima.
    For every arch the notch depths to the neighbouring valleys are reported (board wording: arch height)."""
    cols = np.nonzero(ink_mask.any(axis=0))[0]
    raw = np.array([np.nonzero(ink_mask[:, x])[0].min() for x in cols], dtype=float)
    k = max(1, round(5 * len(cols) / 180))
    top = np.convolve(np.pad(raw, k, mode="edge"), np.ones(2 * k + 1) / (2 * k + 1), mode="valid")
    win = max(6, round(14 * len(cols) / 180))
    tops, valleys = [], []
    for i in range(1, len(cols) - 1):
        if top[i] <= top[i - 1] and top[i] < top[i + 1] and (not tops or cols[i] - tops[-1][0] > win):
            tops.append((cols[i].item(), round(float(top[i]))))
        if top[i] >= top[i - 1] and top[i] > top[i + 1] and (not valleys or cols[i] - valleys[-1][0] > win):
            valleys.append((cols[i].item(), round(float(top[i]))))
    arches = []
    for xa, ya in tops:
        left = [(xv, yv) for xv, yv in valleys if xv < xa]          # nearest valley on each side
        right = [(xv, yv) for xv, yv in valleys if xv > xa]
        hl = (left[-1][1] - ya) if left else None
        hr = (right[0][1] - ya) if right else None
        arches.append({"top_xy": [xa, ya], "notch_depth_left_px": hl, "notch_depth_right_px": hr,
                       "prominence_px": max(v for v in (hl, hr) if v is not None) if (hl is not None or hr is not None) else None})
    prom = [h["prominence_px"] for h in arches if h["prominence_px"] is not None]
    return {"stroke_cols": [int(cols.min()), int(cols.max())], "tops": tops, "valleys": valleys, "arches": arches,
            "leading_arch_prominence_px": prom[0] if prom else None, "tallest_other_arch_prominence_px": max(prom[1:]) if len(prom) > 1 else None,
            "leading_over_tallest_other": round(prom[0] / max(prom[1:]), 2) if len(prom) > 1 and max(prom[1:]) else None}


def palette_map(a48):
    """Pass-2 method: nearest palette colour per pixel, blended pixels excluded from the features."""
    pal = {"bg": BG, "paper": PAPER, "ink": INK, "accent": ACC}
    stack = np.stack([a48 - np.array(v) for v in pal.values()])
    dist = np.sqrt((stack ** 2).sum(axis=3))
    cls = dist.argmin(axis=0)
    blended = np.sort(dist, axis=0)[0] > 40
    names = list(pal.keys())
    feats = []
    for i, n in enumerate(names[1:], start=1):
        mk = (cls == i) & ~blended
        lab, num = ndi.label(mk)
        for k in range(1, num + 1):
            comp = lab == k
            if comp.sum() >= 2:
                b = m1.bbox(comp)
                feats.append({"colour": n, "bbox": b, "w": b[2] - b[0] + 1, "h": b[3] - b[1] + 1, "px": int(comp.sum())})
    pixelmap = ["".join("?" if blended[y, x] else ("." if names[cls[y, x]] == "bg" else names[cls[y, x]][0].upper()) for x in range(48)) for y in range(48)]
    return {"nearest_palette_pixels": {names[i]: int((cls == i).sum()) for i in range(4)}, "blended_pixels": int(blended.sum()),
            "features": sorted(feats, key=lambda f: -f["px"]), "pixelmap": pixelmap}


# ----------------------------------------------------------------------------- feature graphic (FG-1..5)

FG_APPROVED_COPY = ["PDF Signer", "Fill forms. Sign offline.", "No account. No cloud."]


def check_feature_graphic(D: Path, ev: Path, evidence=True):
    """FG-1..5 on <D>/featureGraphic.png.
    Board numbers: m1.analyse_feature (pass 1) and the pass-2 1080 px contrast method (measure_r2.py).
    Exact checks: the banner must equal background + icon.png at 300 px in the pinned square + the pinned accent
    rule + the three declared DejaVu lines (gen.py FEATURE), pixel for pixel; nothing else may be painted."""
    gen = _load("r3_direction_a_r2_gen", D / "gen.py")
    F = gen.FEATURE
    path = D / "featureGraphic.png"
    im = Image.open(path)
    a = np.asarray(im.convert("RGB")).astype(int)
    W, H = F["size"]
    bg = tuple(int(v) for v in a[0, 0])
    b = m1.analyse_feature(path, D / "icon.png", "final")
    res = {"file": path.name, "sha256": m2.sha256(path), "mode": im.mode, "size": list(im.size),
           "chunks": [c["type"] for c in m2.chunk_list(path)], "bg": m1.hexc(bg), "board": b}
    # ---- exact reproduction from icon.png and the declared layout (same order as gen.compose_feature_graphic)
    x, y, s = F["icon_square"]
    rx0, ry0, rx1, ry1 = F["rule"]
    exp_icon = Image.new("RGB", (W, H), gen.BG_RGB)
    exp_icon.paste(Image.open(D / "icon.png").convert("RGB").resize((s, s), Image.LANCZOS), (x, y))
    exp_rule = Image.new("RGB", (W, H), gen.BG_RGB)
    ImageDraw.Draw(exp_rule).rectangle(F["rule"], fill=gen.hex_rgb(F["rule_colour"]))
    exp_text = Image.new("RGB", (W, H), gen.BG_RGB)
    td = ImageDraw.Draw(exp_text)
    for text, fn, size, colour, ty, anchor in F["lines"]:
        gen.draw_text(td, text, fn, size, colour, ty, anchor)
    exp = exp_icon.copy()
    exp.paste(exp_rule, (0, 0), Image.fromarray((np.asarray(exp_rule).astype(int) - np.array(gen.BG_RGB)).max(axis=2) > 0).convert("L"))
    exp.paste(exp_text, (0, 0), Image.fromarray((np.asarray(exp_text).astype(int) - np.array(gen.BG_RGB)).max(axis=2) > 0).convert("L"))
    eia, eta = np.asarray(exp_icon).astype(int), np.asarray(exp_text).astype(int)
    bgc = np.array(gen.BG_RGB)
    sq = np.zeros((H, W), bool); sq[y:y + s, x:x + s] = True
    rl = np.zeros((H, W), bool); rl[ry0:ry1 + 1, rx0:rx1 + 1] = True
    text_px = np.abs(eta - bgc).max(axis=2) > 0
    non_bg = np.abs(a - bgc).max(axis=2) > 0
    rule_rgb = np.array(gen.hex_rgb(F["rule_colour"]))
    d_icon = np.abs(a - eia).max(axis=2)
    res["exact"] = {
        "icon_square": [x, y, x + s - 1, y + s - 1], "icon_source": "icon.png resized to 300 x 300 (LANCZOS)",
        "icon_mad_excluding_rule_rows": round(float(d_icon[sq & ~rl].mean()), 4), "icon_max_excluding_rule_rows": int(d_icon[sq & ~rl].max()),
        "icon_rows_covered_by_rule": int((sq & rl).any(axis=1).sum()),
        "rule_box": list(F["rule"]), "rule_size": [rx1 - rx0 + 1, ry1 - ry0 + 1], "rule_px": int(rl.sum()),
        "rule_all_px_exact_colour": bool((a[rl] == rule_rgb).all()), "rule_colour_px_outside_rule_box": int(((a == rule_rgb).all(axis=2) & ~rl).sum()),
        "text_px": int(text_px.sum()), "text_max_abs_diff_on_text_px": int(np.abs(a - eta).max(axis=2)[text_px].max()),
        "other_graphics_px": int((non_bg & ~sq & ~rl & ~text_px).sum()),
        "full_reproduction_max_abs_diff": int(np.abs(a - np.asarray(exp).astype(int)).max()),
    }
    e = res["exact"]
    # ---- board-style numbers
    tl = b["text_lines"]
    res["text_col_x0"] = min(l["bbox"][0] for l in tl)
    res["right_margin_px"] = b["margins_l_r_t_b"][1]
    f1080 = np.asarray(im.convert("RGB").resize((1080, 527), Image.LANCZOS)).astype(int)
    fbg = tuple(int(v) for v in f1080[0, 0])
    lines1080 = []
    for ln in tl:
        x0, y0, x1, y1 = ln["bbox"]
        sx, sy = 1080 / W, 527 / H
        sub = f1080[int(y0 * sy):int(y1 * sy) + 2, int(x0 * sx):int(x1 * sx) + 2]
        diff = np.abs(sub - np.array(fbg)).max(axis=2) > 8
        core = sub[ndi.binary_erosion(diff)]
        col = tuple(int(v) for v in np.median(core, axis=0)) if core.size else (0, 0, 0)
        lines1080.append({"core_colour_1080": m1.hexc(col), "contrast_vs_bg_after_1080_downscale": round(m1.contrast(col, fbg), 2)})
    res["lines_after_1080_downscale"] = lines1080
    fonts = Path(F["font_dir"])
    res["typography"] = [
        {"text": text, "font_file": str(fonts / fn), "font_sha256": m2.sha256(fonts / fn), "size_px": size,
         "size_dp_at_360dp": round(size / W * 360, 1), "colour": colour, "draw_xy": [F["text_x"], ty], "anchor": anchor,
         "ink_bbox": tl[i]["bbox"] if i < len(tl) else None, "ink_top_y": tl[i]["bbox"][1] if i < len(tl) else None,
         "ink_height_px": tl[i]["height_px"] if i < len(tl) else None,
         "core_colour": tl[i]["core_colour_median"] if i < len(tl) else None,
         "contrast_vs_bg": tl[i]["contrast_vs_bg"] if i < len(tl) else None,
         "contrast_after_1080": lines1080[i]["contrast_vs_bg_after_1080_downscale"] if i < len(lines1080) else None}
        for i, (text, fn, size, colour, ty, anchor) in enumerate(F["lines"])]
    res["rule_contrast_vs_bg"] = b["accent_rule_contrast_vs_bg"]
    sizes = [l["size_px"] for l in res["typography"]]
    crit = {
        "FG-1_file_bg": bool(res["mode"] == "RGB" and res["size"] == [W, H] and res["bg"] == "#0B5563"
                               and set(res["chunks"]) <= {"IHDR", "IDAT", "IEND"}),
        "FG-2_layout": bool(b["icon_square_300_bbox"] == [x, y, x + s - 1, y + s - 1] and e["icon_max_excluding_rule_rows"] == 0
                             and b["accent_rule_bbox"] == [rx0, ry0, rx1, ry1] and e["rule_all_px_exact_colour"]
                             and e["rule_colour_px_outside_rule_box"] == 0 and b["accent_rule_colour"] == "#FFB300"
                             and 422 <= res["text_col_x0"] <= 427 and res["right_margin_px"] >= 78 and e["other_graphics_px"] == 0),
        "FG-3_typography": bool(e["full_reproduction_max_abs_diff"] == 0 and len(tl) == len(F["lines"])
                                 and tl[0]["bbox"][1] == F["lines"][0][4] and sizes[0] == 82 and sizes[1] >= 38 and sizes[2] >= 34
                                 and all(l["core_colour_median"] == t["colour"] for l, t in zip(tl, res["typography"]))
                                 and all(Path(t["font_file"]).exists() for t in res["typography"])),
        "FG-4_contrast_after_1080": bool(all(l["contrast_vs_bg_after_1080_downscale"] >= 4.5 for l in lines1080)),
        "FG-5_copy": [l[0] for l in F["lines"]] == FG_APPROVED_COPY,
    }
    res["criteria"] = crit
    if evidence:
        ov = im.convert("RGB").copy()
        od = ImageDraw.Draw(ov)
        od.rectangle((x, y, x + s - 1, y + s - 1), outline=(255, 255, 255), width=1)
        od.rectangle((rx0 - 1, ry0 - 1, rx1 + 1, ry1 + 1), outline=(255, 255, 255), width=1)
        od.line((F["text_x"], 120, F["text_x"], 420), fill=(255, 255, 255), width=1)
        od.line((W - 1 - 78, 120, W - 1 - 78, 420), fill=(255, 255, 0), width=1)
        od.line((400, F["lines"][0][4], W, F["lines"][0][4]), fill=(255, 0, 255), width=1)
        crop = Image.fromarray(f1080.astype(np.uint8)).crop((440, 150, 1040, 400))          # text column at 1080 px, 1:1
        sheet = Image.new("RGB", (W + 16 + crop.width, H + 24), (30, 32, 36))
        dd = ImageDraw.Draw(sheet)
        sheet.paste(ov, (0, 24)); sheet.paste(crop, (W + 16, 24))
        dd.text((4, 4), "featureGraphic.png native: icon square + rule box (white), text column x=422 (white), "
                             "right-margin limit x=945 (yellow), headline ink top y=164 (magenta)", fill=(255, 255, 255))
        dd.text((W + 20, 4), "text column at 1080 px width, 1:1 (LANCZOS)", fill=(255, 255, 255))
        sheet.save(ev / "featureGraphic_pinned_layout.png")
    return res, crit


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--folder", type=Path, default=HERE)
    ap.add_argument("--out", type=Path, default=REPO / "reports/r3_art2")
    ap.add_argument("--label", default="final")
    ap.add_argument("--no-evidence", action="store_true")
    ap.add_argument("--no-feature", action="store_true", help="skip the feature graphic even if featureGraphic.png exists")
    args = ap.parse_args(argv)
    D, O, lab = args.folder.resolve(), args.out.resolve(), args.label
    ev = O / lab
    ev.mkdir(parents=True, exist_ok=True)
    try:
        rel = str(D.relative_to(REPO))
    except ValueError:
        rel = str(D)

    out = {"generated_utc": dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"), "label": lab, "folder": rel,
           "method": "board/measure.py + board_r2/measure_r2.py imported unchanged (main() not called) + PC checks",
           "inputs_sha256": {n: m2.sha256(D / n) for n in FILES},
           "tools": {"python": sys.version.split()[0], "pillow": Image.__version__, "numpy": np.__version__,
                     "scipy": __import__("scipy").__version__, "cairosvg": __import__("cairosvg").__version__,
                     "rsvg-convert": subprocess.run(["rsvg-convert", "--version"], capture_output=True, text=True, check=False).stdout.strip()}}
    crit = {}

    # ---------------------------------------------------------------- IC-8 files
    out["png_inventory"] = {}
    for n in FILES[1:]:
        im = Image.open(D / n)
        out["png_inventory"][n] = {"mode": im.mode, "size": list(im.size), "chunks": [c["type"] for c in m2.chunk_list(D / n)]}
    inv = out["png_inventory"]
    crit["IC-8_files"] = bool(inv["icon.png"]["mode"] in ("RGB", "P") and inv["icon.png"]["size"] == [512, 512]
                              and inv["icon_48.png"]["size"] == [48, 48] and inv["icon_144.png"]["size"] == [144, 144]
                              and all(set(v["chunks"]) <= {"IHDR", "IDAT", "IEND", "PLTE"} for v in inv.values()))

    # ---------------------------------------------------------------- 512 render: IC-1 / IC-4 / IC-5
    out["icon512"] = m1.analyse_icon(D / "icon.png")
    icon = Image.open(D / "icon.png").convert("RGB")
    a = np.asarray(icon).astype(int)
    ink_x, acc_x, bg_x, pap_x = exact(a, INK), exact(a, ACC), exact(a, BG), exact(a, PAPER)
    ink_t, acc_t = tol(a, INK), tol(a, ACC)
    out["per_colour_radial"] = {n: m2.radial(mask) for n, mask in (("paper", pap_x), ("ink", ink_x), ("accent", acc_x))}
    holes = ndi.binary_fill_holes(~bg_x) & bg_x
    out["enclosed_bg_regions"] = int(ndi.label(holes)[1])
    out["ink_accent_gap_px"] = float(ndi.distance_transform_edt(~acc_t)[ink_t].min().round(1))
    out["ink_adjacent_to_bg_px"] = int((ink_x & ndi.binary_dilation(bg_x)).sum())
    out["accent_adjacent_to_bg_px"] = int((acc_x & ndi.binary_dilation(bg_x)).sum())
    comps = out["icon512"]["colour_components"]
    # measure.py lists every unique colour; an anti-aliased SVG render has many 1-3 px edge blends. The IC-1 count
    # is the number of connected components >= 4 px (measure.py min_area) over all non-background colours.
    by_col = {c["colour"]: c for c in comps}
    out["ic1"] = {"unique_colours": int(out["icon512"]["unique_colours"]),
                  "components_ge_4px_total": int(sum(c["components"] for c in comps)),
                  "token_components": {k: by_col[k]["components"] for k in ("#FFFFFF", "#102A43", "#E65100")},
                  "largest_component_of_non_token_colours_px": max([max(c["component_areas_px"][:1] or [0]) for k, c in by_col.items()
                                                                    if k not in ("#FFFFFF", "#102A43", "#E65100")] or [0])}
    i1 = out["ic1"]
    crit["IC-1_shapes<=3"] = bool(i1["components_ge_4px_total"] == 3 and all(v == 1 for v in i1["token_components"].values())
                                  and out["enclosed_bg_regions"] == 0)

    # ---------------------------------------------------------------- geometry from the SVG (IC-2 / IC-3 / IC-4)
    svg_text = (D / "icon.svg").read_text()
    g = out["svg_geometry"] = m2.svg_geometry(svg_text)

    # ---------------------------------------------------------------- PC-1: no ink or accent outside the paper
    foreign_d = blend_line_distance(a)
    clip = clip_polygon(svg_text)
    paper_region = sheet_region_mask(g["sheet_rect"], clip)        # the sheet as painted, corner cut included
    inside = sheet_inside_mask(g["sheet_rect"], inset=2.0, clip=clip)
    outside = ~inside
    pap_b = m1.bbox(pap_x)
    dist_inside = ndi.distance_transform_edt(paper_region)
    r_ink, r_acc = m2.radial(ink_t)["max_r"], m2.radial(acc_t)["max_r"]
    out["pc1"] = {
        "sheet_clip_polygon": clip,
        "ink_or_accent_px_outside_paper": int(((ink_t | acc_t) & outside).sum()),
        "foreign_colour_px_outside_paper": int(((foreign_d > 3.0) & ~pap_x & outside).sum()),
        "ink_exact_px_outside_paper": int((ink_x & outside).sum()),
        "ink_px_adjacent_to_bg": out["ink_adjacent_to_bg_px"], "accent_px_adjacent_to_bg": out["accent_adjacent_to_bg_px"],
        "ink_exact_px_outside_sheet_rect_no_inset": int((ink_x & ~sheet_inside_mask(g["sheet_rect"], inset=0.0, clip=clip)).sum()),
        "min_distance_to_sheet_edge_px": {"ink": float(dist_inside[ink_t].min().round(1)), "accent": float(dist_inside[acc_t].min().round(1))},
        "max_r_px": {"ink_tolerant": r_ink, "accent_tolerant": r_acc, "ink_exact": out["per_colour_radial"]["ink"]["max_r"],
                     "accent_exact": out["per_colour_radial"]["accent"]["max_r"]},
        "safe_circle_r": round(SAFE_R, 1), "required_max_r_with_4px_margin": round(SAFE_R - PENALTY_MARGIN, 1),
        "margin_to_safe_circle_px": {"ink": round(SAFE_R - r_ink, 1), "accent": round(SAFE_R - r_acc, 1)},
    }
    p1 = out["pc1"]
    crit["PC-1_nothing_off_paper"] = bool(p1["ink_or_accent_px_outside_paper"] == 0 and p1["foreign_colour_px_outside_paper"] == 0
                                          and p1["ink_px_adjacent_to_bg"] == 0 and p1["accent_px_adjacent_to_bg"] == 0
                                          and r_ink <= SAFE_R - PENALTY_MARGIN and r_acc <= SAFE_R - PENALTY_MARGIN)
    crit["A2-6_>=4px_safe_margin"] = crit["PC-1_nothing_off_paper"]

    crit["IC-2_stroke"] = bool(g["cubic_segments"] >= 2 and not g["has_polyline_or_line"] and set(g["other_commands"]) == {"C", "M"}
                               and g["stroke_width"] >= 32)
    crit["IC-3_pen"] = bool(g["pen_body"]["length_px"] >= 150 and g["pen_body"]["width_px"] >= 32)
    sm = g["sheet_margins_to_visible_square"]
    fills = re.findall(r'fill="(#[0-9A-Fa-f]{6})"', svg_text)
    stroke_col = re.search(r'<path [^>]*stroke="(#[0-9A-Fa-f]{6})"', svg_text).group(1)
    out["tokens"] = fills[:2] + [stroke_col] + fills[2:]
    crit["IC-6_tokens"] = out["tokens"] == TOKENS

    # ---------------------------------------------------------------- IC-5 contrast
    out["token_contrasts"] = {"paper_vs_bg": round(m1.contrast(PAPER, BG), 2), "ink_vs_paper": round(m1.contrast(INK, PAPER), 2),
                              "accent_vs_paper": round(m1.contrast(ACC, PAPER), 2), "ink_vs_bg": round(m1.contrast(INK, BG), 2),
                              "ink_vs_accent": round(m1.contrast(INK, ACC), 2)}
    tc = out["token_contrasts"]
    crit["IC-5_contrast"] = bool(tc["paper_vs_bg"] >= 3 and tc["ink_vs_paper"] >= 3 and tc["accent_vs_paper"] >= 3
                                 and out["ink_adjacent_to_bg_px"] == 0 and out["accent_adjacent_to_bg_px"] == 0
                                 and (out["ink_accent_gap_px"] > 0 or tc["ink_vs_accent"] >= 3))

    # ---------------------------------------------------------------- PC-2 / IC-8: the PNG is the SVG render
    renders, out["svg_vs_icon_png"] = {}, {}
    for e in ("cairosvg", "rsvg"):
        renders[e] = m2.render_svg(D / "icon.svg", ev / f"svg_render_{e}_512.png", e)
        out["svg_vs_icon_png"][e] = m2.compare_svg_png(renders[e], icon)
        out["svg_vs_icon_png"][e]["tolerant_bboxes_identical"] = all(out["svg_vs_icon_png"][e][n]["bbox_svg"] == out["svg_vs_icon_png"][e][n]["bbox_png"]
                                                                      for n in ("paper", "ink", "accent"))
    out["svg_engine_tolerance"] = m2.compare_svg_png(renders["cairosvg"], renders["rsvg"])["mad"]
    fgbb = {"icon_png": m1.bbox(~bg_x)}
    for e in ("cairosvg", "rsvg"):
        r = np.asarray(renders[e]).astype(int)
        fgbb[e] = m1.bbox(~exact(r, BG))
        ri, ra = tol(r, INK), tol(r, ACC)
        b = m1.bbox(ri)
        out[f"svg_render_{e}"] = {"stroke_bbox": {"bbox": b, "width": b[2] - b[0] + 1, "height": b[3] - b[1] + 1},
                                  "stroke_radial": m2.radial(ri), "pen_radial": m2.radial(ra),
                                  "accent_components_min_area4": components_min_area(exact(r, ACC))}
    out["fg_bbox"] = fgbb
    out["ic1"]["components_ge_4px_total_rsvg_render"] = components_ge4_all_colours(ev / "svg_render_rsvg_512.png")
    crit["IC-1_shapes<=3"] = bool(crit["IC-1_shapes<=3"] and out["ic1"]["components_ge_4px_total_rsvg_render"] == 3)
    out["fg_bbox_identical"] = len({tuple(v) for v in fgbb.values()}) == 1
    out["downscale_check"] = {n: m1.resample_mad(icon, Image.open(D / n).convert("RGB"),
                                                  [Image.NEAREST, Image.BILINEAR, Image.BICUBIC, Image.LANCZOS, Image.BOX]) for n in ("icon_48.png", "icon_144.png")}
    dc = out["downscale_check"]
    sv = out["svg_vs_icon_png"]
    crit["PC-2_one_geometry_source"] = bool(sv["cairosvg"]["mad"] <= 0.05 and sv["rsvg"]["mad"] <= 0.05 and out["fg_bbox_identical"]
                                            and all(sv[e]["tolerant_bboxes_identical"] for e in ("cairosvg", "rsvg"))
                                            and all(dc[n]["LANCZOS"]["mad"] == 0.0 and dc[n]["LANCZOS"]["max"] == 0 for n in dc)
                                            and all(out[f"svg_render_{e}"]["accent_components_min_area4"] == 1 for e in ("cairosvg", "rsvg")))
    crit["IC-8_files"] = bool(crit["IC-8_files"] and crit["PC-2_one_geometry_source"])
    crit["IC-2_stroke"] = bool(crit["IC-2_stroke"] and out["svg_render_cairosvg"]["stroke_bbox"]["width"] >= 160)

    # ---------------------------------------------------------------- PC-3 / IC-4: sheet inset and masks
    pen_ink = ink_t | acc_t
    out["pc3"] = {"sheet_rect": g["sheet_rect"], "svg_rect_margins_to_visible_square": sm, "rendered_paper_bbox": pap_b,
                  "rendered_margins_to_visible_square": {"left": round(pap_b[0] - VIS0, 2), "right": round(VIS1 - pap_b[2], 2),
                                                         "top": round(pap_b[1] - VIS0, 2), "bottom": round(VIS1 - pap_b[3], 2)}, "masks": {}}
    inside_sq = np.zeros_like(bg_x)
    inside_sq[int(np.floor(VIS0)):int(np.ceil(VIS1)) + 1, int(np.floor(VIS0)):int(np.ceil(VIS1)) + 1] = True
    for shape in ("circle", "rounded"):
        m = adaptive_mask(shape)
        out["pc3"]["masks"][shape] = {"stroke_or_pen_px_clipped": int((pen_ink & inside_sq & ~m).sum()),
                                      "sheet_px_clipped": int((pap_x & ~m).sum()), "sheet_px_total": int(pap_x.sum())}
    mk, rm = out["pc3"]["masks"], out["pc3"]["rendered_margins_to_visible_square"]
    crit["PC-3_sheet>=8px_inside_visible_square"] = bool(all(v >= 8 for v in sm.values()) and all(v >= 8 for v in rm.values())
                                                         and all(mk[s]["stroke_or_pen_px_clipped"] == 0 for s in mk))
    crit["IC-4_safe_zone"] = bool(out["per_colour_radial"]["ink"]["outside_safe_r156.4"] == 0
                                  and out["per_colour_radial"]["accent"]["outside_safe_r156.4"] == 0 and crit["PC-3_sheet>=8px_inside_visible_square"])

    # ---------------------------------------------------------------- PC-5 / A2-5: nib
    pen = g["pen_nib"]
    s_base = float(np.hypot(*(np.array(g["polygons"][1][0]) - np.array(pen["tip"]))))     # nib polygon base distance from the tip
    w_junction = pen["base_width_px"] * min(1.0, pen["length_px"] / s_base) if s_base else pen["base_width_px"]
    out["pc5"] = {"nib_polygon_base_px": pen["base_width_px"], "nib_polygon_base_distance_from_tip_px": round(s_base, 1),
                  "nib_length_px": pen["length_px"], "nib_width_at_body_junction_px": round(w_junction, 1),
                  "nib_base_at_48px": round(w_junction * 48 / 512, 2),
                  "body_length_at_48px": round(g["pen_body"]["length_px"] * 48 / 512, 2), "pen_total_length_px": g["pen_total_length_px"],
                  "body_aspect": round(g["pen_body"]["length_px"] / g["pen_body"]["width_px"], 2)}
    crit["PC-5_nib_base>=32"] = bool(w_junction >= 32)

    # ---------------------------------------------------------------- A2-4: arch profile (leading-arch dominance)
    out["a2_4_arch_profile_512"] = arch_profile(ink_t)
    a48 = np.asarray(Image.open(D / "icon_48.png").convert("RGB")).astype(int)
    out["a2_4_arch_profile_48"] = arch_profile(tol(a48, INK))

    # ---------------------------------------------------------------- 48 / 144 px inventories (pass-1 / pass-2 code)
    out["icon48_pass1_function"] = m1.analyse_icon48(D / "icon_48.png", D / "icon.png")
    out["icon48"] = palette_map(a48)
    a144 = np.asarray(Image.open(D / "icon_144.png").convert("RGB")).astype(int)
    out["icon144"] = {}
    for n, c in (("ink", INK), ("accent", ACC)):
        mkc = np.abs(a144 - np.array(c)).max(axis=2) <= 16
        lab144, num = ndi.label(mkc)
        out["icon144"][n] = {"components": int(num), "largest_areas": sorted([int(v) for v in ndi.sum(mkc, lab144, range(1, num + 1))], reverse=True)[:4],
                             "bbox": m1.bbox(mkc)}

    # ---------------------------------------------------------------- FG-1..5: feature graphic
    if (D / "featureGraphic.png").exists() and not args.no_feature:
        out["feature_graphic"], crit_fg = check_feature_graphic(D, ev, evidence=not args.no_evidence)
        crit.update(crit_fg)

    # ---------------------------------------------------------------- evidence sheets
    if not args.no_evidence:
        i48 = icon.resize((48, 48), Image.LANCZOS)
        c = Image.new("RGB", (512 + 24 + 384 + 24 + 384 + 24 + 3 * 150, 600), (30, 32, 36))
        d = ImageDraw.Draw(c)
        c.paste(icon, (0, 24)); d.text((4, 4), f"{lab}: icon.png 512 native", fill=(255, 255, 255))
        c.paste(i48.resize((384, 384), Image.LANCZOS), (536, 24)); d.text((540, 4), "icon_48 x8 lanczos", fill=(255, 255, 255))
        c.paste(i48.resize((384, 384), Image.NEAREST), (944, 24)); d.text((948, 4), "icon_48 x8 nearest", fill=(255, 255, 255))
        vis = round(512 * 72 / 108); off = (512 - vis) // 2
        x = 1352
        for k, s in enumerate((48, 96, 144)):
            y = 24 + k * 190
            for j, sh in enumerate(("as-is", "circle", "rounded")):
                if sh == "as-is":
                    c.paste(i48.resize((s, s), Image.LANCZOS), (x + j * 150, y))
                else:
                    rgba = Image.new("RGBA", (vis, vis), (0, 0, 0, 0))
                    rgba.paste(icon.crop((off, off, off + vis, off + vis)), (0, 0), Image.fromarray((adaptive_mask(sh)[off:off + vis, off:off + vis] * 255).astype(np.uint8)))
                    im = rgba.resize((s, s), Image.LANCZOS)
                    c.paste(im, (x + j * 150, y), im)
                d.text((x + j * 150, y + s + 2), f"{s}px {sh}", fill=(255, 255, 255))
        c.save(ev / "sizes_and_masks.png")
        ov = icon.copy()
        od = ImageDraw.Draw(ov)
        od.rectangle((VIS0, VIS0, VIS1, VIS1), outline=(255, 0, 0), width=2)
        for r, col in ((VIS_R, (255, 0, 0)), (SAFE_R, (255, 255, 0)), (SAFE_R - PENALTY_MARGIN, (255, 255, 255))):
            od.ellipse((255.5 - r, 255.5 - r, 255.5 + r, 255.5 + r), outline=col, width=2)
        od.text((8, 8), "red: visible square + visible circle r170.7   yellow: safe circle r156.4   white: r152.4 (4 px margin)", fill=(255, 255, 255))
        ov.save(ev / "safezone_overlay.png")
        for e in ("cairosvg", "rsvg"):
            diff = np.abs(np.asarray(renders[e]).astype(int) - a).max(axis=2)
            im = Image.fromarray(np.clip(diff * 8, 0, 255).astype(np.uint8)).convert("RGB")
            sheet_im = Image.new("RGB", (512 * 3 + 48, 540), (30, 32, 36))
            dd = ImageDraw.Draw(sheet_im)
            sheet_im.paste(renders[e], (0, 24)); sheet_im.paste(icon, (536, 24)); sheet_im.paste(im, (1072, 24))
            dd.text((4, 4), f"icon.svg rendered by {e}", fill=(255, 255, 255)); dd.text((540, 4), "icon.png", fill=(255, 255, 255))
            dd.text((1076, 4), f"|diff| x8   max={int(diff.max())}  px>0: {int((diff > 0).sum())}", fill=(255, 255, 255))
            sheet_im.save(ev / f"svg_vs_png_{e}.png")

    out["criteria"] = crit
    (O / f"measure_{lab}.json").write_text(json.dumps(out, indent=1))

    # ---------------------------------------------------------------- summary
    print(f"[{lab}] {rel}  sha256 icon.svg {out['inputs_sha256']['icon.svg'][:12]}  icon.png {out['inputs_sha256']['icon.png'][:12]}")
    print("IC-1:", crit["IC-1_shapes<=3"], out["ic1"], "holes", out["enclosed_bg_regions"],
          "token px", {k: by_col[k]["pixels"] for k in ("#FFFFFF", "#102A43", "#E65100")})
    print("IC-2:", crit["IC-2_stroke"], f"cubic {g['cubic_segments']} cmds {g['other_commands']} width {g['stroke_width']} stroke bbox",
          out["svg_render_cairosvg"]["stroke_bbox"], "centre-line r", g["max_centreline_r"], "+hw", g["max_centreline_plus_half_stroke"])
    print("IC-3:", crit["IC-3_pen"], g["pen_body"], "nib", g["pen_nib"])
    print("IC-4:", crit["IC-4_safe_zone"], "radial", {k: (v["px"], v["max_r"], v["outside_safe_r156.4"]) for k, v in out["per_colour_radial"].items()}, "sheet margins", sm)
    print("IC-5:", crit["IC-5_contrast"], tc, "ink|bg adj", out["ink_adjacent_to_bg_px"], "acc|bg adj", out["accent_adjacent_to_bg_px"], "ink-accent gap", out["ink_accent_gap_px"])
    print("IC-6:", crit["IC-6_tokens"], out["tokens"])
    print("PC-1:", crit["PC-1_nothing_off_paper"], {k: p1[k] for k in ("ink_or_accent_px_outside_paper", "ink_px_adjacent_to_bg", "accent_px_adjacent_to_bg")},
          "min dist to sheet edge", p1["min_distance_to_sheet_edge_px"], "margin to safe circle", p1["margin_to_safe_circle_px"])
    print("PC-2:", crit["PC-2_one_geometry_source"], {e: (sv[e]["mad"], sv[e]["max_abs_diff"]) for e in ("cairosvg", "rsvg")}, "engine tol", out["svg_engine_tolerance"],
          "fg bbox", fgbb, "downscale", {n: dc[n]["LANCZOS"] for n in dc})
    print("PC-3:", crit["PC-3_sheet>=8px_inside_visible_square"], "svg", sm, "rendered", rm, "masks", mk)
    print("PC-5:", crit["PC-5_nib_base>=32"], out["pc5"])
    print("IC-8:", crit["IC-8_files"], {k: (v["mode"], v["size"], v["chunks"]) for k, v in inv.items()})
    for k in ("a2_4_arch_profile_512", "a2_4_arch_profile_48"):
        print(k, "tops", out[k]["tops"], "valleys", out[k]["valleys"], "notches", [(h["notch_depth_left_px"], h["notch_depth_right_px"]) for h in out[k]["arches"]])
    print("48px:", out["icon48"]["nearest_palette_pixels"], "blended", out["icon48"]["blended_pixels"], [(f["colour"], f["bbox"], f["px"]) for f in out["icon48"]["features"]][:6])
    print("144px:", {k: (v["components"], v["largest_areas"], v["bbox"]) for k, v in out["icon144"].items()})
    if "feature_graphic" in out:
        fg, fe, fb = out["feature_graphic"], out["feature_graphic"]["exact"], out["feature_graphic"]["board"]
        print("FG:", fg["mode"], fg["size"], "bg", fg["bg"], "chunks", fg["chunks"], "| icon square", fb["icon_square_300_bbox"],
              "glyph", fb["icon_glyph_bbox"], "| rule", fb["accent_rule_bbox"], fb["accent_rule_colour"], fb["accent_rule_contrast_vs_bg"],
              "| text col x0", out["feature_graphic"]["text_col_x0"], "right margin", out["feature_graphic"]["right_margin_px"],
              "margins", fb["margins_l_r_t_b"])
        print("FG exact: icon max diff excl. rule rows", fe["icon_max_excluding_rule_rows"], "(board in-place MAD", fb["icon_mad_in_place"],
              "includes the", fe["icon_rows_covered_by_rule"], "rule rows) | rule exact", fe["rule_all_px_exact_colour"], fe["rule_size"],
              "| text px", fe["text_px"], "max diff", fe["text_max_abs_diff_on_text_px"], "| other graphics px", fe["other_graphics_px"],
              "| full reproduction max diff", fe["full_reproduction_max_abs_diff"])
        for t in out["feature_graphic"]["typography"]:
            print("   line", repr(t["text"]), Path(t["font_file"]).name, t["size_px"], "px", t["size_dp_at_360dp"], "dp", t["colour"], "ink bbox", t["ink_bbox"],
                  "h", t["ink_height_px"], "core", t["core_colour"], t["contrast_vs_bg"], "| @1080", t["contrast_after_1080"])
        print("FG criteria:", crit_fg)
    ok = all(crit.values())
    print("ALL NUMERIC CRITERIA PASS:", ok, "" if ok else {k: v for k, v in crit.items() if not v})
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
