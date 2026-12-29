package app.geeflow.data.brew.impl

import app.geeflow.data.brew.db.AppDatabase
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.provider.DefaultBrewProfileProvider
import app.geeflow.data.brew.sync.ProfileCollection
import app.geeflow.data.brew.sync.ProfileOrder
import app.geeflow.data.brew.sync.ProfileRevision
import app.geeflow.data.brew.sync.ProfileSnapshot
import org.koin.core.annotation.Singleton
import kotlin.time.Clock
import kotlin.uuid.Uuid

@Singleton
class ProfileSyncStore(
    database: AppDatabase,
    private val dao: BrewsDao,
    private val defaults: DefaultBrewProfileProvider,
) {
    private val queries = database.profileSyncQueries

    fun pinnedIds() = queries.pinned()
        .executeAsList()
        .filterNotNull()
        .toSet()

    fun clearPins(userId: Long) = queries.transaction {
        queries.records(userId).executeAsList().forEach { record ->
            queries.setPin(0, userId, record.syncId)
        }
    }

    fun snapshot(userId: Long): ProfileSnapshot = queries.transactionWithResult {
        val clientId = queries.client(userId).executeAsOneOrNull() ?: run {
            queries.setClient(userId, uuid())
            queries.client(userId).executeAsOne()
        }

        val profiles = dao.getBrewProfilesByUserId(userId).associateBy { it.id }
        val records = queries.records(userId).executeAsList()

        val knownIds = records.mapNotNullTo(mutableSetOf()) { it.localId }
        val syncIds = records.mapTo(mutableSetOf()) { it.syncId }
        val initial = profiles.values
            .filterNot { it.id in knownIds }
            .map { createRevision(it, syncIds) }

        val existing = records.map { record ->
            ProfileRevision(
                syncId = record.syncId,
                modifiedAt = record.modifiedAt,
                revision = record.revision,
                profile = record.localId?.let { checkNotNull(profiles[it]) },
            )
        }

        ProfileSnapshot(
            clientId = clientId,
            entries = (existing + initial).sortedBy { it.profile?.position ?: Int.MAX_VALUE },
            order = queries.orderStamp(userId, ::ProfileOrder).executeAsOne(),
        )
    }

    fun reorder(userId: Long, profiles: List<BrewProfile>) = queries.transaction {
        val current = snapshot(userId)
        val modifiedAt = nextTimestamp(current.order.modifiedAt)

        profiles.forEachIndexed { index, profile ->
            queries.setPosition(index.toLong(), profile.id, userId)
        }

        queries.setOrderStamp(modifiedAt, uuid(), userId)
    }

    fun change(
        userId: Long,
        id: Long,
        deleted: Boolean = false,
        write: () -> Unit,
    ) = queries.transaction {
        val previous = snapshot(userId).entries.find { it.profile?.id == id }
        check(id == BrewProfile.NEW_ID || previous != null)

        write()

        val localId = if (id == BrewProfile.NEW_ID) queries.lastId().executeAsOne() else id
        val modifiedAt = nextTimestamp(previous?.modifiedAt ?: 0L)
        val syncId = previous?.syncId ?: uuid()
        val pinned = localId in pinnedIds()
        check(!deleted || !pinned)

        queries.saveRecord(
            userId = userId,
            syncId = syncId,
            localId = localId.takeUnless { deleted },
            modifiedAt = modifiedAt,
            revision = uuid(),
        )

        // Replacing a record resets its remote pin.
        if (pinned) queries.setPin(1, userId, syncId)
    }

    fun reset(
        userId: Long,
        removed: List<BrewProfile>,
        seed: () -> Unit,
    ) = queries.transaction {
        val byId = snapshot(userId).entries.associateBy { it.profile?.id }

        for (profile in removed) {
            val previous = byId.getValue(profile.id)
            dao.deleteBrewProfile(profile.id)

            queries.saveRecord(
                userId = userId,
                syncId = previous.syncId,
                localId = null,
                modifiedAt = nextTimestamp(previous.modifiedAt),
                revision = uuid(),
            )
        }

        seed()
    }

    fun apply(
        userId: Long,
        before: ProfileSnapshot,
        merged: ProfileCollection,
    ): Boolean = queries.transactionWithResult {
        val current = snapshot(userId)
        if (before != current) return@transactionWithResult false

        val local = current.entries.associateBy { it.syncId }
        val remotePins = merged.pins
            .filterKeys { it != current.clientId }
            .values
            .flatten()
            .toSet()

        var position = 0
        for (entry in merged.entries) {
            val previous = local[entry.syncId]

            if (previous?.revision != entry.revision) {
                applyEntry(userId, entry, previous?.profile, position)
            } else if (previous.profile != null && previous.profile.position != position) {
                queries.setPosition(position.toLong(), previous.profile.id, userId)
            }

            if (entry.profile != null) position++
            queries.setPin(if (entry.syncId in remotePins) 1 else 0, userId, entry.syncId)
        }

        queries.setOrderStamp(merged.order.modifiedAt, merged.order.revision, userId)
        true
    }

    private fun createRevision(profile: BrewProfile, syncIds: MutableSet<String>): ProfileRevision {
        val templateId = templateId(profile)
        val entry = ProfileRevision(
            syncId = templateId?.takeIf { syncIds.add(it) } ?: uuid(),
            modifiedAt = 0,
            revision = uuid(),
            profile = profile,
        )

        save(profile.userId, entry, profile.id)
        return entry
    }

    // Existing installations may already have the same factory recipes with different local IDs.
    private fun templateId(profile: BrewProfile): String? {
        val template = defaults.getDefaultProfiles(profile.userId).find {
            it.copy(id = profile.id, position = profile.position) == profile
        }

        return template?.let { "factory-" + it.name }
    }

    private fun applyEntry(
        userId: Long,
        entry: ProfileRevision,
        old: BrewProfile?,
        position: Int,
    ) {
        val profile = entry.profile
        if (profile == null) {
            old?.let { dao.deleteBrewProfile(it.id) }
            save(userId, entry, null)
            return
        }

        val updated = profile.copy(
            userId = userId,
            id = old?.id ?: BrewProfile.NEW_ID,
            position = position,
            autoLinkOpen = old?.autoLinkOpen ?: false,
        )

        dao.insertBrewProfile(updated)
        save(userId, entry, old?.id ?: queries.lastId().executeAsOne())
    }

    private fun save(userId: Long, entry: ProfileRevision, id: Long?) {
        queries.saveRecord(
            userId = userId,
            syncId = entry.syncId,
            localId = id,
            modifiedAt = entry.modifiedAt,
            revision = entry.revision,
        )
    }
}

private fun nextTimestamp(previous: Long) = maxOf(Clock.System.now().toEpochMilliseconds(), previous + 1)

private fun uuid() = Uuid.random().toString()
