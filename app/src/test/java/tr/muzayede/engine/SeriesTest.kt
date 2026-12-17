package tr.muzayede.engine

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.muzayede.judge.Review
import tr.muzayede.judge.Verdict

class SeriesTest {
    private val players = listOf("Oyuncu 1", "Oyuncu 2")
    private val series = Series(players, 20, 1)

    private fun round(
        a: Int,
        b: Int,
        time: Long,
        names: List<String> = players,
        budget: Int = 20,
        capacity: Int = 1,
        complete: Boolean = true
    ): Round {
        var game = Engine.start(names, budget, capacity, "Kategori $time",
            List(2 * capacity) { "Seçenek $it" })
        if (complete) {
            // Alternating one-point sales leave the last item for a free transfer.
            repeat(2 * capacity - 1) {
                game = Engine.bid(game, 1, game.revision)
                game = Engine.sell(game, game.revision)
            }
            assertEquals(Phase.FINISHED, game.phase)
        }
        fun review(points: Int) = Review(
            List(4) { points / 4 + if (it < points % 4) 1 else 0 }
        )
        return Round(game, Verdict(listOf(review(a), review(b)), false), time)
    }

    @Test fun bosSeriVeBerabereTurGalibiyetGetirmez() {
        assertEquals(listOf(0, 0), series.best)
        assertNull(series.champion)
        val even = round(84, 84, 1)
        assertNull(even.winner)
        val played = series.add(even)
        assertEquals(listOf(0, 0), played.wins)
        assertEquals(listOf(84, 84), played.best)
        assertNull(played.champion)
        assertEquals(listOf(even), played.rounds)
    }

    @Test fun esitSeriyiFinalTuruBozarEnYuksekPuanDegilGalibiyetSayisiBelirler() {
        val tied = series.add(round(100, 10, 1)).add(round(64, 65, 2))
        assertEquals(listOf(1, 1), tied.wins)
        assertNull(tied.champion)
        val final = tied.add(round(79, 80, 3))
        assertEquals(listOf(1, 2), final.wins)
        assertEquals(listOf(100, 80), final.best)
        assertEquals(1, final.champion)
        assertEquals(listOf(79, 80), final.rounds.last().scores)
    }

    @Test fun ayniTurIkiKezEklenemez() {
        val first = series.add(round(91, 74, 7))
        assertSame(first, first.add(round(11, 100, 7)))
        assertEquals(0, first.champion)
        assertEquals(listOf(1, 0), first.wins)
    }

    @Test fun farkliOyuncuButceKontenjanVeBitmemisOyunReddedilir() {
        val invalid = listOf(
            round(82, 31, 1, names = players.reversed()),
            round(12, 44, 2, budget = 15),
            round(60, 29, 3, capacity = 2),
            round(90, 80, 4, complete = false)
        )
        invalid.forEach {
            assertSame(series, series.add(it))
            assertTrue(runCatching { series.copy(rounds = listOf(it)) }.isFailure)
        }
    }

    @Test fun besTurlukSeriAynenYuklenirVeDevamEdebilir() {
        val played = series.add(round(98, 80, 1)).add(round(12, 85, 2))
            .add(round(70, 0, 3)).add(round(90, 67, 4)).add(round(57, 100, 5))
        val restored = Json.decodeFromString<Series>(Json.encodeToString(played))
        assertEquals(played, restored)
        assertEquals(listOf(3, 2), restored.wins)
        assertEquals(listOf(98, 100), restored.best)
        assertEquals(0, restored.champion)
        assertEquals((1..5).map { "Kategori $it" }, restored.rounds.map { it.game.category })
        assertNull(restored.add(round(0, 1, 6)).champion)
    }

    @Test fun oneExtraRoundOnlyAfterRegulationTie() {
        val two = series.copy(roundLimit = 2)
        val a = two.add(round(94, 70, 1))
        assertTrue(!a.atLimit && !a.canBreakTie)
        val tied = a.add(round(70, 75, 2))
        assertTrue(tied.atLimit && tied.canBreakTie && !tied.extraPlayed)
        val restored = Json.decodeFromString<Series>(Json.encodeToString(tied))
        assertTrue(restored.canBreakTie)
        val decisive = restored.add(round(90, 60, 3))
        assertTrue(decisive.extraPlayed && !decisive.canBreakTie)
        assertEquals(0, decisive.champion)
        val even = restored.add(round(91, 91, 3))
        assertTrue(even.extraPlayed && !even.canBreakTie)
        assertNull(even.champion)
        for (finished in listOf(decisive, even)) assertSame(finished, finished.add(round(90, 80, 4)))
    }

    @Test fun leadersCannotExtendAndScheduledDrawsCount() {
        val done = series.copy(roundLimit = 2).add(round(64, 65, 1)).add(round(80, 80, 2))
        assertTrue(done.atLimit && !done.canBreakTie)
        assertSame(done, done.add(round(99, 77, 3)))
        assertTrue(runCatching { done.copy(rounds = done.rounds + round(99, 77, 3)) }.isFailure)
        val odd = series.copy(roundLimit = 3).add(round(80, 80, 1)).add(round(90, 80, 2)).add(round(70, 95, 3))
        assertTrue(odd.canBreakTie)
        assertTrue(runCatching { series.copy(roundLimit = 100) }.isFailure)
        assertEquals(0, Json.decodeFromString<Series>(Json.encodeToString(series)).roundLimit)
    }
}
