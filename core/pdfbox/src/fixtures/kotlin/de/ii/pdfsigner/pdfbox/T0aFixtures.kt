package de.ii.pdfsigner.pdfbox

import java.io.File
import java.security.MessageDigest
import kotlin.io.path.Path

/**
 * T9R — loader for the **authoritative T0a fixture set** (`fixtures/out/`, merged on main
 * at `9b462a5`: 5 deterministic PDFs + `sha256sum`). Copied verbatim into this worktree
 * (the lane branches before the merge; no rebase per the wallclock ruling) until the next
 * natural integration. Tests pin the custody sha256s from `fixtures/out/sha256sum`.
 *
 * The set: multipage (>= 5 pages), form (all AcroForm types incl. signature field),
 * font-declared, font-undeclared, curved-text.
 */
object T0aFixtures {

    /** Worktree-root fixtures dir (walk up from the module working dir, PortTestInit pattern). */
    val dir: File? by lazy {
        var d = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (d != null) {
            val candidate = Path(d.path, "fixtures", "out").toFile()
            if (candidate.isDirectory) return@lazy candidate
            d = d.parentFile
        }
        null
    }

    fun bytes(name: String): ByteArray =
        dir?.resolve(name)?.takeIf { it.isFile }?.readBytes()
            ?: error("fixture fixtures/out/$name not found (T0a authoritative set, main 9b462a5)")

    /** sha256 (hex, lowercase) of a fixture — for custody asserts in the spike battery. */
    fun sha256(name: String): String =
        MessageDigest.getInstance("SHA-256").digest(bytes(name))
            .joinToString("") { "%02x".format(it) }

    /** All-field-types AcroForm PDF (text/checkbox/radio/combo + signature field). */
    const val FORM = "form.pdf"
    /** Multi-page document (>= 5 pages) for page-routed fill content. */
    const val MULTIPAGE = "multipage.pdf"

    /** Custody pins from fixtures/out/sha256sum (T0a merge `9b462a5`). */
    const val FORM_SHA256 = "e215603a9ef06eb91e6d5a8fe0157b16ce2782efb6635c75b3c7e9ca206d6145"
    const val MULTIPAGE_SHA256 = "fce01545e58e2cd1a18c3e48463554ec4e022a816d0d2949ef5e4e0e37ad1da3"
}
