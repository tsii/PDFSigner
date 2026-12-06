#!/usr/bin/env python3
"""Controlled vertical touch drag for C1 final capture (emulator-5560 only)."""
import subprocess

START_Y = 1900
DISTANCE = 798
X = 618
commands = [f"input motionevent DOWN {X} {START_Y}", "sleep 0.2"]
y = START_Y
while y - 10 >= START_Y - DISTANCE:
    y -= 10
    commands += [f"input motionevent MOVE {X} {y}", "sleep 0.03"]
if y != START_Y - DISTANCE:
    y = START_Y - DISTANCE
    commands += [f"input motionevent MOVE {X} {y}", "sleep 0.03"]
commands += ["sleep 1", f"input motionevent UP {X} {y}"]
subprocess.run(
    ["adb", "-s", "emulator-5560", "shell", "\n".join(commands) + "\n"],
    check=True,
    timeout=40,
)
print(
    f"controlled drag: x={X}, start={START_Y}, end={y}, dy={START_Y-y}px, "
    "10px MOVEs + final 8px, 1s pre-UP pause"
)
