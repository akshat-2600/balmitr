package org.balmitr.app.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.balmitr.app.BuildConfig
import org.balmitr.app.data.local.*
import org.balmitr.app.data.network.CareApi
import org.json.JSONObject
import retrofit2.Response
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*

enum class CareKind(val path: String, vararg val keys: String) {
    TASK("follow-up-tasks", "reason", "due_on", "completed_on"),
    VISIT("home-visits", "visited_on", "observations", "counselling", "notes"),
    REFERRAL("referrals", "reason", "destination", "status"),
    INTERVENTION("interventions", "occurred_on", "description")
}

internal fun careDateFormat() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
    isLenient = false
    timeZone = TimeZone.getTimeZone("UTC")
}

private val transitions = mapOf("created" to "referred", "referred" to "attended", "attended" to "closed")

internal fun validateCare(kind: CareKind, changes: Map<String, String>, birth: String, today: String,
                          old: JSONObject? = null) {
    require(changes.isNotEmpty() && changes.keys.all { it in kind.keys })
    if (old == null) {
        require(kind.keys.filterNot { it in setOf("notes", "status", "completed_on") }.all { it in changes })
    } else {
        require(old.optString("status") != "closed" && old.isNull("completed_on"))
        if (old.optString("rules_version").isNotEmpty()) require(changes.keys == setOf("completed_on"))
    }
    for ((key, value) in changes) {
        require(value.isNotBlank() || key == "notes")
        when (key) {
            "status" -> require(value == if (old == null) "created" else transitions[old.getString("status")])
            "reason" -> require(value.length <= 300)
            "destination" -> require(value.length <= 200)
            "due_on", "visited_on", "occurred_on", "completed_on" -> {
                val format = careDateFormat()
                require(runCatching { format.format(format.parse(value)!!) }.getOrNull() == value)
                require(value >= birth && (key == "due_on" || value <= today))
            }
            else -> require(value.length <= 1000)
        }
    }
}

private fun careRow(kind: CareKind, centre: String, json: JSONObject, pending: Boolean): CareEntity {
    val id = UUID.fromString(json.getString("id")).toString()
    val child = UUID.fromString(json.getString("child_id")).toString()
    val version = json.getInt("version")
    require(version > 0)
    val due = if (kind == CareKind.TASK && json.isNull("completed_on")) json.getString("due_on") else null
    return CareEntity(kind.path, id, child, centre, version, json.toString(), due, pending)
}

private fun Response<ResponseBody>.json(): JSONObject {
    if (!isSuccessful) {
        errorBody()?.close()
        if (code() == 401 || code() == 403) throw CentreAccessRevokedException()
        throw IOException("Care request failed (HTTP ${code()})")
    }
    return JSONObject(body()?.string() ?: throw IOException("Empty care response"))
}

class CareConflict : IOException("Care record changed")

class CareRepository(private val api: CareApi, private val children: ChildRepository,
                     private val databases: AccountDatabaseFactory) {
    private companion object { val syncLock = Mutex() }

    private suspend fun <T> scoped(scope: ChildScope, centre: CentreAccess,
                                   block: suspend (BalMitrDatabase) -> T): T {
        children.checkScope(scope, centre)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        try {
            val result = block(db)
            children.checkScope(scope, centre)
            return result
        } finally { db.close() }
    }

    suspend fun cached(scope: ChildScope, centre: CentreAccess) =
        scoped(scope, centre) { it.careDao().records(centre.id) }

    suspend fun save(scope: ChildScope, centre: CentreAccess, child: ChildEntity,
                     kind: CareKind, fields: Map<String, String>, previous: CareEntity? = null) =
        scoped(scope, centre) { db ->
            require(scope.role == "aww")
            val actual = checkNotNull(db.childDao().findByClientUuid(child.clientUuid))
            require(actual.centreServerId == centre.id && actual.deletedAt == null &&
                actual.consentStatus == "recorded" && actual.serverId != null && actual.serverId == child.serverId)
            val dao = db.careDao()
            if (previous != null) {
                require(previous.kind == kind.path && previous.childId == actual.serverId &&
                    previous.centreId == centre.id && dao.find(kind.path, previous.id) == previous)
            }
            val old = previous?.let { JSONObject(it.fields) }
            val changes = fields.mapValues { it.value.trim() }
            validateCare(kind, changes, actual.dateOfBirth, careDateFormat().format(Date()), old)
            val base = previous?.version ?: 0
            val body = JSONObject(changes)
            if (previous == null) body.put("id", UUID.randomUUID().toString()).put("child_id", actual.serverId)
            else body.put("version", base)
            val merged = old ?: JSONObject(body.toString())
            changes.forEach { (key, value) -> merged.put(key, value) }
            if (kind == CareKind.REFERRAL && old == null) merged.put("status", "created")
            val row = careRow(kind, centre.id, merged.put("version", base + 1), true)
            children.checkScope(scope, centre, write = true)
            dao.save(row, CareWrite(kind = row.kind, id = row.id, baseVersion = base, body = body.toString()))
            row
        }

    suspend fun sync(scope: ChildScope, centre: CentreAccess, tasksOnly: Boolean = false) = syncLock.withLock {
        if (tasksOnly) children.verifyCentreAccess(scope, centre) else children.fetchRemote(scope, centre)
        scoped(scope, centre) { db ->
            val dao = db.careDao()
            if (!tasksOnly && scope.role == "aww") for (write in dao.queue(centre.id)) {
                val kind = CareKind.entries.first { it.path == write.kind }
                val body = write.body.toRequestBody("application/json".toMediaType())
                val response = if (write.baseVersion == 0) api.create(kind.path, body, scope.session)
                    else api.update(kind.path, write.id, body, scope.session)
                val data = if (response.code() == 409) {
                    response.errorBody()?.close()
                    val remote = api.get(kind.path, write.id, scope.session).json()
                    val sent = JSONObject(write.body)
                    if (!matchesRetry(sent, remote, write.baseVersion)) throw CareConflict()
                    remote
                } else response.json()
                children.checkScope(scope, centre, write = true)
                dao.acknowledge(write, careRow(kind, centre.id, data, false))
            }
            for (kind in CareKind.entries) {
                if (tasksOnly && kind != CareKind.TASK) continue
                val rows = mutableListOf<CareEntity>()
                var page = 1
                var expected = -1
                while (true) {
                    val result = api.list(kind.path, centre.id, page++, scope.session).json()
                    if (expected == -1) expected = result.getInt("count")
                    check(expected == result.getInt("count") && expected in 0..50000)
                    val items = result.getJSONArray("results")
                    repeat(items.length()) { rows.add(careRow(kind, centre.id, items.getJSONObject(it), false)) }
                    if (result.isNull("next")) break
                    check(items.length() > 0 && rows.size < expected)
                }
                check(rows.size == expected && rows.distinctBy { it.id }.size == expected)
                children.checkScope(scope, centre)
                dao.replace(centre.id, kind.path, rows)
            }
            dao.records(centre.id)
        }
    }

    suspend fun outcome(scope: ChildScope, centre: CentreAccess, id: String): JSONObject {
        children.verifyCentreAccess(scope, centre)
        require(cached(scope, centre).any { it.kind == CareKind.INTERVENTION.path && it.id == id && !it.pending })
        val result = api.outcome(id, scope.session).json()
        children.checkScope(scope, centre)
        return result
    }
}

internal fun matchesRetry(sent: JSONObject, remote: JSONObject, baseVersion: Int): Boolean =
    remote.optInt("version", -1) == baseVersion + 1 &&
        sent.keys().asSequence().all { it == "version" || sent.get(it) == remote.opt(it) }
