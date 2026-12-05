#!/usr/bin/env bash
# C1 OWED-DARK-PAGE — real-device evidence captures (emulator-5560 EXCLUSIVE; AVD acc3_a37,
# 1236x2748 @480dpi = 412x916 dp @3x). Build under test: the RELEASE APK of branch
# close-c1-impl, signed with the disposable debug key for the test install.
# Source: source reports/close_c1/impl/capture_lib.sh   (functions), then run the steps.
export PATH=/opt/android-sdk/platform-tools:$PATH
S=emulator-5560
PKG=de.ii.pdfsigner
DOC=file:///data/local/tmp/multipage.pdf
OUT=${OUT:-/tmp/c1-captures}
LOG=${LOG:-$OUT/capture_log.txt}
mkdir -p "$OUT"
ts() { date -u +%H:%M:%SZ; }
note() { echo "$(ts) $*" | tee -a "$LOG"; }
a() { adb -s "$S" "$@"; }

# Whole-screen frame grab: the emulator CONSOLE screenshot (host-side framebuffer readback,
# `adb emu screenrecord screenshot`, the R3 capture path). The guest `screencap` aborts on this
# AVD since its 19:29 restart ("Assertion failed: !rcEnc->featureInfo()->hasReadColorBufferDma",
# reports/close_c1/impl_gates/screencap_abort.txt) although GLDMA/GLDMA2 are disabled in the
# emulator log — not an app property; the console path delivers the same 1236x2748 frame.
grab() { # grab PATH -> PNG (RGBA 1236x2748)
  a emu screenrecord screenshot "$1" >/dev/null
  sleep 0.6
}

shot() { # shot NAME -> $OUT/NAME.png (whole screen, PNG) + size + sha256 in the log
  grab "$OUT/$1.png"
  note "SHOT $1 $(python3 -c "from PIL import Image;im=Image.open('$OUT/$1.png');print(im.size)") sha256=$(sha256sum "$OUT/$1.png" | cut -c1-16)…"
}

night() { # night yes|no
  a shell cmd uimode night "$1" >/dev/null
  note "UIMODE night $1"
}

pid() { a shell pidof $PKG | tr -d '\r'; }

same_frame() { # same_frame A B -> "same" if the PNGs are byte-identical
  [ "$(sha256sum < "$1")" = "$(sha256sum < "$2")" ] && echo same || echo diff
}

wait_stable() { # polls whole-screen captures until two consecutive pairs are identical
  local i deadline=${1:-40} prev="" cur
  for ((i = 0; i < deadline; i++)); do
    grab "$OUT/.probe.png"
    cur=$(sha256sum < "$OUT/.probe.png")
    if [ -n "$prev" ] && [ "$prev" = "$cur" ]; then
      note "STABLE after $i polls"
      return 0
    fi
    prev=$cur
    sleep 1
  done
  note "WARN not stable after $deadline polls"
  return 1
}

cold_doc() { # force-stop, pm clear, launch the document cold in the CURRENT night mode
  a shell am force-stop $PKG
  a shell pm clear $PKG >/dev/null
  a logcat -c
  sleep 1
  a shell am start -W -a android.intent.action.VIEW -d "$DOC" -t application/pdf >/dev/null 2>&1
  note "COLD start $DOC (night=$(a shell cmd uimode night | tr -d '\r'))"
  sleep 2
  wait_stable 40
  sleep 1.5
}

row_runs() { # row_runs FILE X  -> colour runs (hex, rows) down column X
  python3 - "$1" "$2" <<'EOF'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert('RGB'); x = int(sys.argv[2]); w, h = im.size
runs = []; start = 0; prev = im.getpixel((x, 0))
for y in range(1, h):
    p = im.getpixel((x, y))
    if p != prev:
        if y - start >= 2: runs.append((start, y - 1, prev))
        start = y; prev = p
runs.append((start, h - 1, prev))
for s, e, p in runs:
    print(f"  y {s:4d}-{e:4d} dp {s/3:6.1f}-{(e+1)/3:6.1f} h={(e+1-s)/3:5.1f}dp #{p[0]:02X}{p[1]:02X}{p[2]:02X}")
EOF
}

col_runs() { # col_runs FILE X Y0 Y1 -> every colour run (1 px resolution) in column X between rows Y0..Y1
  python3 - "$1" "$2" "$3" "$4" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert('RGB'); x = int(sys.argv[2]); y0 = int(sys.argv[3]); y1 = int(sys.argv[4])
prev = None; start = y0
for y in range(y0, y1 + 2):
    p = im.getpixel((x, y)) if y <= y1 else None
    if p != prev:
        if prev is not None: print(f"  y {start}-{y-1} ({y-start}px) #{prev[0]:02X}{prev[1]:02X}{prev[2]:02X}")
        start = y; prev = p
PY
}
