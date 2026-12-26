package org.balmitr.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "risk_assessments", primaryKeys = ["centreId", "childId"])
data class RiskEntity(
    val centreId: String, val childId: String, val name: String, val level: String,
    val score: Int, val measured: String?, val method: String, val version: String,
    val direction: String, val factorsJson: String, val fetchedAt: Long
)

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE risk_assessments (
            centreId TEXT NOT NULL, childId TEXT NOT NULL, name TEXT NOT NULL, level TEXT NOT NULL,
            score INTEGER NOT NULL, measured TEXT, method TEXT NOT NULL, version TEXT NOT NULL,
            direction TEXT NOT NULL, factorsJson TEXT NOT NULL, fetchedAt INTEGER NOT NULL,
            PRIMARY KEY(centreId, childId))""")
    }
}

@Dao
interface RiskDao {
    @Query("""SELECT r.* FROM risk_assessments r INNER JOIN children c
        ON r.centreId = c.centreServerId AND r.childId = c.serverId
        WHERE r.centreId = :centre AND c.deletedAt IS NULL AND c.consentStatus = 'recorded'""")
    suspend fun cached(centre: String): List<RiskEntity>

    @Query("DELETE FROM risk_assessments WHERE centreId = :centre")
    suspend fun clear(centre: String)

    @Insert
    suspend fun insert(rows: List<RiskEntity>)

    @Transaction
    suspend fun replace(centre: String, rows: List<RiskEntity>) {
        require(rows.all { it.centreId == centre })
        clear(centre)
        insert(rows)
    }
}
