package com.hansimzorn.wodbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatTest {
    @Test
    fun `unsichere Zeiten bekommen ein ca`() {
        assertEquals("ca. 28 Min.", wod("andi").time.label())
        assertEquals("19 Min.", wod("angie").time.label())
        assertEquals("20 Min.", wod("danny").time.label())
    }

    @Test
    fun `Spannen zeigen Bruchteile als Minuten und Sekunden`() {
        assertEquals("16–24 Min.", rangeLabel(16.0, 24.0))
        assertEquals("15:00–18:45 Min.", rangeLabel(15.0, 18.75))
        assertEquals("13:36–26:30 Min.", rangeLabel(13.6, 26.5))
        assertEquals("24 Min.", rangeLabel(24.0, 24.0))
    }

    @Test
    fun `Mengen tragen ihre Einheit`() {
        val riley = wod("riley").blocks.single().items
        assertEquals("1,5 Meilen", riley[0].amountLabel())
        assertEquals("150", riley[1].amountLabel())
        assertEquals("800 m", wod("palmer-keith").blocks[0].items[0].amountLabel())
        assertEquals("1 Meile", wod("murph").blocks[0].items[0].amountLabel())
        assertEquals("", wod("fran").blocks[0].items[0].amountLabel())
        assertEquals("60 s", wod("durante-core-2").blocks[0].items[3].amountLabel())
    }

    @Test
    fun `Blockueberschrift nennt Name und Runden`() {
        val palmer = wod("palmer-keith").blocks
        assertEquals("Buy-In", palmer[0].heading())
        assertEquals("5 Runden", palmer[1].heading())
        assertEquals("Cindy, 4 Runden", wod("the-payne-train").blocks[3].heading())
        assertNull(wod("angie").blocks[0].heading())
        assertEquals("21-15-9", wod("fran").blocks[0].heading())
    }

    @Test
    fun `Zeitstufen haben ihre Grenze jeweils oben`() {
        assertEquals(TimeBucket.UP_TO_10, TimeBucket.of(10.0))
        assertEquals(TimeBucket.UP_TO_20, TimeBucket.of(10.1))
        assertEquals(TimeBucket.UP_TO_20, TimeBucket.of(20.0))
        assertEquals(TimeBucket.UP_TO_30, TimeBucket.of(30.0))
        assertEquals(TimeBucket.UP_TO_45, TimeBucket.of(45.0))
        assertEquals(TimeBucket.OVER_45, TimeBucket.of(45.5))
    }

    @Test
    fun `Uebungszeile mit Menge Schema oder Maximum`() {
        assertEquals("20 Pull-up", wod("candy").blocks[0].let { it.line(it.items[0]) })
        assertEquals("Thruster", wod("fran").blocks[0].let { it.line(it.items[0]) })
        assertEquals("Max. Pull-up", wod("nicole").blocks[0].let { it.line(it.items[1]) })
    }
}
