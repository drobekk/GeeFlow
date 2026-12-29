package app.geeflow.data.brew.transfer

import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.BrewProgram
import app.geeflow.data.brew.model.CoffeeMetadata
import app.geeflow.data.brew.model.Condition
import app.geeflow.data.brew.model.SingleDoseSettings
import app.geeflow.data.brew.model.validate
import app.geeflow.domain.exception.NewerProfileVersionException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object ProfileJsonCodec {
    const val MAX_FILE_BYTES = 4 * 1024 * 1024
    private const val VERSION = 1
    private val json = Json { encodeDefaults = true }

    private fun BrewProfile.payload() = ProfilePayloadV1(
        name = name,
        description = description,
        program = program,
        finishCondition = finishCondition,
        singleDoseSettings = singleDoseSettings,
        coffee = coffee,
    )

    internal fun sameContent(first: BrewProfile, second: BrewProfile): Boolean =
        first.payload() == second.payload()

    fun encode(profile: BrewProfile): String {
        val payload = profile.payload()
        payload.validate()
        return json.encodeToString(ProfileFileV1(VERSION, payload)).also {
            ProfileLimits.check(it.encodeToByteArray().size <= MAX_FILE_BYTES)
        }
    }

    fun decode(content: String, userId: Long): BrewProfile {
        ProfileLimits.check(content.length <= MAX_FILE_BYTES)
        val root = json.parseToJsonElement(content).jsonObject
        root.checkVersion(VERSION)
        val program = requireNotNull(root["profile"]?.jsonObject?.get("program")).jsonObject
        program.checkVersion(BrewProgram.CURRENT_VERSION)
        val payload = json.decodeFromJsonElement<ProfileFileV1>(root).profile
        payload.validate()
        return BrewProfile(
            userId = userId,
            name = payload.name,
            description = payload.description,
            program = payload.program,
            finishCondition = payload.finishCondition,
            singleDoseSettings = payload.singleDoseSettings,
            coffee = payload.coffee,
        )
    }

    private fun JsonObject.checkVersion(current: Int) {
        val version = requireNotNull(get("version")).jsonPrimitive
        require(!version.isString)
        if (version.int > current) throw NewerProfileVersionException()
        require(version.int == current)
    }
}

@Serializable
private data class ProfileFileV1(val version: Int, val profile: ProfilePayloadV1)

@Serializable
private data class ProfilePayloadV1(
    val name: String,
    val description: String,
    val program: BrewProgram,
    val finishCondition: Condition?,
    val singleDoseSettings: SingleDoseSettings,
    val coffee: CoffeeMetadata,
) {
    fun validate() {
        require(name.isNotBlank())
        program.checkSize()
        program.validate()
        coffee.validate()
        val target = when (finishCondition) {
            is Condition.Volume -> finishCondition.target
            is Condition.Weight -> finishCondition.target
            null -> null
        }
        require(target == null || (target.isFinite() && target > 0f))
        require(singleDoseSettings.grindingSize in SingleDoseSettings.MIN_GRINDING_SIZE..SingleDoseSettings.MAX_GRINDING_SIZE)
        require(singleDoseSettings.grindingSpeed in SingleDoseSettings.MIN_GRINDING_SPEED..SingleDoseSettings.MAX_GRINDING_SPEED)
    }
}

// Bound chart generation and recording resampling before validate() allocates playback points.
private fun BrewProgram.checkSize() {
    when (this) {
        is BrewProgram.Phases -> {
            require(phases.size <= MAX_PHASES)
            require(phases.all { it.maximumDurationMillis in 1..MAX_DURATION_MS })
            require(phases.sumOf { it.maximumDurationMillis } <= MAX_DURATION_MS)
        }
        is BrewProgram.Recording -> {
            require(recording.samples.size <= MAX_SAMPLES)
            require(recording.samples.all { it.elapsedMillis in 0..MAX_DURATION_MS })
        }
    }
}

private const val MAX_DURATION_MS = 60 * 60 * 1000L
private const val MAX_PHASES = 512
private const val MAX_SAMPLES = 20_000
