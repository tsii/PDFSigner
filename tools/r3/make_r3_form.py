#!/usr/bin/env python3
"""Build the original fictional R3 AcroForm fixture (no real-world data).

Background: Cairo PDF surface, DejaVu Sans/DejaVu Sans Bold.
Interactive fields: pypdf, including an empty /FT /Sig CustomerSignature field.
The field appearance font is embedded DejaVu Sans (full font, WinAnsi encoding).
"""
from __future__ import annotations

import hashlib
import json
import os
import shutil
from datetime import datetime, timezone
from pathlib import Path

import cairo
from fontTools.encodings.StandardEncoding import StandardEncoding as standard_encoding
from fontTools.ttLib import TTFont
from pypdf import PdfWriter
from pypdf.generic import (
    ArrayObject,
    BooleanObject,
    DecodedStreamObject,
    DictionaryObject,
    FloatObject,
    NameObject,
    NumberObject,
    TextStringObject,
)

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "reports" / "r3_shots" / "form"
OUT.mkdir(parents=True, exist_ok=True)
BACKGROUND = OUT / "R3-sample-form-background.pdf"
TARGET = OUT / "R3-sample-form.pdf"
LAYOUT = OUT / "form_layout.json"
FONT_REGULAR = Path("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf")
FONT_BOLD = Path("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf")
FONT_LICENSE = Path("/usr/share/doc/fonts-dejavu-core/copyright")
W, H = 595.0, 842.0  # A4-like, PDF points

# Visible boxes in top-down design coordinates. Converted to y-up PDF Rect below.
BOXES_TOP_DOWN = {
    "AccountHolder": (50.0, 322.0, 300.0, 358.0),
    "IBAN": (50.0, 400.0, 545.0, 436.0),
    "Reference": (50.0, 478.0, 300.0, 514.0),
    # Bottom edge is exactly the visible Signature line (top-down y=720).
    "CustomerSignature": (170.0, 650.0, 425.0, 720.0),
}


def pdf_rect(box: tuple[float, float, float, float]) -> list[float]:
    left, top, right, bottom = box
    return [left, H - bottom, right, H - top]


def rounded_rect(ctx: cairo.Context, x: float, y: float, w: float, h: float, r: float) -> None:
    import math

    ctx.new_sub_path()
    ctx.arc(x + w - r, y + r, r, -math.pi / 2, 0)
    ctx.arc(x + w - r, y + h - r, r, 0, math.pi / 2)
    ctx.arc(x + r, y + h - r, r, math.pi / 2, math.pi)
    ctx.arc(x + r, y + r, r, math.pi, 3 * math.pi / 2)
    ctx.close_path()


def draw_background() -> None:
    surface = cairo.PDFSurface(str(BACKGROUND), W, H)
    ctx = cairo.Context(surface)
    ctx.set_source_rgb(1, 1, 1)
    ctx.paint()

    def text(
        x: float,
        y: float,
        value: str,
        size: float,
        *,
        bold: bool = False,
        colour: tuple[float, float, float] = (0.08, 0.12, 0.20),
    ) -> None:
        ctx.select_font_face(
            "DejaVu Sans",
            cairo.FONT_SLANT_NORMAL,
            cairo.FONT_WEIGHT_BOLD if bold else cairo.FONT_WEIGHT_NORMAL,
        )
        ctx.set_font_size(size)
        ctx.set_source_rgb(*colour)
        ctx.move_to(x, y)
        ctx.show_text(value)

    # Header / fictional identity.
    ctx.set_source_rgb(0.08, 0.25, 0.48)
    ctx.rectangle(0, 0, W, 18)
    ctx.fill()
    ctx.set_source_rgb(0.83, 0.20, 0.20)
    rounded_rect(ctx, 385, 30, 162, 31, 7)
    ctx.fill()
    text(398, 51, "SAMPLE / FICTIONAL", 12, bold=True, colour=(1, 1, 1))
    text(48, 94, "Example Mutual Aid Society", 24, bold=True)
    text(48, 122, "Community support request · demonstration form", 12)
    ctx.set_source_rgb(0.65, 0.72, 0.82)
    ctx.set_line_width(1)
    ctx.move_to(48, 143)
    ctx.line_to(547, 143)
    ctx.stroke()

    # Invalid, explicitly fictional examples are printed outside the empty fields.
    ctx.set_source_rgb(0.94, 0.97, 1.0)
    rounded_rect(ctx, 48, 160, 499, 84, 8)
    ctx.fill()
    text(62, 183, "DEMONSTRATION ONLY — no real account, person or organisation.", 11, bold=True)
    text(62, 207, "Example IBAN (invalid): DE00 0000 0000 0000 0000 00", 11)
    text(62, 229, "Example BIC (invalid): DEMO-BIC-INVALID", 11)
    text(337, 229, "Form reference: DEMO-0001", 11, bold=True)

    text(48, 280, "Account details", 18, bold=True)
    text(50, 313, "Account holder", 12, bold=True)
    text(50, 391, "IBAN", 12, bold=True)
    text(50, 469, "Reference", 12, bold=True)
    text(50, 543, "Please use the details supplied by the fictional member.", 11)

    # Visible widget frames; pypdf widget rectangles use exactly the same geometry.
    for name, (left, top, right, bottom) in BOXES_TOP_DOWN.items():
        if name == "CustomerSignature":
            continue
        ctx.set_source_rgb(0.975, 0.985, 1.0)
        ctx.rectangle(left, top, right - left, bottom - top)
        ctx.fill()
        ctx.set_source_rgb(0.30, 0.42, 0.60)
        ctx.set_line_width(1.1)
        ctx.rectangle(left, top, right - left, bottom - top)
        ctx.stroke()

    text(48, 610, "Authorisation", 18, bold=True)
    text(50, 715, "Signature", 12, bold=True)
    # The bottom edge of the /Sig widget Rect is this line (PDF y=122).
    ctx.set_source_rgb(0.16, 0.22, 0.32)
    ctx.set_line_width(1.3)
    ctx.move_to(170, 720)
    ctx.line_to(425, 720)
    ctx.stroke()
    text(170, 742, "Sign inside the frame above", 10, colour=(0.35, 0.40, 0.48))

    ctx.set_source_rgb(0.65, 0.72, 0.82)
    ctx.set_line_width(0.8)
    ctx.move_to(48, 786)
    ctx.line_to(547, 786)
    ctx.stroke()
    text(48, 810, "SAMPLE / FICTIONAL · Demonstration data only · Page 1 of 1", 10)
    surface.finish()


def make_dejavu_font(writer: PdfWriter):
    """Create a simple TrueType AcroForm font dictionary with embedded font bytes."""
    font_bytes = FONT_REGULAR.read_bytes()
    tt = TTFont(FONT_REGULAR, fontNumber=-1, lazy=False)
    upm = tt["head"].unitsPerEm
    hmtx = tt["hmtx"].metrics
    widths = []
    for code in range(256):
        glyph = standard_encoding[code] if code < len(standard_encoding) else ".notdef"
        advance = hmtx.get(glyph, hmtx.get(".notdef", (0, 0)))[0]
        widths.append(NumberObject(round(advance * 1000 / upm)))

    descriptor = DictionaryObject()
    descriptor[NameObject("/Type")] = NameObject("/FontDescriptor")
    descriptor[NameObject("/FontName")] = NameObject("/DejaVuSans")
    descriptor[NameObject("/Flags")] = NumberObject(32)  # non-symbolic
    head = tt["head"]
    descriptor[NameObject("/FontBBox")] = ArrayObject(
        [
            NumberObject(round(head.xMin * 1000 / upm)),
            NumberObject(round(head.yMin * 1000 / upm)),
            NumberObject(round(head.xMax * 1000 / upm)),
            NumberObject(round(head.yMax * 1000 / upm)),
        ]
    )
    hhea = tt["hhea"]
    descriptor[NameObject("/Ascent")] = NumberObject(round(hhea.ascent * 1000 / upm))
    descriptor[NameObject("/Descent")] = NumberObject(round(hhea.descent * 1000 / upm))
    descriptor[NameObject("/CapHeight")] = NumberObject(
        round(getattr(tt["OS/2"], "sCapHeight", 0.7 * upm) * 1000 / upm)
    )
    descriptor[NameObject("/StemV")] = NumberObject(80)
    descriptor[NameObject("/ItalicAngle")] = NumberObject(0)
    font_stream = DecodedStreamObject()
    font_stream.set_data(font_bytes)
    font_stream[NameObject("/Length1")] = NumberObject(len(font_bytes))
    descriptor[NameObject("/FontFile2")] = writer._add_object(font_stream)
    descriptor_ref = writer._add_object(descriptor)

    font = DictionaryObject()
    font[NameObject("/Type")] = NameObject("/Font")
    font[NameObject("/Subtype")] = NameObject("/TrueType")
    font[NameObject("/BaseFont")] = NameObject("/DejaVuSans")
    font[NameObject("/Encoding")] = NameObject("/WinAnsiEncoding")
    font[NameObject("/FirstChar")] = NumberObject(0)
    font[NameObject("/LastChar")] = NumberObject(255)
    font[NameObject("/Widths")] = ArrayObject(widths)
    font[NameObject("/FontDescriptor")] = descriptor_ref
    return writer._add_object(font)


def isolate_background_graphics_state(writer: PdfWriter) -> None:
    """Keep Cairo's top-down CTM local to the background content.

    Cairo emits `1 0 0 -1 0 842 cm` outside its own q/Q pair. Without an outer
    q/Q, later standard y-up PDF content (including exported signature ink) would
    inherit that top-down CTM. Wrapping the complete original stream preserves
    the pixels while restoring the page's standard y-up graphics state.
    """
    page = writer.pages[0]
    original = page.get_contents().get_data()
    wrapped = DecodedStreamObject()
    wrapped.set_data(b"q\n" + original + b"\nQ\n")
    page[NameObject("/Contents")] = writer._add_object(wrapped)


def add_fields(writer: PdfWriter) -> list[dict[str, object]]:
    font_ref = make_dejavu_font(writer)
    font_resources = DictionaryObject()
    font_resources[NameObject("/DejaVuSans")] = font_ref
    resources = DictionaryObject()
    resources[NameObject("/Font")] = font_resources

    fields = ArrayObject()
    evidence: list[dict[str, object]] = []
    for name, box in BOXES_TOP_DOWN.items():
        signature = name == "CustomerSignature"
        rect = pdf_rect(box)
        widget = DictionaryObject()
        widget[NameObject("/Type")] = NameObject("/Annot")
        widget[NameObject("/Subtype")] = NameObject("/Widget")
        widget[NameObject("/FT")] = NameObject("/Sig" if signature else "/Tx")
        widget[NameObject("/T")] = TextStringObject(name)
        widget[NameObject("/TU")] = TextStringObject(
            "Customer signature" if signature else name.replace("Account", "Account ")
        )
        widget[NameObject("/Rect")] = ArrayObject([FloatObject(v) for v in rect])
        widget[NameObject("/F")] = NumberObject(4)  # Print
        widget[NameObject("/Ff")] = NumberObject(0)  # editable, not read-only
        widget[NameObject("/DA")] = TextStringObject("/DejaVuSans 12 Tf 0 g")
        widget[NameObject("/MK")] = DictionaryObject()
        if not signature:
            widget[NameObject("/V")] = TextStringObject("")
            widget[NameObject("/DV")] = TextStringObject("")
            widget[NameObject("/Q")] = NumberObject(0)
            mk = DictionaryObject()
            mk[NameObject("/BC")] = ArrayObject([FloatObject(0.30), FloatObject(0.42), FloatObject(0.60)])
            mk[NameObject("/BG")] = ArrayObject([FloatObject(0.975), FloatObject(0.985), FloatObject(1.0)])
            widget[NameObject("/MK")] = mk
            widget[NameObject("/BS")] = DictionaryObject()
            widget[NameObject("/BS")][NameObject("/W")] = NumberObject(1)
            widget[NameObject("/BS")][NameObject("/S")] = NameObject("/S")
        annotation = writer.add_annotation(0, widget)
        fields.append(annotation.indirect_reference)
        evidence.append(
            {
                "name": name,
                "type": "signature" if signature else "text",
                "rect_pdf_y_up": rect,
                "empty": not signature,
                "editable": True,
            }
        )

    acro = DictionaryObject()
    acro[NameObject("/Fields")] = fields
    acro[NameObject("/DR")] = resources
    acro[NameObject("/DA")] = TextStringObject("/DejaVuSans 12 Tf 0 g")
    acro[NameObject("/NeedAppearances")] = BooleanObject(False)
    writer._root_object[NameObject("/AcroForm")] = acro
    writer._root_object[NameObject("/Lang")] = TextStringObject("en-US")
    return evidence


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main() -> None:
    draw_background()
    writer = PdfWriter(clone_from=str(BACKGROUND))
    isolate_background_graphics_state(writer)
    field_evidence = add_fields(writer)
    writer.metadata = {
        "/Title": "SAMPLE / FICTIONAL — Example Mutual Aid Society",
        "/Author": "PDF Signer R3 fictional test fixture",
        "/Subject": "Original fictional AcroForm for release screenshot capture; no real data",
        "/Keywords": "SAMPLE, FICTIONAL, DEMO-0001, AcroForm",
        "/Creator": "tools/r3/make_r3_form.py (Cairo + pypdf)",
    }
    with TARGET.open("wb") as handle:
        writer.write(handle)
    writer.close()
    os.chmod(TARGET, 0o644)
    os.chmod(BACKGROUND, 0o644)
    if FONT_LICENSE.exists():
        shutil.copyfile(FONT_LICENSE, OUT / "DejaVu-Fonts-LICENSE.txt")
        os.chmod(OUT / "DejaVu-Fonts-LICENSE.txt", 0o644)

    layout = {
        "generated_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "page_points": [W, H],
        "background": BACKGROUND.name,
        "target": TARGET.name,
        "fictional_notice": "SAMPLE / FICTIONAL; Example Mutual Aid Society; no real institution, person or address",
        "invalid_examples": {
            "IBAN": "DE00 0000 0000 0000 0000 00",
            "BIC": "DEMO-BIC-INVALID",
            "form_reference": "DEMO-0001",
        },
        "signature_line_pdf_y_up": 122.0,
        "fr17_auto_anchor_pdf_y_up": H / 6,
        "background_graphics_state": "original Cairo stream wrapped in q/Q; appended PDF content starts in standard y-up user space",
        "fields": field_evidence,
        "font": {
            "family": "DejaVu Sans",
            "regular": str(FONT_REGULAR),
            "bold": str(FONT_BOLD),
            "regular_sha256": sha256(FONT_REGULAR),
            "embedded_in_acroform": True,
            "licence": "Bitstream Vera derivative; DejaVu changes public domain; see DejaVu-Fonts-LICENSE.txt",
            "source": "https://dejavu-fonts.github.io/",
        },
        "target_sha256": sha256(TARGET),
        "target_mode": oct(TARGET.stat().st_mode & 0o777),
    }
    LAYOUT.write_text(json.dumps(layout, indent=2) + "\n", encoding="utf-8")
    os.chmod(LAYOUT, 0o644)
    print(json.dumps({"target": str(TARGET), "sha256": layout["target_sha256"], "fields": field_evidence}, indent=2))


if __name__ == "__main__":
    main()
