#!/usr/bin/env bash
# Shard B (emulator-5562, t13a_acc_a37, 1080x2400) helpers — same cookbook as flow_lib.sh
export PATH="$PATH:/opt/android-sdk/platform-tools:/opt/android-sdk/emulator"
D=emulator-5562
OUT=/home/dev/PDFSigner/reports/t14fr78910/shard_b/raw
HOSTSHOT_CWD=/home/dev/PDFSigner/artifacts/t14fr78910/bootlogs
adb() { command adb -s "$D" "$@"; }

shot() { adb emu screenrecord screenshot "$HOSTSHOT_CWD/_shot_tmp.png" \
  && mv "$HOSTSHOT_CWD/_shot_tmp.png" "$OUT/$1"; }
shot_mean() { python3 - "$OUT/$1" <<'EOF'
import sys
from PIL import Image
import numpy as np
a=np.asarray(Image.open(sys.argv[1]).convert('L'),dtype=float)
print(round(a.mean(),1))
EOF
}
ui_xml() { adb shell rm -f /sdcard/ui.xml; for i in 1 2 3 4 5 6 7 8; do adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; local n=$(adb shell cat /sdcard/ui.xml 2>/dev/null | wc -c); [ "$n" -gt 500 ] && { adb shell cat /sdcard/ui.xml; return 0; }; sleep 2; done; return 1; }
ui_bounds() { ui_xml | python3 - "$1" <<'EOF'
import sys,re
xml=sys.stdin.read(); label=sys.argv[1]
m=re.search(r'text="'+re.escape(label)+r'"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',xml)
if m: a,b,c,d=map(int,m.groups()); print((a+c)//2,(b+d)//2)
else: print("NOTFOUND", label)
EOF
}
ui_grep() { ui_xml | grep -oF "$1" | head -1; }
tap() { adb shell input tap "$1" "$2"; }
logf() { echo "$(date -u +%FT%TZ) $*" >> /home/dev/PDFSigner/reports/t14fr78910/shard_b/capture_log.txt; }
settle() { sleep "${1:-35}"; }
