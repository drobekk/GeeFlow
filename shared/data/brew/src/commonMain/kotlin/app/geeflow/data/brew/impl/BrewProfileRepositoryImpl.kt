package app.geeflow.data.brew.impl

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.CoffeeMetadata
import app.geeflow.data.brew.provider.DefaultBrewProfileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.core.annotation.Singleton

@Singleton
class BrewProfileRepositoryImpl(
    private val brewsDao: BrewsDao,
    private val defaultBrewProfileProvider: DefaultBrewProfileProvider,
) : BrewProfileRepository {

    private val _brewProfiles = MutableStateFlow<List<BrewProfile>>(emptyList())
    override val brewProfiles: StateFlow<List<BrewProfile>> = _brewProfiles.asStateFlow()

    init {
        refresh()
    }

    override fun addBrewProfile(brewProfile: BrewProfile) {
        brewsDao.insertBrewProfile(brewProfile)
        refresh()
    }

    override fun updateDetails(id: Long, userId: Long, name: String, description: String, coffee: CoffeeMetadata) {
        brewsDao.updateDetails(id, userId, name, description, coffee)
        refresh()
    }

    override fun getBrewProfilesForUser(userId: Long): List<BrewProfile> =
        brewsDao.getBrewProfilesByUserId(userId)

    override fun seedDefaultProfilesIfEmpty(userId: Long) {
        if (brewsDao.getBrewProfilesByUserId(userId).isEmpty()) {
            addDefaultProfiles(userId)
        }
    }

    override fun getBrewProfileById(id: Long): BrewProfile? = brewsDao.getBrewProfileById(id)

    private fun addDefaultProfiles(userId: Long) {
        defaultBrewProfileProvider.getDefaultProfiles(userId).forEach { defaultProfile ->
            addBrewProfile(defaultProfile)
        }
    }

    override fun removeBrewProfile(id: Long) {
        brewsDao.deleteBrewProfile(id)
        refresh()
    }

    override fun updateBrewProfilesPositions(profiles: List<BrewProfile>) {
        profiles.forEach { profile ->
            brewsDao.insertBrewProfile(profile)
        }
        refresh()
    }

    override fun resetProfilesForUser(userId: Long) {
        brewsDao.getBrewProfilesByUserId(userId).forEach { profile ->
            brewsDao.deleteBrewProfile(profile.id)
        }
        addDefaultProfiles(userId)
    }

    private fun refresh() {
        _brewProfiles.value = brewsDao.getAllBrewProfiles()
    }
}
