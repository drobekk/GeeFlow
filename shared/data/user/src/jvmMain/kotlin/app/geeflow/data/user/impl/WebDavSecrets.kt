package app.geeflow.data.user.impl

import com.github.javakeyring.Keyring
import kotlin.uuid.Uuid

internal actual object WebDavSecrets {
    actual fun store(password: String): String = Uuid.random().toString().also { key ->
        Keyring.create().use { it.setPassword(SERVICE, key, password) }
    }

    actual fun load(reference: String): String = Keyring.create().use { it.getPassword(SERVICE, reference) }

    actual fun remove(reference: String) {
        Keyring.create().use { it.deletePassword(SERVICE, reference) }
    }
}
