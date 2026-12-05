#!/usr/bin/env python3
"""R3 Direction A rework (attempt iter2): signed sheet + ink stroke + pen. All inside safe circle."""
from PIL import Image, ImageDraw, ImageFont
import math

OUT = "/home/dev/PDFSigner/docs/fdroid/concepts/r3/direction_a_r2"
BG = (0x0B, 0x55, 0x63); PAPER = (255, 255, 255); INK = (0x10, 0x2A, 0x43); ACC = (0xE6, 0x51, 0x00)
S = 512

def cubic(p0, p1, p2, p3, n=60):
    pts = []
    for i in range(n + 1):
        t = i / n; u = 1 - t
        x = u**3*p0[0] + 3*u*u*t*p1[0] + 3*u*t*t*p2[0] + t**3*p3[0]
        y = u**3*p0[1] + 3*u*u*t*p1[1] + 3*u*t*t*p2[1] + t**3*p3[1]
        pts.append((x, y))
    return pts

# Signature: asymmetric, loop + S-turn, 3 cubic segments, bbox x 160-360, y 190-300
seg1 = cubic((165, 275), (195, 185), (250, 185), (238, 245))
seg2 = cubic((238, 245), (228, 295), (285, 295), (295, 235))   # loop-ish turn
seg3 = cubic((295, 235), (305, 290), (340, 280), (368, 232))
STROKE = seg1 + seg2[1:] + seg3[1:]
tail = cubic((368, 232), (374, 222), (380, 218), (385, 221))
STROKE = STROKE + tail[1:]

# Pen: body from A(190,348) to B(330,312), width 34, nib triangle at B end
A = (185, 350); B = (335, 310); W = 34
dx, dy = B[0]-A[0], B[1]-A[1]; L = math.hypot(dx, dy); ux, uy = dx/L, dy/L; nx, ny = -uy, ux
hw = W/2
body = [(A[0]+nx*hw, A[1]+ny*hw), (B[0]+nx*hw, B[1]+ny*hw), (B[0]-nx*hw, B[1]-ny*hw), (A[0]-nx*hw, A[1]-ny*hw)]
tip = (B[0]+ux*30, B[1]+uy*30)
nib = [(B[0]+nx*hw*0.55, B[1]+ny*hw*0.55), (B[0]-nx*hw*0.55, B[1]-ny*hw*0.55), tip]

im = Image.new("RGB", (S, S), BG)
d = ImageDraw.Draw(im)
d.rounded_rectangle([131, 85, 381, 427], radius=24, fill=PAPER)
for (x, y) in STROKE:
    d.ellipse([x-17, y-17, x+17, y+17], fill=INK)
d.polygon(body, fill=ACC)
d.polygon(nib, fill=ACC)
im.save(f"{OUT}/icon.png")

svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512">'
 '<rect width="512" height="512" fill="#0B5563"/>'
 '<rect x="131" y="85" width="250" height="342" rx="24" fill="#FFFFFF"/>'
 '<path d="M 165,275 C 195,185 250,185 238,245 C 228,295 285,295 295,235 C 305,290 340,280 368,232 C 374,222 382,218 390,220"'
 ' stroke="#102A43" stroke-width="34" fill="none" stroke-linecap="round" stroke-linejoin="round"/>'
 f'<polygon points="{body[0][0]:.1f},{body[0][1]:.1f} {body[1][0]:.1f},{body[1][1]:.1f} {body[2][0]:.1f},{body[2][1]:.1f} {body[3][0]:.1f},{body[3][1]:.1f}" fill="#E65100"/>'
 f'<polygon points="{nib[0][0]:.1f},{nib[0][1]:.1f} {nib[1][0]:.1f},{nib[1][1]:.1f} {tip[0]:.1f},{tip[1]:.1f}" fill="#E65100"/>'
 '</svg>')
open(f"{OUT}/icon.svg", "w").write(svg)

icon = Image.open(f"{OUT}/icon.png").convert("RGB")
icon.resize((48, 48), Image.LANCZOS).save(f"{OUT}/icon_48.png")
icon.resize((144, 144), Image.LANCZOS).save(f"{OUT}/icon_144.png")

# Feature graphic
FG = Image.new("RGB", (1024, 500), BG)
fd = ImageDraw.Draw(FG)
tile = icon.resize((300, 300), Image.LANCZOS)
FG.paste(tile, (71, 101))
fd.rectangle([70, 392, 70+301, 392+13], fill=(0xFF, 0xB3, 0x00))
fb = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 82)
fr = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 38)
fr2 = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 34)
fd.text((422, 164), "PDF Signer", font=fb, fill="white")
fd.text((422, 270), "Fill forms. Sign offline.", font=fr, fill="#DCE6EB")
fd.text((422, 325), "No account. No cloud.", font=fr2, fill="#B4C3CD")
FG.save(f"{OUT}/featureGraphic.png")

# Styleframe: LANCZOS resize of custody capture s3_01_after_done.png
src = Image.open("/home/dev/PDFSigner/reports/t14fr17/e2e/s3_01_after_done.png").convert("RGB")
assert src.size == (1236, 2748), src.size
sf = src.resize((864, 1920), Image.LANCZOS)
sf.save(f"{OUT}/screenshot_styleframe.png")

# geometry self-check
import numpy as np
a = np.asarray(icon).astype(int)
cx = cy = 255.5
print("pen length", round(L,1), "body width", W)
xs = [p[0] for p in STROKE]; ys = [p[1] for p in STROKE]
print("stroke bbox w", round(max(xs)-min(xs),1), "width 34")
pts = STROKE + body + nib
rr = [math.hypot(p[0]-cx, p[1]-cy) for p in pts]
print("max r stroke+pen", round(max(rr),1), "(must be <=156 incl. half-width ~+17)")
print("sheet x", 131, 381, "y 85 427")
print("SIZES", icon.size, Image.open(f"{OUT}/icon_48.png").size, Image.open(f"{OUT}/icon_144.png").size, FG.size, sf.size)
