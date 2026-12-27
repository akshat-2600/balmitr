package org.balmitr.app.data

import org.balmitr.app.data.local.FamilyCache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.balmitr.app.data.network.SessionManager
import org.balmitr.app.data.network.SessionSnapshot
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Response
import retrofit2.http.*

internal interface FamilyApi {
    @GET("caregiver/children/")
    suspend fun children(@Tag session: SessionSnapshot): Response<ResponseBody>

    @POST("caregiver/redeem/")
    suspend fun redeem(@Body code: RequestBody, @Tag session: SessionSnapshot): Response<ResponseBody>

    @POST("children/{id}/caregiver-link/")
    suspend fun issue(@Path("id") child: String, @Body person: RequestBody, @Tag session: SessionSnapshot): Response<ResponseBody>

    @DELETE("children/{id}/caregiver-link/")
    suspend fun revoke(@Path("id") child: String, @Tag session: SessionSnapshot): Response<ResponseBody>
}

internal data class Reading(val day: String, val kg: Double)
internal data class CardText(val title: String, val body: String, val source: String, val reviewer: String)
internal data class FamilyChild(val name: String, val months: Int, val next: String?,
    val growth: List<Reading>, val guidance: List<CardText>)
internal data class FamilyPage(val children: List<FamilyChild>, val offline: Boolean = false)

private fun <T> JSONArray.mapRows(block: (JSONObject) -> T) = List(length()) { block(getJSONObject(it)) }

internal fun parseFamily(raw: String): FamilyPage {
    require(raw.length <= 1_000_000)
    return FamilyPage(JSONArray(raw).mapRows { row ->
        FamilyChild(row.getString("name"), row.getInt("months"),
            if (row.isNull("next_visit")) null else row.getString("next_visit"),
            row.getJSONArray("growth").mapRows {
                Reading(it.getString("date"), it.getDouble("kg").also { kg -> require(kg.isFinite() && kg > 0) })
            }, row.getJSONArray("guidance").mapRows {
                CardText(it.getString("title"), it.getString("body"),
                    it.getString("source").also { url -> require(url.startsWith("https://")) },
                    it.getString("reviewer").also { name -> require(name.isNotBlank()) })
            })
    })
}

internal class FamilyRepository(private val api: FamilyApi, private val session: SessionManager,
    private val cache: FamilyCache) {
    private fun body(key: String, value: Any) =
        JSONObject().put(key, value).toString().toRequestBody("application/json".toMediaType())

    fun offlineScope(language: String): ChildScope? {
        val current = session.snapshot() ?: return null
        val saved = cache.read(current, language) ?: return null
        return ChildScope(saved.first, "caregiver", emptyList(), current)
    }

    suspend fun read(scope: ChildScope, language: String, code: String?): FamilyPage {
        check(scope.role == "caregiver" && session.isCurrent(scope.session))
        if (code != null) {
            cache.clear()
            check(api.redeem(body("code", code), scope.session).isSuccessful)
        }
        val reply = try {
            api.children(scope.session)
        } catch (error: java.io.IOException) {
            val current = session.snapshot() ?: throw error
            val saved = cache.read(current, language) ?: throw error
            if (saved.first != scope.userId || !session.isCurrent(scope.session)) throw error
            return parseFamily(saved.second).copy(offline = true)
        }
        cache.clear()
        check(reply.isSuccessful && session.isCurrent(scope.session))
        val raw = requireNotNull(reply.body()).string()
        val page = parseFamily(raw)
        val current = requireNotNull(session.snapshot())
        check(current.generation == scope.session.generation)
        if (page.children.isNotEmpty()) runCatching { cache.save(current, scope.userId, language, raw) }
        return page
    }

    suspend fun manage(scope: ChildScope, child: String, recipient: Long?): String? {
        check(scope.role == "aww" && session.isCurrent(scope.session))
        val reply = if (recipient == null) api.revoke(child, scope.session)
            else api.issue(child, body("recipient", recipient), scope.session)
        check(reply.isSuccessful && session.isCurrent(scope.session))
        if (recipient == null) return null
        return JSONObject(requireNotNull(reply.body()).string()).getString("code")
            .also { require(it.matches(Regex("[0-9A-F]{16}"))) }
    }
}
