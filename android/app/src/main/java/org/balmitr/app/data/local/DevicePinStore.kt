package org.balmitr.app.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

sealed interface PinCheck {
    data object Accepted : PinCheck
    data object Rejected : PinCheck
    data object Locked : PinCheck
}

/** Device-local app lock. PINs are never sent to the server or written in plaintext. */
class DevicePinStore(context: Context, private val alias: String = "balmitr.devicepin.v1",
                     preferenceName: String = "balmitr_device_pin_v1") {
    private val prefs = context.applicationContext.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(alias, null)
        if (existing is SecretKey) return existing
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                .setDigests(KeyProperties.DIGEST_SHA256).build())
            generateKey()
        }
    }

    private fun digest(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 210_000, 256)
        val derived = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
        return try { Mac.getInstance("HmacSHA256").run { init(key()); doFinal(derived) } }
        finally { derived.fill(0) }
    }

    @Synchronized fun isConfigured(): Boolean = prefs.contains("verifier")

    @Synchronized fun create(pin: String) {
        require(!isConfigured())
        require(validPin(pin))
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val verifier = digest(pin, salt)
        check(prefs.edit().putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("verifier", Base64.encodeToString(verifier, Base64.NO_WRAP))
            .putInt("failures", 0).putLong("until", 0L).commit())
    }

    @Synchronized fun verify(pin: String): PinCheck {
        if (!isConfigured()) return PinCheck.Rejected
        if (System.currentTimeMillis() < prefs.getLong("until", 0L)) return PinCheck.Locked
        if (!validPin(pin)) return PinCheck.Rejected
        val salt = Base64.decode(prefs.getString("salt", ""), Base64.NO_WRAP)
        val expected = Base64.decode(prefs.getString("verifier", ""), Base64.NO_WRAP)
        val actual = digest(pin, salt)
        if (MessageDigest.isEqual(expected, actual)) {
            check(prefs.edit().putInt("failures", 0).putLong("until", 0L).commit())
            return PinCheck.Accepted
        }
        val failures = prefs.getInt("failures", 0) + 1
        val until = if (failures >= 5) System.currentTimeMillis() + 30_000 else 0L
        check(prefs.edit().putInt("failures", if (until != 0L) 0 else failures).putLong("until", until).commit())
        return if (until != 0L) PinCheck.Locked else PinCheck.Rejected
    }

    @Synchronized fun change(oldPin: String, newPin: String): PinCheck {
        require(validPin(newPin))
        val result = verify(oldPin)
        if (result != PinCheck.Accepted) return result
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val verifier = digest(newPin, salt)
        check(prefs.edit().putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("verifier", Base64.encodeToString(verifier, Base64.NO_WRAP)).commit())
        return PinCheck.Accepted
    }

    /** Caller must first verify the Android device credential in the system UI. */
    @Synchronized internal fun replaceAfterDeviceAuthentication(newPin: String) {
        require(isConfigured())
        require(validPin(newPin))
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val verifier = digest(newPin, salt)
        check(prefs.edit().putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("verifier", Base64.encodeToString(verifier, Base64.NO_WRAP))
            .putInt("failures", 0).putLong("until", 0L).commit())
    }

    companion object { fun validPin(pin: String): Boolean = pin.matches(Regex("[0-9]{6,8}")) }
}
