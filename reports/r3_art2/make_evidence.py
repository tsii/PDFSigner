#!/usr/bin/env python3
"""Evidence sheets for lane R3-ART2 (reports/r3_art2/final/): previous set vs final set.

  icon_previous_vs_final.png     48 px (x6 nearest, light / dark list), 144 px, 512 px — previous corrected set
                                 (0c336c0, icon_candidates/previous_0c336c0/) above the final set (direction_a_r2/).
  banner_previous_vs_final.png   previous direction_a_r2 banner (HEAD before this lane: pass-2 icon), previous
                                 fastlane banner, final banner — stacked, 1024 x 500 native.
Usage: python3 make_evidence.py   (run from any cwd; paths are relative to the repository root)
"""
from pathlib import Path

from PIL import Image, ImageDraw

REPO = Path(__file__).resolve().parents[2]
R3 = REPO / "docs/fdroid/concepts/r3"
PREV, FINAL = R3 / "icon_candidates/previous_0c336c0", R3 / "direction_a_r2"
OUT = Path(__file__).resolve().parent / "final"


def icon_sheet():
    rows = []
    for name, folder in (("previous 0c336c0 (four-arch scrawl + pencil): blind reading FAILED", PREV),
                         ("final = cand_b (dog-eared page, pen in the ink): blind reading PASSED (exec-a7d47ff1)", FINAL)):
        icon = Image.open(folder / "icon.png").convert("RGB")
        i48, i144 = icon.resize((48, 48), Image.LANCZOS), icon.resize((144, 144), Image.LANCZOS)
        row = Image.new("RGB", (2 * 72 + 24 + 288 + 24 + 150 + 24 + 200, 200), (255, 255, 255))
        d = ImageDraw.Draw(row)
        d.rectangle((0, 80, row.width, 200), fill=(24, 26, 30))
        row.paste(i48, (12, 16)); row.paste(i48, (84, 16)); row.paste(i48, (12, 100)); row.paste(i48, (84, 100))
        row.paste(i48.resize((288, 288), Image.NEAREST).crop((0, 44, 288, 244)), (168, 0))
        row.paste(i144, (168 + 288 + 24, 28))
        row.paste(icon.resize((200, 200), Image.LANCZOS), (168 + 288 + 24 + 150 + 24, 0))
        d.text((12, 150), name, fill=(255, 255, 255))
        rows.append(row)
    sheet = Image.new("RGB", (rows[0].width, sum(r.height for r in rows) + 20), (30, 32, 36))
    dd = ImageDraw.Draw(sheet)
    dd.text((8, 4), "48 px light (top) / dark list | 48 px x6 nearest | 144 px | 512 px -> 200   (author's sight check, not a blind test)", fill=(255, 255, 255))
    y = 20
    for r in rows:
        sheet.paste(r, (0, y)); y += r.height
    sheet.save(OUT / "icon_previous_vs_final.png")


def banner_sheet():
    import subprocess
    prev_r2 = Image.open(__import__("io").BytesIO(subprocess.run(
        ["git", "show", "HEAD:docs/fdroid/concepts/r3/direction_a_r2/featureGraphic.png"], cwd=REPO, capture_output=True, check=True).stdout)).convert("RGB")
    prev_fast = Image.open(__import__("io").BytesIO(subprocess.run(
        ["git", "show", "HEAD:fastlane/metadata/android/en-US/images/featureGraphic.png"], cwd=REPO, capture_output=True, check=True).stdout)).convert("RGB")
    final = Image.open(FINAL / "featureGraphic.png").convert("RGB")
    items = [("previous direction_a_r2/featureGraphic.png (b8b41cf set: pass-2 icon)", prev_r2),
             ("previous fastlane featureGraphic.png", prev_fast),
             ("FINAL direction_a_r2/featureGraphic.png = fastlane (sha256 ae531b6a...)", final)]
    sheet = Image.new("RGB", (1024, sum(500 + 24 for _ in items) + 8), (30, 32, 36))
    d = ImageDraw.Draw(sheet)
    y = 8
    for label, im in items:
        d.text((8, y), label, fill=(255, 255, 255)); y += 20
        sheet.paste(im, (0, y)); y += 504
    sheet.save(OUT / "banner_previous_vs_final.png")


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    icon_sheet()
    banner_sheet()
    print("written:", OUT / "icon_previous_vs_final.png", OUT / "banner_previous_vs_final.png")
