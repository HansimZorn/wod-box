package com.hansimzorn.wodbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Der echte mitgelieferte Katalog; Unit-Tests laufen im Modulordner. */
val testCatalog = parseCatalog(File("src/main/assets/wods.json").readText())

/** Die 31 WODs der ersten Fassung. IDs sind für immer fest, keine darf verschwinden. */
val firstEdition = setOf(
    "andi", "angie", "bad-karma", "bert", "coe", "danny", "dirty-thirty", "durante-core-2",
    "erin", "fat-amy", "filthy-fifty", "hansen", "hotshots-19", "iron-ranger", "loredo", "lupo",
    "mogadishu-mile", "omar", "palmer-keith", "rene", "riley", "roy", "small", "suffer-in-place",
    "super-legs", "the-payne-train", "tommy-mac", "weaver", "webby", "whitten", "zachary-tellier",
)

/** Zweite Fassung: alle Girls und bekannte Hero-WODs. */
private val secondEdition = setOf(
    "amanda", "annie", "badger", "barbara", "barbara-ann", "candy", "chad", "chelsea",
    "cindy", "daniel", "diane", "dt", "elizabeth", "ellen", "eva", "fran",
    "glen", "grace", "grettel", "gwen", "helen", "helton", "hope", "ingrid",
    "isabel", "jackie", "jason", "jerry", "josh", "jt", "karen", "kelly",
    "lane", "linda", "luce", "lyla", "lynne", "maggie", "marguerita", "mary",
    "michael", "morrison", "murph", "nancy", "nate", "nicole", "randy", "ryan",
    "the-seven", "tommy-v",
)

fun wod(id: String) = testCatalog.wods.single { it.id == id }

class CatalogTest {
    @Test
    fun `Katalog enthaelt 81 WODs mit eindeutigen IDs`() {
        assertEquals(81, testCatalog.wods.size)
        assertEquals(81, testCatalog.wods.map { it.id }.toSet().size)
    }

    @Test
    fun `jede Equipment-ID ist definiert`() {
        val defined = testCatalog.equipment.map { it.id }.toSet()
        val used = testCatalog.wods.flatMap { it.equipment + it.optionalEquipment }.toSet()
        assertEquals(emptySet<String>(), used - defined)
    }

    @Test
    fun `keine veroeffentlichte ID ist verschwunden`() {
        assertTrue(testCatalog.wods.map { it.id }.containsAll(firstEdition + secondEdition))
    }

    @Test
    fun `AMRAP hat feste Dauer und Lupo ein Zeitlimit zu zweit`() {
        assertEquals(20, wod("danny").durationMin)
        assertEquals(TimeBasis.FIXED, wod("danny").time.basis)
        assertEquals(50, wod("lupo").timeCapMin)
        assertEquals(2, wod("lupo").participants)
        assertEquals(1, wod("angie").participants)
    }

    @Test
    fun `alle 33 Girls sind dabei`() {
        assertEquals(33, testCatalog.wods.count { it.category == Category.GIRL })
    }

    @Test
    fun `eine Menge fehlt nur bei Wiederholungsschema oder maximalen Wiederholungen`() {
        assertEquals("21-15-9", wod("fran").blocks.single().repScheme)
        val open = testCatalog.wods.filter { w -> w.blocks.any { b -> b.repScheme == null && b.items.any { it.amount == null } } }
        assertEquals(listOf("lane", "lynne", "nicole"), open.map { it.id })
    }
}
