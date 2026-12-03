# FR-13 — engine text-size work (lane L1, exec wallclock)

Branch `lane/fr13-engine`, base 2ae447a. Gates: `:forms:test` green (32 tests × debug/release, 0
failures), `:core:test` NO-SOURCE (contract module ships no tests); extra `:export:test` green.

**API surface added (`:forms`)**
- `PdfBoxFormEngine.resolvedTextSize(document, qualifiedName): Float` — PDF **points** (pt);
  px conversion = the widget-rect pt→px scale the document surface transform already exposes
  (px = pt · scale) — binding that road is L4's AppGraph territory.
- `PdfBoxFormEngine.fill(..., textSizePt: Float? = null)` and
  `applyFieldValues(..., textSizes: Map<String, Float> = emptyMap())` — additive optional
  params, default = computed value.
- `TextSizeLadder` — pure A-/A+ ladder: ±1 pt, hard range 6..72 (+ `clamp`, `isAtMin/Max`);
  no Android deps, tested without Robolectric.
- `FormTextSizes` — in-memory retained sizes keyed by qualified name; reopen resets (clearAll).

**Size semantics (per UX paper §3):** declared /DA size → else AcroForm default /DA size →
else surrounding-text inference (nearest same-page declared-size text widget, centre distance,
enumeration order breaks ties) → else `clamp(round(widgetH_pt · 0.7), 8, 24)` (widget-less
field → 12 pt). `0`/negative `Tf` operands = auto marker, skipped.

**Export /DA·/AP findings:** text fill uses the port's own appearance generation from /DA;
fill now re-renders /AP by rewriting ONLY the `size Tf` operand inside the generated streams
(/DA string untouched → reopen re-resolves; flatten bakes exactly the patched /AP, so
editable vs flattened sizes agree). `core/export` free text already carries explicit
fontSizePt; field flatten needs no change. **Flag for L4:** the exporter's
`applyFieldValues(document, state)` does not thread retained sizes — wire `FormTextSizes`
into the export call if custom step sizes must survive its PREFILLED/flatten modes.

**Tests:** `PdfBoxFormEngineTextSizeTest` (18 witnesses): declared DA size, auto/negative
markers, form-DA fallback, surrounding inference (nearest-win, cross-page ignored), 0.7 clamp
at min/max + rounding, ladder monotonicity + 6/72 bounds, /AP patch (explicit + default),
non-positive rejection, per-field textSizes map, FormTextSizes retain/reset.
