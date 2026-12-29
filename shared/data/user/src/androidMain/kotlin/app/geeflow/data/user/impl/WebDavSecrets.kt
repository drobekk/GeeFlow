package app.geeflow.data.user.impl

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.io.encoding.Base64
import kotlin.uuid.Uuid

internal actual object WebDavSecrets {
    private const val PROVIDER = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val TAG_BITS = 128

    private val store get() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    actual fun store(password: String): String {
        val alias = "$SERVICE." + Uuid.random()
        val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        val spec = KeyGenParameterSpec.Builder(alias, purposes)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()

        val key = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
            .apply { init(spec) }
            .generateKey()

        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
        val ciphertext = cipher.doFinal(password.encodeToByteArray())

        return listOf(alias, Base64.encode(cipher.iv), Base64.encode(ciphertext)).joinToString(":")
    }

    actual fun load(reference: String): String {
        val (alias, iv, encrypted) = reference.split(':')
        require(alias.startsWith("$SERVICE."))

        val key = store.getKey(alias, null) as SecretKey
        val params = GCMParameterSpec(TAG_BITS, Base64.decode(iv))
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, params)

        return cipher.doFinal(Base64.decode(encrypted)).decodeToString()
    }

    actual fun remove(reference: String) {
        val alias = reference.substringBefore(':')
        require(alias.startsWith("$SERVICE."))
        store.deleteEntry(alias)
    }
}
