package com.hansimzorn.wodbox

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

@Entity
data class Setting(@PrimaryKey val key: String, val value: String)

@Entity
data class Favorite(@PrimaryKey val wodId: String)

/** Eigenes WOD im selben JSON-Schema wie der Katalog. */
@Entity
data class StoredWod(@PrimaryKey val id: String, val json: String)

/** Entweder [seconds] oder [rounds] und [reps]. [date] als ISO-Datum, damit es sich sortieren lässt. */
@Entity
data class WorkoutResult(
    @PrimaryKey val id: String,
    val wodId: String,
    val date: String,
    val seconds: Int? = null,
    val rounds: Int? = null,
    val reps: Int? = null,
    val rx: Boolean,
    val note: String = "",
)

data class UserState(
    val equipment: Set<String>,
    val favorites: Set<String> = emptySet(),
    val wods: List<Wod> = emptyList(),
    val results: List<WorkoutResult> = emptyList(),
)

private const val MY_EQUIPMENT = "my_equipment"
private const val TIMER = "timer"

@Dao
interface UserDao {
    @Query("SELECT value FROM Setting WHERE `key` = :key")
    fun setting(key: String): Flow<String?>

    @Upsert
    suspend fun saveSetting(setting: Setting)

    @Query("DELETE FROM Setting WHERE `key` = :key")
    suspend fun deleteSetting(key: String)

    @Query("SELECT wodId FROM Favorite")
    fun favorites(): Flow<List<String>>

    @Upsert
    suspend fun saveFavorite(favorite: Favorite)

    @Query("DELETE FROM Favorite WHERE wodId = :wodId")
    suspend fun deleteFavorite(wodId: String)

    @Query("SELECT * FROM StoredWod")
    fun storedWods(): Flow<List<StoredWod>>

    @Upsert
    suspend fun saveStoredWod(wod: StoredWod)

    @Query("DELETE FROM StoredWod WHERE id = :id")
    suspend fun deleteStoredWod(id: String)

    @Query("SELECT * FROM WorkoutResult ORDER BY date DESC, rowid DESC")
    fun results(): Flow<List<WorkoutResult>>

    @Upsert
    suspend fun saveResult(result: WorkoutResult)

    @Query("DELETE FROM WorkoutResult WHERE id = :id")
    suspend fun deleteResult(id: String)

    @Query("DELETE FROM WorkoutResult WHERE wodId = :wodId")
    suspend fun deleteResultsOf(wodId: String)

    /** null, solange die Frage nach dem Equipment noch nicht beantwortet ist. */
    fun userState(): Flow<UserState?> =
        combine(setting(MY_EQUIPMENT), favorites(), storedWods(), results()) { equipment, favorites, wods, results ->
            equipment?.let { ids ->
                UserState(
                    ids.split(',').filter { it.isNotEmpty() }.toSet(),
                    favorites.toSet(),
                    wods.map { wodJson.decodeFromString<Wod>(it.json) },
                    results,
                )
            }
        }

    suspend fun saveMyEquipment(ids: Set<String>) = saveSetting(Setting(MY_EQUIPMENT, ids.joinToString(",")))

    suspend fun setFavorite(wodId: String, favorite: Boolean) =
        if (favorite) saveFavorite(Favorite(wodId)) else deleteFavorite(wodId)

    suspend fun saveWod(wod: Wod) = saveStoredWod(StoredWod(wod.id, wodJson.encodeToString(wod)))

    /** Samt Favorit und Ergebnissen, die ohne das WOD niemand mehr sehen könnte. */
    @Transaction
    suspend fun deleteWod(id: String) {
        deleteFavorite(id)
        deleteResultsOf(id)
        deleteStoredWod(id)
    }

    suspend fun loadTimer(): TimerRun? = setting(TIMER).first()?.let { wodJson.decodeFromString<TimerRun>(it) }

    suspend fun saveTimer(run: TimerRun?) =
        if (run == null) deleteSetting(TIMER) else saveSetting(Setting(TIMER, wodJson.encodeToString(run)))
}

// Jede Schemaänderung braucht eine Migration mit Test. fallbackToDestructiveMigration ist verboten.
@Database(
    entities = [Setting::class, Favorite::class, StoredWod::class, WorkoutResult::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class UserData : RoomDatabase() {
    abstract fun dao(): UserDao
}

fun openUserData(context: Context): UserData =
    Room.databaseBuilder<UserData>(context, "userdata.db").setDriver(AndroidSQLiteDriver()).build()
