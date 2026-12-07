package org.balmitr.app.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.balmitr.app.BuildConfig
import org.balmitr.app.data.local.AccountDatabaseFactory
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.local.MeasurementEntity
import org.balmitr.app.data.network.ChildApi
import org.json.JSONObject
import java.io.IOException
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class MeasurementDraft(val measurementDate: String, val weightKg: String, val lengthHeightCm: String,
                            val position: String, val oedema: Boolean, val muacMm: String?)

internal fun validMeasurementDraft(draft: MeasurementDraft, birth: String, today: Date = Date()): Boolean {
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    val measured = try { format.parse(draft.measurementDate) } catch (_: Exception) { null } ?: return false
    val born = try { format.parse(birth) } catch (_: Exception) { null } ?: return false
    if (format.format(measured) != draft.measurementDate || format.format(born) != birth || measured.before(born) ||
        draft.measurementDate > format.format(today) || draft.position !in setOf("lying", "standing")) return false
    fun validDecimal(value: String): Boolean {
        if (!value.matches(Regex("[0-9]{1,4}(\\.[0-9]{1,2})?"))) return false
        return try { BigDecimal(value) > BigDecimal.ZERO } catch (_: NumberFormatException) { false }
    }
    return validDecimal(draft.weightKg) && validDecimal(draft.lengthHeightCm) &&
        (draft.muacMm == null || validDecimal(draft.muacMm))
}

/** Access depends on the active, account-scoped ChildScope; no background sync. */
class MeasurementRepository(private val api: ChildApi, private val children: ChildRepository,
                            private val databases: AccountDatabaseFactory) {
    private fun checkedChild(child: ChildEntity?, centre: CentreAccess): ChildEntity {
        if (child == null || child.centreServerId != centre.id || child.deletedAt != null)
            throw IOException("Child is unavailable.")
        return child
    }

    suspend fun cached(scope: ChildScope, centre: CentreAccess, childId: String): List<MeasurementEntity> {
        children.checkScope(scope, centre)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        return try {
            checkedChild(db.childDao().findByClientUuid(childId), centre)
            val rows = db.measurementDao().forChild(childId)
            children.checkScope(scope, centre)
            rows
        } finally { db.close() }
    }

    suspend fun save(scope: ChildScope, centre: CentreAccess, childId: String, draft: MeasurementDraft): String {
        children.checkScope(scope, centre, write = true)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        return try {
            val child = checkedChild(db.childDao().findByClientUuid(childId), centre)
            require(child.consentStatus == "recorded" && validMeasurementDraft(draft, child.dateOfBirth))
            val id = UUID.randomUUID().toString()
            children.checkScope(scope, centre, write = true)
            db.measurementDao().insert(MeasurementEntity(id, null, childId, draft.measurementDate, draft.weightKg,
                draft.lengthHeightCm, draft.position, draft.oedema, draft.muacMm, "PENDING", null))
            id
        } finally { db.close() }
    }

    /** The server child must exist first; failed or rejected requests leave pending rows unchanged. */
    suspend fun syncPending(scope: ChildScope, centre: CentreAccess, childId: String): Int {
        children.checkScope(scope, centre, write = true)
        children.verifyCentreAccess(scope, centre)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        return try {
            val child = checkedChild(db.childDao().findByClientUuid(childId), centre)
            if (child.consentStatus != "recorded") throw IOException("Recorded consent is required.")
            val serverChild = child.serverId ?: throw IOException("Sync the child registration first.")
            UUID.fromString(serverChild)
            var count = 0
            for (item in db.measurementDao().pending(childId)) {
                children.checkScope(scope, centre, write = true)
                val body = JSONObject().put("client_uuid", item.clientUuid).put("measurement_date", item.measurementDate)
                    .put("weight_kg", item.weightKg).put("length_height_cm", item.lengthHeightCm)
                    .put("position", item.position).put("oedema", item.oedema).put("muac_mm", item.muacMm ?: JSONObject.NULL)
                val response = api.createMeasurement(serverChild, body.toString().toRequestBody("application/json".toMediaType()), scope.session)
                if (!response.isSuccessful) throw IOException("Measurement upload failed (HTTP ${response.code()}); local data was kept.")
                val result = JSONObject(response.body()?.string() ?: throw IOException("Missing measurement response."))
                val serverId = result.getString("id")
                UUID.fromString(serverId)
                if (result.getString("client_uuid") != item.clientUuid || result.getString("child_id") != serverChild || result.getInt("version") < 1)
                    throw IOException("Measurement response did not match the local record.")
                children.checkScope(scope, centre, write = true)
                count += db.measurementDao().markSynced(item.clientUuid, childId, serverId, result.getInt("version"))
            }
            count
        } finally { db.close() }
    }

    /** Loads authorised server pages without replacing any pending local measurement. */
    suspend fun fetch(scope: ChildScope, centre: CentreAccess, childId: String): Int {
        children.checkScope(scope, centre)
        children.verifyCentreAccess(scope, centre)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        return try {
            val child = checkedChild(db.childDao().findByClientUuid(childId), centre)
            val serverChild = child.serverId ?: throw IOException("Sync the child registration first.")
            UUID.fromString(serverChild)
            var page = 1
            var count = 0
            while (true) {
                children.checkScope(scope, centre)
                val response = api.measurements(serverChild, page, scope.session)
                if (!response.isSuccessful) throw IOException("Measurement retrieval failed (HTTP ${response.code()}).")
                val result = JSONObject(response.body()?.string() ?: throw IOException("Missing measurement page."))
                val rows = result.getJSONArray("results")
                for (index in 0 until rows.length()) {
                    val row = rows.getJSONObject(index)
                    val clientId = row.getString("client_uuid"); val serverId = row.getString("id")
                    UUID.fromString(clientId); UUID.fromString(serverId)
                    if (row.getString("child_id") != serverChild || row.getInt("version") < 1 || row.get("oedema") !is Boolean)
                        throw IOException("Invalid measurement response.")
                    val draft = MeasurementDraft(row.getString("measurement_date"), row.getString("weight_kg"),
                        row.getString("length_height_cm"), row.getString("position"), row.getBoolean("oedema"),
                        if (row.isNull("muac_mm")) null else row.getString("muac_mm"))
                    if (!validMeasurementDraft(draft, child.dateOfBirth)) throw IOException("Invalid measurement response.")
                    val item = MeasurementEntity(clientId, serverId, childId, draft.measurementDate, draft.weightKg,
                        draft.lengthHeightCm, draft.position, draft.oedema, draft.muacMm, "SYNCED", row.getInt("version"))
                    children.checkScope(scope, centre)
                    if (db.measurementDao().insertIfMissing(item) != -1L) count++ else
                        db.measurementDao().refreshSynced(clientId, childId, serverId, item.measurementDate, item.weightKg,
                            item.lengthHeightCm, item.position, item.oedema, item.muacMm, item.serverVersion!!)
                }
                if (result.isNull("next")) break
                if (++page > 10000) throw IOException("Too many measurement pages.")
            }
            count
        } finally { db.close() }
    }
}
