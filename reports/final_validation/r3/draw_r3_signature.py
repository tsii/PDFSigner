#!/usr/bin/env python3
"""Inject three real curved touch strokes into the R3 signature canvas.

Every point below is sent with Android `input motionevent` (DOWN/MOVE/UP).
No bitmap or pre-rendered signature is used. The absolute coordinates are in
the emulator's 1236x2748 px space; the canvas is [72,1094][1164,1634].
"""
from __future__ import annotations

import json
import os
import subprocess
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
OUT = ROOT / "reports" / "final_validation" / "r3" / "session"
OUT.mkdir(parents=True, exist_ok=True)
CANVAS_LEFT, CANVAS_TOP = 72, 1094

# Three cubic Bezier centre-lines, in canvas-relative pixels. The control points
# intentionally produce curved, non-linear strokes rather than two-point swipes.
CURVES = [
    ((120, 350), (260, 170), (720, 500), (990, 270)),
    ((230, 290), (340, 120), (690, 140), (810, 340)),
    ((380, 370), (460, 230), (650, 220), (710, 360)),
]
INTERVALS = 24
ENV = dict(os.environ)
ENV.update(
    ANDROID_HOME="/opt/android-sdk",
    ANDROID_SERIAL="emulator-5560",
    PATH="/opt/android-sdk/platform-tools:/opt/android-sdk/emulator:" + ENV.get("PATH", ""),
)


def cubic(p0, p1, p2, p3, steps):
    points = []
    for i in range(steps + 1):
        t = i / steps
        u = 1 - t
        x = u**3 * p0[0] + 3 * u * u * t * p1[0] + 3 * u * t * t * p2[0] + t**3 * p3[0]
        y = u**3 * p0[1] + 3 * u * u * t * p1[1] + 3 * u * t * t * p2[1] + t**3 * p3[1]
        points.append((round(x), round(y)))
    return points


def main() -> None:
    evidence = {
        "created_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "device": "emulator-5560",
        "canvas_bounds": [72, 1094, 1164, 1634],
        "method": "adb shell input motionevent DOWN/MOVE.../UP; one real touch gesture per stroke",
        "strokes": [],
    }
    for index, curve in enumerate(CURVES, 1):
        relative = cubic(*curve, INTERVALS)
        absolute = [(CANVAS_LEFT + x, CANVAS_TOP + y) for x, y in relative]
        commands = [f"input motionevent DOWN {absolute[0][0]} {absolute[0][1]}", "sleep 0.03"]
        for x, y in absolute[1:]:
            commands.append(f"input motionevent MOVE {x} {y}")
            commands.append("sleep 0.018")
        commands.append(f"input motionevent UP {absolute[-1][0]} {absolute[-1][1]}")
        script = "\n".join(commands) + "\n"
        subprocess.run(
            ["adb", "-s", "emulator-5560", "shell", script],
            check=True,
            env=ENV,
            timeout=30,
        )
        evidence["strokes"].append(
            {
                "stroke": index,
                "cubic_control_points_canvas_relative": curve,
                "point_count_including_down_up": len(absolute),
                "absolute_points": absolute,
            }
        )
        print(f"stroke {index}: {len(absolute)} curved motion events sent")
    evidence["completed_utc"] = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    (OUT / "signature_strokes.json").write_text(json.dumps(evidence, indent=2) + "\n")


if __name__ == "__main__":
    main()
