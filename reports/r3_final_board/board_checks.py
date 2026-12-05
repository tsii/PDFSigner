#!/usr/bin/env python3
"""R3 FINAL BOARD — one-off mechanical checks (Pillow/numpy/scipy), read-only on inputs.

Attempt R3-FINAL-BOARD-ATT1. Writes only reports/r3_final_board/board_checks.json.
Covers: custody/hashes, exact LANCZOS resize, PNG chunk inventory, alpha, store-copy identity,
clock crops, page registration, ink evidence, UI-XML texts, icon/FG identity with the ART2-accepted commit.
"""
from __future__ import annotations

import hashlib
import json
import subprocess
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage

REPO = Path(__file__).resolve().parents[2]
OUT = REPO / "reports/r3_final_board"
SHOTS = REPO / "reports/r3_shots"
STORE = REPO / "fastlane/metadata/android/en-US/images"
ART = REPO / "docs/fdroid/concepts/r3/direction_a_r2"
NAMES = {1: "1_form.png", 2: "2_pen.png", 3: "3_signed_light.png", 4: "4_signed_dark.png"}
ART2_COMMIT = "5f5536f"
INK = (29, 78, 216)  # app pen blue #1D4ED8

res: dict = {"attempt": "R3-FINAL-BOARD-ATT1", "repo": str(REPO)}


def sha(p: Path) -> str:
    return hashlib.sha256(p.read_bytes()).hexdigest()


def png_chunks(p: Path) -> list[str]:
    d = p.read_bytes()
    assert d[:8] == b"\x89PNG\r\n\x1a\n", p
    i, out = 8, []
    while i < len(d):
        ln = int.from_bytes(d[i:i + 4], "big")
        out.append(d[i + 4:i + 8].decode("latin1"))
        i += 12 + ln
    return out


def arr(im: Image.Image) -> np.ndarray:
    return np.asarray(im).astype(np.int16)


# ---------------------------------------------------------------- 1. screenshots
verify = json.loads((SHOTS / "verify.json").read_text())
sums = {}
for line in (SHOTS / "SHA256SUMS").read_text().splitlines():
    if line.strip():
        h, _, name = line.partition("  ")
        sums[name.strip()] = h
final_sums = {}
for line in (REPO / "reports/R3_FINAL_SET_SHA256SUMS.txt").read_text().splitlines():
    if line.strip():
        h, _, name = line.partition("  ")
        final_sums[name.strip()] = h

raw, fin = {}, {}
shots: dict = {}
for n, name in NAMES.items():
    src = SHOTS / "src" / name
    f = SHOTS / "final" / f"{n}.png"
    st = STORE / "phoneScreenshots" / f"{n}.png"
    s_im = Image.open(src)
    f_im = Image.open(f)
    s_a, f_a = arr(s_im), arr(f_im)
    re = np.asarray(s_im.resize((864, 1920), Image.Resampling.LANCZOS)).astype(np.int16)
    d = np.abs(re - f_a)
    entry = {
        "src": str(src.relative_to(REPO)), "src_sha256": sha(src), "src_size": list(s_im.size), "src_mode": s_im.mode,
        "src_chunks": png_chunks(src),
        "final": str(f.relative_to(REPO)), "final_sha256": sha(f), "final_size": list(f_im.size), "final_mode": f_im.mode,
        "final_chunks": png_chunks(f),
        "store": str(st.relative_to(REPO)), "store_sha256": sha(st),
        "store_cmp_final_identical": st.read_bytes() == f.read_bytes(),
        "lanzos_mad": float(d.mean()), "lanzos_max_abs": int(d.max()),
        "src_alpha_min": int(s_a[..., 3].min()) if s_im.mode == "RGBA" else 255,
        "final_alpha_min": int(f_a[..., 3].min()) if f_im.mode == "RGBA" else 255,
        "exif_chunk": "eXIf" in png_chunks(f) or "eXIf" in png_chunks(src),
        "text_chunks": [c for c in png_chunks(f) + png_chunks(src) if c in ("tEXt", "iTXt", "zTXt", "eXIf")],
        "custody": {
            "src_in_SHA256SUMS": sums.get(f"reports/r3_shots/src/{name}") == sha(src),
            "final_in_SHA256SUMS": sums.get(f"reports/r3_shots/final/{n}.png") == sha(f),
            "src_in_verify_json": verify["shots"][str(n)]["source_sha256"] == sha(src),
            "final_in_verify_json": verify["shots"][str(n)]["final_sha256"] == sha(f),
            "store_in_FINAL_SET": final_sums.get(f"fastlane/metadata/android/en-US/images/phoneScreenshots/{n}.png") == sha(st),
        },
    }
    raw[n] = np.asarray(s_im.convert("RGB"))
    fin[n] = np.asarray(f_im.convert("RGB"))
    shots[n] = entry
res["screenshots"] = shots
res["SHA256SUMS_entries"] = len(sums)

# ---------------------------------------------------------------- 2. clock crops
def clock(n: int) -> dict:
    c = raw[n][0:72, 0:180].astype(np.float32)
    lum = c @ np.array([0.299, 0.587, 0.114], dtype=np.float32)
    bg = float(np.median(lum))
    fg_l = float(np.percentile(lum, 1)) if bg > 128 else float(np.percentile(lum, 99))
    fg = np.abs(lum - bg) > 60
    ys, xs = np.nonzero(fg)
    origin = [int(xs.min()), int(ys.min())]
    end = [int(xs.max()) + 1, int(ys.max()) + 1]
    half = (bg + fg_l) / 2
    mask = lum < half if bg > 128 else lum > half
    return {"bg_lum": round(bg, 1), "fg_lum": round(fg_l, 1), "origin": origin, "end": end,
            "mask": mask, "crop": c.astype(np.uint8), "mean_rgb": [round(float(x), 1) for x in c.reshape(-1, 3).mean(0)]}

clocks = {n: clock(n) for n in NAMES}
res["clock"] = {str(n): {k: v for k, v in clocks[n].items() if k not in ("mask", "crop")} for n in NAMES}
pairs = [(1, 2), (1, 3), (1, 4), (2, 3), (2, 4), (3, 4)]
res["clock_pairs"] = {}
for a, b in pairs:
    ra = raw[a][0:72, 0:180].astype(np.int16)
    rb = raw[b][0:72, 0:180].astype(np.int16)
    # registered tight glyph mask on the union bbox of the two origins
    x0 = min(clocks[a]["origin"][0], clocks[b]["origin"][0]); y0 = min(clocks[a]["origin"][1], clocks[b]["origin"][1])
    x1 = max(clocks[a]["end"][0], clocks[b]["end"][0]); y1 = max(clocks[a]["end"][1], clocks[b]["end"][1])
    xa = clocks[a]["mask"][y0:y1, x0:x1]; xb = clocks[b]["mask"][y0:y1, x0:x1]
    res["clock_pairs"][f"{a}_vs_{b}"] = {
        "raw_crop_mad": round(float(np.abs(ra - rb).mean()), 4),
        "raw_crop_max": int(np.abs(ra - rb).max()),
        "registered_mask_xor_px": int(np.logical_xor(xa, xb).sum()),
        "mask_px": [int(xa.sum()), int(xb.sum())],
    }
# right-hand status area (signal / battery) — position check only
res["status_right_pairs"] = {}
for a, b in pairs:
    ra = raw[a][0:72, 1000:1236].astype(np.int16); rb = raw[b][0:72, 1000:1236].astype(np.int16)
    res["status_right_pairs"][f"{a}_vs_{b}"] = round(float(np.abs(ra - rb).mean()), 4)
# OCR
try:
    import pytesseract
    ocr = {}
    for n in NAMES:
        im = Image.fromarray(clocks[n]["crop"]).resize((720, 288), Image.Resampling.LANCZOS)
        ocr[str(n)] = {"fixed_crop_x4": pytesseract.image_to_string(im, config="--psm 7").strip()}
    res["clock_ocr"] = ocr
except Exception as e:  # pragma: no cover
    res["clock_ocr"] = {"error": str(e)}

# ---------------------------------------------------------------- 3. page registration
def edges(a: np.ndarray) -> np.ndarray:
    g = a.astype(np.float32) @ np.array([0.299, 0.587, 0.114], dtype=np.float32)
    gx = ndimage.sobel(g, axis=1); gy = ndimage.sobel(g, axis=0)
    return np.hypot(gx, gy)

X0, X1, Y0, Y1 = 40, 1196, 264, 850
ref = raw[1][Y0 - 6:Y1 + 6, X0 - 6:X1 + 6]
ref_e = edges(ref)[6:-6, 6:-6]
reg = {}
for n in NAMES:
    cand = edges(raw[n][Y0 - 6:Y1 + 6, X0 - 6:X1 + 6])
    best = (-2, 0, 0); zero = None
    for dy in range(-5, 6):
        for dx in range(-5, 6):
            c = cand[6 + dy:6 + dy + (Y1 - Y0), 6 + dx:6 + dx + (X1 - X0)]
            r = float(np.corrcoef(ref_e.ravel(), c.ravel())[0, 1])
            if r > best[0]:
                best = (r, dx, dy)
            if dx == 0 and dy == 0:
                zero = r
    reg[str(n)] = {"best_ncc": round(best[0], 7), "best_shift": [best[1], best[2]], "zero_shift_ncc": round(zero, 7)}
res["page_registration"] = reg
res["static_header_raw_mad"] = {}
for a, b in [(1, 2), (1, 3), (1, 4), (3, 4)]:
    ra = raw[a][Y0:Y1, X0:X1].astype(np.int16); rb = raw[b][Y0:Y1, X0:X1].astype(np.int16)
    res["static_header_raw_mad"][f"{a}_vs_{b}"] = round(float(np.abs(ra - rb).mean()), 4)

# ---------------------------------------------------------------- 4. bars
bars = {}
for n in NAMES:
    a = raw[n]
    top = a[0:24].reshape(-1, 3).mean(0); bot = a[-24:].reshape(-1, 3).mean(0)
    bars[str(n)] = {"statusbar_mean_rgb_top24": [round(float(x), 1) for x in top],
                    "navbar_mean_rgb_bottom24": [round(float(x), 1) for x in bot]}
res["bars"] = bars

# ---------------------------------------------------------------- 5. ink
def exact_blue(a: np.ndarray) -> np.ndarray:
    return (a[..., 0] == INK[0]) & (a[..., 1] == INK[1]) & (a[..., 2] == INK[2])

ink: dict = {}
cb = (72, 1094, 1164, 1634)
c2 = raw[2][cb[1]:cb[3], cb[0]:cb[2]]
m2 = exact_blue(c2)
ys, xs = np.nonzero(m2)
edt = ndimage.distance_transform_edt(m2)
loc = (edt == ndimage.maximum_filter(edt, size=3)) & m2
w = 2 * edt[loc]
lab, ncomp = ndimage.label(m2)
ink["shot2_canvas"] = {
    "canvas": list(cb), "exact_blue_px": int(m2.sum()), "bbox_in_canvas": [int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1],
    "components": int(ncomp), "stroke_width_px_median_max": [round(float(np.median(w)), 2), round(float(w.max()), 2)],
    "stroke_width_px_p10_p90": [round(float(np.percentile(w, 10)), 2), round(float(np.percentile(w, 90)), 2)],
}
for n in (3, 4):
    m = exact_blue(raw[n])
    ys, xs = np.nonzero(m)
    ink[f"shot{n}"] = {"exact_blue_px": int(m.sum()), "bbox": [int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1]}
# geometric consistency: resample the shot-2 canvas ink mask into the shot-3 bbox
bx = ink["shot3"]["bbox"]; b2 = ink["shot2_canvas"]["bbox_in_canvas"]
sub = Image.fromarray((m2[b2[1]:b2[3], b2[0]:b2[2]] * 255).astype(np.uint8)).resize((bx[2] - bx[0], bx[3] - bx[1]), Image.Resampling.BILINEAR)
sm = np.asarray(sub) > 127
m3 = m3full = exact_blue(raw[3])[bx[1]:bx[3], bx[0]:bx[2]]
ink["shot2_ink_resampled_into_shot3_bbox_iou"] = round(float((sm & m3).sum() / (sm | m3).sum()), 4)
# line position: find the dark signature line row near y=1760 in shot 1
col = raw[1][1700:1800, 500:1100].astype(np.int16).mean(axis=(1, 2))
row = int(np.argmin(col)) + 1700
ink["signature_line_row_shot1"] = row
ink["shot3_ink_bottom_gap_to_line_px"] = row - ink["shot3"]["bbox"][3]
# Account holder field: difference between shot 1 and shot 3 inside the field box (raw coords ~ [100,930,620,1010])
fa = raw[1][925:1015, 100:625].astype(np.int16); fb = raw[3][925:1015, 100:625].astype(np.int16)
ink["account_holder_field_shot1_vs_shot3_mad"] = round(float(np.abs(fa - fb).mean()), 3)
res["ink"] = ink

# ---------------------------------------------------------------- 6. pairwise whole-frame differences (finals)
diffs = {}
for a, b in [(1, 2), (1, 3), (1, 4), (3, 4)]:
    d = np.abs(fin[a] - fin[b]).sum(axis=2)
    changed = d > 24
    rows = np.nonzero(changed.any(axis=1))[0]
    # row bands with changes
    bands = []
    if rows.size:
        start = prev = int(rows[0])
        for r in rows[1:]:
            r = int(r)
            if r > prev + 12:
                bands.append([start, prev]); start = r
            prev = r
        bands.append([start, prev])
    diffs[f"{a}_vs_{b}"] = {"changed_px_gt24": int(changed.sum()), "row_bands_with_changes": bands}
res["final_pairwise_diffs"] = diffs

# ---------------------------------------------------------------- 7. UI XML texts
import xml.etree.ElementTree as ET
ui = {}
for n in NAMES:
    tree = ET.parse(SHOTS / "ui" / f"shot{n}.xml")
    texts = []
    for node in tree.iter("node"):
        t = node.get("text") or ""; cd = node.get("content-desc") or ""
        if t or cd:
            texts.append((t or f"[{cd}]")[:60] + " " + node.get("bounds", ""))
    ui[str(n)] = texts
res["ui_texts"] = ui
saf = ET.parse(SHOTS / "ui" / "stabilized_saf.xml")
res["saf_picker_texts"] = [((n.get("text") or n.get("content-desc") or "")[:70] + " " + n.get("bounds", "")) for n in saf.iter("node") if (n.get("text") or n.get("content-desc"))][:25]
res["saf_picker_packages"] = sorted({n.get("package") for n in saf.iter("node") if n.get("package")})

# ---------------------------------------------------------------- 8. icon / feature graphic identity
def git_blob(commit: str, path: str) -> str | None:
    try:
        return hashlib.sha256(subprocess.run(["git", "show", f"{commit}:{path}"], cwd=REPO, capture_output=True, check=True).stdout).hexdigest()
    except subprocess.CalledProcessError:
        return None

art = {}
for f in ["icon.svg", "icon.png", "icon_48.png", "icon_144.png", "featureGraphic.png", "DejaVu_LICENSE_note.txt"]:
    p = ART / f
    rel = str(p.relative_to(REPO))
    art[f] = {"sha256": sha(p), "blob_at_HEAD": git_blob("HEAD", rel), "blob_at_ART2_commit": git_blob(ART2_COMMIT, rel),
              "size": list(Image.open(p).size) if f.endswith(".png") else None,
              "chunks": png_chunks(p) if f.endswith(".png") else None}
for f, sname in [("icon.png", "icon.png"), ("featureGraphic.png", "featureGraphic.png")]:
    st = STORE / sname
    art[f]["store_cmp_identical"] = st.read_bytes() == (ART / f).read_bytes()
    art[f]["store_sha256"] = sha(st)
res["art"] = art

OUT.mkdir(parents=True, exist_ok=True)
(OUT / "board_checks.json").write_text(json.dumps(res, indent=1, ensure_ascii=False))
print("written", OUT / "board_checks.json")
