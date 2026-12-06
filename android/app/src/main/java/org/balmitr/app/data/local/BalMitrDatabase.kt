package org.balmitr.app.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface ChildDao {
    @Query("SELECT * FROM children WHERE clientUuid = :id LIMIT 1")
    suspend fun findByClientUuid(id: String): ChildEntity?
    @Query("SELECT * FROM children WHERE centreServerId = :centreId AND deletedAt IS NULL ORDER BY name")
    fun observeByCentre(centreId: String): Flow<List<ChildEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(child: ChildEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGuardian(guardian: GuardianEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGuardianChild(link: GuardianChildEntity)

    @Transaction
    suspend fun insertChildAndGuardian(child: ChildEntity, guardian: GuardianEntity, link: GuardianChildEntity) {
        require(link.childClientUuid == child.clientUuid && link.guardianClientUuid == guardian.clientUuid)
        insert(child)
        insertGuardian(guardian)
        insertGuardianChild(link)
    }

    @Query("SELECT guardians.* FROM guardians INNER JOIN guardian_children ON guardians.clientUuid = guardian_children.guardianClientUuid WHERE guardian_children.childClientUuid = :childId")
    suspend fun guardiansForChild(childId: String): List<GuardianEntity>

    @Query("SELECT * FROM children WHERE centreServerId = :centreId AND syncStatus = 'PENDING' AND deletedAt IS NULL ORDER BY clientUuid")
    suspend fun pendingByCentre(centreId: String): List<ChildEntity>

    @Query("SELECT relationship FROM guardian_children WHERE childClientUuid = :childId LIMIT 1")
    suspend fun relationshipForChild(childId: String): String?

    @Query("UPDATE children SET serverId = :serverId, serverVersion = :version, syncStatus = 'SYNCED' WHERE clientUuid = :clientId AND syncStatus = 'PENDING'")
    suspend fun markSynced(clientId: String, serverId: String, version: Int): Int

    @Query("UPDATE children SET serverId = :serverId, name = :name, dateOfBirth = :birth, sex = :sex, serverVersion = :version, consentStatus = :consent, consentNoticeVersion = :notice, deletedAt = NULL WHERE clientUuid = :clientId AND syncStatus = 'SYNCED'")
    suspend fun updateSynced(clientId: String, serverId: String, name: String, birth: String, sex: String,
                             version: Int, consent: String, notice: String): Int

    @Query("UPDATE guardians SET name = :name, contact = :contact, locality = :locality WHERE clientUuid IN (SELECT guardianClientUuid FROM guardian_children WHERE childClientUuid = :childId)")
    suspend fun updateGuardian(childId: String, name: String, contact: String, locality: String)

    @Query("UPDATE guardian_children SET relationship = :relationship WHERE childClientUuid = :childId")
    suspend fun updateRelationship(childId: String, relationship: String)

    @Query("UPDATE children SET deletedAt = :deletedAt WHERE clientUuid = :clientId AND centreServerId = :centreId AND syncStatus = 'SYNCED'")
    suspend fun applyServerDeletion(clientId: String, centreId: String, deletedAt: String): Int

    @Transaction
    suspend fun refreshSynced(child: ChildEntity, guardian: GuardianEntity, relationship: String) {
        if (updateSynced(child.clientUuid, requireNotNull(child.serverId), child.name, child.dateOfBirth,
                child.sex, requireNotNull(child.serverVersion), child.consentStatus, child.consentNoticeVersion) == 1) {
            updateGuardian(child.clientUuid, guardian.name, guardian.contact ?: "", guardian.locality ?: "")
            updateRelationship(child.clientUuid, relationship)
        }
    }
}

@Dao
interface CentreDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(centre: CentreEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(centre: CentreEntity)
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `guardians` (`clientUuid` TEXT NOT NULL, `serverId` TEXT, `name` TEXT NOT NULL, `contact` TEXT, `locality` TEXT, PRIMARY KEY(`clientUuid`))")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_guardians_serverId` ON `guardians` (`serverId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `guardian_children` (`guardianClientUuid` TEXT NOT NULL, `childClientUuid` TEXT NOT NULL, `relationship` TEXT NOT NULL, PRIMARY KEY(`guardianClientUuid`, `childClientUuid`), FOREIGN KEY(`guardianClientUuid`) REFERENCES `guardians`(`clientUuid`) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(`childClientUuid`) REFERENCES `children`(`clientUuid`) ON UPDATE NO ACTION ON DELETE RESTRICT)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_guardian_children_childClientUuid` ON `guardian_children` (`childClientUuid`)")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `children` ADD COLUMN `consentStatus` TEXT NOT NULL DEFAULT 'pending'")
        db.execSQL("ALTER TABLE `children` ADD COLUMN `consentNoticeVersion` TEXT NOT NULL DEFAULT ''")
    }
}

@Database(entities = [UserEntity::class, CentreEntity::class, ChildEntity::class, GuardianEntity::class, GuardianChildEntity::class], version = 3, exportSchema = false)
abstract class BalMitrDatabase : RoomDatabase() {
    abstract fun childDao(): ChildDao
    abstract fun centreDao(): CentreDao
}
