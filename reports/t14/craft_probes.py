#!/usr/bin/env python3
"""T14 evidence-fixture crafter (validation only — no production/fixture code touched).

Crafts two minimal single-field PDFs for the OW-81 and ValueNotBaked probes:
  broken_da_field.pdf — VALID PDF, one AcroForm text field whose /DA is COLOUR-ONLY
      (no Tf operator): opens fine (PdfRenderer), but PDFBox's setValue throws the
      "font is null" IAE -> the engine's raw-/V fallback (OW-38) -> flatten keeps /V,
      no widget, and the export surfaces the ValueNotBaked warning.
  corrupt_probe.pdf — %PDF magic + garbage body: readable FILE, unusable PDF ->
      prepare failure -> the masters' Corrupt error state (OW-81).
"""
import sys


def build_pdf(objects, root=1):
    out = bytearray(b"%PDF-1.7\n%\xe2\xe3\xcf\xd3\n")
    offsets = {}
    for num in sorted(objects):
        offsets[num] = len(out)
        out += f"{num} 0 obj\n".encode()
        out += objects[num]
        out += b"\nendobj\n"
    xref_pos = len(out)
    max_obj = max(objects)
    out += f"xref\n0 {max_obj + 1}\n".encode()
    out += b"0000000000 65535 f \n"
    for num in range(1, max_obj + 1):
        out += f"{offsets[num]:010d} 00000 n \n".encode()
    out += f"trailer\n<< /Size {max_obj + 1} /Root {root} 0 R >>\nstartxref\n{xref_pos}\n%%EOF\n".encode()
    return bytes(out)


def broken_da_field(path):
    content = b"BT /F1 24 Tf 72 700 Td (Broken-DA probe document) Tj ET\n"
    objs = {
        1: b"<< /Type /Catalog /Pages 2 0 R /AcroForm 4 0 R >>",
        2: b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        3: b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /Helv 6 0 R >> >> /Annots [7 0 R] /Contents 8 0 R >>",
        # field: /DA has colour operators ONLY (no Tf) -> unusable for appearances
        4: b"<< /Fields [5 0 R] /DA (/Helv 12 Tf 0 g) /DR << /Font << /Helv 6 0 R >> >> >>",
        5: b"<< /FT /Tx /T (broken_da_field) /DA (0 g) /V (initial) /Kids [7 0 R] >>",
        6: b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
        7: b"<< /Type /Annot /Subtype /Widget /Parent 5 0 R /Rect [100 600 400 630] >>",
        8: f"<< /Length {len(content)} >>\nstream\n".encode() + content + b"endstream",
    }
    open(path, "wb").write(build_pdf(objs))


def corrupt_probe(path):
    # Valid FILE (openable/readable bytes), broken PDF: header magic, then garbage
    # that no xref-repairing renderer accepts.
    open(path, "wb").write(
        b"%PDF-1.7\n1 0 obj\n<< /Type /Catalog /Pages [broken reference, no pages "
        b"tree, no kids, no xref, no trailer\n\x00\x01\x02garbagegarbagegarbage\n"
    )


if __name__ == "__main__":
    broken_da_field("/data/local/tmp/broken_da_field.pdf")
    corrupt_probe("/data/local/tmp/corrupt_probe.pdf")
    print("crafted")
