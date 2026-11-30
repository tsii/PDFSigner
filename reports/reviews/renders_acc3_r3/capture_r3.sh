#!/usr/bin/env bash
# ACC3-R3 (bounded micro-repair, deputy disposition Option A) capture helper — evidence companion, not project tooling.
# Environment = ACC #3/#4/#5's: private AVD acc3_a37, emulator-5582, 1236x2748 @480 (412x916 dp @3x), gesture nav,
# adb root + debug.sf.luma_sampling 0, lossless console captures, ≥20 s settle after every process restart.
# APK: clean build 021fd146… (ACC3-R3 tree 9fec42a).
export ANDROID_SERIAL=emulator-5582
A=/opt/android-sdk/platform-tools/adb
WT=/home/dev/PDFSigner/wt/wiring
R=$WT/reports/reviews/renders_acc3_r3
PKG=de.ii.pdfsigner
LOG=$R/capture_log.txt
mkdir -p "$R/raw" "$R/masters" "$R/tmp"

log() { echo "$(date -u +%H:%M:%S) $*" | tee -a "$LOG"; }
settle() { sleep "${1:-20}"; }
shot() { # lossless console screenshot → raw/render_<name>.png
  local name="$1" f="" i
  rm -rf "$R/tmp/shot"; mkdir -p "$R/tmp/shot"
  "$A" emu screenrecord screenshot "$R/tmp/shot" >/dev/null 2>&1
  for i in $(seq 1 40); do f=$(ls "$R/tmp/shot"/Screenshot_*.png 2>/dev/null | head -1); [ -n "$f" ] && break; sleep 0.25; done
  [ -n "$f" ] || { log "SHOT FAILED $name"; return 1; }
  sleep 0.4
  mv "$f" "$R/raw/render_${name}.png"
  log "$name $(identify -format '%wx%h' "$R/raw/render_${name}.png")"
}
tap() { "$A" shell input tap "$1" "$2"; sleep "${3:-1.0}"; }
key() { "$A" shell input keyevent "$1"; sleep "${2:-1.0}"; }
text() { "$A" shell input text "$1"; sleep "${2:-0.8}"; }
pid() { "$A" shell pidof $PKG | tr -d '\r'; }
view() { # ACTION_VIEW form.pdf (the S02 entry)
  "$A" shell am start -a android.intent.action.VIEW -t application/pdf -d "file:///data/local/tmp/$1" $PKG >/dev/null 2>&1; sleep "${2:-2.0}"; }
side() { # side <S> <theme> [renderName]: master (left) | render (right), whole-screen, 50%
  local s="$1" t="$2" rn="${3:-${1}_${2}}"
  local m="$R/masters/master_${s}_${t}.png"
  [ -f "$m" ] || cp "$WT/reports/reviews/renders_acc4/masters/master_${s}_${t}.png" "$m"
  convert "$m" "$R/raw/render_${rn}.png" +append -resize 50% "$R/side_${s}_${t}.png" && log "side_${s}_${t}.png = master | render_${rn}.png"
}
