package org.balmitr.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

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
)
