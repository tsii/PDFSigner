#!/usr/bin/env python3
"""Pixel comparison and AC colour census for final C1 captures (no acceptance claim)."""
from __future__ import annotations

import hashlib
import json
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[3]
ACCEPTED = ROOT / "reports" / "close_c1" / "impl"
FINAL = ROOT / "reports" / "final_validation" / "c1"
NAMES = [
    "01_night_cold_loaded_p1.png",
    "02_night_placeholder.png",
    "03_night_page_boundary_gap_peep.png",
    "04_night_live_toggle.png",
    "05_light_before_toggle_reference.png",
    "05_light_regression.png",
]


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def rgb(path: Path) -> np.ndarray:
    return np.array(Image.open(path).convert("RGB"))


def diff_stats(a: np.ndarray, b: np.ndarray) -> dict[str, object]:
    delta = np.abs(a.astype(np.int16) - b.astype(np.int16))
    different = np.any(delta != 0, axis=2)
    ys, xs = np.where(different)
    regions = {}
    for name, y0, y1 in (("status_chrome", 0, 240), ("page_window", 240, 2076), ("dock_nav", 2076, 2748)):
        part = different[y0:y1]
        py, px = np.where(part)
        regions[name] = {
            "different_pixels": int(part.sum()),
            "bbox": [int(px.min()), int(py.min() + y0), int(px.max()), int(py.max() + y0)] if len(px) else None,
        }
    return {
        "different_pixels": int(different.sum()),
        "different_percent": float(different.mean() * 100),
        "mad_rgb": float(delta.mean()),
        "max_channel_delta": int(delta.max()),
        "bbox_xyxy": [int(xs.min()), int(ys.min()), int(xs.max()), int(ys.max())] if len(xs) else None,
        "regions": regions,
    }


def hexcol(pixel: np.ndarray) -> str:
    return "#" + "".join(f"{int(v):02X}" for v in pixel)


def samples(im: np.ndarray, points: dict[str, tuple[int, int]]) -> dict[str, str]:
    return {name: hexcol(im[y, x]) for name, (x, y) in points.items()}


def runs_at_x(im: np.ndarray, x: int = 618, y0: int = 240, y1: int = 2078) -> list[dict[str, object]]:
    runs = []
    start = y0
    previous = im[y0, x].copy()
    for y in range(y0 + 1, y1 + 1):
        current = im[y, x] if y < y1 else None
        if current is None or not np.array_equal(current, previous):
            if y - start >= 2:
                runs.append({"y0": start, "y1": y - 1, "rgb": hexcol(previous)})
            start = y
            if current is not None:
                previous = current.copy()
    return runs


def interior_census(im: np.ndarray) -> dict[str, int]:
    crop = im[267:2007, 3:1233]
    return {
        "white_pixels": int((crop == 255).all(axis=2).sum()),
        "placeholder_2B2930_pixels": int((crop == np.array([0x2B, 0x29, 0x30])).all(axis=2).sum()),
    }


def placeholder_census(im: np.ndarray) -> dict[str, object]:
    page = im[240:2076, 0:1236].astype(np.int16)
    forbidden_colours = [(255, 255, 255), (0xE8, 0xE8, 0xE8), (0xFE, 0xF7, 0xFF), (0xCA, 0xC4, 0xD0), (0xD0, 0xCA, 0xD1)]
    mask = np.zeros(page.shape[:2], dtype=bool)
    for colour in forbidden_colours:
        mask |= (np.abs(page - np.array(colour, dtype=np.int16)) <= 12).all(axis=2)
    return {
        "region": "every pixel x=0..1235,y=240..2075",
        "max_channel": int(page.max()),
        "forbidden_pixels_within_12": int(mask.sum()),
        "samples": samples(
            im,
            {
                "page_618_300": (618, 300),
                "page_618_600": (618, 600),
                "page_200_300": (200, 300),
                "page_1100_1600": (1100, 1600),
                "window_618_250": (618, 250),
                "top_outline_618_265": (618, 265),
                "left_outline_0_1000": (0, 1000),
                "skeleton_x400_y351": (400, 351),
                "skeleton_x400_y360": (400, 360),
                "peep_618_2075": (618, 2075),
            },
        ),
    }


def main() -> None:
    final_arrays = {name: rgb(FINAL / name) for name in NAMES}
    accepted_arrays = {name: rgb(ACCEPTED / name) for name in NAMES}
    result: dict[str, object] = {
        "attempt_id": "C1R3-20261205T231254Z-1819909",
        "method": "Pillow RGB exact pixel inequality; MAD is mean absolute channel delta; no board acceptance claimed",
        "files": {},
        "comparisons_to_accepted": {},
        "internal_comparisons": {},
        "measurements": {},
    }
    for name in NAMES:
        result["files"][name] = {
            "accepted_sha256": sha256(ACCEPTED / name),
            "final_sha256": sha256(FINAL / name),
            "byte_identical": (ACCEPTED / name).read_bytes() == (FINAL / name).read_bytes(),
            "final_size": list(Image.open(FINAL / name).size),
            "final_mode": Image.open(FINAL / name).mode,
            "final_min_alpha": int(np.array(Image.open(FINAL / name).convert("RGBA"))[:, :, 3].min()),
        }
        result["comparisons_to_accepted"][name] = diff_stats(accepted_arrays[name], final_arrays[name])
    result["comparisons_to_accepted"]["02_vs_accepted_rec_slow1_f0046"] = diff_stats(
        rgb(ACCEPTED / "rec_slow1_placeholder_f0046.png"), final_arrays["02_night_placeholder.png"]
    )
    result["internal_comparisons"] = {
        "04_night_live_toggle_vs_01_night_cold_loaded_p1": diff_stats(
            final_arrays["01_night_cold_loaded_p1.png"], final_arrays["04_night_live_toggle.png"]
        ),
        "05_light_regression_vs_05_light_before_toggle_reference": diff_stats(
            final_arrays["05_light_before_toggle_reference.png"], final_arrays["05_light_regression.png"]
        ),
    }
    common_night = {
        "window_618_250": (618, 250),
        "top_outline_618_265": (618, 265),
        "paper_618_300": (618, 300),
        "paper_618_600": (618, 600),
        "paper_618_1000": (618, 1000),
        "paper_100_1000": (100, 1000),
        "bottom_outline_618_2011": (618, 2011),
        "shadow_618_2015": (618, 2015),
        "gap_618_2020": (618, 2020),
        "peep_618_2050": (618, 2050),
        "peep_618_2075": (618, 2075),
        "left_outline_0_1000": (0, 1000),
        "right_outline_1234_1000": (1234, 1000),
        "dock_rule_618_2076": (618, 2076),
    }
    for name in ("01_night_cold_loaded_p1.png", "03_night_page_boundary_gap_peep.png", "04_night_live_toggle.png"):
        result["measurements"][name] = {
            "samples": samples(final_arrays[name], common_night),
            "x618_runs": runs_at_x(final_arrays[name]),
        }
        if name != "03_night_page_boundary_gap_peep.png":
            result["measurements"][name]["interior_census_x3_1232_y267_2006"] = interior_census(final_arrays[name])
    result["measurements"]["05_light_before_toggle_reference.png"] = {
        "samples": samples(
            final_arrays["05_light_before_toggle_reference.png"],
            common_night | {"historical_centred_edge_618_265": (618, 265)},
        ),
        "x618_runs": runs_at_x(final_arrays["05_light_before_toggle_reference.png"]),
    }
    result["measurements"]["05_light_regression.png"] = result["measurements"]["05_light_before_toggle_reference.png"]
    result["measurements"]["02_night_placeholder.png"] = placeholder_census(final_arrays["02_night_placeholder.png"])
    (FINAL / "comparison.json").write_text(json.dumps(result, indent=2) + "\n")
    print(json.dumps({
        "comparisons": result["comparisons_to_accepted"],
        "internal": result["internal_comparisons"],
        "placeholder": result["measurements"]["02_night_placeholder.png"],
    }, indent=2))


if __name__ == "__main__":
    main()
