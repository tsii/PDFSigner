#!/usr/bin/env bash
# Records (host console, 60 fps VP9) a cold start of $1 (= path of the document on the device) in
# the CURRENT night mode, pulls nothing (the .webm is written host-side), extracts every frame
# with ffmpeg and prints the frame timeline of the page window (rows 240..2075): per frame the
# sample counts of the page-window colours (stride 4) and the forbidden light colours (AC-3).
#   record_cold.sh /data/local/tmp/multipage.pdf NAME
export PATH=/opt/android-sdk/platform-tools:$PATH
S=emulator-5560
PKG=de.ii.pdfsigner
OUT=${OUT:-/tmp/c1-captures}
name=$2
dir=$OUT/rec_$name
rm -rf "$dir"; mkdir -p "$dir/frames"
adb -s $S shell am force-stop $PKG
adb -s $S shell pm clear $PKG >/dev/null
sleep 1.5
adb -s $S emu screenrecord start --fps 60 --bit-rate 24M --time-limit 25 "$dir/$name.webm" >/dev/null
echo "$(date -u +%H:%M:%S.%N | cut -c1-12) REC start; cold start $1 (night=$(adb -s $S shell cmd uimode night | tr -d '\r'))"
adb -s $S shell am start -W -a android.intent.action.VIEW -d "file://$1" -t application/pdf >/dev/null 2>&1
echo "$(date -u +%H:%M:%S.%N | cut -c1-12) am start -W returned"
sleep 20
adb -s $S emu screenrecord stop >/dev/null
sleep 2
ffmpeg -v error -i "$dir/$name.webm" -vsync 0 "$dir/frames/f%04d.png" 2>&1 | grep -v "non monotonically" | head -3
python3 - "$dir/frames" <<'PY'
import sys, glob
from PIL import Image
files = sorted(glob.glob(sys.argv[1] + '/f*.png'))
def near(p, c, t=6): return all(abs(p[i]-c[i]) <= t for i in range(3))
W=(255,255,255); PH=(0x2B,0x29,0x30); WIN=(0x14,0x12,0x18); OUT=(0x49,0x45,0x4F)
forb = [(255,255,255),(0xE8,0xE8,0xE8),(0xFE,0xF7,0xFF),(0xCA,0xC4,0xD0),(0xD0,0xCA,0xD1)]
prev=None; rows=[]
for i,f in enumerate(files):
    im = Image.open(f).convert('RGB'); px = im.load()
    c = {'white':0,'placeholder':0,'window':0,'outline':0,'forbidden':0,'other':0}
    mx = 0
    for y in range(240, 2076, 4):
        for x in range(0, 1236, 4):
            p = px[x,y]
            if any(near(p,q,14) for q in forb): c['forbidden'] += 1
            if near(p,W): c['white']+=1
            elif near(p,PH): c['placeholder']+=1
            elif near(p,WIN): c['window']+=1
            elif near(p,OUT): c['outline']+=1
            else: c['other']+=1
            mx = max(mx, max(p))
    rows.append((i, f.split('/')[-1], c, mx))
# collapse into phases
def phase(c):
    if c['placeholder'] > 5000: return 'PLACEHOLDER'
    if c['white'] > 20000: return 'PAPER'
    if c['window'] > 60000: return 'CHROME/WINDOW (no page rect yet)'
    return 'splash/transition'
cur=None; start=None
for i, fn, c, mx in rows:
    ph = phase(c)
    if ph != cur:
        if cur is not None: print(f"  {cur}: files {start}..{pfn} ({i-first} frames)")
        cur=ph; start=fn; first=i
    pfn=fn
print(f"  {cur}: files {start}..{pfn} ({len(rows)-first} frames)")
print("frames per phase with detail:")
for i, fn, c, mx in rows:
    if phase(c) in ('PLACEHOLDER',) : print(f"   {fn} t={i/60:.3f}s {c} maxchannel={mx}")
PY
