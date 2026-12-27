package org.balmitr.app.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class TokenPair(val access: String, val refresh: String) {
    override fun toString(): String = "TokenPair([redacted])"
}

/** Single-process token storage. Callers must not log tokens or persisted blobs. */
class TokenStore(
    context: Context,
    keyAlias: String = "balmitr.session.v1",
    preferenceName: String = "balmitr_session_v1",
) : SessionTokenStore {
    private val slot = EncryptedSlot(context, keyAlias, preferenceName)

    override fun save(tokens: TokenPair) {
        require(tokens.access.isNotBlank() && tokens.refresh.isNotBlank())
        slot.save(JSONObject().put("access", tokens.access).put("refresh", tokens.refresh).toString())
    }

    override fun read(): TokenPair? {
        val value = slot.read() ?: return null
        return try {
            val data = JSONObject(value)
            TokenPair(data.getString("access"), data.getString("refresh")).also {
                require(it.access.isNotBlank() && it.refresh.isNotBlank())
            }
        } catch (_: Exception) {
            clear()
            null
        }
    }

    override fun clear() = slot.clear()
}

internal class EncryptedSlot(context: Context, private val keyAlias: String, preferenceName: String) {
    private val preferences = context.applicationContext.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(keyAlias, null)
        if (existing is SecretKey) return existing
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build())
            generateKey()
        }
    }

    @Synchronized
    fun save(payload: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val blob = JSONObject().put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .put("ciphertext", Base64.encodeToString(cipher.doFinal(payload.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP))
        check(preferences.edit().putString("session", blob.toString()).commit()) { "Unable to persist encrypted session" }
    }

    @Synchronized
    fun read(): String? {
        val raw = preferences.getString("session", null) ?: return null
        return try {
            val blob = JSONObject(raw)
            val iv = Base64.decode(blob.getString("iv"), Base64.NO_WRAP)
            val ciphertext = Base64.decode(blob.getString("ciphertext"), Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) {
            // An unreadable or tampered session must never be treated as valid.
            preferences.edit().remove("session").commit()
            null
        }
    }

    @Synchronized
    fun clear() {
        check(preferences.edit().remove("session").commit()) { "Unable to clear encrypted session" }
    }
}
