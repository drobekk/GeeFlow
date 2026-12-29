package app.geeflow.data.brew

import app.geeflow.data.brew.sync.ProfileCollection
import app.geeflow.data.brew.sync.ProfileSnapshot
import kotlinx.coroutines.flow.Flow

interface ProfileSyncSource {
    /** Emits the current local revision and subsequent edits, excluding changes applied from WebDAV. */
    fun localChanges(userId: Long): Flow<Long>

    fun syncSnapshot(userId: Long): ProfileSnapshot

    fun applySync(
        userId: Long,
        snapshot: ProfileSnapshot,
        merged: ProfileCollection,
    ): Boolean

    fun clearRemotePins(userId: Long)
}
