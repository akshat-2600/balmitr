package org.balmitr.app.data

import kotlinx.coroutines.flow.first
import org.balmitr.app.BuildConfig
import org.balmitr.app.data.local.AccountDatabaseFactory
import org.balmitr.app.data.local.CentreEntity
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.local.GuardianChildEntity
import org.balmitr.app.data.local.GuardianEntity
import org.balmitr.app.data.network.ChildApi
import org.balmitr.app.data.network.SessionManager
import org.balmitr.app.data.network.SessionSnapshot
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

internal class ProfileOffline(cause: IOException) : IOException(cause)
data class CentreAccess(val id: String, val name: String)
data class ChildScope internal constructor(val userId: String, val role: String,
                                           val centres: List<CentreAccess>, internal val session: SessionSnapshot)
data class ChildDraft(val name: String, val birthDate: String, val sex: String,
                      val guardian: String, val locality: String, val noticeVersion: String)
class CentreAccessRevokedException : IOException("Centre access is no longer available.")

/** Child data is only opened after a fresh server profile and centre check. */
class ChildRepository(private val api: ChildApi, private val session: SessionManager,
                      private val databases: AccountDatabaseFactory) {
    suspend fun authorize(): ChildScope {
        val snapshot = session.snapshot() ?: throw IOException("Sign in again.")
        val profileResponse = try {
            api.currentUser(snapshot)
        } catch (error: IOException) {
            if (!session.isCurrent(snapshot)) throw error
            throw ProfileOffline(error)
        }
        if (!profileResponse.isSuccessful) throw IOException("Could not verify the account.")
        val profile = JSONObject(profileResponse.body()?.string() ?: throw IOException("Missing account."))
        val userId = profile.getString("id")
        val role = profile.getString("role")
        if (role == "caregiver" && !profile.optBoolean("is_superuser")) {
            check(session.isCurrent(snapshot))
            return ChildScope(userId, role, emptyList(), snapshot).also(SyncJobs::remember)
        }
        if (role !in setOf("aww", "supervisor", "admin") && !profile.optBoolean("is_superuser")) {
            if (session.isCurrent(snapshot)) SyncJobs.remember(ChildScope(userId, role, emptyList(), snapshot))
            throw IOException("This account has no child access.")
        }
        val response = api.centres(snapshot)
        if (!response.isSuccessful) throw IOException("Could not verify centre access.")
        val array = JSONArray(response.body()?.string() ?: throw IOException("Missing centres."))
        val centres = (0 until array.length()).map {
            val item = array.getJSONObject(it)
            CentreAccess(item.getString("id"), item.getString("name"))
        }
        if (!session.isCurrent(snapshot)) throw IOException("Session changed.")
        return ChildScope(userId, if (profile.optBoolean("is_superuser")) "admin" else role, centres, snapshot)
            .also(SyncJobs::remember)
    }

    internal fun checkScope(scope: ChildScope, centre: CentreAccess, write: Boolean = false) {
        if (SyncJobs.revoked(scope, centre)) throw CentreAccessRevokedException()
        if (!session.isCurrent(scope.session) || centre !in scope.centres ||
            (write && scope.role !in setOf("aww", "admin"))) throw IOException("Centre access is unavailable.")
    }

    internal suspend fun verifyCentreAccess(scope: ChildScope, centre: CentreAccess) {
        checkScope(scope, centre)
        val response = api.centres(scope.session)
        if (response.code() == 401 || response.code() == 403) throw CentreAccessRevokedException()
        if (!response.isSuccessful) throw IOException("Could not refresh centre access.")
        val centres = JSONArray(response.body()?.string() ?: throw IOException("Missing centres."))
        checkScope(scope, centre)
        if ((0 until centres.length()).none { centres.getJSONObject(it).getString("id") == centre.id })
            throw CentreAccessRevokedException()
    }

    suspend fun cachedPage(scope: ChildScope, centre: CentreAccess, query: String, page: Int, pageSize: Int = 25): List<ChildEntity> {
        checkScope(scope, centre)
        require(page >= 1 && pageSize in 1..100 && query.length <= 200)
        val offset = (page.toLong() - 1) * pageSize
        require(offset <= Int.MAX_VALUE)
        val escaped = query.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        return try {
            val rows = db.childDao().searchPage(centre.id, escaped, pageSize, offset.toInt())
            checkScope(scope, centre)
            rows
        } finally { db.close() }
    }

    suspend fun cached(scope: ChildScope, centre: CentreAccess): List<ChildEntity> {
        checkScope(scope, centre)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        return try {
            val result = db.childDao().observeByCentre(centre.id).first()
            checkScope(scope, centre)
            result
        } finally { db.close() }
    }

    suspend fun save(scope: ChildScope, centre: CentreAccess, draft: ChildDraft) {
        checkScope(scope, centre, write = true)
        require(draft.name.isNotBlank() && draft.name.length <= 200 && draft.guardian.isNotBlank() &&
            draft.guardian.length <= 200 && draft.locality.length <= 200 && draft.sex in setOf("M", "F") &&
            draft.noticeVersion.isNotBlank() && draft.noticeVersion.length <= 64)
        val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply { isLenient = false }
        val parsed = date.parse(draft.birthDate) ?: throw IllegalArgumentException("Invalid birth date")
        require(date.format(parsed) == draft.birthDate && !parsed.after(java.util.Date()))
        val cutoff = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.YEAR, -6)
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.time
        require(!parsed.before(cutoff))
        val childId = UUID.randomUUID().toString()
        val guardianId = UUID.randomUUID().toString()
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        try {
            db.centreDao().insertIfMissing(CentreEntity(centre.id, centre.name))
            checkScope(scope, centre, write = true)
            db.childDao().insertChildAndGuardian(
                ChildEntity(childId, null, centre.id, draft.name.trim(), draft.birthDate, draft.sex,
                    "PENDING", null, null, null, "recorded", draft.noticeVersion.trim()),
                GuardianEntity(guardianId, null, draft.guardian.trim(), "", draft.locality.trim()),
                GuardianChildEntity(guardianId, childId, ""))
            SyncJobs.publish(db, scope, centre, "pending")
            SyncJobs.request(databases.appContext)
        } finally { db.close() }
    }

    internal val syncEngine: SyncEngine by lazy { SyncEngine(api, this, databases) }

    suspend fun syncPending(scope: ChildScope, centre: CentreAccess): Int =
        syncEngine.run(scope, centre, only = "child")

    suspend fun fetchRemote(scope: ChildScope, centre: CentreAccess): Int =
        syncEngine.fetch(scope, centre)
}
