#!/usr/bin/env python3
"""Small UI-evidence helper: all taps are resolved from a fresh uiautomator dump."""
import argparse
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

SERIAL = "emulator-5560"
ENV = os.environ.copy()
ENV.update({
    "ANDROID_HOME": "/opt/android-sdk",
    "PATH": "/opt/android-sdk/platform-tools:/opt/android-sdk/emulator:" + ENV.get("PATH", ""),
    "ANDROID_SERIAL": SERIAL,
})

def adb(*args, binary=False):
    cp = subprocess.run(["adb", "-s", SERIAL, *args], env=ENV,
                        stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if cp.returncode:
        sys.stderr.buffer.write(cp.stderr)
        raise SystemExit(cp.returncode)
    return cp.stdout if binary else cp.stdout.decode("utf-8", "replace")

def dump(path):
    subprocess.run(["adb", "-s", SERIAL, "shell", "uiautomator", "dump",
                    "/sdcard/waveb2_ui.xml"], env=ENV, check=True,
                   stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    data = adb("exec-out", "cat", "/sdcard/waveb2_ui.xml", binary=True)
    Path(path).write_bytes(data)
    return ET.fromstring(data)

def nodes(root):
    return list(root.iter("node"))

def label(node):
    return node.attrib.get("text") or node.attrib.get("content-desc") or ""

def center(node):
    m = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib["bounds"])
    if not m:
        raise ValueError(node.attrib["bounds"])
    x1, y1, x2, y2 = map(int, m.groups())
    return (x1 + x2) // 2, (y1 + y2) // 2

def find(root, value, contains=False):
    matches = []
    for n in nodes(root):
        labels = [n.attrib.get("text", ""), n.attrib.get("content-desc", "")]
        if any((value in x if contains else value == x) for x in labels):
            matches.append(n)
    return matches

def main():
    p = argparse.ArgumentParser()
    p.add_argument("action", choices=["dump", "list", "tap"])
    p.add_argument("path")
    p.add_argument("value", nargs="?")
    p.add_argument("--contains", action="store_true")
    p.add_argument("--index", type=int, default=0)
    a = p.parse_args()
    root = dump(a.path)
    if a.action == "dump":
        print(f"dump={a.path} nodes={len(nodes(root))}")
        return
    if a.action == "list":
        for i, n in enumerate(nodes(root)):
            text = n.attrib.get("text", "")
            desc = n.attrib.get("content-desc", "")
            if text or desc:
                print(f"{i}: text={text!r} desc={desc!r} class={n.attrib.get('class')!r} "
                      f"clickable={n.attrib.get('clickable')} bounds={n.attrib.get('bounds')} "
                      f"center={center(n)}")
        return
    matches = find(root, a.value or "", a.contains)
    if not matches:
        print(f"NOT_FOUND value={a.value!r} contains={a.contains} dump={a.path}", file=sys.stderr)
        return 2
    if a.index >= len(matches):
        print(f"INDEX_OUT_OF_RANGE matches={len(matches)} index={a.index}", file=sys.stderr)
        return 2
    n = matches[a.index]
    x, y = center(n)
    print(f"TAP value={a.value!r} text={n.attrib.get('text')!r} "
          f"desc={n.attrib.get('content-desc')!r} bounds={n.attrib['bounds']} center=({x},{y})")
    print(adb("shell", "input", "tap", str(x), str(y)), end="")

if __name__ == "__main__":
    main()
