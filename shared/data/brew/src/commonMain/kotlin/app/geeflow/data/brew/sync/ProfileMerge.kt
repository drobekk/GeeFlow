package app.geeflow.data.brew.sync

import kotlin.uuid.Uuid

/** A device can change only its own set of pins. The machine holding a pin owns the program. */
fun ProfileSnapshot.merge(remote: ProfileCollection, boundIds: Set<Long>): ProfileCollection {
    val localPins = entries
        .filter { it.profile?.id in boundIds }
        .mapTo(mutableSetOf()) { it.syncId }

    val pins = remote.pins.toMutableMap()
    if (localPins.isEmpty()) {
        pins.remove(clientId)
    } else {
        pins[clientId] = localPins
    }

    val remotePins = pins
        .filterKeys { it != clientId }
        .values
        .flatten()
        .toSet()

    val merged = remote.entries.associateByTo(linkedMapOf()) { it.syncId }
    for (local in entries) {
        val other = merged[local.syncId]
        val latest = if (local.newerThan(other)) local else checkNotNull(other)

        val owner = when (local.syncId) {
            in localPins -> local
            in remotePins -> other
            else -> null
        }

        merged[local.syncId] = if (owner == null) latest else latest.protectProgram(owner)
    }

    // Keep the winning order and append profiles created independently on the other device.
    if (order > remote.order) {
        val ordered = entries.map { checkNotNull(merged.remove(it.syncId)) }
        return ProfileCollection(ordered + merged.values, pins, order)
    }

    return ProfileCollection(merged.values.toList(), pins, remote.order)
}

private fun ProfileRevision.protectProgram(owner: ProfileRevision): ProfileRevision {
    val pinned = checkNotNull(owner.profile)
    val effective = profile?.copy(
        program = pinned.program,
        finishCondition = pinned.finishCondition,
        singleDoseSettings = pinned.singleDoseSettings,
    ) ?: pinned

    if (effective == profile) return this

    return copy(
        modifiedAt = modifiedAt + 1,
        revision = Uuid.random().toString(),
        profile = effective,
    )
}
