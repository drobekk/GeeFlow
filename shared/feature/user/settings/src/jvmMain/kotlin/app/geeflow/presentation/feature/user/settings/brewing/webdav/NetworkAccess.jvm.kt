package app.geeflow.presentation.feature.user.settings.brewing.webdav

import androidx.compose.runtime.Composable

@Composable
internal actual fun rememberNetworkAccess(onResult: (Boolean) -> Unit): () -> Unit = { onResult(true) }
