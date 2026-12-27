package app.geeflow.presentation.feature.device.dashboard.profiles

import app.geeflow.domain.brew.usecase.ProfileExport
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.write

internal actual suspend fun shareProfileFile(export: ProfileExport) {
    val file = FileKit.openFileSaver(
        suggestedName = export.fileName.removeSuffix(".json"),
        defaultExtension = "json",
        allowedExtensions = setOf("json"),
    ) ?: return
    file.write(export.json.encodeToByteArray())
}
