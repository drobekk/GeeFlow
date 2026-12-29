package app.geeflow.ui.files

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.write

actual suspend fun shareFile(fileName: String, data: ByteArray) {
    val extension = fileName.substringAfterLast('.')
    val file = FileKit.openFileSaver(
        suggestedName = fileName.substringBeforeLast('.'),
        defaultExtension = extension,
        allowedExtensions = setOf(extension),
    ) ?: return
    file.write(data)
}
