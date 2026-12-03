# FR-12 diagnosis

- Fixture: `fixtures/out/fw4.pdf`, 208845 bytes; SHA-256 `92444d8856ce55d9e25dca8b6d1420634fc68b11e1ab1f760916ea29ddd312b2` (https://www.irs.gov/pub/irs-pdf/fw4.pdf).
- Geometry (`pdfinfo -f 1 -l 5 -box`): pages 1–5 | MediaBox = CropBox [0, 0, 611.98, 791.97] pt | Rotate 0.
- 12c refuted for this fixture: crop/rotation mismatch is absent; the renderer guard is at `app/src/main/java/de/ii/pdfsigner/ui/document/real/PdfRendererTileSource.kt:122-133`.
- 12a confirmed as a conditional persistent-blank mechanism, not proven as this fixture's observed trigger: renderer exceptions return null (`PdfRendererTileSource.kt:100-108`); cancellations and closed executor can also return null (`:83-86,101,111`).
- `app/src/main/java/de/ii/pdfsigner/ui/document/DocumentSurface.kt:453,466-475` paints a white page and light-gray missing-tile placeholders; delivery removes pending, does not cache null, and only invalidates (`:922-930`). Drawing does not request tiles.
- Thus a null delivered after the viewport settles is not retried until another request trigger (e.g. gesture end `:530-535`, resize `:363-369`, or scroll/zoom change `:933-935`); a gesture end while still pending also cannot retry it (`:912-915`).
- 12b not established as the observed trigger: provider's 32 MiB holds only one full density-8 tile including overhead, but the separate surface cache is 64 MiB (`surface/TileCache.kt:15-20`); serial execution and provider eviction alone do not prove starvation. A visible set exceeding the surface bound remains a separate possible eviction issue; viewport and delivery evidence are needed before prescribing a second fix.
- 12d: surface zoom ceiling is 24 px/pt (`surface/SurfaceTransform.kt:189`), but tile density caps at 8 (`surface/TileGrid.kt:27-32`); no change without deputy.
- Minimal implementation list: `DocumentSurface.kt:922-930`: schedule bounded, delayed retries for null tiles still visible at the current document/zoom; deduplicate via pending, cancel/guard retries on detach or viewport change, and avoid an infinite immediate failure loop. Add regression tests for null-then-success in a settled viewport and permanent failure/backoff/lifecycle.
- No second fix justified by current evidence; capture render failures and actual visible/cache demand if the reported fixture remains blank after 12a is addressed.
