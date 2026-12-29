package app.geeflow.data.brew.transfer

import app.geeflow.domain.exception.ProfileLimitExceededException

internal object ProfileLimits {
    const val COLLECTION_BYTES = 16 * 1024 * 1024

    fun check(withinLimit: Boolean) {
        if (!withinLimit) throw ProfileLimitExceededException()
    }
}
