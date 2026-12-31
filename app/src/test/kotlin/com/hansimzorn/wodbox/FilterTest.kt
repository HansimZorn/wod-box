package com.hansimzorn.wodbox

import com.hansimzorn.wodbox.TimeBucket.OVER_45
import com.hansimzorn.wodbox.TimeBucket.UP_TO_10
import com.hansimzorn.wodbox.TimeBucket.UP_TO_20
import com.hansimzorn.wodbox.TimeBucket.UP_TO_30
import com.hansimzorn.wodbox.TimeBucket.UP_TO_45
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterTest {
    // Die Abnahmezahlen gelten für die 31 WODs, mit denen sie aufgestellt wurden.
    private val catalog = testCatalog.copy(wods = testCatalog.wods.filter { it.id in firstEdition })

    private fun hits(vararg equipment: String, filter: Filter = Filter()) =
        catalog.search(filter, UserState(equipment.toSet()))

    private fun names(vararg equipment: String, filter: Filter = Filter()) =
        hits(*equipment, filter = filter).map { it.wod.name }

    private val everything = catalog.equipment.map { it.id }.toTypedArray()

    // Abnahmetabelle aus dem Auftrag

    @Test
    fun `Abnahme nichts ausgewaehlt`() = assertEquals(
        setOf("Durante Core 2", "Suffer in Place", "Super Legs", "Zachary Tellier"),
        names().toSet(),
    )

    @Test
    fun `Abnahme Kettlebell`() = assertEquals(6, names("kettlebell").size)

    @Test
    fun `Abnahme Klimmzugstange und Laufstrecke`() = assertEquals(13, names("pullup_bar", "running").size)

    @Test
    fun `Abnahme Klimmzugstange und Laufstrecke ueber 20 bis 45`() = assertEquals(
        setOf("Loredo", "Palmer", "René", "The Payne Train", "Zachary Tellier"),
        names("pullup_bar", "running", filter = Filter(times = setOf(UP_TO_30, UP_TO_45))).toSet(),
    )

    @Test
    fun `Abnahme Kettlebell und Klimmzugstange bis 20`() = assertEquals(
        6,
        names("kettlebell", "pullup_bar", filter = Filter(times = setOf(UP_TO_10, UP_TO_20))).size,
    )

    // Regeln

    @Test
    fun `alles Equipment und keine Filter zeigt alle WODs`() = assertEquals(31, names(*everything).size)

    @Test
    fun `alle fuenf Zeitstufen zusammen entsprechen keiner Auswahl`() =
        assertEquals(31, names(*everything, filter = Filter(times = TimeBucket.entries.toSet())).size)

    @Test
    fun `Gewichtsweste blockiert nie`() = assertTrue("Riley" in names("running"))

    @Test
    fun `mit Ersatz zeigt genau ein fehlendes Geraet samt Ersatz`() {
        val hits = hits("kettlebell", filter = Filter(withSubstitute = true))
        val angie = hits.single { it.wod.id == "angie" }
        assertEquals("Klimmzugstange", angie.missing?.name)
        assertEquals("Ring Rows oder vorgebeugtes Rudern", angie.missing?.substitute)
        assertNull(hits.single { it.wod.id == "fat-amy" }.missing)
        // Palmer bräuchte Laufstrecke und Klimmzugstange: zwei Geräte fehlen.
        assertTrue(hits.none { it.wod.id == "palmer-keith" })
    }

    @Test
    fun `Werte in einem Filter gelten als ODER und Filter untereinander als UND`() {
        val legsOrCore = names(*everything, filter = Filter(focus = setOf(Focus.LEGS, Focus.CORE)))
        assertTrue("Loredo" in legsOrCore && "Hansen" in legsOrCore)
        val heroesOnly = names(
            *everything,
            filter = Filter(focus = setOf(Focus.CORE), categories = setOf(Category.HERO), times = setOf(UP_TO_20)),
        )
        assertEquals(listOf("Iron Ranger"), heroesOnly)
    }

    @Test
    fun `Format und Personen`() {
        assertEquals(setOf("Danny", "Suffer in Place"), names(*everything, filter = Filter(types = setOf(WodType.AMRAP))).toSet())
        assertEquals(setOf("Lupo", "Suffer in Place"), names(*everything, filter = Filter(participants = setOf(2))).toSet())
    }

    @Test
    fun `Suche findet Namen und Uebungen ohne Akzente Bindestriche und Grossschreibung`() {
        assertEquals(listOf("René"), names(*everything, filter = Filter(query = " rene ")))
        assertEquals(listOf("Omar"), names(*everything, filter = Filter(query = "bar facing")))
        assertEquals(listOf("Lupo"), names(*everything, filter = Filter(query = "Toes-to-Bar")))
    }

    @Test
    fun `Sortierung nach Dauer oder Name`() {
        assertEquals(listOf("Durante Core 2", "Super Legs", "Suffer in Place", "Zachary Tellier"), names())
        val byName = names(*everything, filter = Filter(sort = Sort.NAME))
        assertEquals("Andi", byName.first())
        assertEquals(listOf("Palmer", "René", "Riley"), byName.subList(byName.indexOf("Palmer"), byName.indexOf("Palmer") + 3))
    }

    // Null Treffer: welcher Filter ist schuld?

    @Test
    fun `Schuld ist jeder Filter dessen Wegfall Treffer bringt`() {
        // Über 45 Minuten braucht jedes WOD Equipment; ohne Equipment bleiben kürzere übrig.
        val blame = catalog.blame(Filter(times = setOf(OVER_45)), UserState(emptySet()))
        assertEquals(mapOf(Facet.EQUIPMENT to 4, Facet.TIME to 4), blame)
    }

    @Test
    fun `Schuld bleibt leer wenn erst mehrere Filter zusammen weichen muessen`() {
        val filter = Filter(query = "gibt es nicht", times = setOf(OVER_45), participants = setOf(2))
        assertEquals(emptyMap<Facet, Int>(), catalog.blame(filter, UserState(emptySet())))
    }

    @Test
    fun `Filter entfernen setzt nur diesen zurueck`() {
        val filter = Filter(query = "x", times = setOf(OVER_45), focus = setOf(Focus.CORE))
        assertEquals(filter.copy(times = emptySet()), filter.without(Facet.TIME))
        assertEquals(filter.copy(query = ""), filter.without(Facet.SEARCH))
    }
}
