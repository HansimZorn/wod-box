package com.hansimzorn.wodbox

import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class UserDataTest {
    private fun open() = openUserData(ApplicationProvider.getApplicationContext())

    @Test
    fun `Equipment ist vor der ersten Auswahl unbekannt und danach dauerhaft gespeichert`() = runBlocking {
        val first = open()
        assertEquals(UserState(emptySet(), asked = false), first.dao().userState().first())

        first.dao().saveMyEquipment(setOf("kettlebell", "running"))
        first.close()

        val second = open()
        assertEquals(setOf("kettlebell", "running"), second.dao().userState().first().equipment)
        second.close()
    }

    @Test
    fun `leere Auswahl ist auch eine Antwort`() = runBlocking {
        val db = open()
        db.dao().saveMyEquipment(setOf("box"))
        db.dao().saveMyEquipment(emptySet())
        assertEquals(emptySet<String>(), db.dao().userState().first().equipment)
        db.close()
    }

    @Test
    fun `Favoriten Ergebnisse und eigene WODs ueberstehen einen Neustart`() = runBlocking {
        val mine = Draft.copyOf(wod("fran")).toWod()
        val result = timeResult(mine.id, 300)
        val db = open()
        db.dao().setFavorite(mine.id, true)
        db.dao().setFavorite("grace", true)
        db.dao().saveWod(mine)
        db.dao().saveResult(result)
        db.dao().saveMyEquipment(setOf("box"))
        db.close()

        val again = open()
        assertEquals(
            UserState(setOf("box"), setOf(mine.id, "grace"), listOf(mine), listOf(result)),
            again.dao().userState().first(),
        )
        again.dao().deleteWod(mine.id)
        again.dao().setFavorite("grace", false)
        assertEquals(UserState(setOf("box")), again.dao().userState().first())
        again.close()
    }

    /** Legt die Datenbank so an, wie Version 1 der App es tat (Quelle: schemas/1.json). */
    @Test
    fun `Migration von Schema 1 behaelt Mein Equipment`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val schema = Json.parseToJsonElement(File("schemas/com.hansimzorn.wodbox.UserData/1.json").readText())
            .jsonObject.getValue("database").jsonObject
        val file = context.getDatabasePath("userdata.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            schema.getValue("entities").jsonArray.map { it.jsonObject }.forEach {
                val table = it.getValue("tableName").jsonPrimitive.content
                old.execSQL(it.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            }
            schema.getValue("setupQueries").jsonArray.forEach { old.execSQL(it.jsonPrimitive.content) }
            old.execSQL("INSERT INTO Setting VALUES ('my_equipment', 'kettlebell,box')")
            old.version = 1
        }

        val db = open()
        assertEquals(UserState(setOf("kettlebell", "box")), db.dao().userState().first())
        db.dao().setFavorite("fran", true)
        assertEquals(setOf("fran"), db.dao().userState().first().favorites)
        db.close()
    }
}
