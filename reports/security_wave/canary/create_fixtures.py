#!/usr/bin/env python3
"""Create the Wave B1 AcroForm and malformed-parser canary fixtures."""

from pathlib import Path

from pypdf import PdfReader, PdfWriter
from pypdf.generic import (
    ArrayObject,
    BooleanObject,
    DictionaryObject,
    NameObject,
    NumberObject,
    TextStringObject,
)

OUT = Path(__file__).resolve().parent
VALID = OUT / "Alice-contract.pdf"
MALFORMED = OUT / "attackerControlledParserToken.pdf"

writer = PdfWriter()
page = writer.add_blank_page(width=612, height=792)

font = DictionaryObject(
    {
        NameObject("/Type"): NameObject("/Font"),
        NameObject("/Subtype"): NameObject("/Type1"),
        NameObject("/BaseFont"): NameObject("/Helvetica"),
    }
)
font_ref = writer._add_object(font)
resources = DictionaryObject(
    {NameObject("/Font"): DictionaryObject({NameObject("/Helv"): font_ref})}
)

field = DictionaryObject(
    {
        NameObject("/Type"): NameObject("/Annot"),
        NameObject("/Subtype"): NameObject("/Widget"),
        NameObject("/FT"): NameObject("/Tx"),
        NameObject("/T"): TextStringObject("secretField"),
        NameObject("/Rect"): ArrayObject(
            [NumberObject(72), NumberObject(650), NumberObject(300), NumberObject(690)]
        ),
        NameObject("/F"): NumberObject(4),
        NameObject("/DA"): TextStringObject("/Helv 12 Tf 0 g"),
        NameObject("/MK"): DictionaryObject(),
        NameObject("/P"): page.indirect_reference,
    }
)
field_ref = writer._add_object(field)
page[NameObject("/Annots")] = ArrayObject([field_ref])

acroform = DictionaryObject(
    {
        NameObject("/Fields"): ArrayObject([field_ref]),
        NameObject("/DA"): TextStringObject("/Helv 12 Tf 0 g"),
        NameObject("/DR"): resources,
        NameObject("/NeedAppearances"): BooleanObject(True),
    }
)
writer._root_object[NameObject("/AcroForm")] = writer._add_object(acroform)
with VALID.open("wb") as stream:
    writer.write(stream)

# Deliberately malformed: identifiable byte markers, but no valid xref/trailer.
MALFORMED.write_bytes(
    b"%PDF-1.7\n"
    b"% attackerControlledParserToken\n"
    b"1 0 obj\n<< /FT /Tx /T (secretField) >>\nendobj\n"
    b"%%EOF\n"
    b"attackerControlledParserToken\x00truncated"
)

# Validate the required AcroForm structure before the fixture leaves this host.
reader = PdfReader(VALID)
assert len(reader.pages) == 1
fields = reader.get_fields()
assert fields is not None and list(fields) == ["secretField"]
parsed = fields["secretField"]
assert parsed["/FT"] == "/Tx"
assert parsed["/T"] == "secretField"
field_object = reader.trailer["/Root"]["/AcroForm"]["/Fields"][0].get_object()
assert [int(value) for value in field_object["/Rect"]] == [72, 650, 300, 690]
assert int(field_object["/F"]) == 4
page = reader.pages[0]
assert page["/Annots"][0].get_object()["/T"] == "secretField"
assert field_object["/T"] == "secretField"
assert b"attackerControlledParserToken" in MALFORMED.read_bytes()
assert b"secretField" in MALFORMED.read_bytes()
VALID.chmod(0o644)
MALFORMED.chmod(0o644)
print(f"created {VALID.name} ({VALID.stat().st_size} bytes)")
print(f"created {MALFORMED.name} ({MALFORMED.stat().st_size} bytes)")
