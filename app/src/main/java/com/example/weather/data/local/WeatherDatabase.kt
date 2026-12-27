package com.example.weather.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.weather.model.CityLocation
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_locations")
data class SavedLocationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val admin1: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val timezone: String,
    val isCurrentLocation: Boolean,
    val sortOrder: Int
) {
    fun toDomain(): CityLocation = CityLocation(
        id = id,
        name = name,
        admin1 = admin1,
        country = country,
        latitude = latitude,
        longitude = longitude,
        timezone = timezone,
        isCurrentLocation = isCurrentLocation,
        sortOrder = sortOrder
    )

    companion object {
        fun fromDomain(loc: CityLocation): SavedLocationEntity = SavedLocationEntity(
            id = loc.id,
            name = loc.name,
            admin1 = loc.admin1,
            country = loc.country,
            latitude = loc.latitude,
            longitude = loc.longitude,
            timezone = loc.timezone,
            isCurrentLocation = loc.isCurrentLocation,
            sortOrder = loc.sortOrder
        )
    }
}

@Entity(tableName = "weather_cache")
data class WeatherCacheEntity(
    @PrimaryKey val locationId: String,
    val payloadJson: String,
    val fetchedAtMillis: Long
)

@Dao
interface SavedLocationDao {
    @Query("SELECT * FROM saved_locations ORDER BY isCurrentLocation DESC, sortOrder ASC")
    fun observeAll(): Flow<List<SavedLocationEntity>>

    @Query("SELECT * FROM saved_locations ORDER BY isCurrentLocation DESC, sortOrder ASC")
    suspend fun getAllOnce(): List<SavedLocationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SavedLocationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SavedLocationEntity>)

    @Query("DELETE FROM saved_locations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM saved_locations")
    suspend fun count(): Int
}

@Dao
interface WeatherCacheDao {
    @Query("SELECT * FROM weather_cache WHERE locationId = :locationId LIMIT 1")
    suspend fun getCache(locationId: String): WeatherCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCache(entity: WeatherCacheEntity)

    @Query("DELETE FROM weather_cache WHERE locationId = :locationId")
    suspend fun deleteCache(locationId: String)

    @Query("DELETE FROM weather_cache")
    suspend fun clearAll()
}

@Database(
    entities = [SavedLocationEntity::class, WeatherCacheEntity::class],
    version = 1,
    exportSchema = false
)
abstract class WeatherDatabase : RoomDatabase() {
    abstract fun savedLocationDao(): SavedLocationDao
    abstract fun weatherCacheDao(): WeatherCacheDao

    companion object {
        @Volatile
        private var INSTANCE: WeatherDatabase? = null

        fun getInstance(context: Context): WeatherDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WeatherDatabase::class.java,
                    "skypulse_weather.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
