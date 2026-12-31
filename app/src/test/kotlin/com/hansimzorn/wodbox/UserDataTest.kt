package com.hansimzorn.wodbox

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UserDataTest {
    private fun open() = openUserData(ApplicationProvider.getApplicationContext())

    @Test
    fun `Equipment ist vor der ersten Auswahl unbekannt und danach dauerhaft gespeichert`() = runBlocking {
        val first = open()
        assertEquals(null, first.dao().myEquipment().first())

        first.dao().saveMyEquipment(setOf("kettlebell", "running"))
        first.close()

        val second = open()
        assertEquals(setOf("kettlebell", "running"), second.dao().myEquipment().first())
        second.close()
    }

    @Test
    fun `leere Auswahl ist auch eine Antwort`() = runBlocking {
        val db = open()
        db.dao().saveMyEquipment(setOf("box"))
        db.dao().saveMyEquipment(emptySet())
        assertEquals(emptySet<String>(), db.dao().myEquipment().first())
        db.close()
    }
}
