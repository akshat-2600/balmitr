package org.balmitr.app.data

import android.content.Context
import androidx.work.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.balmitr.app.BuildConfig
import org.balmitr.app.data.local.*
import org.balmitr.app.data.network.*
import java.io.IOException
import java.util.concurrent.TimeUnit

data class SyncQueueEntry(val kind: String, val childClientUuid: String, val issue: String?,
    val date: String? = null, val blocked: Boolean = false)

data class SyncProgress(
    val phase: String, val pending: Int, val failed: Int, val lastSync: Long?,
    val issues: Map<Pair<String, String>, String> = emptyMap(),
    val revision: Long = 0L,
    val assessmentsPending: Boolean = false,
    val queue: List<SyncQueueEntry> = emptyList(),
    val generation: Long? = null
)

object SyncJobs {
    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    private val mutable = MutableStateFlow<Map<Pair<String, String>, SyncProgress>>(emptyMap())
    val progress = mutable.asStateFlow()
    internal val lock = Mutex()
    internal data class Access(val owner: String, val generation: Long, val centres: Set<String>)
    private val authorized = MutableStateFlow<Access?>(null)
    internal val access = authorized.asStateFlow()

    internal fun remember(scope: ChildScope) {
        val previous = authorized.value
        if (previous == null || previous.owner != scope.userId || previous.generation != scope.session.generation)
            mutable.value = emptyMap()
        authorized.value = Access(scope.userId, scope.session.generation, scope.centres.map { it.id }.toSet())
    }

    internal fun revoke(scope: ChildScope, centre: CentreAccess) {
        authorized.update { current ->
            if (current != null && current.owner == scope.userId && current.generation == scope.session.generation)
                current.copy(centres = current.centres - centre.id) else current
        }
    }

    internal fun revoked(scope: ChildScope, centre: CentreAccess): Boolean {
        val current = authorized.value ?: return false
        return current.owner == scope.userId && current.generation == scope.session.generation &&
            centre.id !in current.centres
    }

    internal suspend fun publish(db: BalMitrDatabase, scope: ChildScope, centre: CentreAccess, phase: String) {
        val id = centre.id
        val dao = db.syncDao()
        val registrations = db.childDao().pendingByCentre(id)
        val visits = dao.pendingVisits(id)
        val care = db.careDao().queuedStatus(id)
        val failures = dao.failures(id).associate { it.stream to it.value }
        val issues = mutableMapOf<Pair<String, String>, String>()
        val queue = mutableListOf<SyncQueueEntry>()
        fun match(kind: String, key: String, child: String, base: Int = 0, sequence: Long = 0, date: String? = null) {
            val issue = if (failures.isEmpty()) null else failures["failed:" + operationId("$kind:$base", key, sequence)]
            val blocked = (kind to key) in issues
            if (issue != null) issues[kind to key] = issue
            queue.add(SyncQueueEntry(kind, child, issue, date, blocked))
        }
        registrations.forEach { match("child", it.clientUuid, it.clientUuid) }
        visits.forEach { match("measurement", it.clientUuid, it.childClientUuid, date = it.measurementDate) }
        care.forEach { write ->
            val stream = careStreams.entries.firstOrNull { it.value.path == write.kind }
            match(stream?.key ?: "care", write.id, write.childClientUuid, write.baseVersion, write.sequence)
        }
        val pending = queue.count { it.issue == null }
        val last = dao.mark(id, "last")?.at
        val assessmentsPending = dao.hasPendingAssessments(id)
        val key = scope.userId to id
        mutable.update { current ->
            val revision = (current[key]?.revision ?: 0L) + if (phase in setOf("idle", "attention", "retry")) 1L else 0L
            current + (key to SyncProgress(phase, pending, failures.size, last, issues, revision, assessmentsPending,
                if (phase == "denied") emptyList() else queue.toList(), scope.session.generation))
        }
    }

    fun start(context: Context) {
        val periodic = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS)
            .setConstraints(network).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInitialDelay(1, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("balmitr-periodic-sync", ExistingPeriodicWorkPolicy.KEEP, periodic)
        request(context)
    }

    fun request(context: Context) {
        val work = OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(network)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork("balmitr-sync", if (lock.isLocked) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP, work)
    }
}

internal fun needsFullPull(now: Long, previous: Long?): Boolean =
    previous == null || previous <= 0 || previous > now || now - previous >= TimeUnit.DAYS.toMillis(1)

internal class SyncEngine(private val api: ChildApi, private val children: ChildRepository,
                          private val databases: AccountDatabaseFactory) {
    suspend fun fetch(scope: ChildScope, centre: CentreAccess, childId: String? = null): Int =
        SyncJobs.lock.withLock {
            children.verifyCentreAccess(scope, centre)
            val db = databases.open(BuildConfig.BASE_URL, scope.userId)
            try {
                val pull = SyncPull(db, api, scope, centre) { children.checkScope(scope, centre) }
                db.centreDao().insertIfMissing(CentreEntity(centre.id, centre.name))
                val before = db.syncDao().childCount(centre.id)
                pull.pull("child", false)
                if (childId == null) (db.syncDao().childCount(centre.id) - before).coerceAtLeast(0)
                else {
                    val child = db.childDao().findByClientUuid(childId)
                    check(child != null && child.centreServerId == centre.id && child.deletedAt == null &&
                        child.serverId != null && child.consentStatus == "recorded")
                    pull.pull("measurement", false)
                    db.measurementDao().forChild(childId).size
                }
            } finally { db.close() }
        }

    private suspend fun refreshDerived(dao: SyncDao, scope: ChildScope, centre: CentreAccess) {
        val growth = GrowthRepository(api, children, databases)
        for (entry in dao.growthQueue(centre.id)) {
            growth.refreshAssessments(scope, centre, entry.stream.substringAfter(':'))
            dao.remove(centre.id, entry.stream)
        }
        if (dao.mark(centre.id, "risk") != null) {
            val snapshot = RiskRepository(api, children, databases).load(scope, centre)
            if (!snapshot.cached) dao.remove(centre.id, "risk")
        }
    }

    suspend fun run(scope: ChildScope, centre: CentreAccess, only: String? = null, childId: String? = null): Int =
        SyncJobs.lock.withLock {
            fun guard() = children.checkScope(scope, centre, write = only != null)
            guard()
            val db = databases.open(BuildConfig.BASE_URL, scope.userId)
            val dao = db.syncDao()
            try {
                db.centreDao().insertIfMissing(CentreEntity(centre.id, centre.name))
                SyncJobs.publish(db, scope, centre, "running")
                children.verifyCentreAccess(scope, centre)
                val outbox = SyncOutbox(db, api, scope, centre, ::guard)
                val pull = SyncPull(db, api, scope, centre, ::guard)
                val now = System.currentTimeMillis()
                val full = needsFullPull(now, dao.mark(centre.id, "full")?.at)
                val writable = scope.role in setOf("aww", "admin")
                var count = 0
                if (writable && only != "measurement") count += outbox.send(outbox.registrations())
                if (only == null) pull.pull("child", full)
                if (writable && only != "child") count += outbox.send(outbox.visits(childId))
                if (only == null) {
                    if (scope.role == "aww") count += outbox.send(outbox.careWrites())
                    pull.pull("measurement", full)
                    for (kind in careStreams.keys) pull.pull(kind, full)
                    guard()
                    try {
                        refreshDerived(dao, scope, centre)
                        if (!dao.hasPendingAssessments(centre.id)) dao.remove(centre.id, "derived_error")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: CentreAccessRevokedException) {
                        throw e
                    } catch (_: Exception) {
                        // Optional services can be disabled. Keep markers for the next run.
                        dao.put(SyncMark(centre.id, "derived_error", "deferred"))
                    }
                    if (full) dao.put(SyncMark(centre.id, "full", "ok"))
                }
                if (outbox.retry) throw IOException("Retry pending sync operations")
                guard()
                val failed = dao.failures(centre.id).size
                if (only == null && failed == 0 && !dao.hasPendingAssessments(centre.id) &&
                    dao.pendingVisits(centre.id).isEmpty() &&
                    db.childDao().pendingByCentre(centre.id).isEmpty() && db.careDao().queue(centre.id).isEmpty()) {
                    dao.put(SyncMark(centre.id, "last", "ok"))
                    dao.remove(centre.id, "last_error")
                }
                val phase = if (failed == 0) "idle" else "attention"
                dao.put(SyncMark(centre.id, "log:" + (now / 60000 % 24), "$phase:$count:$failed"))
                SyncJobs.publish(db, scope, centre, phase)
                if (only != null && failed > 0) throw CareConflict()
                count
            } catch (e: CancellationException) {
                withContext(kotlinx.coroutines.NonCancellable) {
                    SyncJobs.publish(db, scope, centre, "retry")
                }
                throw e
            } catch (e: Exception) {
                val phase = when (e) {
                    is CentreAccessRevokedException -> {
                        children.invalidateOfflineAccess(scope)
                        "denied"
                    }
                    is CareConflict -> "attention"
                    else -> "retry"
                }
                dao.put(SyncMark(centre.id, "last_error", phase))
                SyncJobs.publish(db, scope, centre, phase)
                throw e
            } finally {
                db.close()
            }
        }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val session = SessionManager.get(applicationContext)
        if (!session.hasSession()) return@withContext Result.success()
        try {
            val api = NetworkModule.childApi(NetworkModule.retrofit(NetworkModule.client(applicationContext)))
            val databases = AccountDatabaseFactory(applicationContext)
            val children = ChildRepository(api, session, databases)
            // Never trust an account ID from persisted job input. Resolve it again after process death.
            val scope = children.authorize()
            val engine = SyncEngine(api, children, databases)
            var retry = false
            for (centre in scope.centres) {
                if (!session.isCurrent(scope.session)) break
                try {
                    engine.run(scope, centre)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: CentreAccessRevokedException) {
                    SyncJobs.revoke(scope, centre)
                    continue
                } catch (_: Exception) {
                    retry = true
                }
            }
            when {
                !retry -> Result.success()
                runAttemptCount < 6 -> Result.retry()
                else -> Result.failure()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (session.hasSession() && runAttemptCount < 6) Result.retry() else Result.failure()
        }
    }
}
