#!/usr/bin/env bash
# T14 — Emulator validation suite capture helper (evidence companion, not project tooling).
# Environment: AVD acc3_a37, emulator-5582, 1236x2748 @480 (412x916 dp @3x), gesture nav,
# adb root + debug.sf.luma_sampling 0, lossless console screenshots, >=20 s settle after
# every process restart. APK = 89da730 build, sha256 21c6459f... (pinned, artifacts/t14/apk/).
export ANDROID_SERIAL=emulator-5582
A=/opt/android-sdk/platform-tools/adb
WT=/home/dev/PDFSigner/wt/suite
R=$WT/reports/t14
PKG=de.ii.pdfsigner
LOG=$R/capture_log.txt
mkdir -p "$R/raw" "$R/session" "$R/xml" "$R/logcat" "$R/pdf" "$R/net"

log() { echo "$(date -u +%H:%M:%S) $*" | tee -a "$LOG"; }
settle() { sleep "${1:-20}"; }
pid() { $A shell pidof $PKG | tr -d '\r'; }
tap() { $A shell input tap "$1" "$2"; sleep "${3:-1.2}"; }
key() { $A shell input keyevent "$1"; sleep "${2:-1.0}"; }
text() { $A shell input text "$1"; sleep "${2:-0.8}"; }
swipe() { $A shell input swipe "$1" "$2" "$3" "$4" "${5:-300}"; sleep "${6:-1.5}"; }
stop_app() { $A shell am force-stop $PKG; sleep 1.5; local p; p=$(pid); [ -z "$p" ] && log "force-stop $PKG: process dead" || log "force-stop $PKG: STILL ALIVE pid $p"; }
shot() { # lossless console screenshot -> raw/<name>.png
  local name="$1" f="" i
  rm -rf "$R/tmpshot"; mkdir -p "$R/tmpshot"
  $A emu screenrecord screenshot "$R/tmpshot" >/dev/null 2>&1
  for i in $(seq 1 40); do f=$(ls "$R/tmpshot"/Screenshot_*.png 2>/dev/null | head -1); [ -n "$f" ] && break; sleep 0.25; done
  [ -n "$f" ] || { log "SHOT FAILED $name"; return 1; }
  sleep 0.4
  mv "$f" "$R/raw/${name}.png"
  log "SHOT $name $(identify -format '%wx%h' "$R/raw/${name}.png") sha16=$(sha256sum "$R/raw/${name}.png" | cut -c1-16)"
}
shotdiff() { # retry-until-different state-change capture: shot <name> <ref-sha16>
  local name="$1" ref="${2:-none}" i newsha
  for i in 1 2 3 4 5 6; do
    shot "$name" >/dev/null 2>&1
    newsha=$(sha256sum "$R/raw/${name}.png" | cut -c1-16)
    if [ "$newsha" != "$ref" ]; then log "SHOTDIFF $name: sha16 $newsha (differs from $ref on attempt $i)"; return 0; fi
    sleep 1.5
  done
  log "SHOTDIFF $name: FAILED to differ from $ref (state change not visible?)"
}
view() { $A shell am start -a android.intent.action.VIEW -t application/pdf -d "file:///data/local/tmp/$1" $PKG >/dev/null 2>&1; sleep "${2:-2.5}"; }
uid() { $A shell dumpsys package $PKG | grep -m1 userId= | grep -o '[0-9]*'; }
sess() { # pull session.pss (checkpoint): tag -> session/<tag>.pss + sha + decoded
  local tag="$1"
  local f="$R/session/session_${tag}.pss"
  $A pull /data/data/$PKG/files/session.pss "$f" >/dev/null 2>&1 || { log "SESS $tag: no session.pss"; return 1; }
  log "SESS $tag: sha256 $(sha256sum "$f" | cut -c1-16)… $(stat -c %s "$f") B; decode: $(python3 "$R/decode_pss.py" "$f" | tr '\n' ';' | cut -c1-400)"
}
xml() { # uiautomator dump -> xml/<tag>.xml
  $A shell uiautomator dump /data/local/tmp/ui.xml >/dev/null 2>&1
  $A pull /data/local/tmp/ui.xml "$R/xml/ui_${1}.xml" >/dev/null 2>&1
  log "XML $1: $($A shell grep -o 'text="[^"]*"' /data/local/tmp/ui.xml 2>/dev/null | tr -d '\r' | tr '\n' '|' | head -c 300)"
}
xmlband() { grep -o 'Page [0-9]* of [0-9]*' "$R/xml/ui_${1}.xml" 2>/dev/null | head -3 | tr '\n' ' '; }
logcat_snap() { # logcat snapshot: tag -> logcat/<tag>.txt (+ crash buffer <tag>_crash.txt)
  $A logcat -d > "$R/logcat/logcat_${1}.txt" 2>/dev/null
  $A logcat -d -b crash > "$R/logcat/logcat_${1}_crash.txt" 2>/dev/null
  log "LOGCAT $1: $(wc -l < "$R/logcat/logcat_${1}.txt") lines; app FATAL: $(grep -c "FATAL EXCEPTION" "$R/logcat/logcat_${1}.txt")"
}
net_snap() { # /proc/net/tcp{,6} filtered by the app uid -> net/<tag>.txt
  local u=$($A shell stat -c %u /data/data/$PKG | tr -d '\r')
  { echo "# app uid=$u  $(date -u +%H:%M:%S)"; echo "== /proc/net/tcp (rows with uid=$u) =="; $A shell awk -v u=$u 'NR==1 || \$4==u' /proc/net/tcp; echo "== /proc/net/tcp6 (rows with uid=$u) =="; $A shell awk -v u=$u 'NR==1 || \$4==u' /proc/net/tcp6; } > "$R/net/net_${1}.txt" 2>/dev/null
  log "NET $1: app-uid socket rows: $(( $(wc -l < "$R/net/net_${1}.txt") - 4 ))"
}
