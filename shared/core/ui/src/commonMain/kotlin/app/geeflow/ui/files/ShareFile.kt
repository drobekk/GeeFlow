package app.geeflow.ui.files

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.readByteArray

@Suppress("InjectDispatcher")
suspend fun pickFileBytes(maxBytes: Int, vararg extensions: String): ByteArray? {
    val file = FileKit.openFilePicker(type = FileKitType.File(extensions.toList())) ?: return null
    return withContext(Dispatchers.IO) {
        file.source().buffered().use { source ->
            if (source.request(maxBytes + 1L)) throw FileTooLargeException()
            source.readByteArray()
        }
    }
}

expect suspend fun shareFile(fileName: String, data: ByteArray)

class FileTooLargeException : IllegalArgumentException()
