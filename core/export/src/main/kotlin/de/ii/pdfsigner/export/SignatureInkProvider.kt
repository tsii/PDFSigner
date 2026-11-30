package de.ii.pdfsigner.export

import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.InkStroke

/**
 * **OW-2 hand-over seam (closed here, contract untouched):** the frozen
 * `Exporter.export(uri, state, mode)` carries no signature-store handle, and the store
 * must not leak into the export lane. This provider is the documented hand-over: the
 * T9 exporter asks it for the already-transformed vector ink of one
 * [SignaturePlacement], and the app's assembly (T13) binds it to
 * `SignatureGeometry.placedStrokes(savedSignature, placement)` (T8, app module) — the
 * KDoc there states: the returned [InkStroke]s are in the **target page's user space**
 * with the placement's position/scale/rotation **already baked in**, page re-stamped to
 * [SignaturePlacement.page], widths and base widths scaled by
 * [SignaturePlacement.scale].
 *
 * **OW-1 (natural size, pinned by T8):** `scale = 1.0` means the placement renders at
 * the saved signature's capture-time ink bounding box size; the provider delivers that
 * semantics, the exporter consumes the result as-is (no store knowledge, no
 * re-derivation — a re-derivation would have no evidence base inside the export lane).
 *
 * The exporter re-stamps the returned strokes' `page` to [SignaturePlacement.page]
 * (defensive; T8 already guarantees it) and rejects an empty result: a placement
 * without ink would be a **silent loss** in the exported PDF — refused loudly with
 * [de.ii.pdfsigner.core.ExportException] instead.
 */
fun interface SignatureInkProvider {

    /**
     * The vector ink the placement renders, in the target page's user space, placement
     * transform already applied (see class KDoc). Must not be empty for a placement.
     */
    fun placedInk(placement: SignaturePlacement): List<InkStroke>
}
