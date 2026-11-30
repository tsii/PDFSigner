#!/usr/bin/env python3
"""Normalized comparison of two dex disassemblies (dexdump -d): drops absolute addresses, raw byte columns and
string/type/field/method index numbers (they shift with any size change); keeps opcode, registers, literals."""
import re, sys, subprocess
DD = "/opt/android-sdk/build-tools/37.0.0/dexdump"
def norm(path):
    out = subprocess.run([DD, "-d", path], capture_output=True).stdout.decode("utf-8", "replace").splitlines()
    res = []
    for l in out:
        if l.startswith(("Processing", "Opened")): continue
        l = re.sub(r"\[[0-9a-f]+\]", "[]", l)                 # code-item addresses in method headers
        if "|" in l:
            l = l.split("|", 1)[1]                             # drop raw bytes + address
            l = re.sub(r"@[0-9a-f]+", "@", l)                  # index refs
            l = re.sub(r"^ *[0-9a-f]+:", "", l)                # instruction address
        else:
            l = re.sub(r"@[0-9a-f]+", "@", l)
        res.append(re.sub(r"\s+", " ", l.strip()))
    return res
for f in sys.argv[1:]:
    a, b = norm(f"a/{f}"), norm(f"b/{f}")
    import difflib
    d = [l for l in difflib.unified_diff(a, b, lineterm="", n=0) if l[:1] in "+-" and not l.startswith(("+++", "---"))]
    print(f"== {f}: normalized lines {len(a)} / {len(b)}; differing lines {len(d)}")
    for l in d[:12]: print("   ", l[:200])
