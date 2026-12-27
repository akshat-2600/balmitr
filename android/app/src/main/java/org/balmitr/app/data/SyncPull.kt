package org.balmitr.app.data

import androidx.room.withTransaction
import org.balmitr.app.data.local.*
import org.balmitr.app.data.network.ChildApi
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

internal class SyncPull(
    private val db: BalMitrDatabase, private val api: ChildApi, private val scope: ChildScope,
    private val centre: CentreAccess, private val guard: () -> Unit
) {
    private val sync = db.syncDao()
    private val children = db.childDao()
    private val visits = db.measurementDao()

    suspend fun pull(kind: String, full: Boolean) {
        val stream = "since:$kind"
        val since = if (full) null else sync.mark(centre.id, stream)?.value
        var cursor: String? = null
        var pages = 0
        do {
            guard()
            val response = api.syncPull(centre.id, kind, if (cursor == null) since else null, cursor, scope.session).syncJson()
            val next = if (response.isNull("next_cursor")) null else response.getString("next_cursor")
            check(next == null || (next.isNotBlank() && next != cursor))
            check(++pages <= 10000)
            val changes = response.getJSONArray("changes")
            db.withTransaction {
                guard()
                repeat(changes.length()) { apply(kind, changes.getJSONObject(it)) }
                if (next == null) {
                    val stamp = response.getString("watermark")
                    check(stamp.isNotBlank() && !response.isNull("watermark"))
                    sync.put(SyncMark(centre.id, stream, stamp))
                }
                guard()
            }
            cursor = next
        } while (cursor != null)
    }

    internal suspend fun apply(kind: String, change: JSONObject) {
        val id = UUID.fromString(change.getString("entity_client_uuid")).toString()
        val server = UUID.fromString(change.getString("server_id")).toString()
        val version = change.getInt("version")
        require(version > 0 && change.get("purge") is Boolean)
        if (change.getBoolean("purge")) {
            require(change.isNull("payload"))
            when (kind) {
                "child" -> {
                    if (sync.hideChild(centre.id, id, server, version, change.getString("updated_at")) == 1) {
                        sync.clearCare(centre.id, server)
                        sync.clearVisits(id)
                        sync.clearRisk(centre.id, server)
                        sync.remove(centre.id, "growth:$id")
                        db.growthDao().deleteAssessments(id)
                        children.updateGuardian(id, "", "", "")
                    }
                }
                "measurement" -> {
                    val visit = sync.visit(id) ?: return
                    if (sync.deleteVisit(centre.id, id, server, version) == 1) {
                        children.findByClientUuid(visit.childClientUuid)?.serverId?.let { sync.clearRisk(centre.id, it) }
                    }
                }
                else -> {
                    require(id == server)
                    sync.deleteCare(centre.id, careStreams.getValue(kind).path, id, version)
                }
            }
            return
        }
        val data = change.getJSONObject("payload")
        require(data.getString("id") == server && data.getInt("version") == version)
        if (kind == "child" || kind == "measurement") require(data.getString("client_uuid") == id)
        if (kind == "child") {
            require(data.getString("centre_id") == centre.id && data.getJSONObject("consent").getString("status") == "recorded")
            val old = children.findByClientUuid(id)
            if (old != null) {
                require(old.centreServerId == centre.id)
                if (old.syncStatus != "SYNCED" || (old.serverVersion ?: 0) > version) return
                require(old.serverId == server)
            }
            if (old == null || old.deletedAt != null || old.consentStatus != "recorded") {
                for (dependent in careStreams.keys + "measurement") sync.remove(centre.id, "since:$dependent")
            }
            val guardian = data.optJSONObject("guardian") ?: JSONObject()
            val guardianId = UUID.randomUUID().toString()
            val contact = GuardianEntity(guardianId, null, guardian.optString("name"),
                guardian.optString("contact"), guardian.optString("locality"))
            val relation = guardian.optString("relationship")
            val row = ChildEntity(id, server, centre.id, data.getString("name"), data.getString("date_of_birth"),
                data.getString("sex"), "SYNCED", version, change.getString("updated_at"), null,
                "recorded", data.getJSONObject("consent").optString("notice_version"))
            if (old == null) children.insertChildAndGuardian(row, contact, GuardianChildEntity(guardianId, id, relation))
            else children.refreshSynced(row, contact, relation)
            return
        }
        val parent = sync.parent(centre.id, data.getString("child_id"))
            ?: throw IOException("Parent must be refreshed before its dependent records")
        if (kind == "measurement") {
            require(data.get("oedema") is Boolean)
            val draft = MeasurementDraft(data.getString("measurement_date"), data.getString("weight_kg"),
                data.getString("length_height_cm"), data.getString("position"), data.getBoolean("oedema"),
                if (data.isNull("muac_mm")) null else data.getString("muac_mm"))
            require(validMeasurementDraft(draft, parent.dateOfBirth))
            val old = sync.visit(id)
            if (old != null) {
                require(old.childClientUuid == parent.clientUuid)
                if (old.syncStatus != "SYNCED" || (old.serverVersion ?: 0) >= version) return
                require(old.serverId == server)
            }
            val row = MeasurementEntity(id, server, parent.clientUuid, draft.measurementDate, draft.weightKg,
                draft.lengthHeightCm, draft.position, draft.oedema, draft.muacMm, "SYNCED", version)
            if (old == null) visits.insert(row)
            else visits.refreshSynced(id, parent.clientUuid, server, row.measurementDate, row.weightKg,
                row.lengthHeightCm, row.position, row.oedema, row.muacMm, version)
            sync.clearRisk(centre.id, data.getString("child_id"))
            if (!data.isNull("assessment")) {
                sync.put(SyncMark(centre.id, "growth:" + parent.clientUuid, "pending"))
                sync.put(SyncMark(centre.id, "risk", "pending"))
            }
        } else {
            require(id == server)
            val row = careRow(careStreams.getValue(kind), centre.id, data, false)
            val old = db.careDao().find(row.kind, id)
            if (old != null) {
                require(old.centreId == centre.id && old.childId == row.childId)
                if (old.pending || old.version > version) return
            }
            db.careDao().put(row)
        }
    }
}
