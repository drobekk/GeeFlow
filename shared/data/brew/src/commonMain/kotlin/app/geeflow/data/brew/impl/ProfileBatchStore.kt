package app.geeflow.data.brew.impl

import app.geeflow.data.brew.ProfileReset
import app.geeflow.data.brew.db.AppDatabase
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.provider.DefaultBrewProfileProvider
import app.geeflow.data.brew.sync.ProfileCollection
import app.geeflow.data.brew.sync.ProfileCollectionCodec
import app.geeflow.data.brew.sync.ProfileRevision
import app.geeflow.data.brew.transfer.ProfileJsonCodec
import app.geeflow.data.brew.transfer.appendedTo
import org.koin.core.annotation.Singleton

@Singleton
class ProfileBatchStore(
    database: AppDatabase,
    private val dao: BrewsDao,
    private val sync: ProfileSyncStore,
    private val defaults: DefaultBrewProfileProvider,
) {
    private val queries = database.profileSyncQueries

    fun seedIfEmpty(userId: Long): Boolean = queries.transactionWithResult {
        // A collection containing deletion records was intentionally emptied.
        if (sync.snapshot(userId).entries.isNotEmpty()) return@transactionWithResult false
        insertDefaults(userId)
        true
    }

    fun append(
        userId: Long,
        profiles: List<BrewProfile>,
        checkSyncSize: Boolean,
        skipDuplicates: Boolean,
    ): List<String> = queries.transactionWithResult {
        require(profiles.isNotEmpty())
        insertCopies(userId, profiles, checkSyncSize, skipDuplicates)
    }

    fun reset(userId: Long, action: ProfileReset): Int = queries.transactionWithResult {
        val entries = sync.snapshot(userId).entries
        queries.clearPins(userId)
        var removed = 0
        for (entry in entries) {
            val profile = entry.profile ?: continue
            dao.deleteBrewProfile(profile.id)
            queries.saveRecord(userId, entry.syncId, null, nextTimestamp(entry.modifiedAt), uuid())
            removed++
        }

        when (action) {
            ProfileReset.DeleteAll -> removed
            ProfileReset.RestoreDefaults -> insertDefaults(userId)
        }
    }

    private fun insertDefaults(userId: Long): Int {
        val profiles = defaults.getDefaultProfiles(userId)
        profiles.forEachIndexed { index, profile ->
            dao.insertBrewProfile(profile.copy(position = index))
        }
        sync.snapshot(userId)
        return profiles.size
    }

    private fun insertCopies(
        userId: Long,
        profiles: List<BrewProfile>,
        checkSyncSize: Boolean,
        skipDuplicates: Boolean,
    ): List<String> {
        val current = sync.snapshot(userId)
        val copies = profiles.appendedTo(current.entries.mapNotNull { it.profile }, skipDuplicates)
        if (copies.isEmpty()) return emptyList()

        val additions = copies.map { profile ->
            require(profile.id == BrewProfile.NEW_ID && profile.userId == userId)
            ProfileRevision(uuid(), nextTimestamp(0), uuid(), profile)
        }

        if (checkSyncSize) {
            ProfileCollectionCodec.encode(ProfileCollection(current.entries + additions, emptyMap(), current.order))
        } else {
            copies.forEach { ProfileJsonCodec.encode(it) }
        }

        additions.forEach { entry ->
            dao.insertBrewProfile(checkNotNull(entry.profile))
            queries.saveRecord(userId, entry.syncId, queries.lastId().executeAsOne(), entry.modifiedAt, entry.revision)
        }
        return copies.map { it.name }
    }
}
