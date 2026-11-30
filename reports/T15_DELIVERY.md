# T15 — Delivery report (release candidate to ts@ii.de)

## Candidate
- Repository: main @ `89da730` (final SHA; design-approved ACC#6, OW-89 guard merged)
- Artifact: `PDFSigner-release-candidate-89da730.apk`
- SHA-256: `21c6459f155f5a9e83fbfe64362af13a968feaf1fa28b566900e7af7cb190351`
- Size: 44,089,297 bytes
- applicationId: `de.ii.pdfsigner` (client-approved 2026-11-30 15:50 UTC)
- Validation: T14 emulator suite 12/12 GREEN on this exact artifact (release gate passed); design acceptance ACC#6 PASS (whole candidate, both themes)
- The delivered file is the suite-pinned artifact (same-SHA rule per the deputy; no cross-build reproducibility claimed per OW-80)

## Delivery channel (client ruling R10): direct SMTP to the recipient MX, unauthenticated
- Host: mail.ii.de:25, envelope From `pdfsigner-delivery@ii.de`, MIME attachment to `ts@ii.de`
- Budget: ≤3 attempts; response codes logged per attempt

## Attempt 1 (FAILED — logged per R10)
- MAIL FROM 250 · RCPT TO 250 · DATA 354 → **421 4.4.2 smtp.ii.de Error: timeout exceeded** during the base64 body push (smtplib's line-by-line send was too slow for the server's DATA-phase timeout). Full log: `artifacts/t15/smtp_log_attempt1.txt`.

## Attempt 2 (ACCEPTED)
- Banner 220 · EHLO 250 · MAIL FROM 250 · RCPT TO 250 · DATA 354 → 60.3 MB dot-stuffed payload pushed in **6.7 s** (raw 256-KB chunks) → **250 2.0.0 Ok: queued as 9BC38838023** · QUIT 221.
- Server advertised SIZE 524288000 (size was never the constraint).
- Full log: `artifacts/t15/smtp_log_attempt2.txt`.

## Result
**DELIVERED** — queued as `9BC38838023` on attempt 2/3. The client accepted the deliverability risk of unauthenticated submission (R10); spam-folder check on the recipient side is advised.
