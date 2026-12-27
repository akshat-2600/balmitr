package org.balmitr.app.data.local

import android.content.Context
import android.util.Base64
import org.balmitr.app.BuildConfig
import org.balmitr.app.data.network.SessionSnapshot
import org.json.JSONObject
import java.security.MessageDigest

/** PIN-gated, bounded offline use of a previously authenticated response. */
internal class FamilyCache(context: Context, name: String = "balmitr.family.v1") {
    private val slot = EncryptedSlot(context, name, name)
    private fun binding(session: SessionSnapshot): String = Base64.encodeToString(
        MessageDigest.getInstance("SHA-256").digest((BuildConfig.BASE_URL + "|" + session.access).toByteArray()),
        Base64.NO_WRAP)

    fun save(session: SessionSnapshot, user: String, language: String, raw: String) {
        val encoded = session.access.split('.')[1]
        val exp = JSONObject(String(Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP),
            Charsets.UTF_8)).getLong("exp")
        val now = System.currentTimeMillis() / 1000
        require(exp > now)
        slot.save(JSONObject().put("binding", binding(session)).put("user", user).put("language", language)
            .put("created", now).put("until", minOf(exp, now + 900)).put("payload", raw).toString())
    }

    fun read(session: SessionSnapshot, language: String): Pair<String, String>? {
        val row = JSONObject(slot.read() ?: return null)
        val now = System.currentTimeMillis() / 1000
        if (binding(session) != row.getString("binding") ||
            now !in row.getLong("created") until row.getLong("until")) {
            clear()
            return null
        }
        if (language != row.getString("language")) return null
        return row.getString("user") to row.getString("payload")
    }

    fun clear() = slot.clear()
}
