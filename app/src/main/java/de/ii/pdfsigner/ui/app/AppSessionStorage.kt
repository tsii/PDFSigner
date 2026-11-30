package de.ii.pdfsigner.ui.app

import de.ii.pdfsigner.session.SessionStorage
import java.io.File

/**
 * The on-device session sink (T13 Phase C): one file in the app's private storage
 * (`filesDir/session.pss`), written atomically (temp file + rename) so a crash
 * mid-save never destroys the previously saved WIP (the same discipline as the
 * signature store). Private storage needs no permission (N7).
 */
class AppSessionStorage(
    private val file: File,
) : SessionStorage {

    private val temp: File get() = File(file.parentFile, file.name + ".tmp")

    override fun write(bytes: ByteArray) {
        file.parentFile?.mkdirs()
        temp.writeBytes(bytes)
        if (!temp.renameTo(file)) {
            // Cross-filesystem or locked rename fallback: plain overwrite.
            file.writeBytes(bytes)
            temp.delete()
        }
    }

    override fun read(): ByteArray? = if (file.isFile) file.readBytes() else null

    override fun clear() {
        file.delete()
        temp.delete()
    }
}
