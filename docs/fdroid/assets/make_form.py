#!/usr/bin/env python3
"""Generate a realistic fictional bank form (SEPA direct-debit mandate) + cursive signature.
All names/numbers fictional. Output: docs/fdroid/assets/{bank_form.png,bank_form.pdf,signature_overlay_note}."""
from PIL import Image, ImageDraw, ImageFont
import math, os

OUT = "docs/fdroid/assets"
os.makedirs(OUT, exist_ok=True)
W, H = 1240, 1754  # A4 ratio
bg = Image.new("RGB", (W, H), "white")
d = ImageDraw.Draw(bg)

def font(sz, bold=False):
    for p in ["/usr/share/fonts/truetype/dejavu/DejaVuSans%s.ttf" % ("-Bold" if bold else ""),
              "/usr/share/fonts/TTF/DejaVuSans%s.ttf" % ("-Bold" if bold else "")]:
        try: return ImageFont.truetype(p, sz)
        except Exception: pass
    return ImageFont.load_default()

M = 110
d.rectangle([M-18, 40, W-M+18, H-60], outline=(30, 60, 120), width=5)
# Bank header band
d.rectangle([M-18, 40, W-M+18, 210], fill=(30, 60, 120))
d.text((M, 62), "NORTHBRIDGE BANK  —  SAMPLE FORM", font=font(40, True), fill="white")
d.text((M, 120), "SEPA Direct Debit Mandate  •  Creditor ID: DE00ZZZ0000999999", font=font(28), fill="white")
d.text((M, 255), "Direct Debit Authorisation (recurring payments)", font=font(36, True), fill=(20, 20, 20))
d.text((M, 305), "Please complete in block capitals and sign below. Fictional sample — no real data.", font=font(24), fill=(90, 90, 90))

y = 380
fields = [
    ("Account holder (first / last name)", "Anna Berger"),
    ("Street and house number", "Lindenweg 14"),
    ("Postal code / City", "81377 München"),
    ("IBAN (sample, not real)", "DE00 1000 0000 0123 4567 89"),
    ("BIC (sample)", "NBADDEFFXXX"),
    ("Reference / contract no.", "NB-2026-04817"),
    ("Place / Date", "München, 04.12.2026"),
]
filled = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 30)
for label, value in fields:
    d.text((M, y), label, font=font(25), fill=(60, 60, 60))
    d.rectangle([M, y+38, W-M, y+92], outline=(120, 120, 120), width=2)
    d.text((M+16, y+46), value, font=filled, fill=(20, 40, 120))
    y += 128

mand = ("I authorise Northbridge Bank to collect recurring payments from the account above. "
        "I understand I can request a refund within eight weeks of the debit date.")
# simple wrap
words, line, yy = mand.split(), "", y + 6
for w in words:
    if d.textlength(line + " " + w, font=font(24)) > W - 2*M:
        d.text((M, yy), line, font=font(24), fill=(40, 40, 40)); yy += 34; line = w
    else: line = (line + " " + w).strip()
d.text((M, yy), line, font=font(24), fill=(40, 40, 40))
yy += 60
d.rectangle([M, yy, W//2-20, yy+90], outline=(120,120,120), width=2)      # place/date box
d.text((M+14, yy+8), "Place / Date", font=font(22), fill=(60,60,60))
d.text((M+14, yy+40), "München, 04.12.2026", font=filled, fill=(20,40,120))
d.rectangle([W//2+20, yy, W-M, yy+90], outline=(30,60,120), width=3)       # signature box
d.text((W//2+34, yy+8), "Signature", font=font(22), fill=(60,60,60))
sigbox = (W//2+20, yy, W-M, yy+90)

# --- dynamic cursive signature (invented, tasteful) inside signature box ---
INK = (12, 32, 150)
x0, y0, x1, y1 = sigbox
# Stroke 1: entry flourish + capital A with loop (tall, slanted)
stroke1 = []
for i in range(26):
    t = i/25
    stroke1.append((x0+100+34*t, y1-12-6*math.sin(t*math.pi)))
for i in range(36):
    t = i/35
    stroke1.append((x0+134+66*t, y1-18-40*math.sin(t*math.pi)))
for i in range(30):
    a = i/29*2*math.pi
    stroke1.append((x0+212+13*math.cos(a+0.6), y1-38+15*math.sin(a+0.6)))
# Stroke 2: flowing 'nna Berger' humps, descending slightly
stroke2 = []
import random
random.seed(11)
humps = [(236, 18), (258, 9), (280, 18), (302, 8), (326, 19), (350, 9),
         (374, 20), (398, 10), (418, 19), (436, 14)]
px_, py_ = x0+228, y1-26
for dx, lift in humps:
    for i in range(1, 9):
        t = i/8
        stroke2.append((px_+(x0+dx-px_)*t,
                        py_+(y1-30-lift-py_)*math.sin(t*math.pi)+random.uniform(-1, 1)))
    px_, py_ = x0+dx, y1-30
# Stroke 3: underline flourish with rising tail
stroke3 = [(x0+95+260*t, y1-7+3*math.sin(t*7.0)-12*t*t) for t in [i/44 for i in range(45)]]
strokes = (stroke1, stroke2) if os.environ.get("PARTIAL") == "1" else (stroke1, stroke2, stroke3)
for pts in strokes:
    d.line(pts, fill=INK, width=5, joint="curve")
    d.line([(x, y+2) for x, y in pts[::2]], fill=INK, width=2, joint="curve")
d.ellipse([x0+362, y1-14, x0+368, y1-8], fill=INK)  # pen-lift dot

bg.save(f"{OUT}/bank_form_mid.png" if os.environ.get("PARTIAL") == "1" else f"{OUT}/bank_form_signed.png")
# unsigned variant = same but signature box empty
bg2 = bg.copy()
d2 = ImageDraw.Draw(bg2)
d2.rectangle([sigbox[0]+1, sigbox[1]+1, sigbox[2]-1, sigbox[3]-1], fill="white")
d2.text((W//2+34, yy+8), "Signature", font=font(22), fill=(60,60,60))
bg2.save(f"{OUT}/bank_form.png")
bg.save(f"{OUT}/bank_form_signed.pdf", "PDF", resolution=150.0)
bg2.save(f"{OUT}/bank_form.pdf", "PDF", resolution=150.0)
for f in ["bank_form.png", "bank_form_signed.png", "bank_form.pdf", "bank_form_signed.pdf"]:
    p = f"{OUT}/{f}"
    print(f, os.path.getsize(p))
print("sigbox(px in 1240-wide form):", sigbox)
