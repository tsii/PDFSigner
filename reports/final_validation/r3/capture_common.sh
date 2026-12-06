#!/usr/bin/env bash
# R3 capture helpers — emulator-5560 ONLY. Source from repo root.
set -euo pipefail
export ANDROID_HOME=/opt/android-sdk
export PATH=/opt/android-sdk/platform-tools:/opt/android-sdk/emulator:$PATH
export ANDROID_SERIAL=emulator-5560
export R3_ROOT=/home/dev/PDFSigner
export R3_OUT=/home/dev/PDFSigner/reports/final_validation/r3
export R3_TARGET_EPOCH=1796472000  # 2026-12-05 12:00:00 UTC
mkdir -p "$R3_OUT"/{src,final,checks,session,ui,export}
ADB=(adb -s emulator-5560)

r3_set_clock() {
  local label="${1:-clock}"
  local log="$R3_OUT/session/clock.log"
  {
    printf '%s | %s | before=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$label" \
      "$("${ADB[@]}" shell 'date -u +%Y-%m-%dT%H:%M:%SZ' | tr -d '\r')"
    "${ADB[@]}" shell settings put global auto_time 0
    "${ADB[@]}" shell "su 0 date -u -s @$R3_TARGET_EPOCH"
    "${ADB[@]}" shell 'su 0 am broadcast -a android.intent.action.TIME_SET' 2>&1
    sleep 2
    printf '%s | %s | after=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$label" \
      "$("${ADB[@]}" shell 'date -u +%Y-%m-%dT%H:%M:%SZ' | tr -d '\r')"
  } | tee -a "$log"
}

r3_capture() {
  local name="$1"
  local dest="$R3_OUT/src/$name.png"
  r3_set_clock "$name"
  "${ADB[@]}" emu screenrecord screenshot "$dest" >/dev/null
  python3 - "$dest" <<'PY'
from PIL import Image
import sys
p = sys.argv[1]
with Image.open(p) as im:
    print(f"CAPTURE {p} mode={im.mode} size={im.width}x{im.height}")
    if (im.width, im.height) != (1236, 2748):
        raise SystemExit("unexpected raw dimensions")
PY
}

r3_dump() {
  local name="$1"
  local remote="/sdcard/r3_${name}.xml"
  "${ADB[@]}" shell uiautomator dump "$remote" >/dev/null
  "${ADB[@]}" pull "$remote" "$R3_OUT/ui/$name.xml" >/dev/null
  printf 'UI_DUMP %s\n' "$R3_OUT/ui/$name.xml"
}

r3_tap() {
  "${ADB[@]}" shell input tap "$1" "$2"
  sleep 1
}
