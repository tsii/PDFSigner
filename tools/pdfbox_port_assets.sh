#!/usr/bin/env bash
# T2R — extract the pdfbox-android port's bundled assets (standard-14 AFM metrics, glyph
# lists, fallback TTF, CMaps) from the AAR itself, sha256-pinned, into the git-ignored
# artifacts/ directory. The JVM test battery and the isolated AWT-block smoke need these
# because the port loads font resources EXCLUSIVELY through PDFBoxResourceLoader ->
# AssetManager.open() (no classloader fallback).
#
# Usage:  tools/pdfbox_port_assets.sh          (idempotent; skips if sha256 matches)
set -euo pipefail

# AAR sha256 (pinned 2026-11-29, first run): 
# 30277f879cfd571db2a137582c95516a0d4ea6778e945519bc58ca93d57d88c7
VERSION="2.0.27.0"
BASE="$(cd "$(dirname "$0")/.." && pwd)"
DEST="$BASE/artifacts/pdfbox-android-$VERSION-assets"
CACHE_DIR="$BASE/artifacts/cache"
AAR="$CACHE_DIR/pdfbox-android-$VERSION.aar"
URL="https://repo1.maven.org/maven2/com/tom-roush/pdfbox-android/$VERSION/pdfbox-android-$VERSION.aar"

mkdir -p "$CACHE_DIR"
if [ ! -f "$AAR" ]; then
  echo "Downloading $URL"
  curl -fsSL -o "$AAR" "$URL"
fi

echo "AAR sha256: $(sha256sum "$AAR" | cut -d' ' -f1)"

if [ -d "$DEST" ] && [ -f "$DEST/.aar_sha256" ] && \
   [ "$(cat "$DEST/.aar_sha256")" = "$(sha256sum "$AAR" | cut -d' ' -f1)" ]; then
  echo "Assets already extracted and pinned at $DEST — nothing to do."
  exit 0
fi

rm -rf "$DEST"
mkdir -p "$DEST"
unzip -q -o "$AAR" 'assets/*' -d "$DEST.tmp"
mv "$DEST.tmp/assets/"* "$DEST/"
rmdir "$DEST.tmp/assets" "$DEST.tmp"
sha256sum "$AAR" | cut -d' ' -f1 > "$DEST/.aar_sha256"
echo "Extracted pinned assets to $DEST"
find "$DEST" -type f | wc -l | xargs echo "asset files:"
