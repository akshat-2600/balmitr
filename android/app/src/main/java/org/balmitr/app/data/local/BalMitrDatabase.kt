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

data class DirectoryGuardian(val childId: String, val guardianName: String)

@Dao
interface ChildDao {
    @Query("""
        SELECT c.clientUuid AS childId, g.name AS guardianName
        FROM children c JOIN guardian_children gc ON gc.childClientUuid = c.clientUuid
        JOIN guardians g ON g.clientUuid = gc.guardianClientUuid
        WHERE c.centreServerId = :centre AND c.deletedAt IS NULL AND c.consentStatus = 'recorded'
        AND (:child IS NULL OR c.clientUuid = :child)
        ORDER BY c.clientUuid, g.name
    """)
    suspend fun directoryGuardians(centre: String, child: String? = null): List<DirectoryGuardian>

    @Query("SELECT * FROM children WHERE clientUuid = :id LIMIT 1")
    suspend fun findByClientUuid(id: String): ChildEntity?
    @Query("SELECT * FROM children WHERE centreServerId = :centreId AND deletedAt IS NULL ORDER BY name")
    fun observeByCentre(centreId: String): Flow<List<ChildEntity>>

    @Query("SELECT * FROM children WHERE centreServerId = :centreId AND deletedAt IS NULL AND (name LIKE '%' || :search || '%' ESCAPE '\\' OR clientUuid LIKE '%' || :search || '%' ESCAPE '\\' OR serverId LIKE '%' || :search || '%' ESCAPE '\\') ORDER BY name, clientUuid LIMIT :limit OFFSET :offset")
    suspend fun searchPage(centreId: String, search: String, limit: Int, offset: Int): List<ChildEntity>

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
interface MeasurementDao {
    // One visit per consented child. The UUID makes same-date ties deterministic.
    @Query("""
        SELECT m.* FROM children c JOIN measurements m ON m.clientUuid = (
            SELECT v.clientUuid FROM measurements v WHERE v.childClientUuid = c.clientUuid
            AND v.measurementDate <= :today
            ORDER BY v.measurementDate DESC, v.clientUuid LIMIT 1
        )
        WHERE c.centreServerId = :centre AND c.deletedAt IS NULL AND c.consentStatus = 'recorded'
        ORDER BY m.measurementDate DESC, m.clientUuid
    """)
    suspend fun dashboardVisits(centre: String, today: String): List<MeasurementEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(item: MeasurementEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(item: MeasurementEntity): Long

    @Query("SELECT * FROM measurements WHERE childClientUuid = :childId ORDER BY measurementDate DESC, clientUuid")
    suspend fun forChild(childId: String): List<MeasurementEntity>

    @Query("SELECT * FROM measurements WHERE childClientUuid = :childId AND syncStatus = 'PENDING' ORDER BY measurementDate, clientUuid")
    suspend fun pending(childId: String): List<MeasurementEntity>

    @Query("UPDATE measurements SET serverId = :serverId, serverVersion = :version, syncStatus = 'SYNCED' WHERE clientUuid = :clientId AND childClientUuid = :childId AND syncStatus = 'PENDING'")
    suspend fun markSynced(clientId: String, childId: String, serverId: String, version: Int): Int

    @Query("UPDATE measurements SET measurementDate = :date, weightKg = :weight, lengthHeightCm = :height, position = :position, oedema = :oedema, muacMm = :muac, serverVersion = :version WHERE clientUuid = :clientId AND childClientUuid = :childId AND serverId = :serverId AND syncStatus = 'SYNCED'")
    suspend fun refreshSynced(clientId: String, childId: String, serverId: String, date: String, weight: String,
                              height: String, position: String, oedema: Boolean, muac: String?, version: Int): Int
}

@Dao
interface GrowthDao {
    @Query("SELECT growth_assessments.* FROM growth_assessments INNER JOIN children ON children.clientUuid = growth_assessments.childClientUuid INNER JOIN measurements ON measurements.childClientUuid = children.clientUuid AND measurements.serverId = growth_assessments.measurementServerId WHERE children.clientUuid = :childId AND children.deletedAt IS NULL AND children.dateOfBirth = growth_assessments.childDateOfBirth AND children.sex = growth_assessments.childSex AND measurements.syncStatus = 'SYNCED' AND measurements.serverVersion = growth_assessments.measurementVersion ORDER BY growth_assessments.measurementDate DESC, growth_assessments.assessmentId DESC")
    suspend fun currentAssessments(childId: String): List<GrowthAssessmentEntity>

    @Query("DELETE FROM growth_assessments WHERE childClientUuid = :childId")
    suspend fun deleteAssessments(childId: String)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAssessments(items: List<GrowthAssessmentEntity>)

    @Transaction
    suspend fun replaceAssessments(childId: String, items: List<GrowthAssessmentEntity>) {
        require(items.all { it.childClientUuid == childId })
        deleteAssessments(childId)
        insertAssessments(items)
    }

    @Query("SELECT * FROM growth_curves WHERE source = :source AND indicator = :indicator AND sex = :sex LIMIT 1")
    suspend fun curve(source: String, indicator: String, sex: String): GrowthCurveEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putCurve(item: GrowthCurveEntity)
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

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `measurements` (`clientUuid` TEXT NOT NULL, `serverId` TEXT, `childClientUuid` TEXT NOT NULL, `measurementDate` TEXT NOT NULL, `weightKg` TEXT NOT NULL, `lengthHeightCm` TEXT NOT NULL, `position` TEXT NOT NULL, `oedema` INTEGER NOT NULL, `muacMm` TEXT, `syncStatus` TEXT NOT NULL, `serverVersion` INTEGER, PRIMARY KEY(`clientUuid`), FOREIGN KEY(`childClientUuid`) REFERENCES `children`(`clientUuid`) ON UPDATE NO ACTION ON DELETE RESTRICT)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_measurements_childClientUuid` ON `measurements` (`childClientUuid`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_measurements_serverId` ON `measurements` (`serverId`)")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `growth_assessments` (`assessmentId` INTEGER NOT NULL, `childClientUuid` TEXT NOT NULL, `measurementServerId` TEXT NOT NULL, `measurementVersion` INTEGER NOT NULL, `childDateOfBirth` TEXT NOT NULL, `childSex` TEXT NOT NULL, `measurementDate` TEXT NOT NULL, `engineVersion` TEXT NOT NULL, `referenceVersion` TEXT NOT NULL, `assessedAt` TEXT NOT NULL, `reviewStatus` TEXT NOT NULL, `resultJson` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`assessmentId`), FOREIGN KEY(`childClientUuid`) REFERENCES `children`(`clientUuid`) ON UPDATE NO ACTION ON DELETE RESTRICT)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_growth_assessments_childClientUuid` ON `growth_assessments` (`childClientUuid`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `growth_curves` (`source` TEXT NOT NULL, `indicator` TEXT NOT NULL, `sex` TEXT NOT NULL, `referenceVersion` TEXT NOT NULL, `engineVersion` TEXT NOT NULL, `tableSha256` TEXT NOT NULL, `reviewStatus` TEXT NOT NULL, `xUnit` TEXT NOT NULL, `yUnit` TEXT NOT NULL, `pointsJson` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`source`, `indicator`, `sex`))")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `food_catalogue` (`id` TEXT NOT NULL, `version` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `food_items` (`foodId` TEXT NOT NULL, `catalogueVersion` TEXT NOT NULL, `nameEn` TEXT NOT NULL, `nameHi` TEXT NOT NULL, `groupName` TEXT NOT NULL, `diet` TEXT NOT NULL, `minAgeMonths` INTEGER NOT NULL, `seasonsJson` TEXT NOT NULL, `regionsJson` TEXT NOT NULL, `priceBand` TEXT NOT NULL, `tagsJson` TEXT NOT NULL, `allergensJson` TEXT NOT NULL, `formNote` TEXT NOT NULL, `reviewed` INTEGER NOT NULL, PRIMARY KEY(`foodId`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `food_nutrients` (`foodId` TEXT NOT NULL, `nutrient` TEXT NOT NULL, `amountPer100g` TEXT NOT NULL, `unit` TEXT NOT NULL, `source` TEXT NOT NULL, PRIMARY KEY(`foodId`, `nutrient`), FOREIGN KEY(`foodId`) REFERENCES `food_items`(`foodId`) ON UPDATE NO ACTION ON DELETE CASCADE)")
    }
}

@Database(entities = [UserEntity::class, CentreEntity::class, ChildEntity::class, GuardianEntity::class, GuardianChildEntity::class, MeasurementEntity::class, GrowthAssessmentEntity::class, GrowthCurveEntity::class, FoodCatalogueEntity::class, FoodItemEntity::class, FoodNutrientEntity::class, RiskEntity::class, CareEntity::class, CareWrite::class, SyncMark::class], version = 9, exportSchema = false)
abstract class BalMitrDatabase : RoomDatabase() {
    abstract fun syncDao(): SyncDao
    abstract fun careDao(): CareDao
    abstract fun riskDao(): RiskDao
    abstract fun childDao(): ChildDao
    abstract fun centreDao(): CentreDao
    abstract fun measurementDao(): MeasurementDao
    abstract fun growthDao(): GrowthDao
    abstract fun foodDao(): FoodDao
}
