#!/usr/bin/env bash
# ACC #3 capture helper (whole-app acceptance seat, 2026-11-30) — evidence companion, not project tooling.
# Environment: PRIVATE AVD `acc3_a37` (copy of t13a_acc_a37 with hw.lcd 1236x2748 @480 = 412x916 dp @3x native,
# gesture nav) so the console screenshot is pixel-exact; `adb root; setprop debug.sf.luma_sampling 0`;
# screencap/PixelCopy stay broken on the API-37 image → lossless console captures
# (`adb emu screenrecord screenshot <dir>`), one PNG per state.
# Usage: source this file; `shot <name>` captures raw/render_<name>.png; `side <S> <theme>` builds side_<S>_<theme>.png.
export ANDROID_SERIAL=emulator-5582
A=/opt/android-sdk/platform-tools/adb
WT=/home/dev/PDFSigner/wt/wiring
R=$WT/reports/reviews/renders_acc3
PKG=de.ii.pdfsigner
mkdir -p "$R/raw" "$R/masters" "$R/tmp"

shot() { # lossless console screenshot → raw/render_<name>.png
  local name="$1" f="" i
  rm -rf "$R/tmp/shot"; mkdir -p "$R/tmp/shot"
  "$A" emu screenrecord screenshot "$R/tmp/shot" >/dev/null 2>&1
  for i in $(seq 1 40); do f=$(ls "$R/tmp/shot"/Screenshot_*.png 2>/dev/null | head -1); [ -n "$f" ] && break; sleep 0.25; done
  [ -n "$f" ] || { echo "SHOT FAILED $name"; return 1; }
  sleep 0.4
  mv "$f" "$R/raw/render_${name}.png"
  echo "$(date -u +%T) $name $(identify -format '%wx%h' "$R/raw/render_${name}.png")"
}
tap() { "$A" shell input tap "$1" "$2"; sleep "${3:-1.0}"; }
swipe() { "$A" shell input swipe "$1" "$2" "$3" "$4" "${5:-300}"; sleep "${6:-1.0}"; }
key() { "$A" shell input keyevent "$1"; sleep "${2:-1.0}"; }
dump() { "$A" shell uiautomator dump /data/local/tmp/ui.xml >/dev/null 2>&1; "$A" pull /data/local/tmp/ui.xml "$R/raw/ui_$1.xml" >/dev/null 2>&1 && echo "dump $1 ok" || echo "dump $1 FAILED"; }
side() { # side <S> <theme>: master (rsvg, Roboto) left | render right, whole-screen, 50%
  local s="$1" t="$2"
  local m="$R/masters/master_${s}_${t}.png"
  [ -f "$m" ] || rsvg-convert -w 1236 -h 2748 "$WT/docs/design/${MASTER[$s]}_${t}.svg" -o "$m"
  convert "$m" "$R/raw/render_${s}_${t}.png" +append -resize 50% "$R/side_${s}_${t}.png" && identify -format "%f %wx%h\n" "$R/side_${s}_${t}.png"
}
# [S]=master basename (used by side(); must be declared before the first side call)
declare -A MASTER=([S01]=S01_open_empty [S02]=S02_document_surface [S03]=S03_pen_sheet [S04]=S04_signature_capture_place [S04b]=S04b_signature_place [S05]=S05_field_editors [S06]=S06_free_text [S07]=S07_export_share)
master_of() { echo "${MASTER[$1]}"; }
