#!/usr/bin/env bash
# ACC #6 (S02-only re-verification) capture helper — evidence companion of the review seat, not project tooling.
# Environment: private AVD acc3_a37, emulator-5582, 1236x2748 @480 (412x916 dp @3x), gesture nav, light,
# adb root, debug.sf.luma_sampling 0, -gpu swiftshader (software draw), lossless console captures,
# >=20 s settle after every process restart. APK = the seat's own gate build (apk_sha256.txt).
# THEME SWITCH RULE (brief, CRITICAL): switch the theme ONLY while the app process is dead
# (force-stop -> cmd uimode night -> settle -> relaunch); never mid-session.
export ANDROID_SERIAL=emulator-5582
A=/opt/android-sdk/platform-tools/adb
WT=/home/dev/PDFSigner/wt/wiring
R=$WT/reports/reviews/renders_acc6_s02
PKG=de.ii.pdfsigner
LOG=$R/capture_log.txt
PX=3 # px per dp (density 480)
mkdir -p "$R/raw" "$R/masters" "$R/tmp"

log() { echo "$(date -u +%H:%M:%S) $*" | tee -a "$LOG"; }
settle() { sleep "${1:-20}"; }
shot() { # lossless console screenshot -> raw/render_<name>.png
  local name="$1" f="" i
  rm -rf "$R/tmp/shot"; mkdir -p "$R/tmp/shot"
  "$A" emu screenrecord screenshot "$R/tmp/shot" >/dev/null 2>&1
  for i in $(seq 1 40); do f=$(ls "$R/tmp/shot"/Screenshot_*.png 2>/dev/null | head -1); [ -n "$f" ] && break; sleep 0.25; done
  [ -n "$f" ] || { log "SHOT FAILED $name"; return 1; }
  sleep 0.4
  mv "$f" "$R/raw/render_${name}.png"
  log "$name $(identify -format '%wx%h' "$R/raw/render_${name}.png") pid $(pid)"
}
tap() { "$A" shell input tap "$1" "$2"; sleep "${3:-1.0}"; }
key() { "$A" shell input keyevent "$1"; sleep "${2:-1.0}"; }
text() { "$A" shell input text "$1"; sleep "${2:-0.8}"; }
pid() { "$A" shell pidof $PKG | tr -d '\r'; }
view() { # ACTION_VIEW <file in /data/local/tmp> (the S02 entry)
  "$A" shell am start -a android.intent.action.VIEW -t application/pdf -d "file:///data/local/tmp/$1" $PKG >/dev/null 2>&1; sleep "${2:-2.0}"; }
stop_app() { # kill ONLY the app's own process; confirm it is gone
  "$A" shell am force-stop $PKG; sleep 1.5; local p; p=$(pid); [ -z "$p" ] && log "force-stop $PKG: process dead" || log "force-stop $PKG: STILL ALIVE pid $p"; }
sess() { # pull session.pss: sha, size, printable strings
  local tag="$1" f="$R/raw/session_${tag}.pss"
  "$A" pull /data/data/$PKG/files/session.pss "$f" >/dev/null 2>&1 || { log "SESSION $tag: no session.pss (absent)"; return 1; }
  log "SESSION $tag: sha256 $(sha256sum "$f" | cut -c1-16)… $(stat -c %s "$f") B; mtime(device) $($A shell stat -c %y /data/data/$PKG/files/session.pss | tr -d '\r' | cut -c12-19); strings: $(strings -n 3 "$f" | tr '\n' '|')"
}
side() { # side <S> <theme> <renderName>: master (left) | render (right), whole-screen, 50%
  local s="$1" t="$2" rn="$3"
  local m="$R/masters/master_${s}_${t}.png"
  [ -f "$m" ] || cp "$WT/reports/reviews/renders_acc4/masters/master_${s}_${t}.png" "$m"
  convert "$m" "$R/raw/render_${rn}.png" +append -resize 50% "$R/side_${s}_${t}.png" && log "side_${s}_${t}.png = master | render_${rn}.png"
}
ui_dump() { # uiautomator dump -> tmp/ui_<tag>.xml (bounds/text of what is on screen)
  local tag="$1"; "$A" shell uiautomator dump /data/local/tmp/ui.xml >/dev/null 2>&1; "$A" pull /data/local/tmp/ui.xml "$R/tmp/ui_${tag}.xml" >/dev/null 2>&1; }
