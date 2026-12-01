package org.balmitr.app.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface ChildDao {
    @Query("SELECT * FROM children WHERE centreServerId = :centreId AND deletedAt IS NULL ORDER BY name")
    fun observeByCentre(centreId: String): Flow<List<ChildEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(child: ChildEntity)
}

@Database(entities = [UserEntity::class, CentreEntity::class, ChildEntity::class], version = 1, exportSchema = false)
abstract class BalMitrDatabase : RoomDatabase() {
    abstract fun childDao(): ChildDao
}
