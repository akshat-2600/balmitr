package org.balmitr.app.data.local

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// All four resources have a server UUID, child, centre and optimistic version.
@Entity(tableName = "care_records", primaryKeys = ["kind", "id"])
data class CareEntity(
    val kind: String, val id: String, val childId: String, val centreId: String,
    val version: Int, val fields: String, val dueOn: String?, val pending: Boolean
)

@Entity(tableName = "care_writes")
data class CareWrite(
    @PrimaryKey(autoGenerate = true) val sequence: Long = 0,
    val kind: String, val id: String, val baseVersion: Int, val body: String
)

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE care_records (kind TEXT NOT NULL, id TEXT NOT NULL,
            childId TEXT NOT NULL, centreId TEXT NOT NULL, version INTEGER NOT NULL,
            fields TEXT NOT NULL, dueOn TEXT, pending INTEGER NOT NULL, PRIMARY KEY(kind,id))""")
        db.execSQL("""CREATE TABLE care_writes (sequence INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            kind TEXT NOT NULL, id TEXT NOT NULL, baseVersion INTEGER NOT NULL, body TEXT NOT NULL)""")
    }
}

private const val VISIBLE = """ FROM care_records r JOIN children c ON c.serverId=r.childId
    WHERE c.centreServerId=r.centreId AND r.centreId=:centre AND c.deletedAt IS NULL
    AND c.consentStatus='recorded' """

// Display projection only. Do not load note bodies into the sync status flow.
data class QueuedCareStatus(val kind: String, val id: String, val baseVersion: Int,
    val sequence: Long, val childClientUuid: String)

@Dao
interface CareDao {
    @Query("SELECT r.*" + VISIBLE + " ORDER BY r.dueOn, r.id")
    suspend fun records(centre: String): List<CareEntity>

    @Query("SELECT EXISTS(SELECT 1" + VISIBLE + " AND r.kind='follow-up-tasks' AND r.dueOn <= :today)")
    suspend fun due(centre: String, today: String): Boolean

    @Query("SELECT * FROM care_records WHERE kind=:kind AND id=:id")
    suspend fun find(kind: String, id: String): CareEntity?

    @Query("""SELECT w.* FROM care_writes w JOIN care_records r ON w.kind=r.kind AND w.id=r.id
        JOIN children c ON c.serverId=r.childId AND c.centreServerId=r.centreId
        WHERE r.centreId=:centre AND c.deletedAt IS NULL AND c.consentStatus='recorded'
        ORDER BY w.sequence""")
    suspend fun queue(centre: String): List<CareWrite>

    @Query("""SELECT w.kind, w.id, w.baseVersion, w.sequence, c.clientUuid AS childClientUuid FROM care_writes w JOIN care_records r ON w.kind=r.kind AND w.id=r.id
        JOIN children c ON c.serverId=r.childId AND c.centreServerId=r.centreId
        WHERE r.centreId=:centre AND c.deletedAt IS NULL AND c.consentStatus='recorded'
        ORDER BY w.sequence""")
    suspend fun queuedStatus(centre: String): List<QueuedCareStatus>

    @Upsert suspend fun put(row: CareEntity)
    @Insert suspend fun enqueue(write: CareWrite)
    @Delete suspend fun remove(write: CareWrite): Int

    @Query("DELETE FROM care_records WHERE centreId=:centre AND kind=:kind AND pending=0")
    suspend fun clearSynced(centre: String, kind: String)

    @Transaction
    suspend fun save(row: CareEntity, write: CareWrite) {
        require(row.id == write.id && row.kind == write.kind && row.pending && row.version == write.baseVersion + 1)
        val old = find(row.kind, row.id)
        check((old?.version ?: 0) == write.baseVersion)
        check(old == null || (old.childId == row.childId && old.centreId == row.centreId))
        put(row)
        enqueue(write)
    }

    @Transaction
    suspend fun acknowledge(write: CareWrite, server: CareEntity) {
        val latest = checkNotNull(find(write.kind, write.id))
        check(server.id == latest.id && server.kind == latest.kind && server.centreId == latest.centreId &&
            server.childId == latest.childId && server.version == write.baseVersion + 1 && !server.pending)
        if (remove(write) == 1 && latest.version == server.version) put(server)
    }

    @Transaction
    suspend fun replace(centre: String, kind: String, rows: List<CareEntity>) {
        clearSynced(centre, kind)
        for (row in rows) {
            require(row.centreId == centre && row.kind == kind && !row.pending)
            if (find(kind, row.id) == null) put(row)
        }
    }
}
