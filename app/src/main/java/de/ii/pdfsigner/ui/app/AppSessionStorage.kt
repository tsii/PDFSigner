package de.ii.pdfsigner.ui.app

import de.ii.pdfsigner.session.SessionStorage
import java.io.File

/**
 * The on-device session sink (T13 Phase C): one file in the app's private storage
 * (`filesDir/session.pss`), written atomically (temp file + rename) so a crash
 * mid-save never destroys the previously saved WIP (the same discipline as the
 * signature store). Private storage needs no permission (N7).
 *
 * T13-R1 (review P3-4), the [write] fallback: `temp` and [file] always live in the
 * SAME directory (the app's private `filesDir`), where `File.renameTo` is the atomic
 * POSIX `rename(2)` — on this platform the fallback is defensive-only (it can only
 * fire for cross-filesystem targets, which this storage never uses). If it ever does
 * fire, the previous WIP is first copied to the `.bak` sibling, so even a torn
 * overwrite cannot destroy the prior session: [read] serves the backup when the live
 * file never materialized; a torn live file is caught downstream by the
 * refuse+inform decoder (never wiped).
 */
class AppSessionStorage(
    private val file: File,
) : SessionStorage {

    private val temp: File get() = File(file.parentFile, file.name + ".tmp")
    private val backup: File get() = File(file.parentFile, file.name + ".bak")

    override fun write(bytes: ByteArray) {
        file.parentFile?.mkdirs()
        temp.writeBytes(bytes)
        if (temp.renameTo(file)) return
        // Defensive fallback (see class KDoc): preserve the previous WIP before the
        // non-atomic overwrite, then drop the helper files on success.
        if (file.isFile) file.copyTo(backup, overwrite = true)
        file.writeBytes(bytes)
        temp.delete()
        backup.delete()
    }

    override fun read(): ByteArray? {
        if (file.isFile) return file.readBytes()
        // Crash-recovery edge of the fallback: the live file never materialized but
        // the pre-overwrite backup survived — the previous WIP is served.
        return if (backup.isFile) backup.readBytes() else null
    }

    override fun clear() {
        file.delete()
        temp.delete()
        backup.delete()
    }
}
