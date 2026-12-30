package org.balmitr.app.data

import android.os.SystemClock
import kotlinx.coroutines.delay
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.balmitr.app.data.network.SessionSnapshot
import org.json.JSONObject
import retrofit2.Response
import retrofit2.http.*
import java.io.IOException
import java.util.UUID

internal interface AnalyticsApi {
    @GET("analytics/centres/")
    suspend fun page(@Query("month") month: String, @Query("centre_id") centre: String?,
        @Query("page") page: Int, @Tag session: SessionSnapshot): Response<ResponseBody>

    @Streaming
    @GET("analytics/export/")
    suspend fun csv(@Query("month") month: String, @Query("centre_id") centre: String,
        @Tag session: SessionSnapshot): Response<ResponseBody>

    @POST("reports/")
    suspend fun request(@Body body: RequestBody, @Tag session: SessionSnapshot): Response<ResponseBody>

    @GET("reports/{id}/")
    suspend fun status(@Path("id") id: String, @Tag session: SessionSnapshot): Response<ResponseBody>

    @Streaming
    @GET("reports/{id}/download/")
    suspend fun download(@Path("id") id: String, @Tag session: SessionSnapshot): Response<ResponseBody>
}

internal data class DashboardQuery(val month: String, val centre: String? = null, val page: Int = 1) {
    init {
        require(month.matches(Regex("20[0-9]{2}-(0[1-9]|1[0-2])")) && page in 1..100000)
    }
}

internal data class Fraction(val count: Int, val total: Int, val severe: Int? = null) {
    init { require(count in 0..total && (severe == null || severe in 0..count)) }
    val share: Float? get() = if (total == 0) null else count.toFloat() / total
}
internal data class Change(val pairs: Int, val delta: Double?)
internal data class CentreStats(val centre: CentreAccess, val coverage: Fraction, val waz: Fraction,
    val haz: Fraction, val whz: Fraction, val overweight: Fraction, val tasks: Fraction, val referrals: Fraction,
    val trend: Change, val interventions: Change, val treated: Int, val visits: Int, val flagged: Int,
    val digitPreference: Boolean, val obese: Int, val oedema: Int)
internal data class DashboardPage(val rows: List<CentreStats>, val more: Boolean, val cached: Boolean = false)

private fun JSONObject.fraction(field: String, severe: Boolean = false): Fraction {
    val item = getJSONObject(field)
    return Fraction(item.getInt("count"), item.getInt("total"), if (severe) item.getInt("severe") else null)
}

private fun JSONObject.change(field: String): Change {
    val item = getJSONObject(field)
    val count = item.getInt("pairs")
    val delta = if (item.isNull("mean_waz_change")) null else item.getDouble("mean_waz_change")
    require(count >= 0 && if (count == 0) delta == null else delta != null && delta.isFinite())
    return Change(count, delta)
}

internal fun parseDashboard(json: String, scope: ChildScope, query: DashboardQuery): DashboardPage {
    val body = JSONObject(json)
    require(body.getInt("page") == query.page)
    val more = !body.isNull("next_page")
    if (more) require(body.getInt("next_page") == query.page + 1)
    val rows = body.getJSONArray("results")
    require(rows.length() <= 10)
    val seen = mutableSetOf<String>()
    return DashboardPage(List(rows.length()) { index ->
        val row = rows.getJSONObject(index)
        val id = row.getString("centre_id")
        require(seen.add(id) && row.getString("month") == query.month && (query.centre == null || query.centre == id))
        val centre = scope.centres.single { it.id == id }
        val quality = row.getJSONObject("quality")
        val visits = quality.getInt("visits")
        val flagged = quality.getInt("implausible")
        require(flagged in 0..visits)
        CentreStats(centre, row.fraction("coverage"), row.fraction("waz", true), row.fraction("haz", true),
            row.fraction("whz", true), row.fraction("overweight"), row.fraction("follow_up"),
            row.fraction("referrals"), row.change("trend"), row.change("interventions"),
            row.getJSONObject("interventions").getInt("children"), visits, flagged, quality.getBoolean("digit_preference"),
            row.getInt("obese"), row.getInt("oedema"))
    }, more)
}

internal class AnalyticsDenied : IllegalStateException("Supervisor access denied")

internal class AnalyticsRepository(private val api: AnalyticsApi, private val authorized: (ChildScope) -> Boolean) {
    private data class Key(val user: String, val generation: Long, val filter: DashboardQuery)
    private val pages = linkedMapOf<Key, Pair<Long, DashboardPage>>()

    @Synchronized fun clear() = pages.clear()
    @Synchronized private fun remember(key: Key, page: DashboardPage) {
        // A successful response may reflect assignment changes affecting other filters.
        if (key.filter.centre == null && key.filter.page == 1 && !page.more) {
            val allowed = page.rows.map { it.centre.id }.toSet()
            pages.entries.removeAll { entry -> entry.value.second.rows.any { it.centre.id !in allowed } }
        }
        pages[key] = SystemClock.elapsedRealtime() to page
        if (pages.size > 12) pages.remove(pages.keys.first())
    }

    private fun checkAccess(scope: ChildScope, centre: String?) {
        check(scope.role == "supervisor" && authorized(scope))
        if (centre != null) check(scope.centres.any { it.id == centre })
    }

    suspend fun load(scope: ChildScope, filter: DashboardQuery): DashboardPage {
        checkAccess(scope, filter.centre)
        val key = Key(scope.userId, scope.session.generation, filter)
        val response = try {
            api.page(filter.month, filter.centre, filter.page, scope.session)
        } catch (error: IOException) {
            checkAccess(scope, filter.centre)
            val saved = synchronized(this) { pages[key] } ?: throw error
            if (SystemClock.elapsedRealtime() - saved.first !in 0L..299999L ||
                saved.second.rows.any { it.centre !in scope.centres }) throw error
            return saved.second.copy(cached = true)
        }
        if (!response.isSuccessful) {
            clear()
            response.errorBody()?.close()
            if (response.code() == 403 || response.code() == 404) throw AnalyticsDenied()
            error("Dashboard unavailable")
        }
        val page = parseDashboard(requireNotNull(response.body()).string(), scope, filter)
        checkAccess(scope, filter.centre)
        remember(key, page)
        return page
    }

    // Compare exactly the same assigned centres. A changed page is not a zero-valued month.
    suspend fun matchingHistory(scope: ChildScope, filter: DashboardQuery, ids: Set<String>): DashboardPage? {
        val page = load(scope, filter)
        return page.takeIf { it.rows.map { row -> row.centre.id }.toSet() == ids }
    }

    suspend fun exportCsv(scope: ChildScope, centre: String, month: String): ByteArray {
        checkAccess(scope, centre)
        val response = api.csv(DashboardQuery(month, centre).month, centre, scope.session)
        if (!response.isSuccessful) {
            response.errorBody()?.close()
            if (response.code() in listOf(403, 404)) {
                clear()
                throw AnalyticsDenied()
            }
            error("Export unavailable")
        }
        return requireNotNull(response.body()).use { body ->
            val type = body.contentType()
            require(type?.type == "text" && type.subtype == "csv")
            val source = body.source()
            require(!source.request(256L * 1024 + 1))
            val bytes = source.readByteArray()
            val lines = bytes.decodeToString().trimEnd('\r', '\n').lines()
            require(lines.size == 2)
            require(lines.first().startsWith("centre_id,month,name,"))
            require(lines[1].startsWith(centre + "," + month + ","))
            checkAccess(scope, centre)
            bytes
        }
    }

    suspend fun generate(scope: ChildScope, centre: String, month: String, child: String?): String {
        checkAccess(scope, centre)
        val input = JSONObject().put("month", month).put("centre_id", centre)
        if (child != null) input.put("child_id", child)
        val response = api.request(input.toString().toRequestBody("application/json".toMediaType()), scope.session)
        check(response.code() == 202)
        val id = JSONObject(requireNotNull(response.body()).string()).getString("id")
        require(UUID.fromString(id).toString() == id)
        repeat(30) {
            delay(1000)
            checkAccess(scope, centre)
            val poll = api.status(id, scope.session)
            check(poll.isSuccessful)
            val job = JSONObject(requireNotNull(poll.body()).string())
            check(job.getString("id") == id)
            when (job.getString("state")) {
                "ready" -> return id
                "queued", "processing" -> Unit
                else -> error("Report unavailable")
            }
        }
        error("Report timeout")
    }

    suspend fun download(scope: ChildScope, centre: String, id: String): ByteArray {
        checkAccess(scope, centre)
        val result = api.download(id, scope.session)
        check(result.isSuccessful)
        return requireNotNull(result.body()).use { body ->
            require(body.contentType()?.subtype == "pdf")
            val source = body.source()
            require(!source.request(5L * 1024 * 1024 + 1))
            val bytes = source.readByteArray()
            require(bytes.size >= 5 && String(bytes, 0, 5, Charsets.US_ASCII) == "%PDF-")
            checkAccess(scope, centre)
            bytes
        }
    }
}
