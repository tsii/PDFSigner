#!/usr/bin/env bash
# T13a — capture :ui screen skeletons on an emulator beside their masters.
#
# Renders every screen (S01–S07 + S04b) in light and dark through the :ui-preview
# harness at the master viewport (412×916 dp via `wm size` 1236×2748 @ 480 dpi = 3x),
# rasterises the matching master with rsvg-convert and writes side-by-side sheets
# (master left, render right) plus the raw renders to artifacts/t13a/.
#
# Usage: tools/t13a_capture.sh [ANDROID_SERIAL]   (expects a booted emulator)
# Needs: adb, emulator, rsvg-convert, ImageMagick convert.
set -euo pipefail
cd "$(dirname "$0")/.."

SERIAL="${1:-${ANDROID_SERIAL:-}}"
ADB=(/opt/android-sdk/platform-tools/adb)
if [[ -n "$SERIAL" ]]; then ADB+=(-s "$SERIAL"); fi
OUT=artifacts/t13a
APK=ui-preview/build/outputs/apk/debug/ui-preview-debug.apk
mkdir -p "$OUT"

# Master viewport 412×916 dp at 3x.
"${ADB[@]}" shell wm size 1236x2748
"${ADB[@]}" shell wm density 480
"${ADB[@]}" shell settings put system font_scale 1.0

# Gesture navigation (24 dp inset, as the masters assume) and no animations.
"${ADB[@]}" shell cmd overlay enable com.android.internal.systemui.navbar.gestural >/dev/null 2>&1 || true
for key in window_animation_scale transition_animation_scale animator_duration_scale; do
  "${ADB[@]}" shell settings put global "$key" 0
done
"${ADB[@]}" install -r -t "$APK" >/dev/null

# The API 37 image's screencap/screenrecord readback is broken on this host
# ("!rcEnc->featureInfo()->hasReadColorBufferDma") and PixelCopy destabilises the guest,
# so the harness draws its decor view into a bitmap (--es capture software) and the
# file is pulled with run-as (debuggable app). System bars are not part of that capture.
screens=(S01 S02 S03 S04 S04b S05 S06 S07)
declare -A master=(
  [S01]=S01_open_empty [S02]=S02_document_surface [S03]=S03_pen_sheet [S04]=S04_signature_capture_place
  [S04b]=S04b_signature_place [S05]=S05_field_editors [S06]=S06_free_text [S07]=S07_export_share
)
PKG=de.ii.pdfsigner.uipreview
for theme in light dark; do
  for s in "${screens[@]}"; do
    "${ADB[@]}" shell run-as "$PKG" rm -f files/preview.png
    "${ADB[@]}" shell am force-stop "$PKG" || true
    sleep 1
    "${ADB[@]}" logcat -c
    "${ADB[@]}" shell am start -W -n "$PKG/.PreviewActivity" --es screen "$s" --es theme "$theme" --es capture software >/dev/null
    for _ in $(seq 1 20); do
      "${ADB[@]}" logcat -d -s PreviewActivity 2>/dev/null | grep -q "saved" && break
      sleep 0.5
    done
    "${ADB[@]}" logcat -d -s PreviewActivity 2>/dev/null | grep -E "insets|saved" | sed "s/^/    [$s $theme] /" || true
    "${ADB[@]}" shell run-as "$PKG" cat files/preview.png > "$OUT/render_${s}_${theme}.png"
    rsvg-convert -w 1236 -h 2748 "docs/design/${master[$s]}_${theme}.svg" -o "$OUT/master_${s}_${theme}.png"
    convert "$OUT/master_${s}_${theme}.png" "$OUT/render_${s}_${theme}.png" +append -resize 50% "$OUT/side_${s}_${theme}.png"
    echo "captured $s $theme $(identify -format '%wx%h' "$OUT/render_${s}_${theme}.png")"
  done
done
"${ADB[@]}" shell wm size reset
"${ADB[@]}" shell wm density reset
echo "done: $OUT/side_<screen>_<theme>.png (master left, render right)"
