#!/usr/bin/env python3
"""D1 / OWED-FR15-SEAM: pixel evidence for real-bitmap tile-dst seams.

Read-only over existing screenshots. No emulator, product code, or build is touched.
Coordinates are absolute screenshot pixels on the 1236x2748 emulator-5560 surface.
The residual test asks whether a row is a coherent bright line: target luminance
above BOTH vertical neighbours. Natural text edges rarely satisfy that on both sides;
a one-pixel compositing leak does, at the tile-dst pitch.
"""
from __future__ import annotations

import hashlib
import json
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "reports" / "close_d1"

CASES = [
    {
        "id": "fw4_fit_p1",
        "path": "reports/t14fr1516/e2e/s6_fit_start.png",
        "page_rect": [0, 264, 1236, 1862],
        "rows": [780, 781, 782, 1297, 1298, 1299, 1815],
        "seam_rows": [781, 1298],
        "blank_rows": [1815],
        "samples": [[81, 781], [206, 781], [267, 1298]],
    },
    {
        "id": "multipage_p2_fit_pre_pinch",
        "path": "reports/t14fr1516/t14r/raw/f15_pre.png",
        "page_rect": [0, 296, 1236, 2044],
        "rows": [826, 827, 828, 829, 830, 1359, 1890, 1891],
        "seam_rows": [828],
        "blank_rows": [1359, 1890, 1891],
        "samples": [[152, 828], [197, 828], [500, 828]],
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


def row_metrics(gray: np.ndarray, y: int, x0: int = 2, x1: int = 1234) -> dict:
    up, row, down = gray[y - 1], gray[y], gray[y + 1]
    residual = row[x0:x1] - np.maximum(up[x0:x1], down[x0:x1])
    same_neighbours = up[x0:x1] == down[x0:x1]
    return {
        "row": y,
        "mean_green": round(float(row[x0:x1].mean()), 3),
        "pixels_gt_2_above_both_neighbours": int((residual > 2).sum()),
        "pixels_gt_10_above_both_neighbours": int((residual > 10).sum()),
        "positive_residual_sum": int(np.maximum(residual, 0).sum()),
        "equal_neighbours_and_gt_10": int((same_neighbours & (residual > 10)).sum()),
        "equal_neighbours_and_plus_13_17": int(
            (same_neighbours & (residual >= 13) & (residual <= 17)).sum()
        ),
        "equal_neighbours_and_plus_55_70": int(
            (same_neighbours & (residual >= 55) & (residual <= 70)).sum()
        ),
        "max_residual": int(residual.max()),
    }


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    report = {"attempt_id": "D1-SEAM-20261204T123941Z", "cases": []}
    for case in CASES:
        path = ROOT / case["path"]
        rgba = np.array(Image.open(path).convert("RGBA"))
        gray = rgba[:, :, 1].astype(np.int16)  # exact green byte; page content is neutral
        x0, y0, x1, y1 = case["page_rect"]
        page = rgba[y0:y1, x0:x1, :3]
        e8 = np.all(page == 0xE8, axis=2)
        ee = np.all(page == 0xEE, axis=2)
        rows = [row_metrics(gray, y) for y in case["rows"]]
        placeholder_by_row = [
            {
                "row": y,
                "E8E8E8_pixels_x2_1233": int(np.all(rgba[y, 2:1234, :3] == 0xE8, axis=1).sum()),
                "EEEEEE_pixels_x2_1233": int(np.all(rgba[y, 2:1234, :3] == 0xEE, axis=1).sum()),
            }
            for y in case["rows"]
        ]
        samples = []
        for x, y in case["samples"]:
            samples.append(
                {
                    "x": x,
                    "row": y,
                    "above_rgba": rgba[y - 1, x].tolist(),
                    "at_rgba": rgba[y, x].tolist(),
                    "below_rgba": rgba[y + 1, x].tolist(),
                }
            )
        report["cases"].append(
            {
                "id": case["id"],
                "path": case["path"],
                "sha256": sha256(path),
                "bytes": path.stat().st_size,
                "page_rect_xyxy": case["page_rect"],
                "row_metrics_green_channel_x2_1233": rows,
                "placeholder_by_row": placeholder_by_row,
                "seam_rows": case["seam_rows"],
                "blank_rows": case["blank_rows"],
                "samples": samples,
                "placeholder_check": {
                    "E8E8E8_pixels_in_page": int(e8.sum()),
                    "E8E8E8_max_pixels_in_one_row": int(e8.sum(axis=1).max()),
                    "E8E8E8_longest_horizontal_run": max(
                        longest_true_run(row) for row in e8
                    ),
                    "EEEEEE_pixels_in_page": int(ee.sum()),
                    "EEEEEE_max_pixels_in_one_row": int(ee.sum(axis=1).max()),
                },
            }
        )

        # Lossless nearest-neighbour evidence crops: no enhancement of pixel values.
        if case["id"] == "fw4_fit_p1":
            crop_box, name = (60, 770, 370, 794), "fw4_fit_p1_row781_crop.png"
        else:
            crop_box, name = (140, 817, 390, 841), "multipage_p2_row828_crop.png"
        crop = Image.open(path).convert("RGBA").crop(crop_box)
        crop.resize((crop.width * 4, crop.height * 4), Image.Resampling.NEAREST).save(OUT / name)

    (OUT / "seam_metrics.json").write_text(json.dumps(report, indent=2) + "\n")
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()