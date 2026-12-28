package org.balmitr.app.data.local

import android.content.Context
import org.balmitr.app.data.CentreAccess
import org.balmitr.app.data.ChildScope
import org.balmitr.app.data.network.SessionSnapshot
import org.json.JSONArray
import org.json.JSONObject

/** Separate encrypted slot. Centre assignments are independent of the UI language. */
internal class AwwScopeCache(context: Context, name: String = "balmitr.aww.scope.v1") {
    private val cache = FamilyCache(context, name)

    @Synchronized
    fun replace(scope: ChildScope) {
        if (scope.role != "aww" || scope.centres.isEmpty()) {
            clear()
            return
        }
        val centres = JSONArray()
        for (centre in scope.centres) {
            centres.put(JSONObject().put("id", centre.id).put("name", centre.name))
        }
        try {
            cache.save(scope.session, scope.userId, "und", centres.toString())
        } catch (_: Exception) {
            // A failed replacement must not leave previous assignments available.
            clear()
        }
    }

    @Synchronized
    fun restore(session: SessionSnapshot): ChildScope? {
        val (user, raw) = cache.read(session, "und") ?: return null
        val rows = JSONArray(raw)
        val centres = (0 until rows.length()).map {
            val row = rows.getJSONObject(it)
            CentreAccess(row.getString("id"), row.getString("name"))
        }
        if (user.isBlank() || centres.isEmpty() || centres.any { it.id.isBlank() }) return null
        return ChildScope(user, "aww", centres, session)
    }

    @Synchronized
    fun clear() = cache.clear()
}
