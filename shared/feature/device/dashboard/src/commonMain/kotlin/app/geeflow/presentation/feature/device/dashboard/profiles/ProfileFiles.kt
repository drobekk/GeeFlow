package app.geeflow.presentation.feature.device.dashboard.profiles

import app.geeflow.data.brew.transfer.ProfileJsonCodec
import app.geeflow.domain.brew.usecase.ProfileExport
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
internal suspend fun pickProfileJson(): String? {
    val file = FileKit.openFilePicker(type = FileKitType.File("json")) ?: return null
    return withContext(Dispatchers.IO) {
        file.source().buffered().use { source ->
            require(!source.request(ProfileJsonCodec.MAX_FILE_BYTES + 1L))
            source.readByteArray().decodeToString(throwOnInvalidSequence = true)
        }
    }
}

internal expect suspend fun shareProfileFile(export: ProfileExport)
