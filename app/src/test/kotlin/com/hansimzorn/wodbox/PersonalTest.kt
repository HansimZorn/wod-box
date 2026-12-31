package com.hansimzorn.wodbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private var nextId = 0

fun timeResult(wodId: String, seconds: Int, date: String = "2027-01-01", rx: Boolean = true) =
    WorkoutResult("r${nextId++}", wodId, date, seconds = seconds, rx = rx)

fun roundsResult(wodId: String, rounds: Int, reps: Int, date: String = "2027-01-01", rx: Boolean = true) =
    WorkoutResult("r${nextId++}", wodId, date, rounds = rounds, reps = reps, rx = rx)

class PersonalTest {
    private val everything = testCatalog.equipment.map { it.id }.toSet()

    private fun user(vararg results: WorkoutResult, favorites: Set<String> = emptySet(), own: List<Wod> = emptyList()) =
        UserState(everything, favorites, own, results.toList())

    private fun timeOf(id: String, user: UserState) = testCatalog.personalized(user).wods.single { it.id == id }.time

    @Test
    fun `Median der eigenen Zeiten ersetzt die typische Dauer`() {
        val odd = user(timeResult("andi", 1200), timeResult("andi", 1500), timeResult("andi", 3000))
        assertEquals(25.0, timeOf("andi", odd).typicalMin, 0.0)
        assertEquals("25 Min.", timeOf("andi", odd).label())
        val even = user(timeResult("andi", 1200), timeResult("andi", 1260))
        assertEquals("20:30 Min.", timeOf("andi", even).label())
    }

    @Test
    fun `AMRAP und feste Dauer bleiben unveraendert`() {
        assertEquals(20.0, timeOf("cindy", user(roundsResult("cindy", 15, 3))).typicalMin, 0.0)
        assertEquals(30.0, timeOf("chelsea", user(timeResult("chelsea", 600))).typicalMin, 0.0)
    }

    @Test
    fun `eigene Zeit wirkt im Zeitfilter`() {
        val user = user(timeResult("fran", 11 * 60))
        val hits = testCatalog.personalized(user).search(Filter(times = setOf(TimeBucket.UP_TO_10)), user)
        assertEquals(false, hits.any { it.wod.id == "fran" })
    }

    @Test
    fun `Bestwert ist die kuerzeste Zeit oder die meisten Runden und Rx geht vor`() {
        val slowRx = timeResult("fran", 400)
        val fastScaled = timeResult("fran", 200, rx = false)
        assertEquals(slowRx, listOf(slowRx, fastScaled).best())
        assertEquals(fastScaled, listOf(fastScaled, timeResult("fran", 300, rx = false)).best())
        val better = roundsResult("cindy", 17, 4)
        assertEquals(better, listOf(roundsResult("cindy", 17, 2), better, roundsResult("cindy", 16, 29)).best())
        assertNull(emptyList<WorkoutResult>().best())
    }

    @Test
    fun `Ergebnis als Text`() {
        assertEquals("3:07", timeResult("fran", 187).score())
        assertEquals("1:02:05", timeResult("murph", 3725).score())
        assertEquals("17 Runden + 4", roundsResult("cindy", 17, 4).score())
        assertEquals("17 Runden", roundsResult("cindy", 17, 0).score())
    }

    @Test
    fun `nur Favoriten und noch nie gemacht`() {
        val user = user(timeResult("fran", 300), favorites = setOf("fran", "grace"))
        assertEquals(
            setOf("fran", "grace"),
            testCatalog.search(Filter(favoritesOnly = true), user).map { it.wod.id }.toSet(),
        )
        assertEquals(
            listOf("grace"),
            testCatalog.search(Filter(favoritesOnly = true, neverDone = true), user).map { it.wod.id },
        )
        assertEquals(mapOf(Facet.NEVER_DONE to 1, Facet.FAVORITES to 80), testCatalog.blame(
            Filter(favoritesOnly = true, neverDone = true),
            user(timeResult("fran", 300), favorites = setOf("fran")),
        ))
    }

    @Test
    fun `zuletzt gemacht steht oben und nie gemachte folgen nach Name`() {
        val user = user(timeResult("fran", 300, "2027-01-02"), timeResult("grace", 200, "2027-02-01"))
        val order = testCatalog.search(Filter(sort = Sort.LAST_DONE), user).map { it.wod.id }
        assertEquals(listOf("grace", "fran", "amanda"), order.take(3))
    }

    @Test
    fun `eigene WODs erscheinen in der Kategorie Eigene`() {
        val mine = wod("fran").copy(id = "1b4e28ba-2fa1-11d2-883f-0016d3cca427", category = Category.CUSTOM)
        val user = user(own = listOf(mine))
        val hits = testCatalog.personalized(user).search(Filter(categories = setOf(Category.CUSTOM)), user)
        assertEquals(listOf(mine.id), hits.map { it.wod.id })
    }
}
