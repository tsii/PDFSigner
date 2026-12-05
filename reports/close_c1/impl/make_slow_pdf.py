#!/usr/bin/env python3
"""C1 OWED-DARK-PAGE — device-state helper: a 3-page A4 PDF whose FIRST page rasterises slowly
(one non-zero fill of a very large zig-zag path, ~N thousand line segments), so the real app
shows page 1's pre-first-tile placeholder long enough to capture it whole-screen (AC-2 / AC-3)
and then the started-page state while the remaining tiles stream (AC-4). Pages 2-3 are plain.
Raw PDF syntax, no third-party modules.

    python3 reports/close_c1/impl/make_slow_pdf.py OUT.pdf [SEGMENTS]
"""
import hashlib
import sys

SEGMENTS = 1_500_000


def build(segments: int = SEGMENTS) -> bytes:
    w, h = 595.276, 841.89
    rows = max(2, segments // 60)
    step = h / rows
    parts = ["0.4 0.5 0.9 rg 0 0 m\n"]
    buf = []
    x = 0.0
    for r in range(rows):
        y = round(r * step, 3)
        direction = 1 if r % 2 == 0 else -1
        start_x = 0.0 if direction == 1 else w
        end_x = w if direction == 1 else 0.0
        buf.append(f"{start_x:.2f} {y} l\n")
        for k in range(1, 60):
            xx = start_x + (end_x - start_x) * k / 59.0
            buf.append(f"{xx:.2f} {y} l\n")
        buf.append(f"{end_x:.2f} {y} l\n")
        if len(buf) > 60000:
            parts.append("".join(buf))
            buf = []
    parts.append("".join(buf))
    parts.append("f\nBT /F1 24 Tf 0 0 0 rg 72 40 Td (slow page) Tj ET\n")
    slow = "".join(parts).encode("latin-1")
    plain = b"BT /F1 24 Tf 0 0 0 rg 72 780 Td (plain page) Tj ET\n"

    objs = []
    objs.append(b"<< /Type /Catalog /Pages 2 0 R >>")
    objs.append(b"<< /Type /Pages /Kids [3 0 R 5 0 R 6 0 R] /Count 3 >>")
    objs.append(b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595.276 841.89] /Resources << /Font << /F1 7 0 R >> >> /Contents 4 0 R >>")
    objs.append(b"<< /Length %d >>\nstream\n" % len(slow) + slow + b"\nendstream")
    objs.append(b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595.276 841.89] /Resources << /Font << /F1 7 0 R >> >> /Contents 8 0 R >>")
    objs.append(b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595.276 841.89] /Resources << /Font << /F1 7 0 R >> >> /Contents 9 0 R >>")
    objs.append(b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
    objs.append(b"<< /Length %d >>\nstream\n" % len(plain) + plain + b"endstream")
    objs.append(b"<< /Length %d >>\nstream\n" % len(plain) + plain + b"endstream")

    out = bytearray(b"%PDF-1.4\n%\xe2\xe3\xcf\xd3\n")
    offsets = []
    for n, body in enumerate(objs, start=1):
        offsets.append(len(out))
        out += b"%d 0 obj\n" % n + body + b"\nendobj\n"
    xref = len(out)
    out += b"xref\n0 %d\n" % (len(objs) + 1)
    out += b"0000000000 65535 f \n"
    for off in offsets:
        out += b"%010d 00000 n \n" % off
    out += b"trailer\n<< /Size %d /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n" % (len(objs) + 1, xref)
    return bytes(out)


if __name__ == "__main__":
    segs = int(sys.argv[2]) if len(sys.argv) > 2 else SEGMENTS
    data = build(segs)
    with open(sys.argv[1], "wb") as fh:
        fh.write(data)
    print(f"{sys.argv[1]} {len(data)} bytes segments={segs} sha256={hashlib.sha256(data).hexdigest()}")
