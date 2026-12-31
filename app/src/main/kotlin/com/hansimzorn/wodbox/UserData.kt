package com.hansimzorn.wodbox

import android.content.Context
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Entity
data class Setting(@PrimaryKey val key: String, val value: String)

private const val MY_EQUIPMENT = "my_equipment"

@Dao
interface UserDao {
    @Query("SELECT value FROM Setting WHERE `key` = :key")
    fun setting(key: String): Flow<String?>

    @Upsert
    suspend fun saveSetting(setting: Setting)

    /** null, solange die Frage nach dem Equipment noch nicht beantwortet ist. */
    fun myEquipment(): Flow<Set<String>?> = setting(MY_EQUIPMENT)
        .map { value -> value?.split(',')?.filter { it.isNotEmpty() }?.toSet() }
        .distinctUntilChanged()

    suspend fun saveMyEquipment(ids: Set<String>) = saveSetting(Setting(MY_EQUIPMENT, ids.joinToString(",")))
}

// Jede Schemaänderung braucht eine Migration mit Test. fallbackToDestructiveMigration ist verboten.
@Database(entities = [Setting::class], version = 1)
abstract class UserData : RoomDatabase() {
    abstract fun dao(): UserDao
}

fun openUserData(context: Context): UserData =
    Room.databaseBuilder<UserData>(context, "userdata.db").setDriver(AndroidSQLiteDriver()).build()
