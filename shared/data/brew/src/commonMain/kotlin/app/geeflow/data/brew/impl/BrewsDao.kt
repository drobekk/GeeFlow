package app.geeflow.data.brew.impl

import app.geeflow.data.brew.db.AppDatabase
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.BrewProgram
import app.geeflow.data.brew.model.CoffeeMetadata
import app.geeflow.data.brew.model.Condition
import app.geeflow.data.brew.model.RoastLevel
import app.geeflow.data.brew.model.SingleDoseSettings
import org.koin.core.annotation.Singleton

@Singleton
class BrewsDao(
    database: AppDatabase,
    private val bindings: ProfileBindingCleaner,
) {
    private val dbQuery = database.brewProfileQueries

    fun getAllBrewProfiles() = dbQuery.selectAll(::mapToBrewProfile).executeAsList()

    fun getBrewProfilesByUserId(userId: Long) =
        dbQuery.selectByUserId(userId, ::mapToBrewProfile).executeAsList()

    fun getBrewProfileById(id: Long) =
        dbQuery.selectById(id, ::mapToBrewProfile).executeAsOneOrNull()

    fun insertBrewProfile(brewProfile: BrewProfile) {
        dbQuery.insertBrewProfile(
            id = if (brewProfile.id == 0L) null else brewProfile.id,
            userId = brewProfile.userId,
            name = brewProfile.name,
            description = brewProfile.description,
            finishCondition = brewProfile.finishCondition,
            autoLinkOpen = if (brewProfile.autoLinkOpen) 1L else 0L,
            singleDoseEnabled = if (brewProfile.singleDoseSettings.enabled) 1L else 0L,
            singleDoseGrindingSize = brewProfile.singleDoseSettings.grindingSize.toLong(),
            singleDoseGrindingSpeed = brewProfile.singleDoseSettings.grindingSpeed.toLong(),
            program = brewProfile.program,
            position = brewProfile.position.toLong(),
            coffeeName = brewProfile.coffee.coffeeName,
            roaster = brewProfile.coffee.roaster,
            doseGrams = brewProfile.coffee.doseGrams,
            targetYieldGrams = brewProfile.coffee.targetYieldGrams,
            targetTimeSeconds = brewProfile.coffee.targetTimeSeconds,
            grinderSetting = brewProfile.coffee.grinderSetting,
            grinderModel = brewProfile.coffee.grinderModel,
            rating = brewProfile.coffee.rating,
            notes = brewProfile.coffee.notes,
            roastLevel = brewProfile.coffee.roastLevel?.name,
        )
    }

    fun updateDetails(id: Long, userId: Long, name: String, description: String, coffee: CoffeeMetadata) {
        dbQuery.updateDetails(
            name = name,
            description = description,
            coffeeName = coffee.coffeeName,
            roaster = coffee.roaster,
            doseGrams = coffee.doseGrams,
            targetYieldGrams = coffee.targetYieldGrams,
            targetTimeSeconds = coffee.targetTimeSeconds,
            grinderSetting = coffee.grinderSetting,
            grinderModel = coffee.grinderModel,
            rating = coffee.rating,
            notes = coffee.notes,
            roastLevel = coffee.roastLevel?.name,
            id = id,
            userId = userId,
        )
    }

    fun deleteBrewProfile(id: Long) {
        bindings.clear(id)
        dbQuery.deleteById(id)
    }

    @Suppress("LongParameterList")
    private fun mapToBrewProfile(
        id: Long,
        userId: Long,
        name: String,
        description: String,
        finishCondition: Condition?,
        autoLinkOpen: Long,
        singleDoseEnabled: Long,
        singleDoseGrindingSize: Long,
        singleDoseGrindingSpeed: Long,
        program: BrewProgram,
        position: Long,
        coffeeName: String,
        roaster: String,
        doseGrams: Double?,
        targetYieldGrams: Double?,
        targetTimeSeconds: Double?,
        grinderSetting: String,
        grinderModel: String,
        rating: Double,
        notes: String,
        roastLevel: String?,
    ): BrewProfile = BrewProfile(
        id = id,
        userId = userId,
        name = name,
        description = description,
        finishCondition = finishCondition,
        autoLinkOpen = autoLinkOpen != 0L,
        singleDoseSettings = SingleDoseSettings(
            enabled = singleDoseEnabled != 0L,
            grindingSize = singleDoseGrindingSize.toInt(),
            grindingSpeed = singleDoseGrindingSpeed.toInt(),
        ),
        program = program,
        position = position.toInt(),
        coffee = CoffeeMetadata(
            coffeeName = coffeeName,
            roaster = roaster,
            doseGrams = doseGrams,
            targetYieldGrams = targetYieldGrams,
            targetTimeSeconds = targetTimeSeconds,
            grinderSetting = grinderSetting,
            grinderModel = grinderModel,
            rating = rating,
            notes = notes,
            roastLevel = RoastLevel.entries.firstOrNull { it.name == roastLevel },
        ),
    )
}
