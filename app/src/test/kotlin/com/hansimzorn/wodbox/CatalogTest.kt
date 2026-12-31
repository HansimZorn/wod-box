package com.hansimzorn.wodbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Der echte mitgelieferte Katalog; Unit-Tests laufen im Modulordner. */
val testCatalog = parseCatalog(File("src/main/assets/wods.json").readText())
fun wod(id: String) = testCatalog.wods.single { it.id == id }

class CatalogTest {
    @Test
    fun `Katalog enthaelt 31 WODs mit eindeutigen IDs`() {
        assertEquals(31, testCatalog.wods.size)
        assertEquals(31, testCatalog.wods.map { it.id }.toSet().size)
    }

    @Test
    fun `jede Equipment-ID ist definiert`() {
        val defined = testCatalog.equipment.map { it.id }.toSet()
        val used = testCatalog.wods.flatMap { it.equipment + it.optionalEquipment }.toSet()
        assertEquals(emptySet<String>(), used - defined)
    }

    // IDs sind für immer fest. Neue WODs dürfen dazukommen, keine darf verschwinden.
    @Test
    fun `keine veroeffentlichte ID ist verschwunden`() {
        val published = setOf(
            "andi", "angie", "bad-karma", "bert", "coe", "danny", "dirty-thirty", "durante-core-2",
            "erin", "fat-amy", "filthy-fifty", "hansen", "hotshots-19", "iron-ranger", "loredo", "lupo",
            "mogadishu-mile", "omar", "palmer-keith", "rene", "riley", "roy", "small", "suffer-in-place",
            "super-legs", "the-payne-train", "tommy-mac", "weaver", "webby", "whitten", "zachary-tellier",
        )
        assertTrue(testCatalog.wods.map { it.id }.containsAll(published))
    }

    @Test
    fun `AMRAP hat feste Dauer und Lupo ein Zeitlimit zu zweit`() {
        assertEquals(20, wod("danny").durationMin)
        assertEquals(TimeBasis.FIXED, wod("danny").time.basis)
        assertEquals(50, wod("lupo").timeCapMin)
        assertEquals(2, wod("lupo").participants)
        assertEquals(1, wod("angie").participants)
    }
}
