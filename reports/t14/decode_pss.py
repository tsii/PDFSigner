#!/usr/bin/env python3
"""T14 evidence companion: decode a PSSE session.pss (envelope + PssCodec payload).

Format (core/session SessionStoreImpl + PssCodec):
  envelope: b"PSSE" + int32 LE schemaVersion + payload
  payload:  b"PSVF" + int32 payloadVersion + string uri + int32 pageCount +
            int32 currentPage + fieldValues + inkStrokes + freeTexts + signaturePlacements
"""
import struct
import sys


class Source:
    def __init__(self, b):
        self.b = b
        self.i = 0

    def int(self):
        v = struct.unpack_from(">i", self.b, self.i)[0]
        self.i += 4
        return v

    def float(self):
        v = struct.unpack_from(">f", self.b, self.i)[0]
        self.i += 4
        return v

    def byte(self):
        v = self.b[self.i]
        self.i += 1
        return v

    def string(self):
        n = self.int()
        v = self.b[self.i:self.i + n].decode("utf-8")
        self.i += n
        return v

    def at_end(self):
        return self.i == len(self.b)


def value(r):
    tag = r.byte()
    if tag == 0:
        return {"type": "Text", "text": r.string()}
    if tag == 1:
        return {"type": "Checkbox", "checked": bool(r.byte())}
    if tag == 2:
        return {"type": "Radio", "on": r.string()}
    if tag == 3:
        return {"type": "Dropdown", "option": r.string()}
    raise ValueError(f"unknown value tag {tag}")


def main(path):
    b = open(path, "rb").read()
    if b[:4] != b"PSSE":
        print("NOT PSSE")
        return
    schema = struct.unpack_from(">i", b, 4)[0]
    r = Source(b[8:])
    marker = r.int()
    print(f"schema={schema} marker={marker:08x} payloadVersion={r.int()} uri={r.string()}")
    print(f"pageCount={r.int()} currentPage={r.int()}")
    n = r.int()
    for _ in range(n):
        name = r.string()
        print(f"  field {name} = {value(r)}")
    n = r.int()
    print(f"inkStrokes={n}")
    for _ in range(n):
        page = r.int()
        color = r.int()
        base = r.float()
        cnt = r.int()
        widths = [r.float() for _ in range(cnt * 3)][2::3]
        print(f"  stroke page={page} color=0x{color & 0xffffffff:08x} baseWidth={base:.3f} points={cnt} width[min..max]={min(widths):.3f}..{max(widths):.3f} widths={[round(w,2) for w in widths][:12]}")
    n = r.int()
    print(f"freeTexts={n}")
    for _ in range(n):
        page = r.int()
        text = r.string()
        size = r.float()
        x = r.float()
        y = r.float()
        fam = None if r.byte() == 0 else r.string()
        print(f"  freetext page={page} sizePt={size:.1f} pos=({x:.1f},{y:.1f}) family={fam} text={text!r}")
    n = r.int()
    print(f"signaturePlacements={n}")
    for _ in range(n):
        page = r.int()
        x = r.float()
        y = r.float()
        s = r.float()
        rot = r.float()
        print(f"  placement page={page} pos=({x:.1f},{y:.1f}) scale={s:.3f} rot={rot:.1f}")
    print(f"atEnd={r.at_end()}")


if __name__ == "__main__":
    main(sys.argv[1])
