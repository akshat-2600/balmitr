package org.balmitr.app.data

import org.balmitr.app.BuildConfig
import org.balmitr.app.data.local.AccountDatabaseFactory
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.local.MeasurementEntity
import org.balmitr.app.data.network.ChildApi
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

/** Access depends on the active, account-scoped ChildScope. */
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
            SyncJobs.publish(db, scope, centre, "pending")
            SyncJobs.request(databases.appContext)
            id
        } finally { db.close() }
    }

    suspend fun syncPending(scope: ChildScope, centre: CentreAccess, childId: String): Int {
        children.checkScope(scope, centre, write = true)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        try {
            val child = checkedChild(db.childDao().findByClientUuid(childId), centre)
            if (child.serverId == null || child.consentStatus != "recorded") throw IOException("Sync registration first")
        } finally { db.close() }
        return children.syncEngine.run(scope, centre, only = "measurement", childId = childId)
    }

    suspend fun fetch(scope: ChildScope, centre: CentreAccess, childId: String): Int =
        children.syncEngine.fetch(scope, centre, childId)
}
