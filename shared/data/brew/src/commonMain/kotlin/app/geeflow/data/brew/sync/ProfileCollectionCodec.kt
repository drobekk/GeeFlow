package app.geeflow.data.brew.sync

import app.geeflow.data.brew.transfer.ProfileJsonCodec
import app.geeflow.data.brew.transfer.ProfileLimits
import app.geeflow.domain.exception.NewerProfileVersionException
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal object ProfileCollectionCodec {
    const val MAX_BYTES = ProfileLimits.COLLECTION_BYTES
    private const val MACHINE_PIN_VERSION = 3
    private const val VERSION = MACHINE_PIN_VERSION
    private const val ORDER_VERSION = 2
    private const val MAX_RECORDS = 10000
    private const val MAX_ID_LENGTH = 100

    fun encode(collection: ProfileCollection): ByteArray {
        ProfileLimits.check(collection.entries.size <= MAX_RECORDS)

        var remaining = MAX_BYTES
        val records = collection.entries.map { entry ->
            val profile = entry.profile?.let {
                val json = ProfileJsonCodec.encode(it)
                remaining -= json.encodeToByteArray().size
                ProfileLimits.check(remaining >= 0)

                Json.parseToJsonElement(json).jsonObject
            }

            Record(
                id = entry.syncId,
                modifiedAt = entry.modifiedAt,
                revision = entry.revision,
                profile = profile,
            )
        }

        val file = CollectionFile(
            version = VERSION,
            profiles = records,
            pins = Json.encodeToJsonElement(collection.pins).jsonObject,
            order = collection.order,
        )
        val bytes = Json.encodeToString(file).encodeToByteArray()
        ProfileLimits.check(bytes.size <= MAX_BYTES)

        return bytes
    }

    fun decode(bytes: ByteArray, userId: Long): ProfileCollection {
        ProfileLimits.check(bytes.size <= MAX_BYTES)

        val json = bytes.decodeToString(throwOnInvalidSequence = true)
        val root = Json.parseToJsonElement(json).jsonObject
        validateVersion(root)

        val file = Json.decodeFromJsonElement<CollectionFile>(root)
        ProfileLimits.check(file.profiles.size <= MAX_RECORDS)
        require(file.profiles.distinctBy { it.id }.size == file.profiles.size)

        val entries = file.profiles.map { it.toRevision(userId) }
        val liveIds = entries
            .filter { it.profile != null }
            .mapTo(mutableSetOf()) { it.syncId }

        val pins = file.decodePins()
        require(pins.size <= MAX_RECORDS)
        require(pins.all { (machine, pin) -> machine.length in 1..MAX_ID_LENGTH && pin.isValid(liveIds) })
        require(file.order.modifiedAt in 0 until Long.MAX_VALUE)
        require(file.order.revision.length <= MAX_ID_LENGTH)

        return ProfileCollection(
            entries = entries,
            pins = pins,
            order = file.order,
        )
    }

    private fun validateVersion(root: JsonObject) {
        val version = requireNotNull(root["version"]).jsonPrimitive
        require(!version.isString)

        if (version.int > VERSION) throw NewerProfileVersionException()

        require(version.int in 1..VERSION)
        if (version.int >= ORDER_VERSION) require("order" in root)
    }

    private fun ProfilePin.isValid(liveIds: Set<String>): Boolean =
        syncId in liveIds && pinnedAt in 0 until Long.MAX_VALUE && clientId.length in 1..MAX_ID_LENGTH

    private fun CollectionFile.decodePins(): Map<String, ProfilePin> {
        if (version >= MACHINE_PIN_VERSION) return Json.decodeFromJsonElement(pins)

        val legacy = Json.decodeFromJsonElement<Map<String, Set<String>>>(pins)
        return buildMap {
            legacy.forEach { (client, ids) ->
                ids.forEachIndexed { index, id -> put("legacy:$client:$index", ProfilePin(id, 0, client)) }
            }
        }
    }

    private fun Record.toRevision(userId: Long): ProfileRevision {
        require(id.isNotBlank() && id.length <= MAX_ID_LENGTH)
        require(revision.isNotBlank() && revision.length <= MAX_ID_LENGTH)
        require(modifiedAt in 0 until Long.MAX_VALUE)

        return ProfileRevision(
            syncId = id,
            modifiedAt = modifiedAt,
            revision = revision,
            profile = profile?.let { ProfileJsonCodec.decode(it.toString(), userId) },
        )
    }

    @OptIn(ExperimentalSerializationApi::class)
    @Serializable
    private data class CollectionFile(
        val version: Int,
        val profiles: List<Record>,
        val pins: JsonObject,
        @EncodeDefault val order: ProfileOrder = ProfileOrder(),
    )

    @Serializable
    private data class Record(
        val id: String,
        val modifiedAt: Long,
        val revision: String,
        val profile: JsonObject?,
    )
}
