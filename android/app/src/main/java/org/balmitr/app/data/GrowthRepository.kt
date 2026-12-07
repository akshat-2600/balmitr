package org.balmitr.app.data

import org.balmitr.app.BuildConfig
import org.balmitr.app.data.local.AccountDatabaseFactory
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.local.GrowthAssessmentEntity
import org.balmitr.app.data.local.GrowthCurveEntity
import org.balmitr.app.data.network.ChildApi
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

/** Account-scoped cache. Network refresh requires a current server centre check. */
class GrowthRepository(private val api: ChildApi, private val children: ChildRepository,
                       private val databases: AccountDatabaseFactory) {
    private fun checked(child: ChildEntity?, centre: CentreAccess): ChildEntity {
        if (child == null || child.deletedAt != null || child.centreServerId != centre.id) throw IOException("Child is unavailable.")
        return child
    }

    suspend fun cachedAssessments(scope: ChildScope, centre: CentreAccess, childId: String): List<GrowthAssessmentEntity> {
        children.checkScope(scope, centre)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        return try {
            checked(db.childDao().findByClientUuid(childId), centre)
            val rows = db.growthDao().currentAssessments(childId)
            children.checkScope(scope, centre)
            rows
        } finally { db.close() }
    }

    suspend fun refreshAssessments(scope: ChildScope, centre: CentreAccess, childId: String): Int {
        children.checkScope(scope, centre)
        children.verifyCentreAccess(scope, centre)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        return try {
            val child = checked(db.childDao().findByClientUuid(childId), centre)
            val serverId = child.serverId ?: throw IOException("Sync child first.")
            UUID.fromString(serverId)
            val profileResponse = api.child(serverId, scope.session)
            if (!profileResponse.isSuccessful) throw IOException("Child verification failed.")
            val profile = JSONObject(profileResponse.body()?.string() ?: throw IOException("Missing child profile."))
            if (profile.getString("id") != serverId || profile.getString("client_uuid") != childId ||
                profile.getString("centre_id") != centre.id || profile.getString("date_of_birth") != child.dateOfBirth ||
                profile.getString("sex") != child.sex) throw IOException("Refresh the child record first.")
            val items = mutableListOf<GrowthAssessmentEntity>()
            val seen = mutableSetOf<Long>()
            var page = 1
            var expectedCount: Int? = null
            var received = 0
            while (true) {
                children.checkScope(scope, centre)
                val response = api.assessments(serverId, page, scope.session)
                if (!response.isSuccessful) throw IOException("Assessment retrieval failed (HTTP ${response.code()}).")
                val body = JSONObject(response.body()?.string() ?: throw IOException("Missing assessment page."))
                val count = body.getInt("count")
                if (count !in 0..25000 || (expectedCount != null && expectedCount != count))
                    throw IOException("Assessment history changed during refresh.")
                expectedCount = count
                val results = body.getJSONArray("results")
                for (i in 0 until results.length()) {
                    val row = results.getJSONObject(i)
                    val id = row.getLong("id")
                    if (id <= 0 || !seen.add(id)) throw IOException("Invalid assessment history.")
                    received++
                    if (row.get("is_current") !is Boolean) throw IOException("Invalid assessment status.")
                    if (!row.getBoolean("is_current")) continue
                    val measurement = row.getString("measurement_id")
                    UUID.fromString(measurement)
                    val version = row.getInt("measurement_version")
                    val engine = row.getString("engine_version"); val reference = row.getString("reference_version")
                    val review = row.getString("review_status"); val result = row.getJSONObject("result")
                    if (version < 1 || engine.isBlank() || reference.isBlank() ||
                        review != "clinical_review_pending" || result.opt("ok") != true ||
                        result.optString("engine_version") != engine || result.optString("reference_version") != reference ||
                        result.optJSONObject("indicators") == null || row.getString("assessed_at").isBlank())
                        throw IOException("Invalid assessment response.")
                    items.add(GrowthAssessmentEntity(id, childId, measurement, version, child.dateOfBirth, child.sex,
                        row.getString("measurement_date"), engine, reference, row.getString("assessed_at"), review,
                        result.toString(), System.currentTimeMillis()))
                }
                if (body.isNull("next")) break
                if (++page > 1000) throw IOException("Too many assessment pages.")
            }
            if (received != expectedCount) throw IOException("Incomplete assessment history.")
            children.checkScope(scope, centre)
            val current = checked(db.childDao().findByClientUuid(childId), centre)
            if (current.serverId != serverId || current.dateOfBirth != child.dateOfBirth || current.sex != child.sex)
                throw IOException("Child changed during refresh.")
            db.growthDao().replaceAssessments(childId, items)
            items.size
        } finally { db.close() }
    }

    suspend fun cachedCurve(scope: ChildScope, centre: CentreAccess, indicator: String, sex: String): GrowthCurveEntity? {
        require(indicator in setOf("wfa", "lhfa", "wfl", "wfh") && sex in setOf("M", "F"))
        children.checkScope(scope, centre)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        return try {
            val curve = db.growthDao().curve("who2006", indicator, sex)
            children.checkScope(scope, centre)
            curve
        } finally { db.close() }
    }

    suspend fun refreshCurve(scope: ChildScope, centre: CentreAccess, indicator: String, sex: String): Int {
        require(indicator in setOf("wfa", "lhfa", "wfl", "wfh") && sex in setOf("M", "F"))
        children.checkScope(scope, centre)
        children.verifyCentreAccess(scope, centre)
        var page = 1
        var first: JSONObject? = null
        val points = JSONArray()
        var lastX = Double.NEGATIVE_INFINITY
        while (true) {
            children.checkScope(scope, centre)
            val response = api.curves(indicator, sex, page, scope.session)
            if (!response.isSuccessful) throw IOException("Curve retrieval failed (HTTP ${response.code()}).")
            val body = JSONObject(response.body()?.string() ?: throw IOException("Missing curve page."))
            val expectedX = if (indicator in setOf("wfl", "wfh")) "cm" else "days"
            val expectedY = if (indicator == "lhfa") "cm" else "kg"
            if (body.getString("source") != "who2006" || body.getString("indicator") != indicator || body.getString("sex") != sex ||
                body.getInt("page") != page || body.getInt("page_size") != 100 || body.getInt("total") !in 1..2000 ||
                body.getString("x_unit") != expectedX || body.getString("y_unit") != expectedY ||
                body.getString("verification_status") != "independent_review_pending" ||
                !body.getString("table_sha256").matches(Regex("[0-9a-f]{64}")) ||
                body.getString("engine_version").isBlank() || body.getString("reference_version").isBlank())
                throw IOException("Invalid curve metadata.")
            if (first == null) first = body else for (key in listOf("total", "table_sha256", "engine_version", "reference_version", "verification_status")) {
                if (body.get(key) != first.get(key)) throw IOException("Curve data changed during refresh.")
            }
            val pagePoints = body.getJSONArray("points")
            if (pagePoints.length() == 0 || pagePoints.length() > 100) throw IOException("Invalid curve page.")
            for (i in 0 until pagePoints.length()) {
                val point = pagePoints.getJSONObject(i)
                if (point.get("x") !is Number) throw IOException("Invalid curve point.")
                val x = point.getDouble("x")
                if (!x.isFinite() || x <= lastX) throw IOException("Invalid curve order.")
                val sd = point.getJSONObject("sd")
                for (z in -3..3) {
                    if (sd.get(z.toString()) !is Number) throw IOException("Invalid curve value.")
                    val value = sd.getDouble(z.toString())
                    if (!value.isFinite() || value <= 0) throw IOException("Invalid curve value.")
                }
                lastX = x; points.put(point)
            }
            if (body.isNull("next_page")) break
            if (body.getInt("next_page") != page + 1 || ++page > 20) throw IOException("Invalid curve pagination.")
        }
        val metadata = first ?: throw IOException("Missing curve data.")
        if (points.length() != metadata.getInt("total")) throw IOException("Incomplete curve data.")
        children.checkScope(scope, centre)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        try {
            children.checkScope(scope, centre)
            db.growthDao().putCurve(GrowthCurveEntity("who2006", indicator, sex, metadata.getString("reference_version"),
                metadata.getString("engine_version"), metadata.getString("table_sha256"), metadata.getString("verification_status"),
                metadata.getString("x_unit"), metadata.getString("y_unit"), points.toString(), System.currentTimeMillis()))
        } finally { db.close() }
        return points.length()
    }
}
