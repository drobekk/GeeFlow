package app.geeflow.data.brew.sync

import app.geeflow.data.brew.model.BrewProfile
import kotlinx.serialization.Serializable

/** A null profile is a retained deletion. Local database IDs never participate in conflict resolution. */
data class ProfileRevision(
    val syncId: String,
    val modifiedAt: Long,
    val revision: String,
    val profile: BrewProfile?,
) {
    fun newerThan(other: ProfileRevision?): Boolean = other == null ||
        compareValuesBy(this, other, { it.modifiedAt }, { it.profile == null }, { it.revision }) > 0
}

/** Independent of recipe revisions so moving a row cannot overwrite an offline edit. */
@Serializable
data class ProfileOrder(
    val modifiedAt: Long = 0,
    val revision: String = "",
) : Comparable<ProfileOrder> {
    override fun compareTo(other: ProfileOrder): Int =
        compareValuesBy(this, other, { it.modifiedAt }, { it.revision })
}

data class ProfileSnapshot(
    val clientId: String,
    val entries: List<ProfileRevision>,
    val order: ProfileOrder = ProfileOrder(),
)

data class LocalProfilePin(
    val profileId: Long,
    val machineId: String,
    val pinnedAt: Long,
)

@Serializable
data class ProfilePin(
    val syncId: String,
    val pinnedAt: Long,
    val clientId: String,
) : Comparable<ProfilePin> {
    override fun compareTo(other: ProfilePin): Int =
        compareValuesBy(this, other, { it.pinnedAt }, { it.syncId }, { it.clientId })
}

data class ProfileCollection(
    val entries: List<ProfileRevision>,
    val pins: Map<String, ProfilePin>,
    val order: ProfileOrder = ProfileOrder(),
)
