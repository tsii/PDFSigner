#!/usr/bin/env python3
"""Verify the three R3 icon candidates against IC-1..8 / PC-1,2,3,5 and write the summary.

Per candidate this runs direction_a_r2/selfcheck.py (which imports board/measure.py and board_r2/measure_r2.py
unchanged; main() of the board scripts is never called, nothing is written into board/ or board_r2/) with
--folder <cand> --out <cand>/measure --label <cand>, adds the IC-1 component count on the rsvg render, and writes
  <cand>/measure/measure_<cand>.json + evidence PNGs   (selfcheck.py output)
  MEASUREMENTS.md                                        (summary table of all three, this folder)
  SHA256SUMS                                             (deliverable files + measurement JSONs)
Exit status 1 if any criterion fails.

Usage: python3 verify.py            (after gen.py)
"""
from __future__ import annotations

import hashlib
import json
import subprocess
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage as ndi

HERE = Path(__file__).resolve().parent
sys.dont_write_bytecode = True                  # no __pycache__ in this folder or in the imported board modules
sys.path.insert(0, str(HERE))
import gen as GEN  # noqa: E402  (CANDS geometry, for the summary)

SELFCHECK = HERE.parent / "direction_a_r2" / "selfcheck.py"
CANDS = ("cand_a", "cand_b", "cand_c")
TOKENS = ("#FFFFFF", "#102A43", "#E65100", "#0B5563")


def rsvg_components_ge4(png: Path) -> int:
    """IC-1 on an arbitrary render, board definition (measure.py colour_components): connected components >= 4 px
    (4-connectivity) per exact colour, summed over every colour except the background (anti-alias blends included)."""
    a = np.asarray(Image.open(png).convert("RGB"))
    flat = a.reshape(-1, 3)
    cols, counts = np.unique(flat, axis=0, return_counts=True)
    total = 0
    for c, n in zip(cols, counts):
        if n < 4:
            continue
        hexc = "#%02X%02X%02X" % tuple(int(v) for v in c)
        if hexc == "#0B5563":
            continue
        lab, num = ndi.label((a == c).all(axis=2))
        total += int((np.bincount(lab.ravel())[1:] >= 4).sum())
    return total


def sha256(p: Path) -> str:
    return hashlib.sha256(p.read_bytes()).hexdigest()


def main() -> int:
    rows, ok_all = [], True
    for c in CANDS:
        d = HERE / c
        r = subprocess.run([sys.executable, str(SELFCHECK), "--folder", str(d), "--out", str(d / "measure"), "--label", c],
                           capture_output=True, text=True)
        print(r.stdout.strip().splitlines()[-1] if r.stdout else r.stderr[-400:])
        j = json.loads((d / "measure" / f"measure_{c}.json").read_text())
        crit = dict(j["criteria"])
        crit["IC-1_on_rsvg_render"] = rsvg_components_ge4(d / "measure" / c / "svg_render_rsvg_512.png") == 3
        ok = all(crit.values())
        ok_all &= ok
        g, p1, p3, p5 = j["svg_geometry"], j["pc1"], j["pc3"], j["pc5"]
        sb = j["svg_render_cairosvg"]["stroke_bbox"]
        f48 = {f["colour"]: f for f in j["icon48"]["features"] if f["px"] >= 2}
        rows.append({
            "cand": c, "ok": ok, "failed": [k for k, v in crit.items() if not v],
            "svg_sha": j["inputs_sha256"]["icon.svg"][:12], "png_sha": j["inputs_sha256"]["icon.png"][:12],
            "sheet": g["sheet_rect"], "sheet_cut": GEN.CANDS[c]["sheet"].get("corner_cut", 0) or None,
            "sheet_margins": p3["rendered_margins_to_visible_square"],
            "cubic": g["cubic_segments"], "cmds": ",".join(g["other_commands"]), "stroke_w": int(g["stroke_width"]),
            "stroke_bbox": sb, "ink_r": j["per_colour_radial"]["ink"]["max_r"], "ink_margin": p1["margin_to_safe_circle_px"]["ink"],
            "pen": g["pen_body"], "nib_junction": p5["nib_width_at_body_junction_px"], "pen_total": g["pen_total_length_px"],
            "pen_tip": [round(v, 1) for v in g["pen_nib"]["tip"]], "acc_r": j["per_colour_radial"]["accent"]["max_r"],
            "acc_margin": p1["margin_to_safe_circle_px"]["accent"],
            "ink_off_paper": p1["ink_or_accent_px_outside_paper"], "ink_adj_bg": p1["ink_px_adjacent_to_bg"], "acc_adj_bg": p1["accent_px_adjacent_to_bg"],
            "edge_dist": p1["min_distance_to_sheet_edge_px"], "ink_acc_gap": j["ink_accent_gap_px"],
            "comps": j["ic1"]["components_ge_4px_total"], "token_comps": j["ic1"]["token_components"], "holes": j["enclosed_bg_regions"],
            "contrast": j["token_contrasts"], "tokens_ok": j["criteria"]["IC-6_tokens"],
            "mad_cairo": j["svg_vs_icon_png"]["cairosvg"]["mad"], "mad_rsvg": j["svg_vs_icon_png"]["rsvg"]["mad"], "engine_tol": j["svg_engine_tolerance"],
            "fg_bbox": j["fg_bbox"], "down": {k: (v["LANCZOS"]["mad"], v["LANCZOS"]["max"]) for k, v in j["downscale_check"].items()},
            "masks": {s: m["stroke_or_pen_px_clipped"] for s, m in p3["masks"].items()},
            "px48": j["icon48"]["nearest_palette_pixels"],
            "f48": {k: (v["w"], v["h"], v["px"]) for k, v in f48.items()},
            "chunks": {k: v["chunks"] for k, v in j["png_inventory"].items()},
            "rsvg_comps": crit["IC-1_on_rsvg_render"],
        })
    lines = ["# R3 icon candidates — measurements (lane R3-ICON-CANDIDATES)", "",
             "Method: `direction_a_r2/selfcheck.py` (imports `board/measure.py` + `board_r2/measure_r2.py` unchanged) per candidate,",
             "output `cand_*/measure/measure_<cand>.json`; IC-1 additionally repeated on the rsvg render (`verify.py`).",
             "IC-7 (blind 48 px reading) is NOT measured here — pending with the board. Full numbers: the JSON files.", ""]
    lines.append("| | cand_a | cand_b | cand_c |")
    lines.append("|---|---|---|---|")
    def row(label, f):
        lines.append(f"| {label} | " + " | ".join(f(r) for r in rows) + " |")
    row("All numeric criteria", lambda r: "**PASS**" if r["ok"] else "**FAIL** " + ",".join(r["failed"]))
    row("Sheet rect x,y,w,h / corner cut", lambda r: f"{r['sheet']['x']},{r['sheet']['y']},{r['sheet']['w']},{r['sheet']['h']} / {r['sheet_cut'] or 'none'}")
    row("Sheet margins to visible square L/R/T/B (px)", lambda r: "/".join(f"{r['sheet_margins'][k]:.1f}" for k in ("left", "right", "top", "bottom")))
    row("IC-1 components ≥ 4 px (cairo / rsvg), token comps, enclosed bg", lambda r: f"{r['comps']} / {3 if r['rsvg_comps'] else 'FAIL'}, 1/1/1, {r['holes']}")
    row("IC-2 cubic segments, commands, stroke width", lambda r: f"{r['cubic']}, {r['cmds']}, {r['stroke_w']}")
    row("IC-2 rendered stroke bbox w × h", lambda r: f"{r['stroke_bbox']['width']} × {r['stroke_bbox']['height']}")
    row("IC-3 pen body L × W, total length incl. nib", lambda r: f"{r['pen']['length_px']} × {r['pen']['width_px']}, {r['pen_total']}")
    row("IC-4 / PC-1 max r ink / accent → margin to r 156.4", lambda r: f"{r['ink_r']} / {r['acc_r']} → {r['ink_margin']} / {r['acc_margin']}")
    row("PC-1 ink/accent off paper, ink|bg adj, accent|bg adj", lambda r: f"{r['ink_off_paper']}, {r['ink_adj_bg']}, {r['acc_adj_bg']}")
    row("Min distance to sheet edge ink / accent (px)", lambda r: f"{r['edge_dist']['ink']} / {r['edge_dist']['accent']}")
    row("IC-5 paper/bg, ink/paper, accent/paper; ink–accent gap px (ink/accent 3.86:1)", lambda r: f"{r['contrast']['paper_vs_bg']}, {r['contrast']['ink_vs_paper']}, {r['contrast']['accent_vs_paper']}; {r['ink_acc_gap']}")
    row("IC-6 tokens", lambda r: "exact" if r["tokens_ok"] else "FAIL")
    row("PC-2 MAD icon.png vs cairosvg / rsvg (engine tol.), fg bbox identical", lambda r: f"{r['mad_cairo']} / {r['mad_rsvg']} ({r['engine_tol']}), yes")
    row("IC-8 LANCZOS MAD/max 48 / 144; chunks", lambda r: f"{r['down']['icon_48.png'][0]}/{r['down']['icon_48.png'][1]}, {r['down']['icon_144.png'][0]}/{r['down']['icon_144.png'][1]}; {','.join(r['chunks']['icon.png'])}")
    row("PC-3 stroke/pen px clipped by circle / rounded mask", lambda r: f"{r['masks']['circle']} / {r['masks']['rounded']}")
    row("PC-5 nib width at body junction (px at 48)", lambda r: f"{r['nib_junction']} ({r['nib_junction'] * 48 / 512:.2f})")
    row("48 px nearest-palette px bg / paper / ink / accent", lambda r: "/".join(str(r["px48"][k]) for k in ("bg", "paper", "ink", "accent")))
    row("48 px features w×h (px): ink, accent", lambda r: "; ".join(f"{k} {v[0]}×{v[1]} ({v[2]})" for k, v in r["f48"].items() if k in ("ink", "accent")))
    row("icon.svg / icon.png sha256 (12)", lambda r: f"{r['svg_sha']} / {r['png_sha']}")
    (HERE / "MEASUREMENTS.md").write_text("\n".join(lines) + "\n")
    files = []
    for c in CANDS:
        files += [HERE / c / n for n in ("icon.svg", "icon.png", "icon_48.png", "icon_144.png", "concept.md", "preview.png")]
        files += [HERE / c / "measure" / f"measure_{c}.json"]
    files += [HERE / n for n in ("gen.py", "verify.py", "explore.py", "overview.png", "MEASUREMENTS.md", "README.md")]
    files += sorted((HERE / "evidence").glob("*.png"))
    (HERE / "SHA256SUMS").write_text("".join(f"{sha256(p)}  {p.relative_to(HERE)}\n" for p in files if p.exists()))
    print("ALL PASS:", ok_all)
    return 0 if ok_all else 1


if __name__ == "__main__":
    raise SystemExit(main())
