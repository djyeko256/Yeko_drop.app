package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import java.io.File

@Dao
interface DropDao {
    @Query("SELECT * FROM exported_drops ORDER BY createdAt DESC")
    fun observeDrops(): Flow<List<DropEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDrop(drop: DropEntity): Long

    @Query("DELETE FROM exported_drops WHERE id = :id")
    suspend fun deleteDropById(id: Long)

    @Query("SELECT * FROM custom_presets ORDER BY createdAt DESC")
    fun observePresets(): Flow<List<CustomPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreset(preset: CustomPresetEntity): Long

    @Delete
    suspend fun deletePreset(preset: CustomPresetEntity)
}

@Database(
    entities = [DropEntity::class, CustomPresetEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dropDao(): DropDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "dropforge.db"
                ).build().also { instance = it }
            }
        }
    }
}

class DropRepository(private val dao: DropDao) {
    val drops: Flow<List<DropEntity>> = dao.observeDrops()
    val customPresets: Flow<List<CustomPresetEntity>> = dao.observePresets()

    suspend fun saveDrop(drop: DropEntity): Long = dao.insertDrop(drop)

    suspend fun deleteDrop(drop: DropEntity) {
        runCatching { File(drop.filePath).delete() }
        dao.deleteDropById(drop.id)
    }

    suspend fun saveCustomPreset(name: String, settings: AudioFilterSettings): Long {
        return dao.insertPreset(
            CustomPresetEntity(
                name = name.trim().ifEmpty { "Custom FX" },
                filterJson = settings.toJsonString(),
            )
        )
    }

    suspend fun deleteCustomPreset(preset: CustomPresetEntity) = dao.deletePreset(preset)
}
