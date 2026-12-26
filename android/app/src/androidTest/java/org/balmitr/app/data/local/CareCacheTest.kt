package org.balmitr.app.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.balmitr.app.data.CareKind
import org.balmitr.app.data.matchesRetry
import org.balmitr.app.data.validateCare
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CareCacheTest {
    private lateinit var db: BalMitrDatabase
    private val task = CareEntity("follow-up-tasks", "id", "child", "a", 1, "{}", "2026-12-27", true)
    private val create = CareWrite(kind = task.kind, id = task.id, baseVersion = 0, body = "{}")

    @Before fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), BalMitrDatabase::class.java).build()
        db.centreDao().insert(CentreEntity("a", "Synthetic"))
        db.childDao().insert(ChildEntity("local", "child", "a", "Test", "2025-01-01", "F",
            "synced", 1, null, null, "recorded"))
    }

    @After fun close() = db.close()

    @Test fun retryRequiresMatchingVersionAndFields() {
        val edit = JSONObject().put("version", 1).put("status", "referred")
        val response = JSONObject().put("version", 2).put("status", "referred")
        assertTrue(matchesRetry(edit, response, 1))
        assertFalse(matchesRetry(edit, response.put("version", 3), 1))
        assertFalse(matchesRetry(edit, response.put("version", 2).put("status", "created"), 1))
    }

    @Test fun offlineCreateAndUpdatePreserveOrder() = runBlocking {
        val dao = db.careDao()
        dao.save(task, create)
        val done = task.copy(version = 2, dueOn = null)
        dao.save(done, create.copy(baseVersion = 1))
        val writes = dao.queue("a")
        assertEquals(listOf(0, 1), writes.map { it.baseVersion })
        dao.acknowledge(writes.first(), task.copy(pending = false))
        assertEquals(done, dao.records("a").single())
        dao.acknowledge(writes.last(), done.copy(pending = false))
        assertTrue(dao.queue("a").isEmpty())
        assertFalse(dao.due("a", "2027-01-01"))
    }

    @Test fun consentAndCentreLimitRemindersAndWrites() = runBlocking {
        val dao = db.careDao()
        dao.save(task, create)
        assertFalse(dao.due("a", "2026-12-26"))
        assertTrue(dao.due("a", "2026-12-27"))
        assertFalse(dao.due("b", "2026-12-28"))
        assertTrue(dao.queue("b").isEmpty())
        db.openHelper.writableDatabase.execSQL("UPDATE children SET consentStatus='withdrawn'")
        assertFalse(dao.due("a", "2026-12-28"))
        assertTrue(dao.queue("a").isEmpty())
        assertTrue(dao.records("a").isEmpty())
    }

    @Test fun refreshPreservesPendingAndRemovesMissingSyncedRows() = runBlocking {
        val dao = db.careDao()
        dao.save(task, create)
        dao.replace("a", task.kind, listOf(task.copy(pending = false), task.copy(id = "b", pending = false)))
        assertEquals(2, dao.records("a").size)
        dao.replace("a", task.kind, emptyList())
        assertEquals(listOf(task), dao.records("a"))
        assertTrue(runCatching { dao.save(task, create) }.isFailure)
        assertEquals(1, dao.queue("a").size)
    }

    @Test fun validatesOfflineDatesAndReferralTransitions() {
        val birth = "2025-01-01"
        val today = "2026-12-27"
        val previous = JSONObject().put("status", "created")
        validateCare(CareKind.REFERRAL, mapOf("status" to "referred"), birth, today, previous)
        assertTrue(runCatching {
            validateCare(CareKind.REFERRAL, mapOf("status" to "closed"), birth, today, previous)
        }.isFailure)
        assertTrue(runCatching {
            validateCare(CareKind.INTERVENTION, mapOf("occurred_on" to "2026-02-30",
                "description" to "Synthetic"), birth, today)
        }.isFailure)
    }
}
