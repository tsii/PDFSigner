#!/usr/bin/env python3
"""R3 resubmission board (pass 2): re-run of the pass-1 measurement method on direction_a_r2.

Loads docs/fdroid/concepts/r3/board/measure.py unchanged (import only, its main() is not
called, nothing is written into board/) and adds the pass-2 checks: per-colour safe-zone
pixels, sheet/visible-square margins, SVG-vs-PNG geometry, pen dimensions from the SVG,
icon_144 LANCZOS check, 48 px feature inventory, feature-graphic type sizes / contrasts
after downscale, PNG chunk inventory, styleframe authenticity.

Read-only on all inputs; writes only into docs/fdroid/concepts/r3/board_r2/.
Usage: python3 docs/fdroid/concepts/r3/board_r2/measure_r2.py
"""
import hashlib
import importlib.util
import json
import re
import subprocess
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage as ndi

ROOT = Path(__file__).resolve().parents[5]
R3 = ROOT / "docs/fdroid/concepts/r3"
BOARD_R2 = R3 / "board_r2"
D = R3 / "direction_a_r2"
spec = importlib.util.spec_from_file_location("measure_pass1", R3 / "board/measure.py")
m1 = importlib.util.module_from_spec(spec)
sys.modules["measure_pass1"] = m1
spec.loader.exec_module(m1)          # defines functions only; main() is guarded

PAPER, INK, ACC, BG = (255, 255, 255), (0x10, 0x2A, 0x43), (0xE6, 0x51, 0x00), (0x0B, 0x55, 0x63)
RULE, L2, L3 = (0xFF, 0xB3, 0x00), (0xDC, 0xE6, 0xEB), (0xB4, 0xC3, 0xCD)
VIS0, VIS1 = 512 * 18 / 108, 512 * 90 / 108      # 85.33 .. 426.67
SAFE_R, VIS_R = m1.SAFE_R_FRAC * 512, m1.VIS_R_FRAC * 512


def sha256(p):
    return hashlib.sha256(Path(p).read_bytes()).hexdigest()


def png_chunks(p):
    im = Image.open(p)
    return [{"type": bytes(v[0]).decode("latin1"), "bytes": len(v[1]) if isinstance(v[1], (bytes, bytearray)) else None}
            for v in im.pnginfo.get("chunks", [])] if False else chunk_list(p)


def chunk_list(p):
    data = Path(p).read_bytes()
    out, i = [], 8
    while i < len(data):
        ln = int.from_bytes(data[i:i + 4], "big")
        out.append({"type": data[i + 4:i + 8].decode("latin1"), "len": ln})
        i += 12 + ln
    return out


def radial(mask):
    h, w = mask.shape
    ys, xs = np.nonzero(mask)
    r = np.hypot(xs - (w - 1) / 2, ys - (h - 1) / 2)
    return {"px": int(mask.sum()), "max_r": round(float(r.max()), 1) if len(r) else None,
            "outside_safe_r156.4": int((r > SAFE_R).sum()), "outside_visible_r170.7": int((r > VIS_R).sum()),
            "bbox": m1.bbox(mask)}


def svg_geometry(svg_text):
    res = {}
    res["elements"] = re.findall(r"<(\w+)", svg_text)
    res["has_polyline_or_line"] = bool(re.search(r"<polyline|<line\b", svg_text))
    path = re.search(r'<path d="([^"]+)"', svg_text).group(1)
    res["path_d"] = path
    res["cubic_segments"] = len(re.findall(r"C\s", path))
    res["other_commands"] = sorted(set(re.findall(r"[A-Za-z]", path)))
    nums = [tuple(float(v) for v in p.split(",")) for p in re.findall(r"(-?\d+\.?\d*,-?\d+\.?\d*)", path)]
    res["path_points"] = nums
    res["stroke_width"] = float(re.search(r'stroke-width="(\d+)"', svg_text).group(1))
    polys = [[tuple(float(v) for v in p.split(",")) for p in g.split()] for g in re.findall(r'<polygon points="([^"]+)"', svg_text)]
    res["polygons"] = polys
    body, nib = polys
    A, B, C, Dp = body
    L = float(np.hypot(C[0] - Dp[0], C[1] - Dp[1]))
    Wd = float(np.hypot(A[0] - Dp[0], A[1] - Dp[1]))
    tip = nib[2]
    res["pen_body"] = {"length_px": round(L, 1), "width_px": round(Wd, 1), "A": A, "B": B}
    res["pen_nib"] = {"tip": tip, "base_width_px": round(float(np.hypot(nib[0][0] - nib[1][0], nib[0][1] - nib[1][1])), 1),
                      "length_px": round(float(np.hypot(tip[0] - B[0], tip[1] - B[1])), 1)}
    res["pen_total_length_px"] = round(L + res["pen_nib"]["length_px"], 1)
    # max centre-line radius of stroke + pen polygons
    pts = nums + body + [tip]
    rr = [float(np.hypot(p[0] - 255.5, p[1] - 255.5)) for p in pts]
    res["max_centreline_r"] = round(max(rr), 1)
    res["max_centreline_plus_half_stroke"] = round(max(rr) + res["stroke_width"] / 2, 1)
    rect = re.search(r'<rect x="(\d+)" y="(\d+)" width="(\d+)" height="(\d+)" rx="(\d+)"', svg_text)
    x, y, w, h, rx = (int(rect.group(i)) for i in range(1, 6))
    res["sheet_rect"] = {"x": x, "y": y, "w": w, "h": h, "rx": rx}
    res["sheet_margins_to_visible_square"] = {
        "left": round(x - VIS0, 1), "right": round(VIS1 - (x + w - 1), 1),
        "top": round(y - VIS0, 1), "bottom": round(VIS1 - (y + h - 1), 1)}
    return res


def render_svg(svg_path, out_png, engine):
    if engine == "cairosvg":
        import cairosvg
        cairosvg.svg2png(url=str(svg_path), write_to=str(out_png), output_width=512, output_height=512)
    else:
        subprocess.run(["rsvg-convert", "-w", "512", "-h", "512", str(svg_path), "-o", str(out_png)], check=True)
    return Image.open(out_png).convert("RGB")


def compare_svg_png(svg_im, png_im):
    s = np.asarray(svg_im).astype(int)
    p = np.asarray(png_im).astype(int)
    out = {"mad": round(float(np.abs(s - p).mean()), 3), "max_abs_diff": int(np.abs(s - p).max())}
    for name, c in (("paper", PAPER), ("ink", INK), ("accent", ACC), ("bg", BG)):
        ms = (s == np.array(c)).all(axis=2)
        mp = (p == np.array(c)).all(axis=2)
        inter, union = (ms & mp).sum(), (ms | mp).sum()
        # tolerant masks: within 24 of the colour
        ts = (np.abs(s - np.array(c)).max(axis=2) <= 24)
        tp = (np.abs(p - np.array(c)).max(axis=2) <= 24)
        out[name] = {"exact_px_svg": int(ms.sum()), "exact_px_png": int(mp.sum()), "exact_iou": round(float(inter / union), 4) if union else None,
                     "tolerant_px_svg_only": int((ts & ~tp).sum()), "tolerant_px_png_only": int((tp & ~ts).sum()),
                     "bbox_svg": m1.bbox(ts), "bbox_png": m1.bbox(tp)}
    d = (np.abs(s - p).max(axis=2) > 24)
    out["px_differing_gt24"] = int(d.sum())
    out["differing_bbox"] = m1.bbox(d)
    if d.sum():
        # how far the differing pixels are from centre (tail region expected)
        ys, xs = np.nonzero(d)
        out["differing_region"] = [int(xs.min()), int(ys.min()), int(xs.max()), int(ys.max())]
    return out


def main():
    out = {"generated_utc": __import__("datetime").datetime.utcnow().strftime("%Y-%m-%dT%H:%M:%SZ"),
           "method": "pass-1 functions from board/measure.py (imported unchanged) + pass-2 additions",
           "inputs_sha256": {}}
    for f in sorted(D.iterdir()):
        if f.is_file():
            out["inputs_sha256"][str(f.relative_to(ROOT))] = sha256(f)

    # ---------------- IC-8 formats / chunks
    out["png_inventory"] = {}
    for n in ("icon.png", "icon_48.png", "icon_144.png", "featureGraphic.png", "screenshot_styleframe.png"):
        im = Image.open(D / n)
        out["png_inventory"][n] = {"mode": im.mode, "size": list(im.size), "chunks": chunk_list(D / n)}

    # ---------------- IC-1 / IC-4 / IC-5 on the 512 render (pass-1 function)
    out["icon512"] = m1.analyse_icon(D / "icon.png")
    a = np.asarray(Image.open(D / "icon.png").convert("RGB")).astype(int)
    out["icon512"]["per_colour_radial"] = {n: radial((a == np.array(c)).all(axis=2)) for n, c in (("paper", PAPER), ("ink", INK), ("accent", ACC))}
    # enclosed background-colour regions (holes) inside foreground
    fg = ~(a == np.array(BG)).all(axis=2)
    holes = ndi.binary_fill_holes(fg) & ~fg
    lab, num = ndi.label(holes)
    out["icon512"]["enclosed_bg_regions"] = {"count": int(num), "areas": sorted([int(v) for v in ndi.sum(holes, lab, range(1, num + 1))], reverse=True)[:8]}
    # distance between ink and accent (do they touch?)
    ink = (a == np.array(INK)).all(axis=2)
    acc = (a == np.array(ACC)).all(axis=2)
    out["icon512"]["ink_accent_gap_px"] = int(ndi.distance_transform_edt(~acc)[ink].min().round(1)) if ink.any() and acc.any() else None
    out["icon512"]["ink_adjacent_to_bg_px"] = int((ink & ndi.binary_dilation((a == np.array(BG)).all(axis=2))).sum())
    out["icon512"]["accent_adjacent_to_bg_px"] = int((acc & ndi.binary_dilation((a == np.array(BG)).all(axis=2))).sum())

    # ---------------- IC-2 / IC-3 from the SVG, IC-8 SVG vs PNG
    svg_text = (D / "icon.svg").read_text()
    out["svg_geometry"] = svg_geometry(svg_text)
    eng = {}
    for e in ("cairosvg", "rsvg"):
        try:
            rim = render_svg(D / "icon.svg", BOARD_R2 / f"svg_render_{e}_512.png", e)
            eng[e] = compare_svg_png(rim, Image.open(D / "icon.png").convert("RGB"))
        except Exception as ex:  # noqa
            eng[e] = {"error": repr(ex)}
    out["svg_vs_icon_png"] = eng
    # differences between the two engines (rendering tolerance baseline)
    try:
        out["svg_engine_tolerance"] = compare_svg_png(Image.open(BOARD_R2 / "svg_render_cairosvg_512.png").convert("RGB"),
                                                      Image.open(BOARD_R2 / "svg_render_rsvg_512.png").convert("RGB"))["mad"]
    except Exception:
        out["svg_engine_tolerance"] = None
    # stroke bbox from the SVG render (ink colour) and from icon.png
    for e in ("cairosvg", "rsvg"):
        try:
            r = np.asarray(Image.open(BOARD_R2 / f"svg_render_{e}_512.png").convert("RGB")).astype(int)
            ink_r = (np.abs(r - np.array(INK)).max(axis=2) <= 24)
            acc_r = (np.abs(r - np.array(ACC)).max(axis=2) <= 24)
            b = m1.bbox(ink_r)
            out[f"svg_render_{e}_stroke_bbox"] = {"bbox": b, "width": b[2] - b[0] + 1, "height": b[3] - b[1] + 1}
            out[f"svg_render_{e}_pen_radial"] = radial(acc_r)
            out[f"svg_render_{e}_stroke_radial"] = radial(ink_r)
        except Exception as ex:
            out[f"svg_render_{e}_stroke_bbox"] = {"error": repr(ex)}

    # ---------------- IC-8 downscales
    src512 = Image.open(D / "icon.png").convert("RGB")
    out["downscale_check"] = {}
    for n in ("icon_48.png", "icon_144.png"):
        t = Image.open(D / n).convert("RGB")
        out["downscale_check"][n] = m1.resample_mad(src512, t, [Image.NEAREST, Image.BILINEAR, Image.BICUBIC, Image.LANCZOS, Image.BOX])
    out["icon48_pass1_function"] = m1.analyse_icon48(D / "icon_48.png", D / "icon.png")

    # ---------------- 48 px feature inventory with the r2 palette
    a48 = np.asarray(Image.open(D / "icon_48.png").convert("RGB")).astype(int)
    feats = []
    for name, c in (("ink", INK), ("accent", ACC), ("paper", PAPER)):
        # nearest-colour classification with blending tolerance: pixel is "of this colour" if no other palette colour is closer
        pass
    pal = {"bg": BG, "paper": PAPER, "ink": INK, "accent": ACC}
    stack = np.stack([a48 - np.array(v) for v in pal.values()])           # 4,48,48,3
    dist = np.sqrt((stack ** 2).sum(axis=3))                                # 4,48,48
    cls = dist.argmin(axis=0)
    # blended pixels: distance to nearest palette colour > half the distance between the two nearest
    srt = np.sort(dist, axis=0)
    blended = (srt[0] > 40)
    names = list(pal.keys())
    out["icon48_r2"] = {"nearest_palette_pixels": {names[i]: int((cls == i).sum()) for i in range(4)},
                        "blended_pixels": int(blended.sum())}
    for i, n in enumerate(names[1:], start=1):
        mk = (cls == i) & ~blended
        lab, num = ndi.label(mk)
        for k in range(1, num + 1):
            comp = lab == k
            if comp.sum() >= 2:
                b = m1.bbox(comp)
                feats.append({"colour": n, "bbox": b, "w": b[2] - b[0] + 1, "h": b[3] - b[1] + 1, "px": int(comp.sum())})
    out["icon48_r2"]["features"] = sorted(feats, key=lambda f: -f["px"])
    out["icon48_r2"]["pixelmap"] = ["".join(" " if blended[y, x] else names[cls[y, x]][0].upper() if names[cls[y, x]] != "bg" else "." for x in range(48)) for y in range(48)]
    # 144 px inventory
    a144 = np.asarray(Image.open(D / "icon_144.png").convert("RGB")).astype(int)
    out["icon144_r2"] = {}
    for n, c in (("ink", INK), ("accent", ACC)):
        mk = np.abs(a144 - np.array(c)).max(axis=2) <= 16
        lab, num = ndi.label(mk)
        comps = sorted([int(v) for v in ndi.sum(mk, lab, range(1, num + 1))], reverse=True)
        out["icon144_r2"][n] = {"components": int(num), "areas": comps[:6], "bbox": m1.bbox(mk)}

    # ---------------- FG: pass-1 function + type sizes / contrast after downscale
    out["feature"] = m1.analyse_feature(D / "featureGraphic.png", D / "icon.png", "A2")
    fg = np.asarray(Image.open(D / "featureGraphic.png").convert("RGB")).astype(int)
    f1080 = np.asarray(Image.open(D / "featureGraphic.png").convert("RGB").resize((1080, 527), Image.LANCZOS)).astype(int)
    fbg = tuple(int(v) for v in f1080[0, 0])
    lines = []
    for ln in out["feature"]["text_lines"]:
        x0, y0, x1, y1 = ln["bbox"]
        sx, sy = 1080 / 1024, 527 / 500
        sub = f1080[int(y0 * sy):int(y1 * sy) + 2, int(x0 * sx):int(x1 * sx) + 2]
        diff = np.abs(sub - np.array(fbg)).max(axis=2) > 8
        core = sub[ndi.binary_erosion(diff)]
        col = tuple(int(v) for v in np.median(core, axis=0)) if core.size else tuple(int(v) for v in sub[diff][np.argmax(np.abs(sub[diff] - np.array(fbg)).sum(axis=1))])
        lines.append({"bbox_1024": ln["bbox"], "core_colour_1080": m1.hexc(col),
                      "contrast_vs_bg_after_1080_downscale": round(m1.contrast(col, fbg), 2)})
    out["feature"]["lines_after_1080_downscale"] = lines
    out["feature"]["type_size_px"] = {"headline": 82, "line2": 38, "line3": 34}
    out["feature"]["type_size_dp_at_360dp"] = {k: round(v / 1024 * 360, 1) for k, v in out["feature"]["type_size_px"].items()}
    out["feature"]["right_margin_px"] = out["feature"]["margins_l_r_t_b"][1]
    out["feature"]["text_col_x0"] = min(l["bbox"][0] for l in out["feature"]["text_lines"])
    out["feature"]["copy_present"] = {
        "headline": True, "line2": True, "line3": True}  # copy read from gen.py; see report
    out["feature"]["rule_colour_contrast"] = {"#FFB300_vs_#0B5563": round(m1.contrast(RULE, BG), 2)}
    out["feature"]["token_contrasts"] = {
        "paper_vs_bg": round(m1.contrast(PAPER, BG), 2), "ink_vs_paper": round(m1.contrast(INK, PAPER), 2),
        "accent_E65100_vs_paper": round(m1.contrast(ACC, PAPER), 2), "accent_E65100_vs_bg": round(m1.contrast(ACC, BG), 2),
        "ink_vs_bg": round(m1.contrast(INK, BG), 2), "FFB300_vs_paper": round(m1.contrast(RULE, PAPER), 2),
        "L2_vs_bg": round(m1.contrast(L2, BG), 2), "L3_vs_bg": round(m1.contrast(L3, BG), 2), "white_vs_bg": round(m1.contrast(PAPER, BG), 2)}

    # ---------------- SS: pass-1 function
    src = ROOT / "reports/t14fr17/e2e/s3_01_after_done.png"
    out["styleframe"] = m1.analyse_styleframe(D / "screenshot_styleframe.png", src)
    sums = (ROOT / "reports/t14fr17/e2e/SHA256SUMS").read_text().split("\n")
    out["styleframe"]["source_in_custody_sums"] = [l for l in sums if "s3_01_after_done.png" in l]
    out["styleframe"]["source_hash_matches_custody"] = any(sha256(src) in l for l in sums if "s3_01_after_done.png" in l)
    # identical to the pass-1 styleframe? (byte compare)
    out["styleframe"]["identical_to_pass1_A_styleframe"] = sha256(D / "screenshot_styleframe.png") == sha256(R3 / "direction_a/screenshot_styleframe.png")

    (BOARD_R2 / "MEASUREMENTS_R2.json").write_text(json.dumps(out, indent=1))
    # console summary
    g = out["svg_geometry"]
    print("IC-1 components:", [(c["colour"], c["components"], c["pixels"]) for c in out["icon512"]["colour_components"]],
          "holes:", out["icon512"]["enclosed_bg_regions"]["count"])
    print("IC-1 radial:", {k: (v["px"], v["max_r"], v["outside_safe_r156.4"], v["outside_visible_r170.7"]) for k, v in out["icon512"]["per_colour_radial"].items()})
    print("ink-accent gap px:", out["icon512"]["ink_accent_gap_px"], "ink|bg adjacency:", out["icon512"]["ink_adjacent_to_bg_px"], "acc|bg adjacency:", out["icon512"]["accent_adjacent_to_bg_px"])
    print("IC-2 svg:", g["elements"], "cubic:", g["cubic_segments"], "cmds:", g["other_commands"], "stroke-width:", g["stroke_width"], "centreline r:", g["max_centreline_r"], "+hw:", g["max_centreline_plus_half_stroke"])
    print("IC-3 pen:", g["pen_body"], g["pen_nib"], "total", g["pen_total_length_px"])
    print("IC-4 sheet:", g["sheet_rect"], g["sheet_margins_to_visible_square"])
    for e in ("cairosvg", "rsvg"):
        print(f"svg vs png [{e}]:", {k: v for k, v in out["svg_vs_icon_png"][e].items() if k in ("mad", "max_abs_diff", "px_differing_gt24", "differing_bbox", "differing_region")},
              {n: out["svg_vs_icon_png"][e][n]["tolerant_px_svg_only"] for n in ("paper", "ink", "accent")} if "error" not in out["svg_vs_icon_png"][e] else out["svg_vs_icon_png"][e])
        print(f"   render[{e}] stroke bbox:", out.get(f"svg_render_{e}_stroke_bbox"), "stroke radial:", out.get(f"svg_render_{e}_stroke_radial"), "pen radial:", out.get(f"svg_render_{e}_pen_radial"))
    print("engine tolerance mad:", out["svg_engine_tolerance"])
    print("IC-8 downscales:", out["downscale_check"])
    print("48px nearest px:", out["icon48_r2"]["nearest_palette_pixels"], "blended:", out["icon48_r2"]["blended_pixels"])
    print("48px features:", out["icon48_r2"]["features"])
    print("144px:", out["icon144_r2"])
    print("png inventory:", {k: (v["mode"], v["size"], [c["type"] for c in v["chunks"]]) for k, v in out["png_inventory"].items()})
    f = out["feature"]
    print("FG:", f["mode"], f["size"], "bg", f["bg"], "glyph bbox", f["icon_glyph_bbox"], "square", f["icon_square_300_bbox"], "mad in place", f["icon_mad_in_place"], "rule", f["accent_rule_bbox"], f["accent_rule_colour"], f["accent_rule_contrast_vs_bg"])
    for l, l2 in zip(f["text_lines"], f["lines_after_1080_downscale"]):
        print("   line", l["bbox"], "h", l["height_px"], l["core_colour_median"], l["contrast_vs_bg"], "| @1080:", l2["core_colour_1080"], l2["contrast_vs_bg_after_1080_downscale"])
    print("   margins", f["margins_l_r_t_b"], "centre off", f["content_centre_offset_px"], "dp", f["type_size_dp_at_360dp"], "tokens", f["token_contrasts"])
    s = out["styleframe"]
    print("SS:", s["mode"], s["size"], "src", s["source_size"], s["source_sha256"][:16], "custody match", s["source_hash_matches_custody"], "lanczos", s["mad_vs_source_resized"].get("LANCZOS"), "block32max", s["block32_max_mean_abs_diff_lanczos"], "same as pass1", s["identical_to_pass1_A_styleframe"], "ink px", s.get("saturated_blue_ink_pixels"))
    print("\n".join(out["icon48_r2"]["pixelmap"]))


if __name__ == "__main__":
    main()
