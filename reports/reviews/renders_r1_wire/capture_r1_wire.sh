#!/usr/bin/env bash
# R1-WIRE master-witness capture (lane D-R1, attempt R1-a2) — evidence companion of the
# repair lane, not project tooling. Environment = ACC #6's: private AVD acc3_a37,
# emulator-5582, 1236x2748 @480 (412x916 dp @3x), gesture nav, adb root,
# debug.sf.luma_sampling 0, software draw, lossless console captures, >=20 s settle
# after every process restart, retry-until-different (a shot identical to its
# predecessor is stale and is retaken).
# States: S01 (empty, WIP-free) and S07 (export/share dialog over the open form.pdf).
# Usage: source this file; then: s01_pass; s07_pass; sides; diffs
export ANDROID_SERIAL=emulator-5582
A=/opt/android-sdk/platform-tools/adb
WT=/home/dev/PDFSigner/wt/r1wire
R=$WT/reports/reviews/renders_r1_wire
PKG=de.ii.pdfsigner
LOG=$R/capture_log.txt
APK=$WT/app/build/outputs/apk/debug/app-debug.apk
PARTNER=/home/dev/PDFSigner/wt/wiring/reports/reviews/renders_acc6_s02/raw  # approved ACC#6 frames of the same states (97acfe9)
mkdir -p "$R/raw" "$R/tmp"

log() { echo "$(date -u +%H:%M:%S) $*" | tee -a "$LOG"; }
settle() { sleep "${1:-20}"; }
tap() { "$A" shell input tap "$1" "$2"; sleep "${3:-1.0}"; }
pid() { "$A" shell pidof $PKG | tr -d '\r'; }
view() { # ACTION_VIEW <file in /data/local/tmp>
  "$A" shell am start -a android.intent.action.VIEW -t application/pdf -d "file:///data/local/tmp/$1" $PKG >/dev/null 2>&1; sleep "${2:-2.0}"; }

shot() { # lossless console screenshot -> raw/render_<name>.png (retry-until-different)
  local name="$1" prev="$2" f="" i new
  for i in $(seq 1 10); do
    rm -rf "$R/tmp/shot"; mkdir -p "$R/tmp/shot"
    "$A" emu screenrecord screenshot "$R/tmp/shot" >/dev/null 2>&1
    f=""; for i in $(seq 1 40); do f=$(ls "$R/tmp/shot"/Screenshot_*.png 2>/dev/null | head -1); [ -n "$f" ] && break; sleep 0.25; done
    [ -n "$f" ] || { log "SHOT FAILED $name"; return 1; }
    sleep 0.4
    new="$R/raw/render_${name}.png"
    mv "$f" "$new"
    if [ -z "$prev" ] || ! cmp -s "$prev" "$new"; then
      log "$name $(identify -format '%wx%h' "$new") pid $(pid) — differs from predecessor (fresh frame)"
      return 0
    fi
    log "$name: identical to predecessor — stale frame, retry $i"
    sleep 2
  done
  log "$name: RETRY-UNTIL-DIFFERENT exhausted (10 identical frames) — keeping last"
  return 1
}

side() { # side <S> <theme> [renderName] — master (left) | render (right), whole-screen, 50%
  local s="$1" t="$2" rn="${3:-${1}_${2}}"
  rsvg-convert -w 1236 -h 2748 "$WT/docs/design/${s}_${t}.svg" -o "$R/masters/master_${s}_${t}.png"
  convert "$R/masters/master_${s}_${t}.png" "$R/raw/render_${rn}.png" +append -resize 50% "$R/side_${s}_${t}.png" &&
    log "side_${s}_${t}.png = master | render_${rn}.png $(identify -format '%wx%h' "$R/side_${s}_${t}.png")"
}

diffpx() { # pixel diff vs the approved ACC#6 frame of the same state
  local name="$1" partner="$2"
  local d="$R/raw/diff_${name}.png"
  compare -metric AE "$PARTNER/$partner" "$R/raw/render_${name}.png" "$d" 2>"$R/raw/diff_${name}.ae" || true
  log "diff ${name} vs approved ${partner}: AE $(cat "$R/raw/diff_${name}.ae") px (0 = identical)"
}

adb() { "$A" "$@"; }
