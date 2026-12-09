# PDF Signer — rotated/cropped-page signature fix delivery

- Sent: 2026-12-09T18:04:17Z (SMTP transcript timestamp)
- Relay: mail.ii.de:25, response `250 2.0.0 Ok: queued as AB79A8387CF`
- Recipient: ts@ii.de
- Message-ID: <179683945813.60169.2565852082574001031@ii.de>
- Attachment: PDFSigner-final-82300cac.apk (35,474,087 bytes)
- APK SHA-256: 82300cac330b760ba7377db6fcd6ef9805a5eca9c458b4a042ea085fde03152d
- Signing certificate SHA-256: 8d0892b32197a408f4529688ee293612d14d6593f1e5d3f4ccbbd9d8532959e2 (same dedicated release key as v11)
- Fix commits: 35e94b1 (PageGeometry seam), 09be82e (review gaps), merged as 9f98cc2/5a17fcb
- Evidence: reports/FIX_SIGNATURE_GEOMETRY_IMPL.md, reports/REVIEW_SIGNATURE_GEOMETRY_IMPL.md, reports/REVIEW_SIGNATURE_GEOMETRY_FOLLOWUP.md, reports/BOARD_SIGNATURE_GEOMETRY_VISUAL.md, reports/signature_geometry_probe.json, reports/signature_geometry_probe_api34.json
- Final gates: reports/final_signature_geometry_root.log EXIT 0; reports/final_signature_geometry_connected.log EXIT 0 (app 13/13, pdfbox 4/4)
- Note: legacy rotated-page sessions require re-placement; identity sessions unaffected. Already exported bad PDFs must be regenerated.
