#!/usr/bin/env bash
# ACC T13a capture recipe (acceptance seat, 2026-11-29) — evidence companion, not project tooling.
# Environment that makes the API 37 default image usable for edge-to-edge renders on this host:
#   adb root; setprop debug.sf.luma_sampling 0      (stops the SurfaceFlinger RegionSampling abort loop)
#   navigation_mode 2 + gestural navbar overlay     (24 dp gesture inset as the masters assume)
# Then per screen: no `logcat -c`, retry `am start` (system_server aborts in TaskSnapshot readback
# when an app task stops — GoldfishMapper::readFromHost assert; it restarts within ~15 s).
set -uo pipefail
SERIAL="${1:-emulator-5580}"
ADB=(/opt/android-sdk/platform-tools/adb -s "$SERIAL")
PKG=de.ii.pdfsigner.uipreview
OUT="${2:-/tmp/t13a_acc/r}"
screens=(${3:-S01 S02 S03 S04 S04b S05 S06 S07})
themes=(${4:-light dark})
mkdir -p "$OUT"
"${ADB[@]}" shell wm size 1236x2748
"${ADB[@]}" shell wm density 480
"${ADB[@]}" shell settings put system font_scale 1.0
for theme in "${themes[@]}"; do
  for s in "${screens[@]}"; do
    "${ADB[@]}" shell run-as "$PKG" rm -f files/preview.png 2>/dev/null
    "${ADB[@]}" shell am force-stop "$PKG" >/dev/null 2>&1
    ok=0
    for try in $(seq 1 30); do
      if "${ADB[@]}" shell am start -W -n "$PKG/.PreviewActivity" --es screen "$s" --es theme "$theme" --es capture software >/dev/null 2>&1; then ok=1; break; fi
      sleep 2
    done
    [[ $ok == 1 ]] || { echo "FAILED start $s $theme"; continue; }
    saved=0
    for _ in $(seq 1 30); do
      "${ADB[@]}" shell run-as "$PKG" ls files/ 2>/dev/null | grep -q preview.png && { saved=1; break; }
      sleep 0.5
    done
    sleep 1
    "${ADB[@]}" shell run-as "$PKG" cat files/preview.png > "$OUT/render_${s}_${theme}.png"
    echo "$(date -u +%T) $s $theme $(identify -format '%wx%h' "$OUT/render_${s}_${theme}.png" 2>/dev/null) start_tries=$try"
  done
done
"${ADB[@]}" shell wm size reset
"${ADB[@]}" shell wm density reset
