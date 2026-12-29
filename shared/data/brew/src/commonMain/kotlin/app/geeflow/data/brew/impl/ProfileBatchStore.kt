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
        insertDefaults(userId, emptyList())
        true
    }

    fun append(
        userId: Long,
        profiles: List<BrewProfile>,
        checkSyncSize: Boolean,
    ): List<String> = queries.transactionWithResult {
        require(profiles.isNotEmpty())
        insertCopies(userId, profiles, checkSyncSize)
    }

    fun reset(userId: Long, boundIds: Set<Long>, action: ProfileReset): Int = queries.transactionWithResult {
        val pinned = boundIds + sync.pinnedIds()
        val retained = mutableListOf<BrewProfile>()
        var removed = 0

        for (entry in sync.snapshot(userId).entries) {
            val profile = entry.profile ?: continue
            if (profile.id in pinned) {
                val position = retained.size
                queries.setPosition(position.toLong(), profile.id, userId)
                retained += profile.copy(position = position)
            } else {
                dao.deleteBrewProfile(profile.id)
                queries.saveRecord(userId, entry.syncId, null, nextTimestamp(entry.modifiedAt), uuid())
                removed++
            }
        }

        when (action) {
            ProfileReset.DeleteAll -> removed
            ProfileReset.RestoreDefaults -> insertDefaults(userId, retained)
            is ProfileReset.Replace -> {
                val incoming = action.profiles.withoutPinnedCopies(retained)
                insertCopies(userId, incoming, action.checkSyncSize).size
            }
        }
    }

    private fun insertDefaults(userId: Long, retained: List<BrewProfile>): Int {
        val profiles = defaults.getDefaultProfiles(userId).withoutPinnedCopies(retained)
        profiles.forEachIndexed { index, profile ->
            dao.insertBrewProfile(profile.copy(position = retained.size + index))
        }
        sync.snapshot(userId)
        return profiles.size
    }

    private fun insertCopies(
        userId: Long,
        profiles: List<BrewProfile>,
        checkSyncSize: Boolean,
    ): List<String> {
        val current = sync.snapshot(userId)
        val copies = profiles.appendedTo(current.entries.mapNotNull { it.profile })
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

private fun List<BrewProfile>.withoutPinnedCopies(pinned: List<BrewProfile>): List<BrewProfile> =
    filterNot { profile -> pinned.any { it.name == profile.name && ProfileJsonCodec.sameContent(it, profile) } }
