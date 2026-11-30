From: pdfsigner-delivery@ii.de
To: ts@ii.de
Subject: PDF Signer - release candidate APK (suite-validated, commit 89da730)

PDF Signer release candidate — re-delivery with the proven transport encoding
(the earlier two attempts used a hand-rolled serialization that arrived damaged
on your side; this send uses the sequential ESMTP + explicit base64 mechanism
proven in the sister project).

  File:       PDFSigner-release-candidate-89da730.apk
  Size:       44,089,297 bytes (must match EXACTLY after download)
  SHA-256:     21c6459f155f5a9e83fbfe64362af13a968feaf1fa28b566900e7af7cb190351
  Commit:     89da730 (main; design-approved ACC#6, OW-89 guard merged)
  applicationId: de.ii.pdfsigner (client-approved 2026-11-30)

Validation state of this exact artifact:
  - T14 emulator validation suite: 12/12 GREEN (release gate passed)
  - Design acceptance: ACC#6 PASS, all screens both themes
  - Zero permissions beyond baseline; no INTERNET; zero app-originated
    network connections witnessed during a full flow on device

Installation (GrapheneOS, Pixel 10 Pro XL):
  1. Download the .apk attachment (44,089,297 bytes).
  2. Open it from the Files app; allow installing from this source when prompted.
  3. The system installer should accept it. If it still reports a problem,
     check the file size first — any deviation means the transport truncated
     it again.

Delivery channel per the approved ruling: direct SMTP to mail.ii.de:25,
unauthenticated; full ESMTP transcript logged per attempt.
