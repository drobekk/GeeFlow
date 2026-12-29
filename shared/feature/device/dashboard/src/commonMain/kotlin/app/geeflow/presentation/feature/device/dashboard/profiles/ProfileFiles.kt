package app.geeflow.presentation.feature.device.dashboard.profiles

import app.geeflow.data.brew.transfer.ProfileJsonCodec
import app.geeflow.domain.brew.usecase.ProfileExport
import app.geeflow.ui.files.pickFileBytes
import app.geeflow.ui.files.shareFile

internal suspend fun pickProfileJson(): String? =
    pickFileBytes(ProfileJsonCodec.MAX_FILE_BYTES, "json")?.decodeToString(throwOnInvalidSequence = true)

internal suspend fun shareProfileFile(export: ProfileExport) {
    shareFile(export.fileName, export.data)
}
