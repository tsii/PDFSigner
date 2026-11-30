#!/usr/bin/env bash
# ACC #5 capture helper (final whole-app acceptance, iteration 3/3, 2026-11-30) — evidence companion, not project tooling.
# Environment = ACC #3/#4's: private AVD acc3_a37 (hw.lcd 1236x2748 @480 = 412x916 dp @3x native, gesture nav), console port 5582,
# `adb root; setprop debug.sf.luma_sampling 0`, lossless console captures (`adb emu screenrecord screenshot <dir>`;
# screencap/PixelCopy and `uiautomator dump` stay broken on the API-37 image), ≥20 s settle after every process restart.
# Usage: source this file; `shot <name>` → raw/render_<name>.png; `side <S> <theme> [renderName]` → side_<S>_<theme>.png.
export ANDROID_SERIAL=emulator-5582
A=/opt/android-sdk/platform-tools/adb
WT=/home/dev/PDFSigner/wt/wiring
R=$WT/reports/reviews/renders_acc5
PKG=de.ii.pdfsigner
LOG=$R/capture_log.txt
mkdir -p "$R/raw" "$R/masters" "$R/tmp"
echo "# ACC #5 capture log (UTC) — private AVD acc3_a37, emulator-5582, APK bbf8bead… (clean gate at 4c92187), console screenshots 1236x2748" >> "$LOG"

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
swipe() { "$A" shell input swipe "$1" "$2" "$3" "$4" "${5:-300}"; sleep "${6:-1.0}"; }
key() { "$A" shell input keyevent "$1"; sleep "${2:-1.0}"; }
text() { "$A" shell input text "$1"; sleep "${2:-0.8}"; }
pid() { "$A" shell pidof $PKG | tr -d '\r'; }
live() { # liveness probe: app frame counter (advances only if the window keeps drawing) + WM responsiveness
  local fr; fr=$("$A" shell dumpsys gfxinfo $PKG 2>/dev/null | grep "Total frames rendered" | tr -dc '0-9'); log "live: frames=${fr:-NO_GFXINFO} wm=$("$A" shell service check window 2>&1 | tr -d '\r' | head -1)"; }
side() { # side <S> <theme> [renderName]: master (left) | render (right), whole-screen, 50%
  local s="$1" t="$2" rn="${3:-${1}_${2}}"
  local m="$R/masters/master_${s}_${t}.png"
  [ -f "$m" ] || cp "$WT/reports/reviews/renders_acc4/masters/master_${s}_${t}.png" "$m"
  convert "$m" "$R/raw/render_${rn}.png" +append -resize 50% "$R/side_${s}_${t}.png" && log "side_${s}_${t}.png = master | render_${rn}.png $(identify -format '%wx%h' "$R/side_${s}_${t}.png")"
}
crashbuf() { "$A" logcat -b crash -d > "$R/raw/crash_buffer_$1.log" 2>&1; log "crash buffer → raw/crash_buffer_$1.log ($(wc -l < "$R/raw/crash_buffer_$1.log") lines; FATAL EXCEPTION count: $(grep -c 'FATAL EXCEPTION' "$R/raw/crash_buffer_$1.log"); app FATAL: $(grep -A3 'FATAL EXCEPTION' "$R/raw/crash_buffer_$1.log" | grep -c "de.ii.pdfsigner"))"; }
view() { # ACTION_VIEW a file in /data/local/tmp into the app
  "$A" shell am start -a android.intent.action.VIEW -t application/pdf -d "file:///data/local/tmp/$1" $PKG >/dev/null 2>&1; sleep "${2:-2.0}"; }
adb() { "$A" "$@"; }   # the SDK adb is not on PATH in this harness shell
