package com.hansimzorn.wodbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DraftTest {
    private val valid = Draft(
        name = " Garage ", minutes = "12",
        blocks = listOf(DraftBlock(rounds = "3", items = listOf(DraftItem(amount = "1,5", unit = Item.Unit.MILES, movement = "Run"), DraftItem()))),
    )

    @Test
    fun `gueltiger Entwurf wird zum eigenen WOD`() {
        val wod = valid.toWod()
        assertEquals("Garage", wod.name)
        assertEquals(Category.CUSTOM, wod.category)
        assertEquals(12.0, wod.time.typicalMin, 0.0)
        assertEquals(TimeBasis.ESTIMATE, wod.time.basis)
        assertEquals(3, wod.blocks.single().rounds)
        assertEquals(listOf(Item(1.5, Item.Unit.MILES, "Run")), wod.blocks.single().items)
        assertNotEquals(valid.toWod().id, wod.id)
    }

    @Test
    fun `Pflichtangaben werden einzeln benannt`() {
        assertEquals(emptyList<String>(), valid.problems())
        assertEquals(
            listOf("Name fehlt", "Dauer in Minuten fehlt", "Mindestens eine Übung fehlt"),
            Draft().problems(),
        )
        assertEquals(listOf("Dauer in Minuten fehlt"), valid.copy(minutes = "0").problems())
        assertEquals(
            listOf("Menge „viele“ ist keine Zahl"),
            valid.copy(blocks = listOf(DraftBlock(items = listOf(DraftItem(amount = "viele", movement = "Burpee"))))).problems(),
        )
        assertEquals(
            listOf("Bei einer Menge fehlt die Übung"),
            valid.copy(blocks = valid.blocks + DraftBlock(items = listOf(DraftItem(amount = "10")))).problems(),
        )
    }

    @Test
    fun `AMRAP bekommt eine feste Dauer`() {
        val wod = valid.copy(type = WodType.AMRAP).toWod()
        assertEquals(12, wod.durationMin)
        assertEquals(TimeBasis.FIXED, wod.time.basis)
        assertNull(valid.toWod().durationMin)
    }

    @Test
    fun `Kopie eines Katalog-WODs behaelt Aufbau und Gewichte`() {
        for (source in testCatalog.wods) {
            val copy = Draft.copyOf(source).toWod()
            assertNotEquals(source.id, copy.id)
            assertEquals(source.name, source.blocks, copy.blocks)
            assertEquals(source.equipment, copy.equipment)
            assertEquals(source.optionalEquipment, copy.optionalEquipment)
            assertEquals(source.durationMin, copy.durationMin)
            assertEquals(source.timeCapMin, copy.timeCapMin)
            assertEquals(source.participants, copy.participants)
            assertEquals(source.time.typicalMin, copy.time.typicalMin, 0.0)
        }
    }

    @Test
    fun `Bearbeiten behaelt die ID`() {
        val wod = valid.toWod()
        assertEquals(wod.id, Draft.edit(wod).copy(name = "Neu").toWod().id)
    }
}
