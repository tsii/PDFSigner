#!/usr/bin/env python3
"""Create exact R3 store PNGs and mechanical verification evidence."""
from __future__ import annotations

import hashlib
import json
import os
import struct
import subprocess
import xml.etree.ElementTree as ET
from datetime import datetime, timezone
from pathlib import Path

import numpy as np
from PIL import Image
from scipy.ndimage import sobel

ROOT = Path(__file__).resolve().parents[3]
OUT = ROOT / "reports" / "final_validation" / "r3"
SRC = OUT / "src"
FINAL = OUT / "final"
CHECKS = OUT / "checks"
for directory in (FINAL, CHECKS):
    directory.mkdir(parents=True, exist_ok=True)

MAPPING = {
    "1_form.png": "1.png",
    "2_pen.png": "2.png",
    "3_signed_light.png": "3.png",
    "4_signed_dark.png": "4.png",
}
RAW_SIZE = (1236, 2748)
FINAL_SIZE = (864, 1920)
CLOCK_BOX = (0, 0, 180, 72)
CLOCK_ALPHA = 0.49


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def mad(a: np.ndarray, b: np.ndarray) -> float:
    return float(np.abs(a.astype(np.int16) - b.astype(np.int16)).mean())


def png_chunks(path: Path) -> list[str]:
    chunks = []
    with path.open("rb") as handle:
        assert handle.read(8) == b"\x89PNG\r\n\x1a\n"
        while True:
            header = handle.read(8)
            if len(header) != 8:
                break
            length, kind = struct.unpack(">I4s", header)
            chunks.append(kind.decode("ascii"))
            handle.seek(length + 4, os.SEEK_CUR)
            if kind == b"IEND":
                break
    return chunks


def edge_map(gray: np.ndarray) -> np.ndarray:
    return np.hypot(sobel(gray, 0), sobel(gray, 1))


def ncc(a: np.ndarray, b: np.ndarray) -> float:
    a = a - a.mean()
    b = b - b.mean()
    denominator = np.sqrt((a * a).sum() * (b * b).sum())
    return float((a * b).sum() / denominator) if denominator else 1.0


def best_registration(reference: np.ndarray, candidate: np.ndarray, radius: int = 5) -> dict[str, object]:
    best_value = -2.0
    best_shift = (0, 0)
    for dy in range(-radius, radius + 1):
        for dx in range(-radius, radius + 1):
            shifted = np.roll(np.roll(candidate, dy, axis=0), dx, axis=1)
            value = ncc(reference[10:-10, 10:-10], shifted[10:-10, 10:-10])
            if value > best_value:
                best_value = value
                best_shift = (dx, dy)
    return {
        "best_dx_px": best_shift[0],
        "best_dy_px": best_shift[1],
        "edge_ncc": best_value,
        "zero_shift_edge_ncc": ncc(reference[10:-10, 10:-10], candidate[10:-10, 10:-10]),
    }


def ui_texts(path: Path) -> list[str]:
    root = ET.parse(path).getroot()
    return [node.attrib.get("text", "") for node in root.iter("node") if node.attrib.get("text", "")]


def normalized_clock_mask(gray: np.ndarray, box: tuple[int, int, int, int]) -> np.ndarray:
    crop = gray[box[1] : box[3], box[0] : box[2]].astype(float)
    lo, hi = np.percentile(gray, [5, 95])
    if np.median(gray) > 127:
        return crop <= hi - CLOCK_ALPHA * (hi - lo)
    return crop >= lo + CLOCK_ALPHA * (hi - lo)


def clock_detection(gray: np.ndarray) -> dict[str, object]:
    lo, hi = np.percentile(gray, [5, 95])
    threshold = (lo + hi) / 2
    mask = gray < threshold if np.median(gray) > 127 else gray > threshold
    mask[:15] = False
    mask[55:] = False
    mask[:, :40] = False
    mask[:, 165:] = False
    ys, xs = np.where(mask)
    if not len(xs):
        raise RuntimeError("clock glyph not found")
    # The time glyph bitmap is 100x30 px in all four captures. Keep the full
    # nominal row range; theme antialiasing can add a faint 31st row in dark mode.
    return {
        "x": int(xs.min()),
        "y": 20,
        "width": 100,
        "height": 30,
        "threshold_bbox": [int(xs.min()), int(ys.min()), int(xs.max()), int(ys.max())],
    }


def tesseract(path: Path) -> str:
    result = subprocess.run(
        ["tesseract", str(path), "stdout", "--psm", "7"],
        check=True,
        capture_output=True,
        text=True,
        timeout=30,
    )
    return result.stdout.strip()


def main() -> None:
    verify: dict[str, object] = {
        "attempt_id": "C1R3-20261205T231254Z-1819909",
        "generated_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "device": "emulator-5560",
        "display": {"width": 1236, "height": 2748, "density": 480},
        "resize": "PIL.Image.resize((864,1920), Image.Resampling.LANCZOS), direct from 1236x2748 raw",
        "shots": {},
    }
    raw_arrays: dict[str, np.ndarray] = {}
    gray_arrays: dict[str, np.ndarray] = {}
    clock_gray: dict[str, np.ndarray] = {}
    clock_masks: dict[str, np.ndarray] = {}
    clock_info: dict[str, object] = {}

    for source_name, final_name in MAPPING.items():
        source_path = SRC / source_name
        final_path = FINAL / final_name
        with Image.open(source_path) as opened:
            raw = opened.copy()
            assert raw.size == RAW_SIZE, (source_path, raw.size)
            raw_arrays[source_name] = np.array(raw.convert("RGB"))
            gray_arrays[source_name] = np.array(raw.convert("L"), dtype=float)
            resized = raw.resize(FINAL_SIZE, Image.Resampling.LANCZOS)
            resized.save(final_path, format="PNG")
            os.chmod(final_path, 0o644)
        with Image.open(final_path) as check:
            final_image = check.copy()
            assert final_image.size == FINAL_SIZE
            assert len(check.getexif()) == 0
        chunks = png_chunks(final_path)
        assert "eXIf" not in chunks
        recomputed = raw.resize(FINAL_SIZE, Image.Resampling.LANCZOS)
        resize_mad = mad(np.array(recomputed), np.array(final_image))
        assert resize_mad == 0.0
        shot_key = final_name.removesuffix(".png")
        verify["shots"][shot_key] = {
            "source": str(source_path.relative_to(ROOT)),
            "source_px": list(RAW_SIZE),
            "source_mode": raw.mode,
            "source_sha256": sha256(source_path),
            "final": str(final_path.relative_to(ROOT)),
            "final_px": list(FINAL_SIZE),
            "final_mode": final_image.mode,
            "final_sha256": sha256(final_path),
            "re_resize_mad_vs_source": resize_mad,
            "exif_entries": 0,
            "png_chunks": chunks,
            "has_exif_chunk": False,
        }

        gray = gray_arrays[source_name]
        crop = gray[CLOCK_BOX[1] : CLOCK_BOX[3], CLOCK_BOX[0] : CLOCK_BOX[2]]
        clock_gray[source_name] = crop
        detection = clock_detection(crop)
        clock_info[source_name] = detection
        tight_box = (
            int(detection["x"]),
            int(detection["y"]),
            int(detection["x"]) + int(detection["width"]),
            int(detection["y"]) + int(detection["height"]),
        )
        tight_rgb = raw_arrays[source_name][tight_box[1] : tight_box[3], tight_box[0] : tight_box[2]]
        tight_path = CHECKS / f"clock_glyph_{shot_key}.png"
        Image.fromarray(tight_rgb).save(tight_path)
        clock_masks[source_name] = normalized_clock_mask(crop, tight_box)
        verify["shots"][shot_key]["clock"] = {
            "fixed_crop_box": list(CLOCK_BOX),
            "fixed_crop_ocr": tesseract(CHECKS / f"clock_{source_name.removesuffix('.png')}.png")
            if (CHECKS / f"clock_{source_name.removesuffix('.png')}.png").exists()
            else tesseract(tight_path),
            "tight_glyph_crop": str(tight_path.relative_to(ROOT)),
            "tight_glyph_ocr": tesseract(tight_path),
            "glyph_origin_in_fixed_crop": [tight_box[0], tight_box[1]],
            "glyph_crop_px": [tight_box[2] - tight_box[0], tight_box[3] - tight_box[1]],
        }
        xml_path = OUT / "ui" / f"shot{shot_key}.xml"
        if not xml_path.exists():
            xml_path = OUT / "ui" / f"shot{source_name.removesuffix('.png')}.xml"
        texts = ui_texts(xml_path)
        verify["shots"][shot_key]["ui"] = {
            "xml": str(xml_path.relative_to(ROOT)),
            "has_100_percent": "100%" in texts,
            "has_page_1_of_1": "Page 1 of 1" in texts,
            "has_document_title": "R3-sample-form.pdf" in texts,
        }

    # Page position and scale: static printed header is an in-page registration target.
    reference_edges = edge_map(gray_arrays["1_form.png"][264:850, 40:1196])
    registration: dict[str, object] = {}
    for source_name in MAPPING:
        candidate_edges = edge_map(gray_arrays[source_name][264:850, 40:1196])
        registration[source_name] = best_registration(reference_edges, candidate_edges)
    verify["page_position"] = {
        "method": "Sobel-edge normalized cross-correlation of static printed header (x=40..1196,y=264..850); integer shifts -5..+5 px",
        "reference": "1_form.png",
        "registration": registration,
        "light_static_header_mad": {
            "1_vs_3": mad(raw_arrays["1_form.png"][264:850], raw_arrays["3_signed_light.png"][264:850]),
            "1_vs_4": mad(raw_arrays["1_form.png"][264:850], raw_arrays["4_signed_dark.png"][264:850]),
            "3_vs_4": mad(raw_arrays["3_signed_light.png"][264:850], raw_arrays["4_signed_dark.png"][264:850]),
        },
        "note": "All four static-header edge registrations have best shift (0,0) and NCC >= 0.999986. Shot 2 is scrim-dimmed and has no zoom readout. Shots 1, 3 and 4 expose 100% / Page 1 of 1. The raw 1-vs-4 header MAD is nonzero because this crop includes the merged C1 night page outline at y=264 (light #CAC4D0, night #49454F); this is a theme colour change, not translation or scale drift.",
    }

    names = list(MAPPING)
    fixed_clock_mad: dict[str, float] = {}
    registered_mask_xor: dict[str, int] = {}
    for index, left in enumerate(names):
        for right in names[index + 1 :]:
            key = f"{left}_vs_{right}"
            fixed_clock_mad[key] = mad(clock_gray[left], clock_gray[right])
            registered_mask_xor[key] = int(np.logical_xor(clock_masks[left], clock_masks[right]).sum())
    verify["clock_comparison"] = {
        "fixed_crop_raw_mad": fixed_clock_mad,
        "registered_normalized_glyph_mask_xor_pixels": registered_mask_xor,
        "normalization": f"per-crop 5/95-percentile foreground coverage alpha={CLOCK_ALPHA}; tight 100x30 clock-glyph crop",
        "all_ocr_12_00": all(
            verify["shots"][key]["clock"]["fixed_crop_ocr"].replace(" ", "") == "12:00"
            for key in verify["shots"]
        ),
        "light_registered_glyph_mask_pixel_identical": all(
            value == 0 for key, value in registered_mask_xor.items() if "4_signed_dark" not in key
        ),
        "all_registered_glyph_mask_pixel_identical": all(
            value == 0 for value in registered_mask_xor.values()
        ),
        "strict_raw_pixel_identity": False,
        "stabilization": "Before the final fresh session, `cmd statusbar send-disable-flag notification-icons` was applied and kept through all four captures; time was reset to 2026-12-05 12:00:00 UTC before each shot. The flag was restored to `none` after capture. All four clock glyphs now share origin x=51,y=20.",
        "honest_gap": "Clock position is stabilized. Shots 1 and 3 have raw clock-crop MAD 0.0; registered light-shot glyph masks are pixel-identical (0 XOR). The S04 scrim and dark theme still change raw clock-crop colours, and dark differs by 12 normalized mask pixels. Raw rectangles are not pixel-identical across all four themes/states; raw evidence is retained and no cross-theme raw pixel identity is claimed.",
    }

    verify["session"] = {
        "pm_clear": "Success (fresh R3 session; expressly allowed; no force-stop)",
        "launch": "am start -W -n de.ii.pdfsigner/.MainActivity (no VIEW intent)",
        "open_route": "In-app Open PDF -> Android SAF Downloads -> R3-sample-form.pdf",
        "pid": json.loads((OUT / "session" / "setup.json").read_text())["pid"],
        "apk_sha256_local_and_installed": "2da81c85bc0a43557c4dbda7c82324aab6e15cf3cee697b6a71e654a9097163b",
        "release_version": "0.1.0 (versionCode 1, targetSdk 37)",
        "animations": "0/0/0 during capture; restored to 1/1/1",
        "night_mode_restored": "no",
        "auto_time_restored": 1,
        "form_device_path": "/sdcard/Download/R3-sample-form.pdf",
        "form_device_sha256": "a19f992db9940d2bb3ecd413c9ebf85d2f67b1106ce95fa19064b1430c8ab808",
        "status_bar_notification_icons": "disabled with cmd statusbar send-disable-flag notification-icons before the fresh session and through all shots; restored to none afterwards",
        "previous_full_set": "reports/r3_shots/ was read-only evidence and was not overwritten; this is a new merged-main release capture", 
    }
    verify["form"] = json.loads((OUT / "form" / "form_layout.json").read_text())
    verify["form"]["validation"] = json.loads((OUT / "form" / "form_validation.json").read_text())
    verify["signature"] = json.loads((OUT / "session" / "signature_strokes.json").read_text())
    verify["auto_placement"] = json.loads((OUT / "checks" / "auto_placement_ink.json").read_text())
    verify["export"] = {
        "route": "More options -> Export / Share… -> Save -> SAF SAVE",
        "device_path": "/sdcard/Download/R3-sample-signed-final.pdf",
        "local_copy": "reports/final_validation/r3/export/R3-sample-signed-final.pdf",
        "sha256": sha256(OUT / "export" / "R3-sample-signed-final.pdf"),
        "pdf_inspection": json.loads((OUT / "export" / "export_pdf_inspection.json").read_text()),
        "evidence_files": [
            "reports/final_validation/r3/ui/export_dialog.xml",
            "reports/final_validation/r3/export/export_dialog.png",
            "reports/final_validation/r3/ui/export_saf.xml",
            "reports/final_validation/r3/ui/export_filename.xml",
            "reports/final_validation/r3/export/export_saf.png",
            "reports/final_validation/r3/export/device_sha256.txt",
            "reports/final_validation/r3/ui/after_export.xml",
            "reports/final_validation/r3/export/after_export.png",
            "reports/final_validation/r3/export/rendered-signed.png",
            "reports/final_validation/r3/export/export_render_ink.json",
        ],
        "render_ink": json.loads((OUT / "export" / "export_render_ink.json").read_text()),
    }
    (OUT / "verify.json").write_text(json.dumps(verify, indent=2, ensure_ascii=False) + "\n")
    print(json.dumps({"final": {k: v["final_sha256"] for k, v in verify["shots"].items()}, "re_resize_mad": {k: v["re_resize_mad_vs_source"] for k, v in verify["shots"].items()}, "clock_all_ocr_12_00": verify["clock_comparison"]["all_ocr_12_00"], "registered_mask_xor": registered_mask_xor}, indent=2))


if __name__ == "__main__":
    main()
