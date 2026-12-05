#!/usr/bin/env bash
# C1 OWED-DARK-PAGE implementation — full unfiltered gates on branch close-c1-impl, one at a time,
# offline (worktree wt/close-c1impl). Logs: reports/close_c1/impl_gates/<gate>.log
# (EXIT code appended; load snapshots load_<gate>.{before,after}.txt).
set -u
cd /home/dev/PDFSigner/wt/close-c1impl || exit 1
export ANDROID_HOME=/opt/android-sdk
G=reports/close_c1/impl_gates
run() {
  local name=$1; shift
  free -g > "$G/load_$name.before.txt"
  echo "START $(date -u +%FT%TZ) cwd=$(pwd) head=$(git rev-parse --short HEAD) dirty=$(git status --short | grep -v '^??' | wc -l)" > "$G/$name.log"
  echo "CMD ./gradlew $*" >> "$G/$name.log"
  ./gradlew "$@" --offline --no-build-cache >> "$G/$name.log" 2>&1
  echo "EXIT=$?" >> "$G/$name.log"
  free -g > "$G/load_$name.after.txt"
  echo "END $(date -u +%FT%TZ)" >> "$G/$name.log"
}
run testDebugUnitTest :app:testDebugUnitTest
run testReleaseUnitTest :app:testReleaseUnitTest
run frHarnessTest :app:frHarnessTest
run frHarnessReleaseTest :app:frHarnessReleaseTest
run modules_test :core:test :font:test :freetext:test :pdfbox-shims:test :forms:test :export:test :session:test :ui:testDebugUnitTest :ui:testReleaseUnitTest :ui-preview:testDebugUnitTest :pdfbox:testDebugUnitTest
( cd ink && ../gradlew test --offline --no-build-cache > "$OLDPWD/$G/ink_test.log" 2>&1; echo "EXIT=$?" >> "$OLDPWD/$G/ink_test.log" )
echo "ALL GATES DONE $(date -u +%FT%TZ)" > "$G/_done.txt"
