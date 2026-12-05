#!/usr/bin/env python3
"""Variant exploration (lane R3-ICON-CANDIDATES): render stroke variants for one candidate and show them at
48 px next to the 512 render, so that stroke topologies can be compared before one is chosen. The sheets kept as
evidence of the decisions are evidence/variants_explored_{a,b,c}.png (loop -> letter-like blob, two-S -> m/w lean,
single S kept). Writes into evidence/ only.
Usage: python3 explore.py <cand> '<json list of stroke dicts>' [out.png]"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parent))
import gen  # noqa: E402

name, variants, out = sys.argv[1], json.loads(sys.argv[2]), (sys.argv[3] if len(sys.argv) > 3 else "scratch_variants.png")
geo = dict(gen.CANDS[name])
cols = 3
cw, ch = 200 + 16 + 384 + 16, 384 + 24
sheet = Image.new("RGB", (cw * cols, ch * ((len(variants) + cols - 1) // cols)), (30, 32, 36))
d = ImageDraw.Draw(sheet)
for i, st in enumerate(variants):
    geo["stroke"] = st
    svg = gen.build_svg(geo)
    p = Path(gen.HERE / "evidence" / "_tmp.svg"); p.write_text(svg)
    import cairosvg
    cairosvg.svg2png(url=str(p), write_to=str(gen.HERE / "evidence" / "_tmp.png"), output_width=512, output_height=512)
    icon = Image.open(gen.HERE / "evidence" / "_tmp.png").convert("RGB")
    i48 = icon.resize((48, 48), Image.LANCZOS)
    x, y = (i % cols) * cw, (i // cols) * ch
    sheet.paste(icon.resize((200, 200), Image.LANCZOS), (x, y + 24))
    sheet.paste(i48.resize((384, 384), Image.NEAREST), (x + 216, y + 24))
    d.text((x, y + 4), f"variant {i}: {st.get('label', '')}", fill=(255, 255, 255))
sheet.save(gen.HERE / "evidence" / out)
print("wrote evidence/" + out)
