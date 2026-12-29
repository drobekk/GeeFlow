package app.geeflow.ui.files

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.cacheDir
import io.github.vinceglb.filekit.createDirectories
import io.github.vinceglb.filekit.delete
import io.github.vinceglb.filekit.dialogs.shareFile
import io.github.vinceglb.filekit.div
import io.github.vinceglb.filekit.lastModified
import io.github.vinceglb.filekit.list
import io.github.vinceglb.filekit.write
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.uuid.Uuid

@Suppress("InjectDispatcher")
actual suspend fun shareFile(fileName: String, data: ByteArray) {
    val file = withContext(Dispatchers.IO) {
        val root = FileKit.cacheDir / "profile-shares"
        root.createDirectories()
        // The receiving app can still be reading a previous share after the sheet closes.
        val cutoff = Clock.System.now() - 1.days
        root.list().filter { it.lastModified() < cutoff }.forEach { it.delete(recursively = true) }
        val directory = root / Uuid.random().toString()
        directory.createDirectories()
        (directory / fileName).also { it.write(data) }
    }
    FileKit.shareFile(file)
}
