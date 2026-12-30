package org.balmitr.app.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.balmitr.app.data.local.*
import org.balmitr.app.data.network.ChildApi
import org.balmitr.app.data.network.SessionSnapshot
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Response
import java.io.IOException
import java.lang.reflect.Proxy
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SyncEngineTest {
    private fun uuid() = UUID.randomUUID().toString()
    private val centre = CentreAccess(uuid(), "Synthetic centre")
    private val scope = ChildScope("1", "aww", listOf(centre), SessionSnapshot("synthetic", 1L))
    private val child = ChildEntity(uuid(), uuid(), centre.id, "Synthetic", "2020-01-01", "F",
        "SYNCED", 1, null, null, "recorded", "fixture")
    private lateinit var db: BalMitrDatabase
    private val replies = ArrayDeque<JSONObject>()
    private val unusedApi = Proxy.newProxyInstance(ChildApi::class.java.classLoader, arrayOf(ChildApi::class.java)) { _, method, _ ->
        error("Unexpected API call: ${method.name}")
    } as ChildApi

    // Throw from Kotlin directly so a Java proxy cannot wrap the simulated transport failure.
    private val api = object : ChildApi by unusedApi {
        private fun nextReply(): Response<ResponseBody> {
            if (replies.isEmpty()) throw IOException("Synthetic interruption")
            return Response.success(replies.removeFirst().toString().toResponseBody())
        }

        override suspend fun syncPush(body: RequestBody, session: SessionSnapshot) = nextReply()

        override suspend fun syncPull(centre: String, kind: String, since: String?, cursor: String?,
                                      session: SessionSnapshot) = nextReply()
    }

    @Before fun open() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), BalMitrDatabase::class.java).build()
        db.centreDao().insert(CentreEntity(centre.id, centre.name))
        db.childDao().insert(child)
    }

    @After fun close() = db.close()

    private fun outbox() = SyncOutbox(db, api, scope, centre) {}
    private fun pull() = SyncPull(db, api, scope, centre) {}
    private fun visit() = MeasurementEntity(uuid(), null, child.clientUuid, "2021-01-01",
        "10", "75", "lying", false, null, "PENDING", null)

    private fun reply(item: Upload, status: String, server: String = uuid()) {
        val result = JSONObject().put("index", 0).put("status", status).put("server_id", server)
            .put("operation_id", item.operation).put("entity_client_uuid", item.id).put("version", 1)
        replies.add(JSONObject().put("results", JSONArray().put(result)))
    }

    private fun tombstone(id: String, server: String, version: Int) = JSONObject()
        .put("entity_client_uuid", id).put("server_id", server).put("version", version)
        .put("purge", true).put("payload", JSONObject.NULL).put("updated_at", "2026-01-01T00:00:00Z")

    @Test fun interruptedVisitReusesOperationAndPersistsAcknowledgement() = runBlocking {
        val row = visit()
        db.measurementDao().insert(row)
        val first = outbox().visits().single()
        try {
            outbox().send(listOf(first))
            fail("Expected transport failure")
        } catch (_: IOException) { }
        val retry = outbox().visits().single()
        assertEquals(first.operation, retry.operation)
        assertEquals(child.serverId, retry.envelope().getString("child_id"))
        reply(retry, "accepted")
        assertEquals(1, outbox().send(listOf(retry)))
        assertTrue(outbox().visits().isEmpty())
        assertEquals("SYNCED", db.syncDao().visit(row.clientUuid)?.syncStatus)
        assertEquals(1, db.syncDao().growthQueue(centre.id).size)
    }

    @Test fun conflictPreservesBothQueuedCareEdits() = runBlocking {
        val kind = CareKind.REFERRAL.path
        val id = uuid()
        val row = CareEntity(kind, id, requireNotNull(child.serverId), centre.id, 1, "{}", null, true)
        db.careDao().save(row, CareWrite(kind = kind, id = id, baseVersion = 0, body = "{}"))
        db.careDao().save(row.copy(version = 2), CareWrite(kind = kind, id = id, baseVersion = 1, body = "{}"))
        val items = outbox().careWrites()
        assertNotEquals(items.first().operation, items.last().operation)
        reply(items.first(), "conflict")
        assertEquals(0, outbox().send(items))
        assertEquals(0, outbox().send(outbox().careWrites()))
        assertEquals(2, db.careDao().queue(centre.id).size)
        assertEquals("conflict", db.syncDao().failures(centre.id).single().value)
        assertTrue(db.careDao().queuedStatus(uuid()).isEmpty())
        SyncJobs.publish(db, scope, centre, "attention")
        val snapshot = requireNotNull(SyncJobs.progress.value[scope.userId to centre.id])
        assertEquals(1, snapshot.pending)
        assertEquals(1, snapshot.failed)
        assertEquals(2, snapshot.queue.size)
        assertEquals("conflict", snapshot.queue.first().issue)
        assertTrue(snapshot.queue.last().blocked)
        assertNull(snapshot.queue.last().issue)
    }

    @Test fun queueOnlyIncludesTheSelectedCentreAndHidesDeniedRows() = runBlocking {
        db.measurementDao().insert(visit())
        SyncJobs.publish(db, scope, centre, "pending")
        val key = scope.userId to centre.id
        val snapshot = requireNotNull(SyncJobs.progress.value[key])
        assertEquals("measurement", snapshot.queue.single().kind)
        assertEquals(child.clientUuid, snapshot.queue.single().childClientUuid)
        assertTrue(db.syncDao().pendingVisits(uuid()).isEmpty())
        SyncJobs.publish(db, scope, centre, "denied")
        assertTrue(requireNotNull(SyncJobs.progress.value[key]).queue.isEmpty())
    }

    @Test fun deletionProtectsPendingAndNewerVisits() = runBlocking {
        val pending = visit()
        val server = uuid()
        val synced = visit().copy(serverId = server, syncStatus = "SYNCED", serverVersion = 3)
        db.measurementDao().insert(pending)
        db.measurementDao().insert(synced)
        pull().apply("measurement", tombstone(pending.clientUuid, uuid(), 5))
        pull().apply("measurement", tombstone(synced.clientUuid, server, 2))
        assertEquals(2, db.measurementDao().forChild(child.clientUuid).size)
        pull().apply("measurement", tombstone(synced.clientUuid, server, 4))
        assertEquals(listOf(pending), db.measurementDao().forChild(child.clientUuid))
    }

    @Test fun incompletePageDoesNotAdvanceWatermark() = runBlocking {
        val stamp = "2026-01-01T00:00:00Z"
        db.syncDao().put(SyncMark(centre.id, "since:child", stamp))
        replies.add(JSONObject().put("changes", JSONArray()).put("next_cursor", "page-two"))
        try {
            pull().pull("child", false)
            fail("Expected second page interruption")
        } catch (_: IOException) { }
        assertEquals(stamp, db.syncDao().mark(centre.id, "since:child")?.value)
        val next = "2026-01-02T00:00:00Z"
        replies.add(JSONObject().put("changes", JSONArray()).put("next_cursor", JSONObject.NULL).put("watermark", next))
        pull().pull("child", false)
        assertEquals(next, db.syncDao().mark(centre.id, "since:child")?.value)
    }

    @Test fun withdrawalStopsDependentUploadsWithoutLosingDrafts() = runBlocking {
        val row = visit()
        db.measurementDao().insert(row)
        pull().apply("child", tombstone(child.clientUuid, requireNotNull(child.serverId), 2))
        assertTrue(outbox().visits().isEmpty())
        assertEquals(row, db.syncDao().visit(row.clientUuid))
        assertNull(db.syncDao().parent(centre.id, requireNotNull(child.serverId)))
    }
}
