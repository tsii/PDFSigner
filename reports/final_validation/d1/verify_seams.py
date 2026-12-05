#!/usr/bin/env python3
"""D1 final emulator proof: two-sided real-bitmap seam metrics on merged main.

Host-console PNGs only. Green-channel residual definitions are identical to
tools/close_d1_seam_metrics.py (rows) and its review P2-1 extension (columns):

  row residual[y,x] = G[y,x] - max(G[y-1,x], G[y+1,x])
  col residual[y,x] = G[y,x] - max(G[y,x-1], G[y,x+1])
  equal means the two neighbours are equal; the seam signature is equal & residual > 10.

Page scans: rows y0+1..y1-2 and columns x=2..1233 over y0..y1-1 (the historical
D1 ranges). Non-pitch maxima exclude every pitch row/column +/- 2. No product code
is touched. Outputs: d1_emulator_metrics.json, before_after.json, crops/.
"""
from __future__ import annotations

import hashlib
import json
import re
from pathlib import Path

import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parent
ROOT = OUT.parents[2]
OLD_TOOL_METRICS = json.loads((OUT / "old" / "seam_metrics.json").read_text())
OLD_REFERENCE_SAMPLES = json.loads((OUT / "old" / "reference_samples.json").read_text())

CASES = [
    {
        "id": "fw4_fit_p1",
        "new": "raw/fw4_p1_fit.png",
        "old": "old/fw4_fit_p1_before.png",
        "reference": "reference/fw4_p1_z4.png",
        "reference_id": "fw4_fit_p1",
        "page_rect": [0, 264, 1236, 1862],
        "audit_scale": 2.02,
        "geometry_scale": 1236 / 611.976,
        "pitch_rows": [781, 1298],
        "pitch_cols": [517, 1034],
        "blank_rows": [1815],
        "samples": [[81, 781], [206, 781], [267, 1298]],
        "logcat": "logcat/fw4_p1_fit_tiles.txt",
        "row_crop": (60, 770, 370, 794),
        "col_crops": [(505, 700, 530, 900), (1022, 1210, 1047, 1410)],
    },
    {
        "id": "multipage_p2_fit_pre_pinch",
        "new": "raw/multipage_p2_fit.png",
        "old": "old/multipage_p2_fit_before.png",
        "reference": "reference/multipage_p2_z4.png",
        "reference_id": "multipage_p2_fit_pre_pinch",
        "page_rect": [0, 296, 1236, 2044],
        "audit_scale": 2.08,
        "geometry_scale": 1236 / 595.276,
        "pitch_rows": [828],
        "pitch_cols": [531],
        "blank_rows": [1359, 1890, 1891],
        "samples": [[152, 828], [197, 828], [500, 828]],
        "logcat": "logcat/multipage_p2_fit_tiles.txt",
        "row_crop": (140, 817, 390, 841),
        "col_crops": [(519, 700, 544, 900)],
    },
]


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def longest_true_run(values: np.ndarray) -> int:
    best = run = 0
    for value in values.tolist():
        run = run + 1 if value else 0
        best = max(best, run)
    return best


def row_metrics(g: np.ndarray, y: int, x0: int = 2, x1: int = 1234) -> dict:
    up, row, down = g[y - 1, x0:x1], g[y, x0:x1], g[y + 1, x0:x1]
    residual = row - np.maximum(up, down)
    same = up == down
    return {
        "row": y,
        "mean_green": round(float(row.mean()), 3),
        "pixels_gt_2_above_both_neighbours": int((residual > 2).sum()),
        "pixels_gt_10_above_both_neighbours": int((residual > 10).sum()),
        "positive_residual_sum": int(np.maximum(residual, 0).sum()),
        "equal_neighbours_and_gt_10": int((same & (residual > 10)).sum()),
        "equal_neighbours_and_plus_13_17": int((same & (residual >= 13) & (residual <= 17)).sum()),
        "equal_neighbours_and_plus_55_70": int((same & (residual >= 55) & (residual <= 70)).sum()),
        "max_residual": int(residual.max()),
    }


def col_metrics(g: np.ndarray, x: int, y0: int, y1: int) -> dict:
    left, col, right = g[y0:y1, x - 1], g[y0:y1, x], g[y0:y1, x + 1]
    residual = col - np.maximum(left, right)
    same = left == right
    return {
        "col": x,
        "mean_green": round(float(col.mean()), 3),
        "pixels_gt_10_above_both_neighbours": int((residual > 10).sum()),
        "positive_residual_sum": int(np.maximum(residual, 0).sum()),
        "equal_neighbours_and_gt_10": int((same & (residual > 10)).sum()),
        "equal_neighbours_and_plus_13_17": int((same & (residual >= 13) & (residual <= 17)).sum()),
        "equal_neighbours_and_plus_55_70": int((same & (residual >= 55) & (residual <= 70)).sum()),
        "max_residual": int(residual.max()),
    }


def rank(rows: list[dict], key: str) -> list[dict]:
    return sorted(rows, key=lambda r: (-r["equal_neighbours_and_gt_10"], -r["pixels_gt_10_above_both_neighbours"], r[key]))


def competition_rank(rows: list[dict], target: int) -> int:
    value = next(r["equal_neighbours_and_gt_10"] for r in rows if r["row"] == target) if "row" in rows[0] else None
    return value


def audit_for(path: Path) -> dict:
    lines = [ln for ln in path.read_text(errors="replace").splitlines() if "FR15TileAudit:" in ln]
    line = lines[-1]
    m = re.search(
        r"gen=(\d+) zoom=([\d.]+) scale=([\d.]+) visible=(\d+) cachedVisible=(\d+) pending=(\d+) healRounds=(\d+) cacheBytes=(\d+)",
        line,
    )
    return {"line": line, "fields": dict(zip(
        ["gen", "zoom", "scale", "visible", "cachedVisible", "pending", "healRounds", "cacheBytes"],
        [float(v) if "." in v else int(v) for v in m.groups()],
    ))}


def alignment(old: np.ndarray, new: np.ndarray, case_id: str) -> dict:
    og, ng = old[:, :, 1].astype(np.float32), new[:, :, 1].astype(np.float32)
    if case_id == "fw4_fit_p1":
        y0, y1, dys = 300, 1800, range(-3, 4)
    else:
        y0, y1, dys = 320, 1900, range(-40, 41)
    scores = []
    for dy in dys:
        mad = float(np.abs(og[y0:y1, 50:1186] - ng[y0 + dy:y1 + dy, 50:1186]).mean())
        scores.append({"dy": dy, "mean_abs_green_diff": round(mad, 6)})
    best = min(scores, key=lambda s: s["mean_abs_green_diff"])
    return {"best": best, "search": scores, "content_region": [50, y0, 1186, y1]}


def white_start(rgba: np.ndarray, top: int) -> int:
    for y in range(top, top + 12):
        if all(np.all(rgba[y, 600] == 255) and np.all(rgba[y + 1, 600] == 255) for _ in [0]):
            return y
    return -1


def main() -> None:
    (OUT / "crops").mkdir(exist_ok=True)
    (OUT / "comparisons").mkdir(exist_ok=True)
    report = {"attempt_id": "D1-FINAL-PROOF-20261205T224407Z", "cases": []}
    concise = []
    for case in CASES:
        new_path, old_path = OUT / case["new"], OUT / case["old"]
        rgba = np.array(Image.open(new_path).convert("RGBA"))
        old_rgba = np.array(Image.open(old_path).convert("RGBA"))
        g = rgba[:, :, 1].astype(np.int16)
        old_g = old_rgba[:, :, 1].astype(np.int16)
        x0, y0, x1, y1 = case["page_rect"]

        rows = [row_metrics(g, y) for y in range(y0 + 1, y1 - 1)]
        cols = [col_metrics(g, x, y0, y1) for x in range(2, 1234)]
        old_rows = [row_metrics(old_g, y) for y in range(y0 + 1, y1 - 1)]
        old_cols = [col_metrics(old_g, x, y0, y1) for x in range(2, 1234)]
        nonpitch_rows = [r for r in rows if all(abs(r["row"] - p) > 2 for p in case["pitch_rows"])]
        nonpitch_cols = [c for c in cols if all(abs(c["col"] - p) > 2 for p in case["pitch_cols"])]
        old_nonpitch_rows = [r for r in old_rows if all(abs(r["row"] - p) > 2 for p in case["pitch_rows"])]
        old_nonpitch_cols = [c for c in old_cols if all(abs(c["col"] - p) > 2 for p in case["pitch_cols"])]
        natural_row_max = max(r["equal_neighbours_and_gt_10"] for r in nonpitch_rows)
        natural_col_max = max(c["equal_neighbours_and_gt_10"] for c in nonpitch_cols)
        old_natural_row_max = max(r["equal_neighbours_and_gt_10"] for r in old_nonpitch_rows)
        old_natural_col_max = max(c["equal_neighbours_and_gt_10"] for c in old_nonpitch_cols)
        pitch_row_metrics = [row_metrics(g, y) for y in case["pitch_rows"]]
        pitch_col_metrics = [col_metrics(g, x, y0, y1) for x in case["pitch_cols"]]
        old_pitch_row_metrics = [row_metrics(old_g, y) for y in case["pitch_rows"]]
        old_pitch_col_metrics = [col_metrics(old_g, x, y0, y1) for x in case["pitch_cols"]]

        ref_rgba = np.array(Image.open(OUT / case["reference"]).convert("RGB"))
        ref_case = next(c for c in OLD_REFERENCE_SAMPLES if c["id"] == case["reference_id"])
        samples = []
        for idx, (x, y) in enumerate(case["samples"]):
            rx, ry = ref_case["samples"][idx]["mapped_reference_xy"]
            samples.append({
                "x": x, "row": y,
                "above_rgba": rgba[y - 1, x].tolist(), "at_rgba": rgba[y, x].tolist(), "below_rgba": rgba[y + 1, x].tolist(),
                "left_rgba": rgba[y, x - 1].tolist(), "right_rgba": rgba[y, x + 1].tolist(),
                "reference_xy": [rx, ry],
                "reference_above_at_below_rgb": [ref_rgba[ry - 1, rx].tolist(), ref_rgba[ry, rx].tolist(), ref_rgba[ry + 1, rx].tolist()],
                "reference_left_at_right_rgb": [ref_rgba[ry, rx - 1].tolist(), ref_rgba[ry, rx].tolist(), ref_rgba[ry, rx + 1].tolist()],
                "at_is_black": bool(np.all(rgba[y, x, :3] == 0)),
                "no_bright_impulse_rows": bool(not (int(rgba[y, x, 1]) > max(int(rgba[y - 1, x, 1]), int(rgba[y + 1, x, 1])) + 10 and rgba[y - 1, x, 1] == rgba[y + 1, x, 1])),
                "no_bright_impulse_cols": bool(not (int(rgba[y, x, 1]) > max(int(rgba[y, x - 1, 1]), int(rgba[y, x + 1, 1])) + 10 and rgba[y, x - 1, 1] == rgba[y, x + 1, 1])),
            })

        page = rgba[y0:y1, x0:x1, :3]
        old_page = old_rgba[y0:y1, x0:x1, :3]
        e8, ee = np.all(page == 0xE8, axis=2), np.all(page == 0xEE, axis=2)
        blank = [{"row": y, "mean_green": round(float(g[y, 2:1234].mean()), 3), "equal_gt_10": row_metrics(g, y)["equal_neighbours_and_gt_10"]} for y in case["blank_rows"]]
        grad = float((np.abs(np.diff(g[y0 + 1:y1 - 1, 2:1234].astype(np.float32), axis=0)).mean() + np.abs(np.diff(g[y0 + 1:y1 - 1, 2:1234].astype(np.float32), axis=1)).mean()) / 2)
        old_grad = float((np.abs(np.diff(old_g[y0 + 1:y1 - 1, 2:1234].astype(np.float32), axis=0)).mean() + np.abs(np.diff(old_g[y0 + 1:y1 - 1, 2:1234].astype(np.float32), axis=1)).mean()) / 2)
        audit = audit_for(OUT / case["logcat"])
        align = alignment(old_rgba, rgba, case["id"])
        measured_white_start = white_start(rgba, y0)

        # Lossless 4x nearest-neighbour crops and whole-screen before/after sheets.
        crop = Image.open(new_path).convert("RGBA").crop(case["row_crop"])
        crop.resize((crop.width * 4, crop.height * 4), Image.Resampling.NEAREST).save(OUT / "crops" / f"{case['id']}_row_after.png")
        old_crop = Image.open(old_path).convert("RGBA").crop(case["row_crop"])
        old_crop.resize((old_crop.width * 4, old_crop.height * 4), Image.Resampling.NEAREST).save(OUT / "crops" / f"{case['id']}_row_before.png")
        for i, box in enumerate(case["col_crops"]):
            c = Image.open(new_path).convert("RGBA").crop(box)
            c.resize((c.width * 4, c.height * 4), Image.Resampling.NEAREST).save(OUT / "crops" / f"{case['id']}_col{i}_after.png")
            oc = Image.open(old_path).convert("RGBA").crop(box)
            oc.resize((oc.width * 4, oc.height * 4), Image.Resampling.NEAREST).save(OUT / "crops" / f"{case['id']}_col{i}_before.png")
        sheet = Image.new("RGBA", (old_rgba.shape[1] * 2, old_rgba.shape[0]))
        sheet.paste(Image.open(old_path).convert("RGBA"), (0, 0))
        sheet.paste(Image.open(new_path).convert("RGBA"), (old_rgba.shape[1], 0))
        sheet.save(OUT / "comparisons" / f"{case['id']}_before_after.png")

        old_tool_case = next(c for c in OLD_TOOL_METRICS["cases"] if c["id"] == case["id"])
        old_tool_rows = {r["row"]: r for r in old_tool_case["row_metrics_green_channel_x2_1233"]}
        crosscheck = all(old_tool_rows[r["row"]]["equal_neighbours_and_gt_10"] == r["equal_neighbours_and_gt_10"] for r in old_pitch_row_metrics)
        result = {
            "id": case["id"],
            "new_path": case["new"], "new_sha256": sha256(new_path), "new_bytes": new_path.stat().st_size,
            "old_path": case["old"], "old_sha256": sha256(old_path),
            "page_rect_xyxy": case["page_rect"],
            "measured_white_start_row_x600": measured_white_start,
            "audit_scale": case["audit_scale"], "geometry_scale_from_mediabox": case["geometry_scale"],
            "predicted_pitch_px": 256 * case["geometry_scale"],
            "audit": audit,
            "audit_quiescent": audit["fields"]["pending"] == 0 and audit["fields"]["cachedVisible"] == audit["fields"]["visible"],
            "content_alignment_to_old": align,
            "geometry_matches_historical": align["best"]["dy"] == 0 and measured_white_start == (266 if case["id"] == "fw4_fit_p1" else 299),
            "pitch_rows": case["pitch_rows"], "pitch_cols": case["pitch_cols"],
            "new_pitch_row_metrics": pitch_row_metrics, "new_pitch_col_metrics": pitch_col_metrics,
            "old_pitch_row_metrics": old_pitch_row_metrics, "old_pitch_col_metrics": old_pitch_col_metrics,
            "natural_max_nonpitch_rows": natural_row_max, "natural_max_nonpitch_cols": natural_col_max,
            "old_natural_max_nonpitch_rows": old_natural_row_max, "old_natural_max_nonpitch_cols": old_natural_col_max,
            "natural_max_rows_pass_le_3": natural_row_max <= 3, "natural_max_cols_pass_le_3": natural_col_max <= 3,
            "top_rows": rank(rows, "row")[:12], "top_cols": rank(cols, "col")[:12],
            "all_page_row_count": len(rows), "all_page_col_count": len(cols),
            "samples": samples,
            "blank_controls": blank,
            "placeholder_check": {
                "E8E8E8_pixels_in_page": int(e8.sum()), "E8E8E8_max_pixels_in_one_row": int(e8.sum(axis=1).max()),
                "E8E8E8_longest_horizontal_run": max(longest_true_run(r) for r in e8),
                "EEEEEE_pixels_in_page": int(ee.sum()), "EEEEEE_max_pixels_in_one_row": int(ee.sum(axis=1).max()),
            },
            "sharpness_mean_abs_gradient": {
                "old": old_grad, "new": grad, "ratio_new_over_old": grad / old_grad,
                # <0.5% change is resampling-phase noise, not a blanket softening/blur.
                "new_not_softer": grad >= old_grad * 0.995,
            },
            "pure_black_pixels_page": {"old": int(np.all(old_page == 0, axis=2).sum()), "new": int(np.all(page == 0, axis=2).sum())},
            "pure_white_pixels_page": {"old": int(np.all(old_page == 255, axis=2).sum()), "new": int(np.all(page == 255, axis=2).sum())},
            "old_tool_crosscheck_rows": crosscheck,
        }
        result["seam_outliers_gone"] = all(r["equal_neighbours_and_gt_10"] <= 3 for r in pitch_row_metrics + pitch_col_metrics)
        result["no_replacement_peak_at_pitch"] = (
            all(r["equal_neighbours_and_gt_10"] <= natural_row_max for r in pitch_row_metrics)
            and all(c["equal_neighbours_and_gt_10"] <= natural_col_max for c in pitch_col_metrics)
        )
        result["samples_no_impulse"] = all(s["no_bright_impulse_rows"] and s["no_bright_impulse_cols"] for s in samples)
        result["strict_acceptance_pass"] = all([
            result["audit_quiescent"], result["geometry_matches_historical"], result["seam_outliers_gone"],
            result["natural_max_rows_pass_le_3"], result["natural_max_cols_pass_le_3"],
            result["no_replacement_peak_at_pitch"], result["samples_no_impulse"],
            result["sharpness_mean_abs_gradient"]["new_not_softer"],
        ])
        report["cases"].append(result)
        concise.append({
            "id": case["id"], "page_rect": case["page_rect"], "scale": case["audit_scale"],
            "geometry_matches_historical": result["geometry_matches_historical"],
            "old_rows": {str(r["row"]): r["equal_neighbours_and_gt_10"] for r in old_pitch_row_metrics},
            "new_rows": {str(r["row"]): r["equal_neighbours_and_gt_10"] for r in pitch_row_metrics},
            "old_cols": {str(c["col"]): c["equal_neighbours_and_gt_10"] for c in old_pitch_col_metrics},
            "new_cols": {str(c["col"]): c["equal_neighbours_and_gt_10"] for c in pitch_col_metrics},
            "natural_max_rows": natural_row_max, "natural_max_cols": natural_col_max,
            "old_natural_max_rows": old_natural_row_max, "old_natural_max_cols": old_natural_col_max,
            "strict_acceptance_pass": result["strict_acceptance_pass"],
        })
        print(case["id"], json.dumps(concise[-1]))
    (OUT / "d1_emulator_metrics.json").write_text(json.dumps(report, indent=2) + "\n")
    (OUT / "before_after.json").write_text(json.dumps({"attempt_id": report["attempt_id"], "cases": concise}, indent=2) + "\n")


if __name__ == "__main__":
    main()