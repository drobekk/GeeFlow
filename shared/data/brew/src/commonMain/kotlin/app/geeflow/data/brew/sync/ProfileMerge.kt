package app.geeflow.data.brew.sync

import kotlin.uuid.Uuid

/** A machine runs one program. A new binding replaces the previous one, regardless of client. */
fun ProfileSnapshot.merge(remote: ProfileCollection, bindings: Set<LocalProfilePin>): ProfileCollection {
    val pins = mergePins(remote.pins, bindings)
    val localSyncIds = pins.values.filter { it.clientId == clientId }.mapTo(mutableSetOf()) { it.syncId }
    val remotePins = pins.values.filter { it.clientId != clientId }.mapTo(mutableSetOf()) { it.syncId }

    val merged = remote.entries.associateByTo(linkedMapOf()) { it.syncId }
    for (local in entries) {
        val other = merged[local.syncId]
        val latest = if (local.newerThan(other)) local else checkNotNull(other)

        val owner = when (local.syncId) {
            in localSyncIds -> local
            in remotePins -> other
            else -> null
        }

        merged[local.syncId] = if (latest.profile == null || owner == null) latest else latest.protectProgram(owner)
    }

    val livePins = pins.filterValues { merged[it.syncId]?.profile != null }

    // Keep the winning order and append profiles created independently on the other device.
    if (order > remote.order) {
        val ordered = entries.map { checkNotNull(merged.remove(it.syncId)) }
        return ProfileCollection(ordered + merged.values, livePins, order)
    }

    return ProfileCollection(merged.values.toList(), livePins, remote.order)
}

private fun ProfileSnapshot.mergePins(
    remote: Map<String, ProfilePin>,
    bindings: Set<LocalProfilePin>,
): Map<String, ProfilePin> {
    val syncIds = entries.mapNotNull { entry -> entry.profile?.let { it.id to entry.syncId } }.toMap()
    val result = remote.filterValues { it.clientId != clientId }.toMutableMap()

    for (binding in bindings) {
        val syncId = syncIds[binding.profileId] ?: continue
        val candidate = ProfilePin(syncId, binding.pinnedAt, clientId)
        val current = result[binding.machineId]
        val sameWrite = current?.syncId == syncId && current.pinnedAt == binding.pinnedAt
        if (!sameWrite && (current == null || candidate > current)) result[binding.machineId] = candidate
    }
    return result
}

private fun ProfileRevision.protectProgram(owner: ProfileRevision): ProfileRevision {
    val pinned = checkNotNull(owner.profile)
    val effective = checkNotNull(profile).copy(
        program = pinned.program,
        finishCondition = pinned.finishCondition,
        singleDoseSettings = pinned.singleDoseSettings,
    )

    if (effective == profile) return this

    return copy(
        modifiedAt = modifiedAt + 1,
        revision = Uuid.random().toString(),
        profile = effective,
    )
}
