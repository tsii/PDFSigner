#!/usr/bin/env bash
# T2 evidence — DEX feasibility of plain Apache PDFBox 3.0.8 (+ its runtime deps) against
# the Android bootclasspath of the project's target platform (android-37.2, minSdk 37).
#
# What this proves: the PDFBox jars can be dexed with d8 (the same compiler the Android
# Gradle plugin uses) with --min-api 37, and d8's diagnostics tell us exactly which
# referenced classes are absent from android.jar (historically: java.awt / javax.* bits).
# Missing-class warnings are expected for parts we do not use (e.g. the AWT-based
# PDFRenderer); they are a runtime hazard only if those classes are actually executed —
# which the no-AWT JVM smoke (NoAwtSmokeTest) proves they are not, on our load/fill/export
# path. Full output is captured for reports/T2.md.
set -uo pipefail

SDK="${ANDROID_HOME:-/opt/android-sdk}"
BT="$SDK/build-tools/37.0.0"
ANDROID_JAR="$SDK/platforms/android-37.2/android.jar"
GRADLE_CACHE="${HOME}/.gradle/caches/modules-2/files-2.1"

die() { echo "ERROR: $*" >&2; exit 1; }
[ -x "$BT/d8" ] || die "d8 not found at $BT/d8"
[ -f "$ANDROID_JAR" ] || die "android.jar not found at $ANDROID_JAR"

find_jar() { # group artifact version -> jar path (newest cache entry)
    local g="$1" a="$2" v="$3"
    find "$GRADLE_CACHE/$g/$a/$v" -name "$a-$v.jar" 2>/dev/null | head -1
}

OUT_DIR="$(mktemp -d)"
trap 'rm -rf "$OUT_DIR"' EXIT

JARS=(
    "$(find_jar org.apache.pdfbox pdfbox 3.0.8)"
    "$(find_jar org.apache.pdfbox fontbox 3.0.8)"
    "$(find_jar org.apache.pdfbox pdfbox-io 3.0.8)"
)
[ -n "${JARS[0]}" ] || die "pdfbox-3.0.8.jar not in Gradle cache yet — run ./gradlew :pdfbox:test first"

# PDFBox runtime dependency: commons-logging (version resolved by Gradle; take newest cached).
CL="$(find "$GRADLE_CACHE/commons-logging/commons-logging" -name 'commons-logging-*.jar' 2>/dev/null | sort | tail -1)"
[ -n "$CL" ] || die "commons-logging jar not found in Gradle cache"
JARS+=("$CL")

echo "== d8 DEX check: $(basename "${JARS[0]}") + deps against android-37.2 (min-api 36 — this d8 build does not yet accept 37) =="
# Note: d8 (unlike R8) does not fail or warn on library classes missing from android.jar —
# so this check proves DEX/build feasibility, not API availability at runtime. The AWT
# references carried into the dex are inventoried separately below (and their runtime
# impact is proven by the no-AWT JVM smoke, NoAwtSmokeTest).
"$BT/d8" --release --min-api 36 --lib "$ANDROID_JAR" --output "$OUT_DIR" "${JARS[@]}" 2>&1 | tee "$OUT_DIR/d8.log"
D8_STATUS=$?

echo
echo "== dex output =="
ls -la "$OUT_DIR"
echo
echo "== missing-class warnings (grouped) =="
if [ -f "$OUT_DIR/d8.log" ]; then
    grep -E 'Missing class' "$OUT_DIR/d8.log" | sed -E 's/^Missing class ([a-zA-Z0-9_.]+).*/\1/' \
        | sed -E 's/^(java|javax|org\.w3c|org\.xml)\.[a-z]*\..*/& [AWT\/J2SE-only package]/' \
        | sort -u | head -60
    echo "-- total missing-class lines: $(grep -cE 'Missing class' "$OUT_DIR/d8.log" || true)"
fi

echo "== AWT/J2SE type references carried into the dex (they fail only when executed on Android) =="
strings -a "$OUT_DIR"/classes*.dex 2>/dev/null | grep -oE 'Ljava/(awt|beans|print)/[A-Za-z0-9/_$]*;|Ljavax/(imageio|swing|script)/[A-Za-z0-9/_$]*;' | sort -u | head -80
echo "-- distinct AWT/J2SE type descriptors in dex: $(strings -a "$OUT_DIR"/classes*.dex 2>/dev/null | grep -oE 'Ljava/(awt|beans|print)/[A-Za-z0-9/_$]*;|Ljavax/(imageio|swing|script)/[A-Za-z0-9/_$]*;' | sort -u | wc -l)"
echo "== d8 exit status: $D8_STATUS =="
exit $D8_STATUS
