package app.geeflow.presentation.feature.device.dashboard.profiledetails

import app.geeflow.data.brew.model.CoffeeMetadata

internal data class ProfileSuggestions(
    val roasters: List<String> = emptyList(),
    val grinders: List<String> = emptyList(),
)

internal fun List<CoffeeMetadata>.toProfileSuggestions() = ProfileSuggestions(
    roasters = names(CoffeeMetadata::roaster),
    grinders = names(CoffeeMetadata::grinderModel),
)

private fun List<CoffeeMetadata>.names(select: (CoffeeMetadata) -> String) = asSequence()
    .map { select(it).trim() }
    .filter { it.isNotEmpty() }
    .distinctBy { it.lowercase() }
    .sortedBy { it.lowercase() }
    .toList()
