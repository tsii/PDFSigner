#!/usr/bin/env python3
"""R2 composites: real app chrome (emulator-5560 captures) + generated form in page viewport only."""
from PIL import Image, ImageDraw
import hashlib, os

A = "docs/fdroid/assets"
chrome_light = Image.open("/tmp/fdroid_pen.png").convert("RGB")
chrome_dark = Image.open("/tmp/fdroid_dark.png").convert("RGB")
VP = (2, 304, 1232, 1743)  # x, y, w, h of page viewport in 1236x2748 capture

def find_top(im):
    px = im.load(); W, _ = im.size
    def blueish(p): return p[2] > 100 and p[2] > p[0] + 40 and p[0] < 90
    for y in range(200, 420):
        if sum(1 for x in range(0, W, 5) if blueish(px[x, y])) > 40:
            return y
    return 304

print("dark viewport top:", find_top(chrome_dark))

def composite(base, form_file):
    form = Image.open(f"{A}/{form_file}").convert("RGB").resize((VP[2], VP[3]), Image.LANCZOS)
    out = base.copy()
    out.paste(form, (VP[0], VP[1]))
    return out.resize((864, 1920), Image.LANCZOS)

shots = [("bank_form.png", chrome_light), ("bank_form_mid.png", chrome_light),
         ("bank_form_signed.png", chrome_light), ("bank_form_signed.png", chrome_dark)]
os.makedirs("/tmp/fdroid_out", exist_ok=True)
for i, (f, base) in enumerate(shots, 1):
    p = f"/tmp/fdroid_out/{i}.png"
    composite(base, f).save(p)
    print(i, f, os.path.getsize(p))

# feature graphic: paste REAL icon into the white rounded square, keep rest
icon_path = "fastlane/metadata/android/en-US/images/icon.png"
before = hashlib.sha256(open(icon_path, "rb").read()).hexdigest()
print("icon sha256:", before)
fg = Image.open("fastlane/metadata/android/en-US/images/featureGraphic.png").convert("RGB")
icon = Image.open(icon_path).convert("RGB").resize((280, 280), Image.LANCZOS)
mask = Image.new("L", (280, 280), 0)
ImageDraw.Draw(mask).rounded_rectangle([0, 0, 280, 280], radius=60, fill=255)
fg.paste(icon, (62, 110), mask)
fg.save("/tmp/fdroid_out/featureGraphic.png")
print("featureGraphic ok", fg.size)
