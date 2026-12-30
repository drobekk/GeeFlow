package app.geeflow.data.brew

import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.CoffeeMetadata
import kotlinx.coroutines.flow.StateFlow

interface BrewProfileRepository {
    val brewProfiles: StateFlow<List<BrewProfile>>

    fun clearMachinePin(machineId: String)

    fun addBrewProfile(brewProfile: BrewProfile)

    fun appendProfiles(
        userId: Long,
        profiles: List<BrewProfile>,
        checkSyncSize: Boolean = false,
        skipDuplicates: Boolean = false,
    ): List<String>

    fun updateDetails(
        id: Long,
        userId: Long,
        name: String,
        description: String,
        coffee: CoffeeMetadata,
    )

    fun getBrewProfilesForUser(userId: Long): List<BrewProfile>

    fun getBrewProfileById(id: Long): BrewProfile?

    fun removeBrewProfile(id: Long)

    fun updateBrewProfilesPositions(profiles: List<BrewProfile>)

    fun resetProfilesForUser(userId: Long, action: ProfileReset): Int

    fun seedDefaultProfilesIfEmpty(userId: Long)
}
