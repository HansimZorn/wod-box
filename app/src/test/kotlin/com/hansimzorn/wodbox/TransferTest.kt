package com.hansimzorn.wodbox

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransferTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: UserData

    private val mine = Draft.copyOf(wod("fran")).copy(name = "Meins").toWod()
    private val unshared = Draft.copyOf(wod("grace")).copy(name = "Nicht favorisiert").toWod()

    @Before
    fun open() {
        db = openUserData(context)
    }

    @After
    fun close() = db.close()

    /** App-Daten löschen und neu starten. */
    private fun wipe() {
        db.close()
        context.deleteDatabase("userdata.db")
        open()
    }

    private fun state() = runBlocking { db.dao().userState().first() }

    private fun fill() = runBlocking {
        val dao = db.dao()
        dao.saveMyEquipment(setOf("box", "rope"))
        dao.saveWod(mine)
        dao.saveWod(unshared)
        dao.setFavorite("murph", true)
        dao.setFavorite(mine.id, true)
        dao.saveResult(timeResult("murph", 3000).copy(note = "zäh"))
        dao.saveResult(roundsResult("cindy", 17, 4, rx = false))
    }

    private fun import(text: String, catalog: Catalog = testCatalog): ImportPlan = runBlocking {
        planImport(parseExport(text), catalog, state()).also { db.dao().applyImport(it) }
    }

    private fun rejects(text: String, reason: String) {
        val before = state()
        try {
            import(text)
            fail("Import hätte scheitern müssen")
        } catch (e: ImportException) {
            assertTrue("${e.message}", reason in e.message!!)
        }
        assertEquals(before, state())
    }

    // Abnahme

    @Test
    fun `Vollsicherung stellt nach geloeschten App-Daten alles wieder her und ein zweiter Import aendert nichts`() {
        fill()
        val before = state()
        val backup = exportBackup(testCatalog, before)
        wipe()
        assertEquals(false, state().asked)

        import(backup)
        val restored = state()
        assertEquals(before.copy(results = emptyList(), wods = emptyList()), restored.copy(results = emptyList(), wods = emptyList()))
        assertEquals(before.results.toSet(), restored.results.toSet())
        assertEquals(before.wods.toSet(), restored.wods.toSet())

        val second = import(backup)
        assertTrue(second.isEmpty)
        assertEquals(restored, state())
    }

    @Test
    fun `Teilen enthaelt Favoriten samt eigener WODs aber keine Ergebnisse`() {
        fill()
        val shared = exportShare(testCatalog, state())
        assertTrue("zäh" !in shared && "Nicht favorisiert" !in shared && "rope" !in shared.substringBefore("\"wods\""))
        wipe()
        import(shared)
        assertEquals(setOf("murph", mine.id), state().favorites)
        assertEquals(listOf(mine), state().wods)
        assertEquals(emptyList<WorkoutResult>(), state().results)
        assertEquals("Beim ersten Start wird weiter nach dem Equipment gefragt", false, state().asked)
    }

    @Test
    fun `kaputte zu grosse und neuere Dateien aendern nichts`() {
        fill()
        val good = exportBackup(testCatalog, state())
        rejects("", "keine WOD-Box-Datei")
        rejects("Hallo", "keine WOD-Box-Datei")
        rejects("[]", "keine WOD-Box-Datei")
        rejects("{\"a\":1}", "keine WOD-Box-Datei")
        rejects("[".repeat(200_000), "keine WOD-Box-Datei")
        rejects("{\"a\":".repeat(200_000), "keine WOD-Box-Datei")
        rejects(good.dropLast(20), "keine WOD-Box-Datei")
        rejects(good.replace("\"formatVersion\":1", "\"formatVersion\":2"), "neueren Version")
        rejects(good.replace("\"favorites\"", "\"favs\""), "beschädigt")
        rejects(good.replace("\"unit\":\"reps\"", "\"unit\":\"stones\""), "beschädigt")
    }

    @Test
    fun `Datei wird nur bis fuenf Megabyte gelesen`() {
        assertEquals(MAX_IMPORT_BYTES, readLimited(ByteArray(MAX_IMPORT_BYTES).inputStream()).length)
        try {
            readLimited(ByteArray(MAX_IMPORT_BYTES + 1).inputStream())
            fail("zu groß")
        } catch (e: ImportException) {
            assertTrue("5 MB" in e.message!!)
        }
    }

    @Test
    fun `unzulaessige Inhalte werden abgelehnt`() {
        fun file(wod: Wod = mine, result: WorkoutResult = timeResult(mine.id, 60)) =
            exportBackup(testCatalog, UserState(setOf("box"), setOf(wod.id), listOf(wod), listOf(result)))
        import(file())
        val block = mine.blocks.first()
        listOf(
            file(mine.copy(name = "")),
            file(mine.copy(name = "x".repeat(101))),
            file(mine.copy(note = "x".repeat(1001))),
            file(mine.copy(blocks = emptyList())),
            file(mine.copy(blocks = List(51) { block })),
            file(mine.copy(blocks = listOf(block.copy(rounds = 0)))),
            file(mine.copy(blocks = listOf(block.copy(items = listOf(Item(-1.0, Item.Unit.REPS, "Burpee")))))),
            file(mine.copy(blocks = listOf(block.copy(items = listOf(Item(1.0, Item.Unit.REPS, "x".repeat(101))))))),
            file(mine.copy(time = mine.time.copy(typicalMin = 0.0))),
            file(mine.copy(scoreSource = "javascript:alert(1)")),
            file(mine.copy(equipment = listOf("../../x"))),
            file(result = timeResult(mine.id, -1)),
            file(result = timeResult(mine.id, 60, date = "gestern")),
            file(result = timeResult(mine.id, 60).copy(rounds = 3)),
            file(result = timeResult(mine.id, 60).copy(note = "x".repeat(1001))),
            file().replace(mine.id, "kein-uuid"),
        ).forEachIndexed { i, text ->
            try {
                parseExport(text)
                fail("Fall $i hätte abgelehnt werden müssen")
            } catch (e: ImportException) {
                assertTrue("Fall $i: ${e.message}", "beschädigt" in e.message!!)
            }
        }
    }

    @Test
    fun `Verweis auf ein unbekanntes WOD ohne Definition wird abgelehnt`() {
        fill()
        rejects(exportShare(testCatalog, state()).replace("\"favorites\":[", "\"favorites\":[\"fehlt\","), "beschädigt")
    }

    // Nur ergänzen

    @Test
    fun `gleiche ID mit anderem Inhalt kommt als Kopie und bleibt beim zweiten Import einzeln`() {
        fill()
        val shared = exportShare(testCatalog, state())
        val edited = mine.copy(name = "Meins, geändert")
        runBlocking { db.dao().saveWod(edited) }

        import(shared)
        val copies = state().wods.filter { it.id !in setOf(mine.id, unshared.id) }
        assertEquals("Meins (Kopie)", copies.single().name)
        assertEquals(mine.blocks, copies.single().blocks)
        assertTrue(edited in state().wods)
        assertTrue(copies.single().id in state().favorites)

        val after = state()
        assertTrue(import(shared).isEmpty)
        assertEquals(after, state())
    }

    @Test
    fun `vorhandenes Equipment und vorhandene Ergebnisse bleiben unveraendert`() {
        fill()
        val backup = exportBackup(testCatalog, state())
        runBlocking {
            db.dao().saveMyEquipment(setOf("rings"))
            state().results.forEach { db.dao().saveResult(it.copy(note = "neu")) }
            db.dao().setFavorite("fran", true)
        }
        val before = state()
        import(backup)
        assertEquals(before, state())
    }

    @Test
    fun `Favorit aus neuerem Katalog funktioniert auf dem aelteren und spaeter nur einmal`() {
        runBlocking {
            db.dao().saveMyEquipment(emptySet())
            db.dao().setFavorite("murph", true)
        }
        val shared = exportShare(testCatalog, state())
        wipe()
        runBlocking { db.dao().saveMyEquipment(emptySet()) }

        val older = testCatalog.copy(wods = testCatalog.wods.filter { it.id in firstEdition })
        import(shared, older)
        assertEquals(wod("murph"), older.personalized(state()).wods.single { it.id == "murph" })
        // Nach dem App-Update kennt der Katalog das WOD selbst.
        assertEquals(1, testCatalog.personalized(state()).wods.count { it.id == "murph" })
    }

    @Test
    fun `Katalog-WOD laesst sich durch eine Datei nicht verfaelschen`() {
        fill()
        val forged = exportShare(testCatalog, state()).replace("\"name\":\"Murph\"", "\"name\":\"Gefälscht\"")
        import(forged)
        assertEquals("Murph", testCatalog.personalized(state()).wods.single { it.id == "murph" }.name)
        assertNull(state().wods.find { it.name == "Gefälscht" })
    }

    @Test
    fun `alles was der Editor zulaesst uebersteht Export und Import`() {
        val extreme = Draft(
            name = "x".repeat(MAX_NAME), minutes = "99999", timeCap = "9999", note = "x".repeat(MAX_NOTE),
            blocks = listOf(DraftBlock("999", "x".repeat(40), "x".repeat(40), listOf(DraftItem("9999999", movement = "x".repeat(MAX_NAME), weight = "x".repeat(40))))),
        ).toWod()
        val text = exportBackup(testCatalog, UserState(emptySet(), wods = listOf(extreme) + testCatalog.wods.map { Draft.copyOf(it).toWod() }))
        assertEquals(82, parseExport(text).wods.size)
    }

    // Vorschau

    @Test
    fun `Vorschau nennt vorhandene und neue Eintraege`() {
        fill()
        val shared = exportShare(testCatalog, state())
        wipe()
        runBlocking { db.dao().setFavorite("murph", true) }
        val plan = planImport(parseExport(shared), testCatalog, state())
        assertEquals("2 Favoriten, davon 1 neu; 1 eigenes WOD, davon 1 neu", plan.summary)
        assertNotEquals(true, plan.isEmpty)
    }
}
