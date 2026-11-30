#!/usr/bin/env python3
"""ACC #4 — APK provenance: lane-installed APK (incremental build, sha 6f99d53f…) vs the clean gate build at a72d574."""
import hashlib, sys, zipfile
a, b = sys.argv[1], sys.argv[2]
za, zb = zipfile.ZipFile(a), zipfile.ZipFile(b)
ea = {i.filename: hashlib.sha256(za.read(i.filename)).hexdigest() for i in za.infolist()}
eb = {i.filename: hashlib.sha256(zb.read(i.filename)).hexdigest() for i in zb.infolist()}
print(f"lane APK     {hashlib.sha256(open(a,'rb').read()).hexdigest()}  {len(open(a,'rb').read()):,} B")
print(f"clean APK    {hashlib.sha256(open(b,'rb').read()).hexdigest()}  {len(open(b,'rb').read()):,} B")
print(f"entries {len(ea)} / {len(eb)}; only-lane {sorted(set(ea)-set(eb))}; only-clean {sorted(set(eb)-set(ea))}")
same = [k for k in ea if k in eb and ea[k] == eb[k]]
diff = [k for k in ea if k in eb and ea[k] != eb[k]]
print(f"byte-identical entries: {len(same)}; differing: {diff}")
def gap(z):
    IL = z.infolist(); tot = 0
    for i in range(1, len(IL)):
        prev_end = IL[i-1].header_offset + 30 + len(IL[i-1].filename) + len(IL[i-1].extra) + IL[i-1].compress_size
        if IL[i].header_offset > prev_end: tot += IL[i].header_offset - prev_end
    return tot
for k in diff:
    ia, ib = za.getinfo(k), zb.getinfo(k)
    print(f"  {k}: lane {ia.file_size:,} B / clean {ib.file_size:,} B (Δ {ib.file_size-ia.file_size:+,} B)")
print(f"inter-entry gaps: lane {gap(za):,} B / clean {gap(zb):,} B")
