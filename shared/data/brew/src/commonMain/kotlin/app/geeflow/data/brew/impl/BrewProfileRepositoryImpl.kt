package app.geeflow.data.brew.impl

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.ProfileReset
import app.geeflow.data.brew.ProfileSyncSource
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.CoffeeMetadata
import app.geeflow.data.brew.sync.ProfileCollection
import app.geeflow.data.brew.sync.ProfileSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.koin.core.annotation.Singleton

@Singleton
class BrewProfileRepositoryImpl(
    private val sync: ProfileSyncStore,
    private val brewsDao: BrewsDao,
    private val batches: ProfileBatchStore,
) : BrewProfileRepository, ProfileSyncSource {

    private val localRevisions = MutableStateFlow<Map<Long, Long>>(emptyMap())
    private val _brewProfiles = MutableStateFlow<List<BrewProfile>>(emptyList())
    override val brewProfiles: StateFlow<List<BrewProfile>> = _brewProfiles.asStateFlow()

    init {
        refresh()
    }

    override fun localChanges(userId: Long) =
        localRevisions.map { it[userId] ?: 0L }.distinctUntilChanged()

    override fun syncSnapshot(userId: Long) = sync.snapshot(userId)

    override fun applySync(
        userId: Long,
        snapshot: ProfileSnapshot,
        merged: ProfileCollection,
    ): Boolean {
        val applied = sync.apply(userId, snapshot, merged)
        if (applied) refresh()

        return applied
    }

    override fun clearRemotePins(userId: Long) {
        sync.clearPins(userId)
        refresh()
    }

    override fun clearMachinePin(machineId: String) {
        sync.clearMachinePin(machineId)
        refresh()
    }

    override fun addBrewProfile(brewProfile: BrewProfile) {
        sync.change(brewProfile.userId, brewProfile.id) {
            if (brewProfile.id in sync.remotePins()) {
                val old = checkNotNull(brewsDao.getBrewProfileById(brewProfile.id))
                check(brewProfile.program == old.program)
                check(brewProfile.finishCondition == old.finishCondition)
                check(brewProfile.singleDoseSettings == old.singleDoseSettings)
            }

            brewsDao.insertBrewProfile(brewProfile)
        }

        publishChange(brewProfile.userId)
    }

    override fun appendProfiles(
        userId: Long,
        profiles: List<BrewProfile>,
        checkSyncSize: Boolean,
        skipDuplicates: Boolean,
    ): List<String> {
        val names = batches.append(userId, profiles, checkSyncSize, skipDuplicates)
        if (names.isNotEmpty()) publishChange(userId)
        return names
    }

    override fun updateDetails(
        id: Long,
        userId: Long,
        name: String,
        description: String,
        coffee: CoffeeMetadata,
    ) {
        sync.change(userId, id) {
            brewsDao.updateDetails(id, userId, name, description, coffee)
        }

        publishChange(userId)
    }

    override fun getBrewProfilesForUser(userId: Long): List<BrewProfile> =
        brewsDao.getBrewProfilesByUserId(userId)

    override fun seedDefaultProfilesIfEmpty(userId: Long) {
        if (batches.seedIfEmpty(userId)) publishChange(userId)
    }

    override fun getBrewProfileById(id: Long): BrewProfile? =
        brewsDao.getBrewProfileById(id)?.copy(remoteMachineIds = sync.remotePins()[id].orEmpty())

    override fun removeBrewProfile(id: Long) {
        val profile = brewsDao.getBrewProfileById(id) ?: return

        sync.change(profile.userId, id, deleted = true) {
            brewsDao.deleteBrewProfile(id)
        }

        publishChange(profile.userId)
    }

    override fun updateBrewProfilesPositions(profiles: List<BrewProfile>) {
        val userId = profiles.firstOrNull()?.userId ?: return
        require(profiles.all { it.userId == userId })

        sync.reorder(userId, profiles)
        publishChange(userId)
    }

    override fun resetProfilesForUser(userId: Long, action: ProfileReset): Int {
        val count = batches.reset(userId, action)
        publishChange(userId)
        return count
    }

    private fun publishChange(userId: Long) {
        refresh()

        localRevisions.update { revisions ->
            val nextRevision = (revisions[userId] ?: 0L) + 1L
            revisions + (userId to nextRevision)
        }
    }

    private fun refresh() {
        val pins = sync.remotePins()
        _brewProfiles.value = brewsDao.getAllBrewProfiles().map { profile ->
            profile.copy(remoteMachineIds = pins[profile.id].orEmpty())
        }
    }
}
