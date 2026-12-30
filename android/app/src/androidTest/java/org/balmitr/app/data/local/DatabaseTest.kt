package org.balmitr.app.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseTest {
    private lateinit var db: BalMitrDatabase

    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), BalMitrDatabase::class.java).build()
    }
    @After fun close() = db.close()

    @Test fun pendingAssessmentMarkersStayScopedUntilBothClear() = runBlocking {
        val dao = db.syncDao()
        dao.put(SyncMark("a", "growth:one", "pending"))
        dao.put(SyncMark("a", "risk", "pending"))
        dao.put(SyncMark("a", "last", "ok"))
        assertEquals(false, dao.hasPendingAssessments("b"))
        assertEquals(true, dao.hasPendingAssessments("a"))
        dao.remove("a", "risk")
        assertEquals(true, dao.hasPendingAssessments("a"))
        dao.remove("a", "growth:one")
        assertEquals(false, dao.hasPendingAssessments("a"))
    }

    @Test fun riskCacheRequiresConsentAndMatchingCentre() = runBlocking {
        db.centreDao().insert(CentreEntity("a", "Synthetic centre"))
        db.childDao().insert(child("child-a", "a").copy(serverId = "s", consentStatus = "recorded"))
        db.childDao().insert(child("child-b", "a").copy(serverId = "t", consentStatus = "pending"))
        val row = RiskEntity("a", "s", "Synthetic", "watch", 10, "2026-01-01", "rules",
            "fixture", "steady", "[]", 123L)
        db.riskDao().replace("a", listOf(row, row.copy(childId = "t")))
        assertEquals(listOf(row), db.riskDao().cached("a"))
        assertEquals(emptyList<RiskEntity>(), db.riskDao().cached("b"))
        db.riskDao().replace("a", emptyList())
        assertEquals(emptyList<RiskEntity>(), db.riskDao().cached("a"))
    }

    @Test fun dashboardUsesOneLatestConsentedVisitPerChildInCentre() = runBlocking {
        for (centre in listOf("a", "b")) db.centreDao().insert(CentreEntity(centre, "Synthetic"))
        val dao = db.measurementDao()
        val visit = MeasurementEntity("v1", null, "one", "2026-12-01", "9.10", "75.00",
            "lying", false, null, "PENDING", null)
        for (id in listOf("one", "other", "removed", "pending", "two")) {
            db.childDao().insert(child(id, if (id == "other") "b" else "a").copy(
                consentStatus = if (id == "pending") "pending" else "recorded",
                deletedAt = if (id == "removed") "2026-12-01" else null))
            dao.insert(visit.copy(clientUuid = "v-" + id, childClientUuid = id))
        }
        dao.insert(visit.copy(measurementDate = "2026-12-02"))
        dao.insert(visit.copy(clientUuid = "v2", measurementDate = "2026-12-02"))
        dao.insert(visit.copy(clientUuid = "future", measurementDate = "2027-01-01"))
        assertEquals(listOf("v1", "v-two"), dao.dashboardVisits("a", "2026-12-03").map { it.clientUuid })
        assertEquals(listOf("v-other"), dao.dashboardVisits("b", "2026-12-03").map { it.clientUuid })
    }

    @Test fun emptyCentreHasNoChildren() = runBlocking {
        assertEquals(emptyList<ChildEntity>(), db.childDao().observeByCentre("synthetic-centre").first())
    }

    @Test fun guardianDirectoryRespectsCentreConsentDeletionAndProfile() = runBlocking {
        for (centre in listOf("a", "b")) db.centreDao().insert(CentreEntity(centre, "Synthetic"))
        val dao = db.childDao()
        for (id in listOf("one", "two", "pending", "deleted", "outside")) {
            val row = child(id, if (id == "outside") "b" else "a").copy(
                consentStatus = if (id == "pending") "pending" else "recorded",
                deletedAt = if (id == "deleted") "2026-12-01" else null)
            dao.insertChildAndGuardian(row, GuardianEntity("g-$id", null, "Guardian $id", null, null),
                GuardianChildEntity("g-$id", id, "parent"))
        }
        assertEquals(listOf("one", "two"), dao.directoryGuardians("a").map { it.childId })
        assertEquals(listOf("Guardian two"), dao.directoryGuardians("a", "two").map { it.guardianName })
        assertEquals(emptyList<DirectoryGuardian>(), dao.directoryGuardians("b", "one"))
    }

    @Test fun childAndGuardianAreSavedTogether() = runBlocking {
        db.centreDao().insert(CentreEntity("centre-a", "Synthetic centre"))
        val child = child("child-a", "centre-a")
        val guardian = GuardianEntity("guardian-a", null, "Synthetic guardian", null, null)
        db.childDao().insertChildAndGuardian(child, guardian, GuardianChildEntity("guardian-a", "child-a", "parent"))
        assertEquals(listOf(child), db.childDao().observeByCentre("centre-a").first())
        assertEquals(listOf(guardian), db.childDao().guardiansForChild("child-a"))
    }

    @Test fun guardianFailureRollsBackChildInsert() = runBlocking {
        db.centreDao().insert(CentreEntity("centre-a", "Synthetic centre"))
        val guardian = GuardianEntity("guardian-a", null, "Synthetic guardian", null, null)
        db.childDao().insertGuardian(guardian)
        try {
            db.childDao().insertChildAndGuardian(child("child-a", "centre-a"), guardian, GuardianChildEntity("guardian-a", "child-a", "parent"))
            fail("Expected duplicate guardian insert to fail")
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            // The earlier child insert must roll back with the failed guardian insert.
        }
        assertEquals(emptyList<ChildEntity>(), db.childDao().observeByCentre("centre-a").first())
    }

    @Test fun separateAccountDatabasesDoNotShareChildRecords() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val backend = "https://synthetic-${java.util.UUID.randomUUID()}.test/"
        val factory = AccountDatabaseFactory(context)
        val accountOne = factory.open(backend, "101")
        val accountTwo = factory.open(backend, "102")
        try {
            accountOne.centreDao().insert(CentreEntity("centre-a", "Synthetic centre"))
            accountOne.childDao().insert(child("child-a", "centre-a"))
            assertEquals(1, accountOne.childDao().observeByCentre("centre-a").first().size)
            assertEquals(emptyList<ChildEntity>(), accountTwo.childDao().observeByCentre("centre-a").first())
        } finally {
            accountOne.close()
            accountTwo.close()
            context.deleteDatabase(AccountDatabaseFactory.databaseName(backend, "101"))
            context.deleteDatabase(AccountDatabaseFactory.databaseName(backend, "102"))
        }
    }

    @Test fun serverDeletionOnlyHidesMatchingSyncedChild() = runBlocking {
        db.centreDao().insert(CentreEntity("centre-a", "Synthetic A"))
        db.centreDao().insert(CentreEntity("centre-b", "Synthetic B"))
        val synced = child("synced", "centre-a").copy(syncStatus = "SYNCED", serverId = "server-1", serverVersion = 1)
        val pending = child("pending", "centre-a")
        val other = child("other", "centre-b").copy(syncStatus = "SYNCED", serverId = "server-2", serverVersion = 1)
        db.childDao().insert(synced)
        db.childDao().insert(pending)
        db.childDao().insert(other)
        assertEquals(0, db.childDao().applyServerDeletion("pending", "centre-a", "2025-01-01T00:00:00Z"))
        assertEquals(0, db.childDao().applyServerDeletion("other", "centre-a", "2025-01-01T00:00:00Z"))
        assertEquals(1, db.childDao().applyServerDeletion("synced", "centre-a", "2025-01-01T00:00:00Z"))
        assertEquals(listOf(pending), db.childDao().observeByCentre("centre-a").first())
        assertEquals(listOf(other), db.childDao().observeByCentre("centre-b").first())
        assertEquals(1, db.childDao().updateSynced("synced", "server-1", synced.name, synced.dateOfBirth,
            synced.sex, 2, "pending", ""))
        assertEquals(2, db.childDao().observeByCentre("centre-a").first().size)
    }

    @Test fun migrationPreservesExistingChildData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "migration-test-${java.util.UUID.randomUUID()}.db"
        try {
            val old = context.openOrCreateDatabase(name, android.content.Context.MODE_PRIVATE, null)
            old.execSQL("CREATE TABLE users (serverId TEXT NOT NULL PRIMARY KEY, role TEXT NOT NULL)")
            old.execSQL("CREATE TABLE centres (serverId TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL)")
            old.execSQL("CREATE TABLE children (clientUuid TEXT NOT NULL PRIMARY KEY, serverId TEXT, centreServerId TEXT NOT NULL, name TEXT NOT NULL, dateOfBirth TEXT NOT NULL, sex TEXT NOT NULL, syncStatus TEXT NOT NULL, serverVersion INTEGER, updatedAt TEXT, deletedAt TEXT, FOREIGN KEY(centreServerId) REFERENCES centres(serverId) ON UPDATE NO ACTION ON DELETE RESTRICT)")
            old.execSQL("CREATE INDEX index_children_centreServerId ON children (centreServerId)")
            old.execSQL("CREATE UNIQUE INDEX index_children_serverId ON children (serverId)")
            old.execSQL("INSERT INTO centres (serverId, name) VALUES ('centre-a', 'Synthetic centre')")
            old.execSQL("INSERT INTO children (clientUuid, centreServerId, name, dateOfBirth, sex, syncStatus) VALUES ('child-a', 'centre-a', 'Synthetic child', '2024-01-01', 'F', 'PENDING')")
            old.version = 1
            old.close()
            val migrated = Room.databaseBuilder(context, BalMitrDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9).build()
            try {
                assertEquals(listOf(child("child-a", "centre-a")), migrated.childDao().observeByCentre("centre-a").first())
                assertEquals(emptyList<MeasurementEntity>(), migrated.measurementDao().forChild("child-a"))
                val guardian = GuardianEntity("guardian-a", null, "Synthetic guardian", null, null)
                migrated.childDao().insertGuardian(guardian)
                migrated.childDao().insertGuardianChild(GuardianChildEntity("guardian-a", "child-a", "parent"))
                assertEquals(listOf(guardian), migrated.childDao().guardiansForChild("child-a"))
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun measurementsRemainChildScopedAndPendingUntilAcknowledged() = runBlocking {
        db.centreDao().insert(CentreEntity("centre-a", "Synthetic"))
        db.childDao().insert(child("child-a", "centre-a"))
        db.childDao().insert(child("child-b", "centre-a"))
        val item = MeasurementEntity("measurement-a", null, "child-a", "2025-01-01", "9.10", "75.00", "lying", false, null, "PENDING", null)
        db.measurementDao().insert(item)
        assertEquals(listOf(item), db.measurementDao().pending("child-a"))
        assertEquals(emptyList<MeasurementEntity>(), db.measurementDao().forChild("child-b"))
        assertEquals(0, db.measurementDao().markSynced("measurement-a", "child-b", "server-a", 1))
        assertEquals(1, db.measurementDao().markSynced("measurement-a", "child-a", "server-a", 1))
        assertEquals(emptyList<MeasurementEntity>(), db.measurementDao().pending("child-a"))
        assertEquals("SYNCED", db.measurementDao().forChild("child-a").single().syncStatus)
    }

    @Test fun childSearchPagesByNameAndIdentifierWithinCentre() = runBlocking {
        db.centreDao().insert(CentreEntity("centre-a", "Synthetic A"))
        db.centreDao().insert(CentreEntity("centre-b", "Synthetic B"))
        db.childDao().insert(child("child-a", "centre-a").copy(name = "A Child"))
        db.childDao().insert(child("child-b", "centre-a").copy(name = "B Child"))
        db.childDao().insert(child("child-c", "centre-b").copy(name = "C Child"))
        assertEquals("child-b", db.childDao().searchPage("centre-a", "Child", 1, 1).single().clientUuid)
        assertEquals("child-a", db.childDao().searchPage("centre-a", "child-a", 25, 0).single().clientUuid)
        assertEquals(emptyList<ChildEntity>(), db.childDao().searchPage("centre-a", "child-c", 25, 0))
    }

    private fun child(id: String, centre: String) = ChildEntity(
        clientUuid = id, serverId = null, centreServerId = centre, name = "Synthetic child",
        dateOfBirth = "2024-01-01", sex = "F", syncStatus = "PENDING", serverVersion = null,
        updatedAt = null, deletedAt = null,
    )
}
