package de.ii.pdfsigner.saveshare

import de.ii.pdfsigner.core.ExportMode

/**
 * T10 (duty D-F5-share) — file-name conventions for everything the app writes out.
 *
 * Both export modes land at a user-visible destination (SAF picker location, share
 * sheet target), so the exported file name must say WHAT it is: the **original
 * document name + a per-mode suffix** (client ruling: S07's master shows
 * `contract-signed.pdf` for the flattened mode — the flattened suffix reproduces
 * exactly that shape):
 *  - [FLATTENED_FINAL][ExportMode.FLATTENED_FINAL] → `-signed` (the final, baked PDF);
 *  - [PREFILLED_EDITABLE_FORM][ExportMode.PREFILLED_EDITABLE_FORM] → `-editable`
 *    (still a live form).
 *
 * All output is i18n-neutral ASCII (N6): suffixes are English by design and are not
 * localizable (they name the document TYPE, not UI text).
 */
object ExportNaming {

    /** The one MIME type this app reads and writes (F1/F5). */
    const val PDF_MIME = "application/pdf"

    /** Canonical PDF file extension (lowercase; comparison is case-insensitive). */
    const val PDF_EXTENSION = ".pdf"

    /** Mode suffix: the flattened final PDF (values baked, nothing editable). */
    const val SUFFIX_FLATTENED = "-signed"

    /** Mode suffix: the prefilled but still editable form. */
    const val SUFFIX_EDITABLE = "-editable"

    /** Fallback stem when the source document had no usable name at all. */
    const val DEFAULT_STEM = "document"

    /**
     * Hard byte cap for the user-edited stem (P2 fix, review exec-0e1b0dfb):
     * Android file systems bound a single file NAME at NAME_MAX = **255 bytes**
     * (ext4/f2fs — the same bound the SAF CreateDocument destination and the
     * FileProvider staging dir sit on). The S07 edit field is unbounded text, so the
     * sanitized stem is truncated to at most [MAX_STEM_BYTES] UTF-8 bytes BEFORE the
     * `.pdf` extension is ensured: 240 + 4 (`.pdf`) = 244 bytes leaves headroom
     * under the 255-byte limit. The cap is BYTE-based, not char-based — a 200-char
     * emoji edit is ~800 UTF-8 bytes and would still crash `File.writeBytes` with
     * ENAMETOOLONG under a naive `.take(200)`.
     */
    const val MAX_STEM_BYTES = 240

    /** The suffix the given [mode] appends to the original document stem. */
    fun suffix(mode: ExportMode): String = when (mode) {
        ExportMode.FLATTENED_FINAL -> SUFFIX_FLATTENED
        ExportMode.PREFILLED_EDITABLE_FORM -> SUFFIX_EDITABLE
    }

    /**
     * The suggested file name for one export: `<original stem><mode suffix>.pdf`.
     *
     * Rules (evidence: `ExportNamingTest`):
     *  - the `.pdf` extension of the original name is stripped first (case-insensitive),
     *    then re-appended — never doubled;
     *  - if the stem ALREADY carries this mode's suffix (the user exported a document
     *    whose name ends in `-signed`/`-editable`), the suffix is not appended a second
     *    time (`contract-signed.pdf` flattened stays `contract-signed.pdf`);
     *  - path separators and characters that are illegal in file names on Android are
     *    replaced with `_` (the name travels into an SAF `EXTRA_TITLE` and a
     *    FileProvider share file — it must never smuggle a path);
     *  - an empty/whitespace name falls back to [DEFAULT_STEM].
     */
    fun suggestedFileName(displayName: String, mode: ExportMode): String {
        val cleaned = sanitize(displayName).trim()
        val lowered = cleaned.lowercase()
        val stem = if (lowered.endsWith(PDF_EXTENSION)) cleaned.dropLast(PDF_EXTENSION.length) else cleaned
        val base = if (stem.isEmpty()) DEFAULT_STEM else stem
        val sfx = suffix(mode)
        return if (base.endsWith(sfx)) {
            base + PDF_EXTENSION
        } else {
            base + sfx + PDF_EXTENSION
        }
    }

    /**
     * The user-edited S07 file name as the ACTUAL export name (OW-93): sanitized (a
     * name must never smuggle a path into the SAF `EXTRA_TITLE` or the FileProvider
     * staging dir), byte-capped to [MAX_STEM_BYTES] (P2: an unbounded edit must not
     * overflow the 255-byte file-name limit on the staging/SAF write), the `.pdf`
     * extension ensured (case-insensitive, AFTER the cap). No mode suffix is
     * appended — the S07 field edits the FULL name (its prefill already carries
     * the suffix).
     *
     * A BLANK edit is the CALLER's contract ([AppGraph.withEditedName] short-circuits
     * it to the engine suggestion — the UI path never relies on the fallback below);
     * the [DEFAULT_STEM] fallback is defense-in-depth so a direct call can never
     * produce an empty file name (P3 fix, review exec-0e1b0dfb: previously documented
     * as a reachable branch — dead on the UI path, kept as a guard).
     */
    fun editedFileName(name: String): String {
        val cleaned = byteCapped(sanitize(name).trim(), MAX_STEM_BYTES).ifEmpty { DEFAULT_STEM }
        return if (cleaned.lowercase().endsWith(PDF_EXTENSION)) {
            cleaned
        } else {
            cleaned + PDF_EXTENSION
        }
    }

    /**
     * Strips what a picked share file name must never contain: path separators
     * (a name must not carry directory structure into the SAF `EXTRA_TITLE` or the
     * FileProvider staging dir) and characters illegal on Android file systems.
     */
    /**
     * Truncates [name] to at most [maxBytes] UTF-8 bytes without splitting a code
     * point (the result is a real file name — no U+FFFD replacement chars). Applied
     * BEFORE the `.pdf` extension is ensured (see [MAX_STEM_BYTES]).
     */
    private fun byteCapped(name: String, maxBytes: Int): String {
        var used = 0
        var end = 0
        while (end < name.length) {
            val codePoint = name.codePointAt(end)
            val size = when {
                codePoint <= 0x7F -> 1
                codePoint <= 0x7FF -> 2
                codePoint <= 0xFFFF -> 3
                else -> 4
            }
            if (used + size > maxBytes) break
            used += size
            end += Character.charCount(codePoint)
        }
        return name.substring(0, end)
    }

    private fun sanitize(name: String): String = name
        .replace(Regex("[\\\\/]"), "_")
        .replace(Regex("[:*?\"<>|]"), "_")
}
