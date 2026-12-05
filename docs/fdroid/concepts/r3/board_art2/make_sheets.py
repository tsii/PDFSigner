"""R3 ART2 board evidence sheets (short, illustrative; measurements come from reports/r3_art2/measure_final.json)."""
from PIL import Image, ImageDraw
import numpy as np
from scipy import ndimage as ndi
D = 'docs/fdroid/concepts/r3/direction_a_r2/'
O = 'docs/fdroid/concepts/r3/board_art2/'
icon = Image.open(D + 'icon.png').convert('RGB'); a = np.asarray(icon).astype(int)
T = {'bg': (0x0B, 0x55, 0x63), 'paper': (255, 255, 255), 'ink': (0x10, 0x2A, 0x43), 'acc': (0xE6, 0x51, 0x00)}
M = {k: np.all(a == v, axis=2) for k, v in T.items()}
bgd = ndi.binary_dilation(M['bg'])
print('ink px adjacent to bg:', int((M['ink'] & bgd).sum()), '| accent px adjacent to bg:', int((M['acc'] & bgd).sum()),
      '| ink on bg (1.74:1 risk) px:', int((M['ink'] & M['bg']).sum()))
tol = {k: np.all(np.abs(a - np.asarray(v)) <= 16, axis=2) for k, v in T.items()}
for k in ('ink', 'acc'):
    lab, n = ndi.label(tol[k]); print(k, 'tolerant(±16) components:', n, 'largest', int(np.bincount(lab.ravel())[1:].max()))
fg = Image.open(D + 'featureGraphic.png').convert('RGB'); f = np.asarray(fg).astype(int)
i300 = np.asarray(icon.resize((300, 300), Image.LANCZOS)).astype(int)
print('icon tile vs icon.png@300, rows above the rule (y<392): max abs diff', int(np.abs(i300[:291] - f[101:392, 71:371]).max()))
# sheet 01: 48 px x8 nearest on light/dark, 144 native and x2
i48 = Image.open(D + 'icon_48.png').convert('RGB'); i144 = Image.open(D + 'icon_144.png').convert('RGB')
s = Image.new('RGB', (8 * 48 * 2 + 40 + 144 * 3 + 20, 8 * 48 + 20), (128, 128, 128))
s.paste(Image.new('RGB', (384 + 20, 404), (245, 245, 245)), (0, 0)); s.paste(i48.resize((384, 384), Image.NEAREST), (10, 10))
s.paste(Image.new('RGB', (384 + 20, 404), (27, 27, 27)), (404, 0)); s.paste(i48.resize((384, 384), Image.NEAREST), (414, 10))
s.paste(i144, (808, 10)); s.paste(i144.resize((288, 288), Image.NEAREST), (960, 10)); s.save(O + '01_icon48_x8_nearest_icon144.png')
# sheet 02: feature graphic at 360 px (1x) and 720 px (2x) display width
w = 720; f360 = fg.resize((360, 176), Image.LANCZOS); f720 = fg.resize((720, 352), Image.LANCZOS)
s = Image.new('RGB', (w + 20, 176 + 352 + 60), (128, 128, 128)); s.paste(f360, (10, 25)); s.paste(f720, (10, 176 + 50))
d = ImageDraw.Draw(s); d.text((10, 6), 'featureGraphic at 360 px (1x, 360 dp view)', fill=(255, 255, 255)); d.text((10, 176 + 32), 'at 720 px (2x)', fill=(255, 255, 255)); s.save(O + '02_feature_at_360_and_720px.png')
# sheet 03: masks (illustrative): 48/96/144 as-is, circle, rounded square
def mask(im, kind):
    n = im.size[0]; m = Image.new('L', (n * 4, n * 4), 0); d = ImageDraw.Draw(m)
    if kind == 'circle': d.ellipse((0, 0, n * 4 - 1, n * 4 - 1), fill=255)
    else: d.rounded_rectangle((0, 0, n * 4 - 1, n * 4 - 1), radius=int(n * 4 * 0.22), fill=255)
    out = Image.new('RGB', (n, n), (255, 255, 255)); out.paste(im, (0, 0), m.resize((n, n), Image.LANCZOS)); return out
rows = []
for n in (48, 96, 144):
    im = icon.resize((n, n), Image.LANCZOS); row = Image.new('RGB', (n * 3 + 40, n), (128, 128, 128))
    row.paste(im, (0, 0)); row.paste(mask(im, 'circle'), (n + 20, 0)); row.paste(mask(im, 'rounded'), (2 * n + 40, 0)); rows.append(row)
s = Image.new('RGB', (max(r.size[0] for r in rows), sum(r.size[1] for r in rows) + 40), (128, 128, 128)); y = 0
for r in rows: s.paste(r, (0, y)); y += r.size[1] + 20
s.save(O + '03_icon_masks_48_96_144.png')
# sheet 04: pen/ink junction zoom x3 nearest (512 render), crop [170,240]-[390,400]
s = icon.crop((170, 240, 390, 400)).resize((660, 480), Image.NEAREST); s.save(O + '04_pen_ink_junction_x3_nearest.png')
print('sheets written')
