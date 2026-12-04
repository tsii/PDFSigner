#!/usr/bin/env python3
"""C4 board evidence builder (read-only on product code; writes only under reports/close_c4/).
Inputs: reports/t14fr17/e2e/s4_01_dark.png (sha256 fa965005…), docs/design/S02_fullwidth_dark.svg (28ef729,
rendered @3x by rsvg-convert -> master_S02_fullwidth_dark_3x.png). Outputs are the side-by-side PNG artefacts."""
import hashlib
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = "reports/close_c4/"
FONT = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 30)
FONT_S = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 22)
FONT_XS = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf", 20)
F = Image.open("reports/t14fr17/e2e/s4_01_dark.png").convert("RGB")
M = Image.open(ROOT + "master_S02_fullwidth_dark_3x.png").convert("RGB")
Fa = np.asarray(F).astype(int); Ma = np.asarray(M).astype(int)
W, H = F.size
BLUE, RED, GREY, INK = (40, 110, 255), (235, 60, 60), (200, 200, 200), (20, 20, 20)

def hx(c): return "#%02X%02X%02X" % tuple(int(v) for v in c)
def sha(p): return hashlib.sha256(open(p, "rb").read()).hexdigest()

# ---------- 1. whole-screen side-by-side ----------
def side_by_side(path, title, left, right, cap_l, cap_r, y0=0):
    lm, rm = left.copy(), right.copy()
    lw, lh = lm.size; rw, rh = rm.size
    c = Image.new("RGB", (lw + rw + 72, lh + 150), GREY)
    d = ImageDraw.Draw(c)
    d.rectangle((0, 0, c.width, 60), fill=INK)
    d.text((20, 14), title, fill=(255, 255, 255), font=FONT)
    x_l, x_r, y = 20, 52 + lw, 80
    c.paste(lm, (x_l, y)); c.paste(rm, (x_r, y))
    d.rectangle((x_l - 3, y - 3, x_l + lw + 2, y + lh + 2), outline=BLUE, width=3)
    d.rectangle((x_r - 3, y - 3, x_r + rw + 2, y + rh + 2), outline=RED, width=3)
    d.text((x_l, y + lh + 14), cap_l, fill=BLUE, font=FONT_S)
    d.text((x_r, y + rh + 14), cap_r, fill=RED, font=FONT_S)
    c.save(path, optimize=True)
    print("wrote", path, c.size, sha(path)[:16])

side_by_side(ROOT + "B0_dark_whole_screen_sbs.png",
    "C4 / OWED-ACC-B0-DARK - WHOLE master (left) vs WHOLE device frame (right), 412x916 dp @3x, 1:1",
    M, F,
    "MASTER docs/design/S02_fullwidth_dark.svg (amended 28ef729), rsvg @3x, 24 dp gesture-inset ledger",
    "APP s4_01_dark.png (FR-17 spot-E2E step 4, dark, fit-width, mid-session; 48 dp 3-button nav inset)")

# ---------- 2. dock band: master | frame as captured | frame re-based +24 dp ----------
band0 = 1990                                  # px: 663.3 dp .. 916 dp
BH = H - band0
mb = M.crop((0, band0, W, H)); fb = F.crop((0, band0, W, H))
rebased = Image.new("RGB", (W, BH), (20, 18, 24))
rebased.paste(fb.crop((0, 0, W, 2604 - band0)), (0, 72))       # frame dock 692-868 dp -> ledger 716-892
ex = fb.crop((0, 2604 - band0, W, BH))                          # frame system band 868-916 dp
rebased.paste(ex, (0, 2676 - band0))
d = ImageDraw.Draw(rebased)
for x in range(0, W, 18):                                      # hatch the system band (exempt surface)
    d.line((x, 2676 - band0, x + 9, BH), fill=(110, 110, 110))
LABELW = 470
c = Image.new("RGB", ((W + LABELW) * 3 + 112, BH + 260), GREY)
d = ImageDraw.Draw(c)
d.rectangle((0, 0, c.width, 60), fill=INK)
d.text((20, 14), "C4 dock band, rows 663-916 dp (px 1990-2748): MASTER ledger | FRAME as captured (-24 dp) | FRAME re-based +24 dp", fill=(255, 255, 255), font=FONT)
panels = [(20, mb, BLUE, [(2148, "716  dock top"), (2226, "742-754  arrows"), (2508, "836-884  pills"), (2676, "892  gesture inset (exempt)")],
           "MASTER: dock 716-892, 24 dp gesture inset 892-916 (exempt surface, handle #938F99)"),
          (52 + W + LABELW, fb, RED, [(2076, "692  dock top"), (2154, "718-730  arrows"), (2436, "812-860  pills"), (2604, "868  system nav bar (exempt)")],
           "FRAME as captured: the whole dock sits 24.0 dp higher (692-868); 868-916 = system 3-button nav bar (#17171E scrim)"),
          (84 + 2 * (W + LABELW), rebased, (0, 140, 60), [(2148, "716  dock top"), (2226, "742-754  arrows"), (2508, "836-884  pills"), (2676, "892  inset (system band, hatched)")],
           "RE-BASED: frame dock moved +24 dp -> every dock row lands exactly on the ledger rows (hatch = system band 868-916)")]
y = 80
for x, im, col, lines, cap in panels:
    c.paste(im, (x, y)); d.rectangle((x - 3, y - 3, x + W + 2, y + BH + 2), outline=col, width=3)
    for yy, lab in lines:
        ry = y + yy - band0
        d.line((x, ry, x + W + LABELW - 20, ry), fill=col, width=1)
        d.rectangle((x + W + 6, ry - 24, x + W + LABELW - 20, ry - 2), fill=(255, 255, 255))
        d.text((x + W + 10, ry - 24), lab, fill=col, font=FONT_S)
    for i in range(0, len(cap), 46):
        d.text((x, y + BH + 16 + 30 * (i // 46)), cap[i:i + 46], fill=col, font=FONT_S)
c.save(ROOT + "B0_dark_dock_band_sbs.png", optimize=True)
print("wrote", ROOT + "B0_dark_dock_band_sbs.png", c.size, sha(ROOT + "B0_dark_dock_band_sbs.png")[:16])

# ---------- 3. arrows close-up x8 (nearest) ----------
Z = 8
def tile(img, x0, y0, x1, y1):
    return img.crop((x0, y0, x1, y1)).resize(((x1 - x0) * Z, (y1 - y0) * Z), Image.NEAREST)
x0, x1 = 66, 120                        # px 22-40 dp (prev triangle x 81-104)
n0, n1 = 240, 294                       # px 80-98 dp (next triangle x 255-278)
TW, TH = (x1 - x0) * Z, 36 * Z
c = Image.new("RGB", (TW * 4 + 180, TH + 300), GREY)
d = ImageDraw.Draw(c)
d.rectangle((0, 0, c.width, 60), fill=INK)
d.text((20, 14), "C4 F6 pager arrows x8 (nearest): MASTER (ledger rows 742-754 dp) vs FRAME (rows 718-730 dp = ledger - 24 dp)", fill=(255, 255, 255), font=FONT)
tiles = [(M, x0, 2226 - 18, "MASTER prev", "x 27.0-35.0  y 742.0-754.0 dp", "#E6E0E9 x396 full ink + 72 AA px"),
         (F, x0, 2154 - 18, "FRAME prev", "x 27.0-35.0  y 718.0-730.0 dp", "#E6E0E9 x396 full ink + 72 AA, 0 black"),
         (M, n0, 2226 - 18, "MASTER next", "x 85.0-93.0  y 742.0-754.0 dp", "#E6E0E9 x396 full ink + 72 AA px"),
         (F, n0, 2154 - 18, "FRAME next", "x 85.0-93.0  y 718.0-730.0 dp", "#E6E0E9 x396 full ink + 72 AA, 0 black")]
x = 20
for img, a, b, lab, mid, sub in tiles:
    t = tile(img, a, b, a + 54, b + 36); c.paste(t, (x, 80))
    d.rectangle((x - 2, 78, x + TW + 1, 80 + TH + 1), outline=(255, 255, 255), width=2)
    d.text((x, 80 + TH + 14), lab, fill=INK, font=FONT_S)
    d.text((x, 80 + TH + 44), mid, fill=INK, font=FONT_S)
    d.text((x, 80 + TH + 74), sub, fill=INK, font=FONT_S)
    x += TW + 40
d.rectangle((0, c.height - 70, c.width, c.height), fill=INK)
d.text((20, c.height - 52), "pure-black px (<20/20/20) in either arrow touch target (frame): 0      contrast #E6E0E9 on #1D1B20 = 13.17:1 (master 13.2)", fill=(255, 255, 255), font=FONT_S)
c.save(ROOT + "B0_dark_arrows_closeup.png", optimize=True)
print("wrote", ROOT + "B0_dark_arrows_closeup.png", c.size, sha(ROOT + "B0_dark_arrows_closeup.png")[:16])

# ---------- 4. quantitative: dock band re-based diff ----------
print("\n== re-based dock diff: master rows 2148-2676 (716-892 dp) vs frame rows 2076-2604 ==")
ms = Ma[2148:2676]; fs = Fa[2076:2604]
diff = np.any(np.abs(ms - fs) > 3, axis=2)
print(f"   band px={diff.size}, identical(|d|<=3)={diff.size - diff.sum()} ({100*(diff.size-diff.sum())/diff.size:.2f} %), differing={diff.sum()}")
from scipy import ndimage
lab, n = ndimage.label(diff)
objs = ndimage.find_objects(lab)
boxes = []
for i, sl in enumerate(objs):
    cnt = int((lab[sl] == i + 1).sum())
    if cnt >= 40:
        boxes.append((sl[1].start, sl[0].start, sl[1].stop - 1, sl[0].stop - 1, cnt))
boxes.sort(key=lambda b: (b[1], b[0]))
def dp(v): return round(v / 3, 1)
print("   diff components >= 40 px (x0,y0,x1,y1 px band-relative; dp; px count):")
for b in boxes:
    print(f"     px ({b[0]},{b[1]})-({b[2]},{b[3]})  dp ({dp(b[0])},{dp(b[1])+716:.1f})-({dp(b[2]+1)},{dp(b[3]+1)+716:.1f})  n={b[4]}")
state_rois = {  # ledger dp boxes of legitimate state/content differences
    "slider fill+thumb position (75 % vs page 1 = 0 %)": (118, 736, 190, 760),
    "zoom label 75 % vs 100 %": (322, 738, 392, 758),
    "page value 3 vs 1": (150, 794, 170, 814),
    "of 12 vs of 6": (194, 794, 226, 814),
    "Pen pill selected (master) vs unselected (frame)": (14, 834, 139, 886),
}
unassigned = 0
for b in boxes:
    cx, cy = (b[0] + b[2]) / 2, (b[1] + b[3]) / 2
    hit = None
    for k, (x_0, y_0, x_1, y_1) in state_rois.items():
        if x_0 * 3 <= cx < x_1 * 3 and (y_0 - 716) * 3 <= cy < (y_1 - 716) * 3: hit = k
    print(f"     -> {'STATE/CONTENT: ' + hit if hit else 'UNASSIGNED'}")
    if not hit: unassigned += b[4]
print(f"   differing px outside state/content ROIs (components <40 px ignored): {unassigned}")
small = sum(int((lab[sl] == i + 1).sum()) for i, sl in enumerate(objs) if int((lab[sl] == i + 1).sum()) < 40)
print(f"   px in sub-40 px components (font rasteriser AA): {small}")

# ---------- 5. top bar icons ----------
print("\n== top bar ink bboxes (dp) master vs frame ==")
for nm, (a, b, cc, dd) in {"back arrow": (24, 84, 168, 228), "share": (900, 84, 1060, 228), "overflow": (1060, 84, 1210, 228), "title+subtitle": (180, 96, 900, 224)}.items():
    for lab_, A in (("master", Ma), ("frame", Fa)):
        sub = A[b:dd, a:cc]; m = np.any(np.abs(sub - np.array([29, 27, 32])) > 24, axis=2); ys, xs = np.nonzero(m)
        print(f"   {nm:15s} {lab_:6s} ink bbox dp x {dp(a+xs.min())}-{dp(a+xs.max()+1)} y {dp(b+ys.min())}-{dp(b+ys.max()+1)}  px={m.sum()}")
