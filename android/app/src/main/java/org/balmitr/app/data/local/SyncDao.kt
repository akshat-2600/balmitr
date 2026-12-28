package org.balmitr.app.data.local

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// The durable outbox is the existing PENDING rows plus ordered care_writes.
// Keep only checkpoints, result codes and timestamps here, never request bodies.
@Entity(tableName = "sync_marks", primaryKeys = ["centre", "stream"])
data class SyncMark(val centre: String, val stream: String, val value: String, val at: Long = System.currentTimeMillis())

val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE sync_marks (centre TEXT NOT NULL, stream TEXT NOT NULL,
            value TEXT NOT NULL, `at` INTEGER NOT NULL, PRIMARY KEY(centre,stream))""")
    }
}

@Dao
interface SyncDao {
    @Upsert suspend fun put(mark: SyncMark)

    @Query("SELECT * FROM sync_marks WHERE centre=:centre AND stream=:stream")
    suspend fun mark(centre: String, stream: String): SyncMark?

    @Query("DELETE FROM sync_marks WHERE centre=:centre AND stream=:stream")
    suspend fun remove(centre: String, stream: String)

    @Query("SELECT * FROM sync_marks WHERE centre=:centre AND stream LIKE 'failed:%'")
    suspend fun failures(centre: String): List<SyncMark>

    @Query("SELECT * FROM sync_marks WHERE centre=:centre AND stream LIKE 'growth:%' ORDER BY `at` LIMIT 20")
    suspend fun growthQueue(centre: String): List<SyncMark>

    @Query("SELECT EXISTS(SELECT 1 FROM sync_marks WHERE centre=:centre AND (stream='risk' OR stream LIKE 'growth:%'))")
    suspend fun hasPendingAssessments(centre: String): Boolean

    @Query("SELECT COUNT(*) FROM children WHERE centreServerId=:centre AND deletedAt IS NULL")
    suspend fun childCount(centre: String): Int

    @Query("""SELECT m.* FROM measurements m JOIN children c ON c.clientUuid=m.childClientUuid
        WHERE c.centreServerId=:centre AND c.deletedAt IS NULL AND c.consentStatus='recorded'
        AND m.syncStatus='PENDING' ORDER BY m.measurementDate, m.clientUuid""")
    suspend fun pendingVisits(centre: String): List<MeasurementEntity>

    @Query("SELECT * FROM children WHERE centreServerId=:centre AND serverId=:serverId AND deletedAt IS NULL AND consentStatus='recorded'")
    suspend fun parent(centre: String, serverId: String): ChildEntity?

    @Query("SELECT * FROM measurements WHERE clientUuid=:id")
    suspend fun visit(id: String): MeasurementEntity?

    @Query("""DELETE FROM measurements WHERE clientUuid=:id AND serverId=:server AND syncStatus='SYNCED'
        AND serverVersion<=:version AND childClientUuid IN (SELECT clientUuid FROM children WHERE centreServerId=:centre)""")
    suspend fun deleteVisit(centre: String, id: String, server: String, version: Int): Int

    @Query("DELETE FROM care_records WHERE kind=:kind AND id=:id AND centreId=:centre AND pending=0 AND version<=:version")
    suspend fun deleteCare(centre: String, kind: String, id: String, version: Int)

    @Query("DELETE FROM care_records WHERE centreId=:centre AND childId=:server AND pending=0")
    suspend fun clearCare(centre: String, server: String)

    @Query("DELETE FROM measurements WHERE childClientUuid=:id AND syncStatus='SYNCED'")
    suspend fun clearVisits(id: String)

    @Query("DELETE FROM risk_assessments WHERE centreId=:centre AND childId=:server")
    suspend fun clearRisk(centre: String, server: String)

    @Query("""UPDATE children SET deletedAt=:stamp, serverVersion=:version, consentStatus='withdrawn'
        WHERE clientUuid=:id AND serverId=:server AND centreServerId=:centre AND syncStatus='SYNCED'
        AND serverVersion<=:version""")
    suspend fun hideChild(centre: String, id: String, server: String, version: Int, stamp: String): Int
}
