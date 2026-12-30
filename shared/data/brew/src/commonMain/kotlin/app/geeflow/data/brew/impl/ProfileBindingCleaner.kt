package app.geeflow.data.brew.impl

/** Clears machine references in the same SQL transaction as the profile deletion. */
fun interface ProfileBindingCleaner {
    fun clear(profileId: Long)
}
