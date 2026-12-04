#!/bin/bash
# Validate F-Droid fastlane metadata for PDF Signer
fail=0
chk(){ local f=$1 max=$2; local n=$(wc -m < "$f"); if [ "$n" -gt "$max" ]; then echo "FAIL $f chars=$n > $max"; fail=1; else echo "OK $f chars=$n <= $max"; fi; }
chk fastlane/metadata/android/en-US/title.txt 50
chk fastlane/metadata/android/en-US/short_description.txt 80
chk fastlane/metadata/android/en-US/full_description.txt 4000
chk fastlane/metadata/android/en-US/changelogs/1.txt 500
chk fastlane/metadata/android/de-DE/title.txt 50
chk fastlane/metadata/android/de-DE/short_description.txt 80
chk fastlane/metadata/android/de-DE/full_description.txt 4000
chk fastlane/metadata/android/de-DE/changelogs/1.txt 500
python3 - <<'PYEOF'
from PIL import Image
import sys
req = {"fastlane/metadata/android/en-US/images/icon.png":(512,512),
 "fastlane/metadata/android/en-US/images/featureGraphic.png":(1024,500)}
ok=True
for p,sz in req.items():
    im=Image.open(p); print(("OK " if im.size==sz else "FAIL ")+f"{p} {im.size} expect {sz}")
    ok &= (im.size==sz)
import glob
shots=sorted(glob.glob("fastlane/metadata/android/en-US/images/phoneScreenshots/*.png"))
print(f"screenshots: {len(shots)}")
ok &= (4<=len(shots)<=6)
for s in shots:
    print("OK",s,Image.open(s).size)
sys.exit(0 if ok else 1)
PYEOF
[ $? -ne 0 ] && fail=1
# changelog versionCode match
vc=$(grep -E "versionCode" app/build.gradle.kts | grep -oE "[0-9]+")
[ -f "fastlane/metadata/android/en-US/changelogs/$vc.txt" ] && echo "OK changelog matches versionCode $vc" || { echo "FAIL changelog versionCode"; fail=1; }
exit $fail
