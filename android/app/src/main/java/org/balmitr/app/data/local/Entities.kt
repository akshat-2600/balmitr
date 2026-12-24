package org.balmitr.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo

@Entity(tableName = "users")
data class UserEntity(@PrimaryKey val serverId: String, val role: String)

@Entity(tableName = "centres")
data class CentreEntity(@PrimaryKey val serverId: String, val name: String)

@Entity(
    tableName = "children",
    foreignKeys = [ForeignKey(entity = CentreEntity::class, parentColumns = ["serverId"], childColumns = ["centreServerId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("centreServerId"), Index(value = ["serverId"], unique = true)],
)
data class ChildEntity(
    @PrimaryKey val clientUuid: String,
    val serverId: String?,
    val centreServerId: String,
    val name: String,
    val dateOfBirth: String,
    val sex: String,
    val syncStatus: String,
    val serverVersion: Int?,
    val updatedAt: String?,
    val deletedAt: String?,
    @ColumnInfo(defaultValue = "'pending'") val consentStatus: String = "pending",
    @ColumnInfo(defaultValue = "''") val consentNoticeVersion: String = "",
)

@Entity(tableName = "guardians", indices = [Index(value = ["serverId"], unique = true)])
data class GuardianEntity(
    @PrimaryKey val clientUuid: String,
    val serverId: String?,
    val name: String,
    val contact: String?,
    val locality: String?,
)

@Entity(
    tableName = "guardian_children",
    primaryKeys = ["guardianClientUuid", "childClientUuid"],
    foreignKeys = [
        ForeignKey(entity = GuardianEntity::class, parentColumns = ["clientUuid"], childColumns = ["guardianClientUuid"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = ChildEntity::class, parentColumns = ["clientUuid"], childColumns = ["childClientUuid"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("childClientUuid")],
)
data class GuardianChildEntity(
    val guardianClientUuid: String,
    val childClientUuid: String,
    val relationship: String,
)

@Entity(tableName = "measurements", foreignKeys = [ForeignKey(entity = ChildEntity::class,
    parentColumns = ["clientUuid"], childColumns = ["childClientUuid"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("childClientUuid"), Index(value = ["serverId"], unique = true)])
data class MeasurementEntity(
    @PrimaryKey val clientUuid: String,
    val serverId: String?,
    val childClientUuid: String,
    val measurementDate: String,
    val weightKg: String,
    val lengthHeightCm: String,
    val position: String,
    val oedema: Boolean,
    val muacMm: String?,
    val syncStatus: String,
    val serverVersion: Int?,
)

@Entity(tableName = "growth_assessments", foreignKeys = [ForeignKey(entity = ChildEntity::class,
    parentColumns = ["clientUuid"], childColumns = ["childClientUuid"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("childClientUuid")])
data class GrowthAssessmentEntity(@PrimaryKey val assessmentId: Long, val childClientUuid: String,
    val measurementServerId: String, val measurementVersion: Int, val childDateOfBirth: String, val childSex: String,
    val measurementDate: String, val engineVersion: String, val referenceVersion: String, val assessedAt: String,
    val reviewStatus: String, val resultJson: String, val fetchedAt: Long)

@Entity(tableName = "growth_curves", primaryKeys = ["source", "indicator", "sex"])
data class GrowthCurveEntity(val source: String, val indicator: String, val sex: String,
    val referenceVersion: String, val engineVersion: String, val tableSha256: String,
    val reviewStatus: String, val xUnit: String, val yUnit: String, val pointsJson: String, val fetchedAt: Long)

@Entity(tableName = "food_catalogue")
data class FoodCatalogueEntity(@PrimaryKey val id: String = "current", val version: String, val fetchedAt: Long)

@Entity(tableName = "food_items")
data class FoodItemEntity(@PrimaryKey val foodId: String, val catalogueVersion: String,
    val nameEn: String, val nameHi: String, val groupName: String, val diet: String,
    val minAgeMonths: Int, val seasonsJson: String, val regionsJson: String,
    val priceBand: String, val tagsJson: String, val allergensJson: String,
    val formNote: String, val reviewed: Boolean)

@Entity(tableName = "food_nutrients", primaryKeys = ["foodId", "nutrient"],
    foreignKeys = [ForeignKey(entity = FoodItemEntity::class, parentColumns = ["foodId"],
        childColumns = ["foodId"], onDelete = ForeignKey.CASCADE)])
data class FoodNutrientEntity(val foodId: String, val nutrient: String, val amountPer100g: String,
    val unit: String, val source: String)
