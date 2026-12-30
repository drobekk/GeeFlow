package app.geeflow.data.brew.transfer

import app.geeflow.data.brew.model.BrewProfile

internal fun List<BrewProfile>.appendedTo(
    existing: List<BrewProfile>,
    skipDuplicates: Boolean,
): List<BrewProfile> {
    val names = existing.mapTo(mutableSetOf()) { it.name }
    val start = (existing.maxOfOrNull { it.position } ?: -1) + 1
    val copies = mutableListOf<BrewProfile>()

    for (profile in this) {
        if (skipDuplicates && (existing.any(profile::matchesCopy) || copies.any(profile::matchesCopy))) continue

        var name = profile.name
        var suffix = 2
        while (!names.add(name)) {
            name = "${profile.name} ($suffix)"
            suffix++
        }
        copies += profile.copy(name = name, position = start + copies.size)
    }
    return copies
}

private fun BrewProfile.matchesCopy(existing: BrewProfile): Boolean {
    if (existing.name == name) return ProfileJsonCodec.sameContent(this, existing)
    val suffix = existing.name.removePrefix("$name (").removeSuffix(")").toIntOrNull() ?: return false
    return suffix >= 2 && existing.name == "$name ($suffix)" &&
        ProfileJsonCodec.sameContent(this, existing.copy(name = name))
}
