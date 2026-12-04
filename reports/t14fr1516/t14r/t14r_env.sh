#!/usr/bin/env bash
# T14R — FR-15/16 candidate regression-suite capture helper (evidence companion, not project tooling).
# Device: ONLY emulator-5560, 1236x2748 @3.0. Host capture only (adb emu screenrecord screenshot).
# NO force-stop except F6 cold restart. No HOME (TaskSnapshotPer SIGABRT image defect).
# APK pin: 11cb41e97b2e95f9e836f4e7deaed149271a8af5641a6e28460ef8d1f0de1a8b (main-worktree build,
# proven byte-identical to installed base.apk on 2026-12-04).
export ANDROID_SERIAL=emulator-5560
A=/home/dev/android-sdk/platform-tools/adb
R=/home/dev/PDFSigner/reports/t14fr1516/t14r
PKG=de.ii.pdfsigner
LOG=$R/capture_log.txt
mkdir -p "$R/raw" "$R/session" "$R/xml" "$R/logcat" "$R/pdf" "$R/pm"

log() { echo "$(date -u +%H:%M:%S) $*" | tee -a "$LOG"; }
settle() { sleep "${1:-20}"; }
pid() { $A -s emulator-5560 shell pidof $PKG | tr -d '\r'; }
tap() { $A -s emulator-5560 shell input tap "$1" "$2"; sleep "${3:-1.2}"; }
key() { $A -s emulator-5560 shell input keyevent "$1"; sleep "${2:-1.0}"; }
text() { $A -s emulator-5560 shell input text "$1"; sleep "${2:-0.8}"; }
swipe() { $A -s emulator-5560 shell input swipe "$1" "$2" "$3" "$4" "${5:-300}"; sleep "${6:-1.5}"; }
shot() { # lossless console screenshot -> raw/<name>.png
  local name="$1" f="" i
  rm -rf "$R/tmpshot"; mkdir -p "$R/tmpshot"
  $A -s emulator-5560 emu screenrecord screenshot "$R/tmpshot" >/dev/null 2>&1
  for i in $(seq 1 40); do f=$(ls "$R/tmpshot"/Screenshot_*.png 2>/dev/null | head -1); [ -n "$f" ] && break; sleep 0.25; done
  [ -n "$f" ] || { log "SHOT FAILED $name"; return 1; }
  sleep 0.4
  mv "$f" "$R/raw/${name}.png"
  log "SHOT $name sha16=$(sha256sum "$R/raw/${name}.png" | cut -c1-16)"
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
view() { $A -s emulator-5560 shell am start -a android.intent.action.VIEW -t application/pdf -d "file:///data/local/tmp/$1" $PKG >/dev/null 2>&1; sleep "${2:-2.5}"; }
uid() { $A -s emulator-5560 shell dumpsys package $PKG | grep -m1 userId= | grep -o '[0-9]*'; }
sess() { # pull session.pss (checkpoint): tag -> session/<tag>.pss + sha + decoded
  local tag="$1"
  local f="$R/session/session_${tag}.pss"
  $A -s emulator-5560 pull /data/data/$PKG/files/session.pss "$f" >/dev/null 2>&1 || { log "SESS $tag: no session.pss"; return 1; }
  log "SESS $tag: sha256 $(sha256sum "$f" | cut -c1-16)… $(stat -c %s "$f") B; decode: $(python3 /home/dev/PDFSigner/reports/t14/decode_pss.py "$f" | tr '\n' ';' | cut -c1-400)"
}
xml() { # uiautomator dump -> xml/<tag>.xml
  $A -s emulator-5560 shell uiautomator dump /data/local/tmp/t14r_ui.xml >/dev/null 2>&1
  $A -s emulator-5560 pull /data/local/tmp/t14r_ui.xml "$R/xml/ui_${1}.xml" >/dev/null 2>&1
  log "XML $1: $($A -s emulator-5560 shell grep -o 'text="[^"]*"' /data/local/tmp/t14r_ui.xml 2>/dev/null | tr -d '\r' | tr '\n' '|' | head -c 300)"
}
logcat_snap() { # logcat snapshot: tag -> logcat/<tag>.txt (+ crash buffer <tag>_crash.txt)
  $A -s emulator-5560 logcat -d > "$R/logcat/logcat_${1}.txt" 2>/dev/null
  $A -s emulator-5560 logcat -d -b crash > "$R/logcat/logcat_${1}_crash.txt" 2>/dev/null
  log "LOGCAT $1: $(wc -l < "$R/logcat/logcat_${1}.txt") lines; app FATAL: $(grep -c "FATAL EXCEPTION" "$R/logcat/logcat_${1}.txt")"
}
pinch() { # MTInject pinch: pinch <cx> <cy> <startspan> <endspan> <steps> <dur_ms>
  $A -s emulator-5560 shell CLASSPATH=/data/local/tmp/MTInject.jar app_process / MTInject pinch \
    $(($1-$3/2)) "$2" $(($1+$3/2)) "$2" $(($1-$4/2)) "$2" $(($1+$4/2)) "$2" "$5" "$6"
  sleep "${7:-1.0}"
}
sigsha() { $A -s emulator-5560 shell sha256sum /data/data/$PKG/files/signature.sig 2>/dev/null | tr -d '\r' | awk '{print substr($1,1,16)}'; }
fileslist() { $A -s emulator-5560 shell ls /data/data/$PKG/files/ | tr -d '\r' | tr '\n' ' '; }
