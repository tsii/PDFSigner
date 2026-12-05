#!/usr/bin/env python3
"""Small UIAutomator XML inspector used for dump-derived R3 touch targets."""
from __future__ import annotations

import argparse
import json
import re
import xml.etree.ElementTree as ET
from pathlib import Path


def centre(bounds: str) -> tuple[int, int] | None:
    match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds)
    if not match:
        return None
    left, top, right, bottom = map(int, match.groups())
    return (left + right) // 2, (top + bottom) // 2


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("xml", type=Path)
    parser.add_argument("query", nargs="?", default="")
    parser.add_argument("--all", action="store_true")
    args = parser.parse_args()
    root = ET.parse(args.xml).getroot()
    rows = []
    for node in root.iter("node"):
        text = node.attrib.get("text", "")
        desc = node.attrib.get("content-desc", "")
        rid = node.attrib.get("resource-id", "")
        bounds = node.attrib.get("bounds", "")
        haystack = "\n".join((text, desc, rid))
        if args.query and args.query.lower() not in haystack.lower():
            continue
        if not args.all and not args.query and not (text or desc):
            continue
        rows.append(
            {
                "text": text,
                "content_desc": desc,
                "resource_id": rid,
                "class": node.attrib.get("class", ""),
                "clickable": node.attrib.get("clickable") == "true",
                "enabled": node.attrib.get("enabled") == "true",
                "focused": node.attrib.get("focused") == "true",
                "bounds": bounds,
                "center": centre(bounds),
            }
        )
    print(json.dumps(rows, indent=2, ensure_ascii=False))


if __name__ == "__main__":
    main()
