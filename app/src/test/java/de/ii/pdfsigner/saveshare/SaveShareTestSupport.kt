package de.ii.pdfsigner.saveshare

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import kotlin.io.path.Path

/**
 * T10 test support — the Robolectric-tier equivalents of the :export battery's
 * `T0aFixtures`/`ExportTestInit` (the app tier cannot use :pdfbox's fixture sources
 * or the shims route; see [PortAssetsShadow]).
 */
internal object SaveShareTestSupport {

    // ---------------------------------------------------------------- fixtures

    /** Worktree root (located like :export's ExportTestInit: walk up to fixtures/out). */
    val worktreeRoot: File by lazy {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (Path(dir.path, "fixtures", "out").toFile().isDirectory) return@lazy dir
            dir = dir.parentFile
        }
        error("worktree root (fixtures/out) not found above ${System.getProperty("user.dir")}")
    }

    /**
     * The authoritative T0a form.pdf (custody pin `T0aFixtures.FORM_SHA256`, verbatim
     * from core/pdfbox/src/fixtures — the stateful OW-22-fixed set, `b49fab4`).
     */
    const val FORM_SHA256 = "64b1b1c296a6c2b6ebbd26560be2206ba39b994c5e6e924244e9a3acfe2a4656"

    fun formPdfBytes(): ByteArray = readFixture("form.pdf")

    private fun readFixture(name: String): ByteArray {
        val file = Path(worktreeRoot.path, "fixtures", "out", name).toFile()
        check(file.isFile) { "fixture fixtures/out/$name not found (T0a authoritative set)" }
        return file.readBytes()
    }

    fun sha256(bytes: ByteArray): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    // ---------------------------------------------------------------- port init

    /**
     * Inits the port asset backend for the Robolectric tier: the extracted AAR assets
     * (artifacts/pdfbox-android-2.0.27.0-assets, sha-pinned by tools/pdfbox_port_assets.sh).
     * Idempotent per JVM.
     */
    fun initPortAssets() {
        if (PortAssetsShadow.baseDir == null) {
            val dir = Path(worktreeRoot.path, "artifacts", "pdfbox-android-2.0.27.0-assets").toFile()
            check(dir.isDirectory) { "run tools/pdfbox_port_assets.sh first (missing ${dir.path})" }
            PortAssetsShadow.baseDir = dir
        }
    }

    /** The Robolectric application context (the same tier the existing app tests use). */
    fun appContext(): android.content.Context = org.robolectric.RuntimeEnvironment.getApplication()
}

/**
 * The Robolectric-tier SAF **destination**: a real `ContentProvider` (registered through
 * `Robolectric.setupContentProvider`, the same registration path Robolectric uses for
 * manifest-declared providers) that backs every `content://test.documents/<name>` Uri
 * with a real file in a per-run temp directory.
 *
 * The engine's `ContentResolver.openOutputStream(uri, "wt")` and the production
 * ingestion path's `ContentResolver.openInputStream(uri)` both resolve through the
 * REAL framework stack (ContentResolver → ContentProviderClient → provider.openFile)
 * — this provider is the only test double in that chain, and it records the WRITE
 * MODES it was asked for (the `"wt"` truncate-request evidence of the re-save
 * overwrite semantics).
 *
 * File descriptors are built from `java.io` streams (not `ParcelFileDescriptor.open`,
 * which would need `Os.open` natives) — identical observable behaviour on this tier.
 */
internal class TestSafProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val key = uri.path ?: error("no path: $uri")
        val file = files.getOrPut(key) {
            File(storageDir, key.trim('/').replace('/', '_')).apply { createNewFile() }
        }
        openedModes.add(key to mode)
        // The stream objects are RETAINED: their FileDescriptors back the returned PFD,
        // and a GC-finalized stream would close the fd mid-transfer.
        return if (mode.startsWith("w")) {
            // "wt"/"w" = truncate (SAF CreateDocument semantics), "wa" = append.
            val append = mode.contains('a')
            if (!append) file.writeBytes(ByteArray(0)) // truncate now — the stream starts empty
            val out = FileOutputStream(file, append).also { openStreams.add(it) }
            fromFd(out.fd)
        } else {
            val input = FileInputStream(file).also { openStreams.add(it) }
            fromFd(input.fd)
        }
    }

    /**
     * `ParcelFileDescriptor(FileDescriptor)` is hidden from the compileSdk stub
     * (@UnsupportedAppUsage) but present at runtime; hidden-API enforcement does not
     * exist on the JVM tier, so reflection is the seam-free route. File descriptors are
     * built from `java.io` streams (not `ParcelFileDescriptor.open`, which would need
     * `Os.open` natives) — identical observable behaviour on this tier.
     */
    private fun fromFd(fd: FileDescriptor): ParcelFileDescriptor =
        ParcelFileDescriptor::class.java
            .getConstructor(FileDescriptor::class.java)
            .newInstance(fd)

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String = ExportNaming.PDF_MIME
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        const val AUTHORITY = "test.documents"

        /** Per-run storage dir for the destinations (fresh per test class init). */
        val storageDir: File by lazy { Files.createTempDirectory("t10-saf-dest").toFile() }

        /** Uri → backing file (the provider's "DocumentsProvider" storage). */
        val files = mutableMapOf<String, File>()

        /** Every (uri, mode) the provider was asked to open — the write-mode evidence. */
        val openedModes = mutableListOf<Pair<String, String>>()

        /** Retained backing streams (see [openFile]). */
        private val openStreams = mutableListOf<java.io.Closeable>()

        fun uriFor(name: String): Uri = Uri.parse("content://$AUTHORITY/$name")

        /** Stages bytes as the SOURCE document and returns its content Uri. */
        fun stageSource(name: String, bytes: ByteArray): Uri {
            val file = File(storageDir, "src-$name").apply { writeBytes(bytes) }
            val key = "/$name"
            files[key] = file
            return uriFor(name)
        }

        fun reset() {
            files.clear()
            openedModes.clear()
            openStreams.forEach { runCatching { it.close() } }
            openStreams.clear()
        }
    }
}
