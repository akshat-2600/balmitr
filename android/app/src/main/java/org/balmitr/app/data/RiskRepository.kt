package org.balmitr.app.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.balmitr.app.BuildConfig
import org.balmitr.app.data.local.AccountDatabaseFactory
import org.balmitr.app.data.local.RiskEntity
import org.balmitr.app.data.network.ChildApi
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID

internal data class RiskSnapshot(val rows: List<RiskEntity>, val cached: Boolean)

internal val riskLevels = listOf("high", "watch", "unknown", "low")

internal fun filterRisk(rows: List<RiskEntity>, level: String?, before: String?) =
    rows.filter { (level == null || it.level == level) &&
        (before == null || (it.measured != null && it.measured < before)) }
        .sortedWith(compareBy<RiskEntity> { riskLevels.indexOf(it.level) }
            .thenByDescending { it.score }.thenBy { it.childId })

internal fun RiskEntity.factors(): List<Pair<String, String>> {
    val array = JSONArray(factorsJson)
    return List(array.length()) {
        val factor = array.getJSONObject(it)
        factor.optString("code") to factor.getString("text")
    }
}

internal fun parseRisk(row: JSONObject, centre: String, time: Long): RiskEntity {
    require(row.getString("centre_id") == centre && row.get("provisional") == true)
    val id = row.getString("child_id")
    require(UUID.fromString(id).toString() == id)
    val explanation = row.getJSONObject("explanation")
    val factors = explanation.getJSONArray("factors")
    require(factors.length() <= 32)
    repeat(factors.length()) {
        val factor = factors.getJSONObject(it)
        require(factor.getString("code").isNotBlank() && factor.getString("text").length in 1..300)
    }
    val date = if (row.isNull("last_measured")) null else row.getString("last_measured")
    if (date != null) {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false }
        require(format.format(requireNotNull(format.parse(date))) == date)
    }
    val result = RiskEntity(centre, id, row.getString("name"), row.getString("level"),
        row.get("score") as Int, date, row.getString("method"), row.getString("model_version"),
        explanation.getString("trend"), factors.toString(), time)
    require(result.level in riskLevels && result.score >= 0 && result.method == "rules")
    require(result.name.isNotBlank() && result.version.isNotBlank() && result.version.length <= 64)
    require(result.direction in setOf("up", "down", "steady", "unknown"))
    require(date != null || result.level == "unknown")
    return result
}

internal class RiskRepository(private val api: ChildApi, private val children: ChildRepository,
                              private val databases: AccountDatabaseFactory) {
    private val lock = Mutex()

    suspend fun load(scope: ChildScope, centre: CentreAccess): RiskSnapshot = lock.withLock {
        children.checkScope(scope, centre)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        try {
            val dao = db.riskDao()
            val result = try {
                val rows = download(scope, centre)
                children.verifyCentreAccess(scope, centre)
                children.checkScope(scope, centre)
                dao.replace(centre.id, rows)
                RiskSnapshot(rows, false)
            } catch (e: CentreAccessRevokedException) {
                dao.clear(centre.id)
                throw e
            } catch (e: IOException) {
                children.checkScope(scope, centre)
                val cached = dao.cached(centre.id)
                if (cached.isEmpty()) throw e
                RiskSnapshot(cached, true)
            }
            children.checkScope(scope, centre)
            result
        } finally { db.close() }
    }

    private suspend fun download(scope: ChildScope, centre: CentreAccess): List<RiskEntity> {
        val rows = mutableListOf<RiskEntity>()
        var snapshot: String? = null
        var count = -1
        var page = 1
        val time = System.currentTimeMillis()
        do {
            val response = api.risks(centre.id, page++, scope.session)
            if (response.code() in setOf(401, 403, 404)) throw CentreAccessRevokedException()
            check(response.isSuccessful)
            val payload = requireNotNull(response.body()).string()
            require(payload.length <= 1_000_000)
            val root = JSONObject(payload)
            val token = root.getString("snapshot")
            require(token.matches(Regex("[0-9a-f]{64}")) && (snapshot == null || token == snapshot))
            snapshot = token
            val total = root.getInt("count")
            require(total in 0..10000 && (count == -1 || count == total))
            count = total
            val items = root.getJSONArray("results")
            require(items.length() == minOf(50, count - rows.size))
            repeat(items.length()) { rows.add(parseRisk(items.getJSONObject(it), centre.id, time)) }
        } while (rows.size < count)
        require(rows.distinctBy { it.childId }.size == count)
        return rows
    }
}
