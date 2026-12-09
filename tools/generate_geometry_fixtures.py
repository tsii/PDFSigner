#!/usr/bin/env python3
"""Deterministic rotated/cropped fw4 fixture variants for the signature-geometry fix.

Source: app/src/androidTest/assets/fw4.pdf (W-4 good control, /Rotate 0,
MediaBox == CropBox). Writes the variants next to it. Requires pypdf 7.x.
The checked-in outputs and app/src/androidTest/assets/sha256sum are the custody pins.
"""
from pathlib import Path
from pypdf import PdfReader, PdfWriter
from pypdf.generic import ArrayObject, FloatObject, NameObject, NumberObject

ASSETS = Path(__file__).resolve().parent.parent / "app" / "src" / "androidTest" / "assets"
SOURCE = ASSETS / "fw4.pdf"


def clone(reader: PdfReader) -> PdfWriter:
    writer = PdfWriter()
    writer.clone_document_from_reader(reader)
    return writer


def save(writer: PdfWriter, name: str) -> None:
    with (ASSETS / name).open("wb") as fh:
        writer.write(fh)


def main() -> None:
    reader = PdfReader(str(SOURCE))
    for rotation in (90, 180, 270):
        writer = clone(reader)
        writer.pages[0][NameObject("/Rotate")] = NumberObject(rotation)
        save(writer, f"fw4-r{rotation}.pdf")

    writer = clone(reader)
    writer.pages[0][NameObject("/CropBox")] = ArrayObject(
        [FloatObject(36), FloatObject(48), FloatObject(575.976), FloatObject(719.968)]
    )
    save(writer, "fw4-crop.pdf")

    writer = clone(reader)
    writer.pages[0][NameObject("/MediaBox")] = ArrayObject(
        [FloatObject(36), FloatObject(24), FloatObject(647.976), FloatObject(815.968)]
    )
    writer.pages[0][NameObject("/CropBox")] = ArrayObject(
        [FloatObject(72), FloatObject(72), FloatObject(611.976), FloatObject(767.968)]
    )
    writer.pages[0][NameObject("/Rotate")] = NumberObject(180)
    save(writer, "fw4-offset-r180.pdf")

    writer = clone(reader)
    rotations = [0, 90, 180, 270, 0]
    for index, page in enumerate(writer.pages):
        page[NameObject("/Rotate")] = NumberObject(rotations[index])
        if index == 1:
            page[NameObject("/CropBox")] = ArrayObject(
                [FloatObject(30), FloatObject(40), FloatObject(580), FloatObject(750)]
            )
        if index == 3:
            page[NameObject("/MediaBox")] = ArrayObject(
                [FloatObject(10), FloatObject(20), FloatObject(621.976), FloatObject(811.968)]
            )
            page[NameObject("/CropBox")] = ArrayObject(
                [FloatObject(20), FloatObject(30), FloatObject(600), FloatObject(780)]
            )
        if index == 4:
            page[NameObject("/UserUnit")] = FloatObject(1.5)
    save(writer, "fw4-mixed-geometry.pdf")

    writer = clone(reader)
    writer.pages[0][NameObject("/UserUnit")] = FloatObject(1.5)
    save(writer, "fw4-userunit.pdf")


if __name__ == "__main__":
    main()
