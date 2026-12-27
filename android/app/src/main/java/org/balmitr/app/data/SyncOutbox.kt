package org.balmitr.app.data

import androidx.room.withTransaction
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.balmitr.app.data.local.*
import org.balmitr.app.data.network.ChildApi
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Response
import java.io.IOException
import java.util.UUID

internal val careStreams = mapOf(
    "follow_up_task" to CareKind.TASK, "home_visit" to CareKind.VISIT,
    "referral" to CareKind.REFERRAL, "intervention" to CareKind.INTERVENTION
)

internal fun Response<ResponseBody>.syncJson(): JSONObject {
    if (!isSuccessful) {
        errorBody()?.close()
        if (code() == 401 || code() == 403) throw CentreAccessRevokedException()
        throw IOException("Sync HTTP ${code()}")
    }
    return JSONObject(body()?.string() ?: throw IOException("Empty sync reply"))
}

internal fun operationId(kind: String, id: String, sequence: Long = 0): String =
    UUID.nameUUIDFromBytes("sync-v1:$kind:$id:$sequence".toByteArray()).toString()

internal data class Upload(
    val kind: String, val id: String, val payload: JSONObject,
    val parent: String? = null, val localParent: String? = null, val write: CareWrite? = null
) {
    val base = write?.baseVersion ?: 0
    val operation = operationId("$kind:$base", id, write?.sequence ?: 0)

    fun envelope(): JSONObject = JSONObject().apply {
        put("entity_type", kind)
        put("entity_client_uuid", id)
        put("operation_id", operation)
        put("operation_type", if (base == 0) "CREATE" else "UPDATE")
        put("payload_version", 1)
        if (base > 0) put("base_server_version", base)
        if (parent != null) put("child_id", parent)
        put("payload", payload)
    }
}

internal class SyncOutbox(
    private val db: BalMitrDatabase, private val api: ChildApi,
    private val scope: ChildScope, private val centre: CentreAccess, private val guard: () -> Unit
) {
    private val sync = db.syncDao()
    private val children = db.childDao()
    private val care = db.careDao()
    var retry = false
        private set

    suspend fun registrations(): List<Upload> = children.pendingByCentre(centre.id).map { row ->
        val guardian = children.guardiansForChild(row.clientUuid).single()
        val body = JSONObject().put("name", row.name).put("date_of_birth", row.dateOfBirth).put("sex", row.sex)
            .put("guardian", JSONObject().put("name", guardian.name).put("contact", guardian.contact ?: "")
                .put("locality", guardian.locality ?: "").put("relationship", children.relationshipForChild(row.clientUuid) ?: ""))
            .put("consent", JSONObject().put("status", row.consentStatus).put("notice_version", row.consentNoticeVersion))
        Upload("child", row.clientUuid, body)
    }

    suspend fun visits(childId: String? = null): List<Upload> = sync.pendingVisits(centre.id).mapNotNull { row ->
        if (childId != null && row.childClientUuid != childId) return@mapNotNull null
        val parent = children.findByClientUuid(row.childClientUuid)?.serverId ?: return@mapNotNull null
        val body = JSONObject().put("measurement_date", row.measurementDate).put("weight_kg", row.weightKg)
            .put("length_height_cm", row.lengthHeightCm).put("position", row.position)
            .put("oedema", row.oedema).put("muac_mm", row.muacMm ?: JSONObject.NULL)
        Upload("measurement", row.clientUuid, body, parent, row.childClientUuid)
    }

    suspend fun careWrites(): List<Upload> = care.queue(centre.id).map { write ->
        val record = checkNotNull(care.find(write.kind, write.id))
        val body = JSONObject(write.body)
        listOf("id", "child_id", "version").forEach { body.remove(it) }
        val kind = careStreams.entries.single { it.value.path == write.kind }.key
        Upload(kind, write.id, body, record.childId, write = write)
    }

    // At most one operation for a given care record per request. A failed edit
    // must never allow its successor to be applied to an unrelated server version.
    suspend fun send(rows: List<Upload>): Int {
        var accepted = 0
        val queues = rows.groupBy { it.kind to it.id }.mapValues { ArrayDeque(it.value) }.toMutableMap()
        while (queues.isNotEmpty()) {
            val batch = mutableListOf<Upload>()
            for (key in queues.keys.take(50)) {
                val queue = queues.getValue(key)
                val item = queue.removeFirst()
                if (sync.mark(centre.id, "failed:" + item.operation) != null) {
                    queues.remove(key)
                    continue
                }
                batch.add(item)
                if (queue.isEmpty()) queues.remove(key)
            }
            if (batch.isEmpty()) continue
            val json = JSONObject().put("centre_id", centre.id).put("operations", JSONArray(batch.map { it.envelope() }))
            guard()
            val reply = api.syncPush(json.toString().toRequestBody("application/json".toMediaType()), scope.session)
                .syncJson().getJSONArray("results")
            check(reply.length() == batch.size)
            db.withTransaction {
                guard()
                batch.forEachIndexed { index, item ->
                    val result = reply.getJSONObject(index)
                    check(result.getInt("index") == index && result.getString("operation_id") == item.operation &&
                        result.getString("entity_client_uuid") == item.id)
                    val status = result.getString("status")
                    if (status == "accepted") {
                        acknowledge(item, UUID.fromString(result.getString("server_id")).toString(), result.getInt("version"))
                        accepted++
                    } else {
                        queues.remove(item.kind to item.id)
                        when (status) {
                            "retry" -> retry = true
                            "invalid", "conflict", "denied" -> sync.put(SyncMark(centre.id, "failed:" + item.operation, status))
                            else -> throw IOException("Unknown sync status")
                        }
                    }
                }
            }
        }
        return accepted
    }

    private suspend fun acknowledge(item: Upload, server: String, version: Int) {
        require(version > 0)
        when (item.kind) {
            "child" -> check(children.markSynced(item.id, server, version) == 1)
            "measurement" -> {
                val parent = checkNotNull(item.localParent)
                check(db.measurementDao().markSynced(item.id, parent, server, version) == 1)
                sync.clearRisk(centre.id, checkNotNull(item.parent))
                sync.put(SyncMark(centre.id, "growth:$parent", "pending"))
                sync.put(SyncMark(centre.id, "risk", "pending"))
            }
            else -> {
                val write = checkNotNull(item.write)
                val latest = checkNotNull(care.find(write.kind, item.id))
                check(item.id == server && version == item.base + 1)
                care.acknowledge(write, latest.copy(version = version, pending = false))
            }
        }
    }
}
