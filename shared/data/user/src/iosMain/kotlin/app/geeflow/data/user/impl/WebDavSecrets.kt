package app.geeflow.data.user.impl

import com.russhwolf.settings.ExperimentalSettingsApi
import com.russhwolf.settings.KeychainSettings
import kotlin.uuid.Uuid

@OptIn(ExperimentalSettingsApi::class)
internal actual object WebDavSecrets {
    private val keychain = KeychainSettings(SERVICE)

    actual fun store(password: String): String = Uuid.random().toString().also { key ->
        keychain.putString(key, password)
    }

    actual fun load(reference: String): String = checkNotNull(keychain.getStringOrNull(reference))

    actual fun remove(reference: String) = keychain.remove(reference)
}
