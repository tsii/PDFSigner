package de.ii.pdfsigner.ui.app

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * T13-R1 (review P3-4): the AppSessionStorage write path's atomicity discipline —
 * happy-path round-trip leaves no helper files, the crash-recovery edge of the
 * defensive `renameTo` fallback (a surviving `.bak` without a live file) serves the
 * previous WIP, and `clear` removes every sibling. The fallback trigger itself is
 * platform-unreachable on filesDir (same-filesystem POSIX rename — see the class
 * KDoc); its safety mechanics are what these tests pin.
 */
class AppSessionStorageTest {

    private fun newStorage(): Pair<AppSessionStorage, File> {
        val dir = Files.createTempDirectory("session-storage").toFile()
        val file = File(dir, "session.pss")
        return AppSessionStorage(file) to file
    }

    @Test
    fun `write reads back round-trip and leaves no helper files on the happy path`() {
        val (storage, file) = newStorage()
        val bytes = byteArrayOf(1, 2, 3, 4)
        storage.write(bytes)
        assertArrayEquals(bytes, storage.read())
        assertFalse(File(file.parentFile, "session.pss.tmp").isFile)
        assertFalse(File(file.parentFile, "session.pss.bak").isFile)
    }

    @Test
    fun `read serves the pre-overwrite backup when the live file never materialized`() {
        val (storage, file) = newStorage()
        // Crash-recovery edge of the defensive fallback: only the .bak survived
        // (the torn overwrite case is caught downstream by the refuse+inform decoder).
        File(file.parentFile, "session.pss.bak").writeBytes(byteArrayOf(9, 8, 7))
        assertArrayEquals(byteArrayOf(9, 8, 7), storage.read())
    }

    @Test
    fun `clear removes the live file, the temp file and the backup`() {
        val (storage, file) = newStorage()
        storage.write(byteArrayOf(1))
        File(file.parentFile, "session.pss.bak").writeBytes(byteArrayOf(2))
        storage.clear()
        assertNull(storage.read())
        assertFalse(file.isFile)
        assertFalse(File(file.parentFile, "session.pss.tmp").isFile)
        assertFalse(File(file.parentFile, "session.pss.bak").isFile)
    }
}
