package app.geeflow.core.presentation

import app.geeflow.domain.exception.NewerProfileVersionException
import app.geeflow.domain.exception.ProfileLimitExceededException
import app.geeflow.ui.files.FileTooLargeException
import geeflow.shared.core.ui.generated.resources.Res
import geeflow.shared.core.ui.generated.resources.profile_limit_exceeded
import geeflow.shared.core.ui.generated.resources.profile_list_file_error
import geeflow.shared.core.ui.generated.resources.profile_list_invalid_file
import geeflow.shared.core.ui.generated.resources.profile_list_update_required
import org.jetbrains.compose.resources.getString

suspend fun Throwable.profileTransferMessage(): String {
    val message = when (this) {
        is NewerProfileVersionException -> Res.string.profile_list_update_required
        is ProfileLimitExceededException, is FileTooLargeException -> Res.string.profile_limit_exceeded
        is IllegalArgumentException -> Res.string.profile_list_invalid_file
        else -> Res.string.profile_list_file_error
    }
    return getString(message)
}
