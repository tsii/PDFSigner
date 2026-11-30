package de.ii.pdfsigner.saveshare

import de.ii.pdfsigner.core.ExportMode
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * T10 — the file-name conventions of [ExportNaming] (pure JVM, no framework):
 * original name + mode suffix, no doubled extensions, no path smuggling, S07-master
 * shape (`contract-signed.pdf` in the flattened mode).
 */
class ExportNamingTest {

    @Test
    fun `flattened suffix reproduces the s07 master shape`() {
        assertEquals("contract-signed.pdf", ExportNaming.suggestedFileName("contract.pdf", ExportMode.FLATTENED_FINAL))
        assertEquals("contract-editable.pdf", ExportNaming.suggestedFileName("contract.pdf", ExportMode.PREFILLED_EDITABLE_FORM))
    }

    @Test
    fun `extension stripping is case insensitive and never doubles`() {
        assertEquals("contract-signed.pdf", ExportNaming.suggestedFileName("contract.PDF", ExportMode.FLATTENED_FINAL))
        assertEquals("no-extension-signed.pdf", ExportNaming.suggestedFileName("no-extension", ExportMode.FLATTENED_FINAL))
    }

    @Test
    fun `an already suffixed name is not suffixed twice`() {
        assertEquals(
            "contract-signed.pdf",
            ExportNaming.suggestedFileName("contract-signed.pdf", ExportMode.FLATTENED_FINAL),
        )
        // But switching the mode on an already-saved flattened export still names the mode.
        assertEquals(
            "contract-signed-editable.pdf",
            ExportNaming.suggestedFileName("contract-signed.pdf", ExportMode.PREFILLED_EDITABLE_FORM),
        )
    }

    @Test
    fun `path separators and illegal characters are replaced not stripped into paths`() {
        assertEquals(
            "report_backup-signed.pdf",
            ExportNaming.suggestedFileName("report/backup.pdf", ExportMode.FLATTENED_FINAL),
        )
        assertEquals(
            "a_b_2c-signed.pdf",
            ExportNaming.suggestedFileName("a:b*2c.pdf", ExportMode.FLATTENED_FINAL),
        )
    }

    @Test
    fun `an unusable name falls back to the default stem`() {
        assertEquals("document-signed.pdf", ExportNaming.suggestedFileName("", ExportMode.FLATTENED_FINAL))
        assertEquals("document-editable.pdf", ExportNaming.suggestedFileName("   ", ExportMode.PREFILLED_EDITABLE_FORM))
        assertEquals("document-signed.pdf", ExportNaming.suggestedFileName(".pdf", ExportMode.FLATTENED_FINAL))
    }
}
