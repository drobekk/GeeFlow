package app.geeflow.data.brew.transfer

import app.geeflow.data.brew.model.BrewProfile

internal fun List<BrewProfile>.appendedTo(existing: List<BrewProfile>): List<BrewProfile> {
    val names = existing.mapTo(mutableSetOf()) { it.name }
    val start = (existing.maxOfOrNull { it.position } ?: -1) + 1

    return mapIndexed { index, profile ->
        var name = profile.name
        var suffix = 2
        while (!names.add(name)) {
            name = "${profile.name} ($suffix)"
            suffix++
        }
        profile.copy(name = name, position = start + index)
    }
}
