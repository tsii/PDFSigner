#!/usr/bin/env python3
"""R3 concept-selection board: reproducible measurements.

Read-only on all inputs; writes only into docs/fdroid/concepts/r3/board/.
Usage: python3 docs/fdroid/concepts/r3/board/measure.py
"""
import hashlib
import json
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage as ndi

ROOT = Path(__file__).resolve().parents[5]
R3 = ROOT / "docs/fdroid/concepts/r3"
BOARD = R3 / "board"
DIRS = {"A": R3 / "direction_a", "B": R3 / "direction_b"}

# Android adaptive-icon geometry on the 108 dp canvas (docs: "Adaptive icons"):
# 72 dp visible viewport, 66 dp safe-zone circle.
SAFE_R_FRAC = (66 / 108) / 2      # 0.3056 of canvas width -> radius
VIS_R_FRAC = (72 / 108) / 2       # 0.3333


def sha256(p: Path) -> str:
    return hashlib.sha256(p.read_bytes()).hexdigest()


def lin(c):
    c = c / 255.0
    return np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)


def lum(rgb):
    r, g, b = (lin(float(v)) for v in rgb[:3])
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast(a, b):
    la, lb = lum(a), lum(b)
    return float((max(la, lb) + 0.05) / (min(la, lb) + 0.05))


def hexc(rgb) -> str:
    return "#%02X%02X%02X" % tuple(int(v) for v in rgb[:3])


def bbox(mask, ox=0, oy=0):
    ys, xs = np.nonzero(mask)
    if len(xs) == 0:
        return None
    return [int(xs.min()) + ox, int(ys.min()) + oy, int(xs.max()) + ox, int(ys.max()) + oy]


def top_colours(arr, n=8):
    flat = arr.reshape(-1, arr.shape[2])
    cols, counts = np.unique(flat, axis=0, return_counts=True)
    order = np.argsort(-counts)[:n]
    return [(hexc(cols[i]), int(counts[i])) for i in order]


def colour_components(arr, bg, min_area=4):
    """Connected components per exact colour (works for flat palette renders)."""
    flat = arr.reshape(-1, arr.shape[2])
    cols, counts = np.unique(flat, axis=0, return_counts=True)
    out = []
    for c, n in zip(cols, counts):
        if tuple(int(v) for v in c) == tuple(bg):
            continue
        mask = (arr == c).all(axis=2)
        lab, num = ndi.label(mask)  # 4-connectivity
        areas = np.bincount(lab.ravel())[1:]
        areas = areas[areas >= min_area]
        for k in range(1, num + 1):
            pass
        comps = [int(a) for a in areas]
        out.append({
            "colour": hexc(c), "pixels": int(n),
            "components": len(comps), "component_areas_px": sorted(comps, reverse=True)[:12],
        })
    return out


def analyse_icon(path: Path):
    im = Image.open(path)
    mode, size = im.mode, im.size
    rgb = im.convert("RGB")
    a = np.asarray(rgb).astype(int)
    bg = tuple(int(v) for v in a[0, 0])
    diff = np.abs(a - np.array(bg)).max(axis=2)
    fg = diff > 8
    h, w = fg.shape
    cx, cy = (w - 1) / 2.0, (h - 1) / 2.0
    ys, xs = np.nonzero(fg)
    r = np.hypot(xs - cx, ys - cy)
    safe_r, vis_r = SAFE_R_FRAC * w, VIS_R_FRAC * w
    res = {
        "file": str(path.relative_to(ROOT)), "sha256": sha256(path),
        "mode": mode, "size": [w, h], "bg": hexc(bg),
        "unique_colours": int(len(np.unique(a.reshape(-1, 3), axis=0))),
        "top_colours": top_colours(a),
        "fg_bbox": bbox(fg),
        "fg_bbox_pct_of_canvas": None,
        "centre_of_fg_mass": [round(float(xs.mean()) - cx, 1), round(float(ys.mean()) - cy, 1)],
        "max_radius_px": round(float(r.max()), 1),
        "p999_radius_px": round(float(np.percentile(r, 99.9)), 1),
        "safe_zone_radius_px": round(safe_r, 1),
        "visible_radius_px": round(vis_r, 1),
        "fg_px_outside_safe_zone": int((r > safe_r).sum()),
        "fg_px_outside_visible_circle": int((r > vis_r).sum()),
        "fg_px_total": int(fg.sum()),
    }
    x0, y0, x1, y1 = res["fg_bbox"]
    res["fg_bbox_pct_of_canvas"] = [round(100 * (x1 - x0 + 1) / w, 1), round(100 * (y1 - y0 + 1) / h, 1)]
    res["corner_radius_of_outer_shape_note"] = "see colour_components"
    res["colour_components"] = colour_components(a, bg)
    # contrast of each flat colour against bg
    res["contrast_vs_bg"] = {c["colour"]: round(contrast(tuple(int(c["colour"][i:i + 2], 16) for i in (1, 3, 5)), bg), 2)
                             for c in res["colour_components"]}
    return res


def resample_mad(src: Image, target: Image, filters):
    out = {}
    t = np.asarray(target.convert("RGB")).astype(int)
    filters = [Image.Resampling(int(f)) for f in filters]
    for f in filters:
        r = np.asarray(src.convert("RGB").resize(target.size, f)).astype(int)
        d = np.abs(r - t)
        out[f.name] = {"mad": round(float(d.mean()), 3), "max": int(d.max())}
    return out


def analyse_icon48(path48: Path, path512: Path):
    im = Image.open(path48)
    a = np.asarray(im.convert("RGB")).astype(int)
    bg = tuple(int(v) for v in a[0, 0])
    diff = np.abs(a - np.array(bg)).max(axis=2)
    fg = diff > 8
    src = Image.open(path512)
    uniq = np.unique(a.reshape(-1, 3), axis=0)
    res = {
        "file": str(path48.relative_to(ROOT)), "sha256": sha256(path48),
        "mode": im.mode, "size": list(im.size), "bg": hexc(bg),
        "unique_colours": int(len(uniq)),
        "anti_aliased": bool(len(uniq) > 4),
        "fg_bbox": bbox(fg),
        "fg_pixels": int(fg.sum()),
        "fg_pixels_of_2304": round(100 * fg.sum() / fg.size, 1),
        "origin_check_mad_vs_512_resample": resample_mad(
            src, im.convert("RGB"),
            [Image.NEAREST, Image.BILINEAR, Image.BICUBIC, Image.LANCZOS, Image.BOX]),
    }
    # per-colour pixel counts at 48 px (nearest palette colour), to show what survives
    pal = {"teal_bg_A": (0x0B, 0x55, 0x63), "navy_bg_B": (0x12, 0x20, 0x3E), "white": (255, 255, 255),
           "amber": (0xFF, 0xB3, 0x00), "ink_navy": (0x10, 0x2A, 0x43), "disc_teal": (0x00, 0xBF, 0xA5)}
    counts = {}
    for name, c in pal.items():
        d = np.abs(a - np.array(c)).max(axis=2)
        counts[name] = int((d <= 10).sum())
    res["pixels_nearest_palette_colour_tol10"] = counts
    # smallest visible feature: per-colour component bboxes at 48 px
    feats = []
    for name, c in pal.items():
        if c == bg:
            continue
        d = np.abs(a - np.array(c)).max(axis=2)
        m = d <= 10
        lab, num = ndi.label(m)
        for k in range(1, num + 1):
            comp = lab == k
            if comp.sum() >= 2:
                b = bbox(comp)
                feats.append({"colour": name, "bbox": b, "w": b[2] - b[0] + 1, "h": b[3] - b[1] + 1, "px": int(comp.sum())})
    res["features_at_48px"] = sorted(feats, key=lambda f: -f["px"])
    return res


def segments(rowmask):
    segs, start = [], None
    for i, v in enumerate(list(rowmask) + [False]):
        if v and start is None:
            start = i
        elif not v and start is not None:
            segs.append((start, i - 1))
            start = None
    return segs


def analyse_feature(path: Path, icon_path: Path, label: str):
    im = Image.open(path)
    a = np.asarray(im.convert("RGB")).astype(int)
    h, w = a.shape[:2]
    bg = tuple(int(v) for v in a[0, 0])
    diff = np.abs(a - np.array(bg)).max(axis=2)
    fg = diff > 8
    res = {"file": str(path.relative_to(ROOT)), "sha256": sha256(path), "mode": im.mode,
           "size": [w, h], "bg": hexc(bg), "unique_colours": int(len(np.unique(a.reshape(-1, 3), axis=0)))}
    # icon glyph: left column block, above the accent rule
    left = fg[:, :400].copy()
    left[380:, :] = False
    res["icon_glyph_bbox"] = bbox(left)
    # accent rule
    rule = fg[380:, :400]
    res["accent_rule_bbox"] = bbox(rule, 0, 380)
    if res["accent_rule_bbox"]:
        x0, y0, x1, y1 = res["accent_rule_bbox"]
        res["accent_rule_colour"] = hexc(a[(y0 + y1) // 2, (x0 + x1) // 2])
        res["accent_rule_contrast_vs_bg"] = round(contrast(a[(y0 + y1) // 2, (x0 + x1) // 2], bg), 2)
    # text lines
    right = fg[:, 400:]
    lines = []
    for y0, y1 in segments(right.any(axis=1)):
        m = np.zeros_like(fg)
        m[y0:y1 + 1, 400:] = fg[y0:y1 + 1, 400:]
        b = bbox(m)
        sub = a[y0:y1 + 1, 400:]
        subfg = fg[y0:y1 + 1, 400:]
        cols, counts = np.unique(sub[subfg], axis=0, return_counts=True)
        dom = tuple(int(v) for v in cols[np.argmax(counts)])
        # core (non-edge) colour: pixels whose 4 neighbours are also fg -> avoids AA tint
        er = ndi.binary_erosion(subfg)
        core = tuple(int(v) for v in np.median(sub[er], axis=0)) if er.sum() else dom
        lines.append({
            "bbox": b, "height_px": b[3] - b[1] + 1, "dominant_colour": hexc(dom),
            "core_colour_median": hexc(core), "contrast_vs_bg": round(contrast(core, bg), 2),
        })
    res["text_lines"] = lines
    # overall content bbox + margins
    res["content_bbox"] = bbox(fg)
    x0, y0, x1, y1 = res["content_bbox"]
    res["margins_l_r_t_b"] = [x0, w - 1 - x1, y0, h - 1 - y1]
    res["content_centre_offset_px"] = [round((x0 + x1) / 2 - (w - 1) / 2, 1), round((y0 + y1) / 2 - (h - 1) / 2, 1)]
    # icon placement check: scale the 512 icon to 300 and align glyph bboxes
    icon = Image.open(icon_path).convert("RGB").resize((300, 300), Image.LANCZOS)
    ia = np.asarray(icon).astype(int)
    ibg = tuple(int(v) for v in ia[0, 0])
    ifg = np.abs(ia - np.array(ibg)).max(axis=2) > 8
    ib = bbox(ifg)
    gb = res["icon_glyph_bbox"]
    off = (gb[0] - ib[0], gb[1] - ib[1])
    res["icon_square_300_offset_xy"] = [int(off[0]), int(off[1])]
    res["icon_square_300_bbox"] = [int(off[0]), int(off[1]), int(off[0]) + 299, int(off[1]) + 299]
    x, y = off
    region = a[y:y + 300, x:x + 300]
    d = np.abs(region - ia).max(axis=2)
    res["icon_mad_in_place"] = round(float(d.mean()), 3)
    res["icon_max_abs_diff_in_place"] = int(d.max())
    res["icon_bg_equals_feature_bg"] = hexc(ibg) == hexc(bg)
    res["icon_glyph_height_px"] = gb[3] - gb[1] + 1
    res["icon_glyph_height_pct_of_500"] = round(100 * (gb[3] - gb[1] + 1) / h, 1)
    res["icon_square_pct_of_500"] = 60.0
    return res


def analyse_styleframe(path: Path, src: Path):
    im = Image.open(path)
    s = Image.open(src)
    res = {
        "file": str(path.relative_to(ROOT)), "sha256": sha256(path), "mode": im.mode, "size": list(im.size),
        "source": str(src.relative_to(ROOT)), "source_sha256": sha256(src), "source_mode": s.mode,
        "source_size": list(s.size),
        "scale": round(im.size[0] / s.size[0], 5),
        "mad_vs_source_resized": resample_mad(s, im, [Image.NEAREST, Image.BILINEAR, Image.BICUBIC, Image.LANCZOS, Image.BOX, Image.HAMMING]),
    }
    # local deviation map (32 px blocks) against LANCZOS resize
    t = np.asarray(im.convert("RGB")).astype(int)
    r = np.asarray(s.convert("RGB").resize(im.size, Image.LANCZOS)).astype(int)
    d = np.abs(r - t).max(axis=2)
    bh, bw = 32, 32
    H, W = d.shape
    blocks = d[:H // bh * bh, :W // bw * bw].reshape(H // bh, bh, W // bw, bw).mean(axis=(1, 3))
    res["block32_max_mean_abs_diff_lanczos"] = round(float(blocks.max()), 3)
    res["blocks32_mean_over_2pct_of_blocks"] = round(float((blocks > 2).mean() * 100), 2)
    # ink pixels: strongly saturated blue strokes in the page viewport
    blue = (t[..., 2] > 150) & (t[..., 0] < 110) & (t[..., 1] < 110)
    res["saturated_blue_ink_pixels"] = int(blue.sum())
    if blue.sum():
        res["ink_bbox"] = bbox(blue)
    return res


def main():
    out = {"generated_utc": __import__("datetime").datetime.utcnow().strftime("%Y-%m-%dT%H:%M:%SZ"),
           "inputs_sha256": {}, "icons_512": {}, "icons_48": {}, "feature": {}, "styleframe": {}}
    for k, d in DIRS.items():
        for f in sorted(d.iterdir()):
            if f.is_file():
                out["inputs_sha256"][str(f.relative_to(ROOT))] = sha256(f)
        out["icons_512"][k] = analyse_icon(d / "icon.png")
        out["icons_48"][k] = analyse_icon48(d / "icon_48.png", d / "icon.png")
        out["feature"][k] = analyse_feature(d / "featureGraphic.png", d / "icon.png", k)
    src = {"A": ROOT / "reports/t14fr17/e2e/s3_01_after_done.png", "B": ROOT / "reports/t14fr17/e2e/s1_01_open.png"}
    for k, d in DIRS.items():
        out["styleframe"][k] = analyse_styleframe(d / "screenshot_styleframe.png", src[k])
    (BOARD / "MEASUREMENTS.json").write_text(json.dumps(out, indent=1))
    print(json.dumps(out, indent=1))


if __name__ == "__main__":
    main()
