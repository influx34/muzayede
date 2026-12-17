package tr.muzayede.engine

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class EngineTest {
    private val players = listOf("İpek", "Çağrı")
    private val category = "Kahvaltı menüsü"

    private fun game(budget: Int = 20, capacity: Int = 5, seed: Int = 7): Game =
        Engine.start(players, budget, capacity, category,
            List(2 * capacity) { "Ürün ${it + 1}" }, Random(seed))

    private fun Game.offer(price: Int) = Engine.bid(this, price, revision)
    private fun Game.accept() = Engine.sell(this, revision)
    private fun Game.assign(player: Int) = Engine.give(this, player, revision)
    private fun Game.sellTo(player: Int, price: Int): Game {
        val open = if (turn == player) this else offer(1)
        val highest = open.offer(price)
        assertEquals(player, highest.leader)
        assertEquals(price, highest.high)
        return highest.accept()
    }

    @Test fun k01_kuraRastgeleKaynakKullanirVeIkiOyuncuDaBaslayabilir() {
        val starters = (1..100).map { seed ->
            val g = game(seed = seed)
            assertEquals(Random(seed).nextInt(2), g.starter)
            assertEquals(g.starter, g.turn)
            g.starter
        }
        assertEquals(setOf(0, 1), starters.toSet())
    }

    @Test fun k02_ilkTeklifHakkiKazananKimOlursaOlsunDegisir() {
        var g = game()
        val first = g.starter
        repeat(4) { i ->
            g = g.sellTo(first, 2)
            assertEquals((first + i + 1) % 2, g.starter)
            assertEquals(g.starter, g.turn)
            assertEquals(listOf(0, 0), g.bids)
            assertEquals(1, g.minimum)
        }
    }

    @Test fun k03_esitDusukVeSifirTeklifEngellenir() {
        val start = game()
        assertSame(start, start.offer(0))
        val g = start.offer(3)
        assertSame(g, g.offer(3))
        assertSame(g, g.offer(2))
        assertEquals(4, g.minimum)
        assertEquals(4, g.offer(4).high)
    }

    @Test fun k04_teklifGuncelBakiyeyiAsamaz() {
        val first = game()
        assertSame(first, first.offer(21))
        val second = first.offer(19).accept().offer(1)
        assertEquals(1, second.balances[second.turn])
        assertFalse(second.canBid)
        assertSame(second, second.offer(2))
        assertTrue(second.canSell)
    }

    @Test fun k05_ilkTeklifSatisaYeter() {
        val first = game()
        assertFalse(first.canSell)
        assertSame(first, first.accept())
        val g = first.offer(1)
        assertTrue(g.canSell)
        assertEquals(first.turn, g.leader)
        assertEquals(1 - first.turn, g.turn)
        val sold = g.accept()
        assertEquals(listOf(g.current), sold.rosters[first.turn])
        assertEquals(19, sold.balances[first.turn])
        assertFalse(sold.canSell)
        assertNull(sold.leader)
    }

    @Test fun k06_tekliflerUcretsizSadeceKazananSonBedeliOder() {
        val first = game()
        val g = first.offer(2).offer(4).offer(7)
        assertEquals(first.balances, g.balances)
        assertEquals(7, g.bids[first.turn])
        assertEquals(4, g.bids[1 - first.turn])
        val sold = g.accept()
        assertEquals(13, sold.balances[first.turn])
        assertEquals(20, sold.balances[1 - first.turn])
    }

    @Test fun k07_butcesiKalanDagitimHakkiniAlir() {
        val first = game()
        val g = first.offer(20).accept()
        assertEquals(Phase.DISTRIBUTION, g.phase)
        assertEquals(1 - first.turn, g.distributor)
        assertFalse(g.canBid)
        assertFalse(g.canSell)
        assertSame(g, g.offer(1))
        assertSame(g, g.accept())
    }

    @Test fun k08_kendineAlmakBirPuan() {
        val g = game().offer(20).accept()
        val owner = requireNotNull(g.distributor)
        val next = g.assign(owner)
        assertEquals(19, next.balances[owner])
        assertEquals(0, next.balances[1 - owner])
        assertEquals(listOf(g.current), next.rosters[owner])
        assertEquals(owner, next.distributor)
    }

    @Test fun k09_rakibeVermekUcretsiz() {
        val g = game().offer(20).accept()
        val rival = 1 - requireNotNull(g.distributor)
        val next = g.assign(rival)
        assertEquals(g.balances, next.balances)
        assertEquals(g.pool.take(2), next.rosters[rival])
        assertEquals(g.pool[2], next.current)
    }

    @Test fun k10_doluKontenjandaYeniTeklifVeAktarimYok() {
        val finished = game(capacity = 1).offer(2).accept()
        assertEquals(Phase.FINISHED, finished.phase)
        assertFalse(finished.canBid)
        assertFalse(finished.canSell)
        assertSame(finished, finished.offer(3))
        assertSame(finished, finished.accept())
        assertSame(finished, finished.assign(0))
        assertSame(finished, finished.assign(1))
    }

    @Test fun k11_altinciSatistaDortUrunBirAndaUcretsizAktarilir() {
        var g = game()
        for (i in 0..4) g = g.sellTo(if (i == 1) 1 else 0, 2)
        val before = g.balances
        // Filling the last slot takes priority even when spending the last point.
        val end = g.sellTo(0, before[0])
        assertEquals(Phase.FINISHED, end.phase)
        assertEquals(listOf(0, before[1]), end.balances)
        assertEquals(listOf(g.pool[1]) + g.pool.drop(6), end.rosters[1])
        assertEquals(listOf(5, 5), end.rosters.map { it.size })
        assertNull(end.current)
        assertNull(end.distributor)
    }

    @Test fun k12_ikiButceSifirsaOrtakKararlaUcretsizDagitilir() {
        val g = game(budget = 1, capacity = 4).offer(1).accept()
        val shared = g.assign(requireNotNull(g.distributor))
        assertEquals(Phase.SHARED, shared.phase)
        assertEquals(listOf(0, 0), shared.balances)
        assertNull(shared.distributor)
        assertFalse(shared.canBid)
        val mid = shared.assign(1).assign(0)
        assertEquals(shared.pool[2], mid.rosters[1].last())
        assertEquals(shared.pool[3], mid.rosters[0].last())
        val end = mid.assign(1).assign(1)
        assertEquals(Phase.FINISHED, end.phase)
        assertEquals(listOf(0, 0), end.balances)
        assertEquals(shared.pool.takeLast(2), end.rosters[0].takeLast(2))
    }

    @Test fun k13_havuzTamKontenjanKadarEssizUrunIcerir() {
        for (size in 1..10) assertEquals(2 * size, game(capacity = size).pool.size)
        fun invalid(pool: List<String>) = runCatching {
            Engine.start(players, 20, 1, category, pool)
        }.exceptionOrNull() is IllegalArgumentException
        assertTrue(invalid(listOf("Çay")))
        assertTrue(invalid(listOf("Çay", "Bal", "Süt")))
        assertTrue(invalid(listOf("Çay", " çay ")))
        assertTrue(invalid(listOf("", "Bal")))
    }

    @Test fun k14_yenidenAcarkenSiraHavuzTekliflerVeSatislarKorunur() {
        val open = game().offer(4).accept().offer(2).offer(3)
        val distribution = game(budget = 1).offer(1).accept()
        val shared = distribution.assign(requireNotNull(distribution.distributor))
        val end = shared.assign(0).assign(0).assign(0).assign(0)
        for (g in listOf(game(), open, distribution, shared, end)) {
            val restored = Json.decodeFromString<Game>(Json.encodeToString(g))
            assertEquals(g, restored)
            assertEquals(g.phase, restored.phase)
            assertEquals(g.current, restored.current)
            assertEquals(g.rosters, restored.rosters)
            assertEquals(g.balances, restored.balances)
            assertEquals(g.turn, restored.turn)
            assertEquals(g.accept(), restored.accept())
            assertEquals(g.assign(1), restored.assign(1))
        }
    }

    @Test fun eskiSurumdenGelenDokunuslarVeYanlisModReddedilir() {
        val first = game()
        assertSame(first, first.assign(0))
        val bid = first.offer(20)
        assertSame(bid, Engine.sell(bid, first.revision))
        val sold = bid.accept()
        assertSame(sold, Engine.sell(sold, bid.revision))
        assertSame(sold, sold.assign(2))
        assertSame(sold, sold.assign(-1))
        val given = sold.assign(0)
        assertSame(given, Engine.give(given, 0, sold.revision))
        val newOffer = first.offer(1)
        assertSame(newOffer, Engine.bid(newOffer, 2, first.revision))
    }

    @Test fun dagitimdaDolanKontenjanKalanButcedenOnceliklidir() {
        val g = game(capacity = 3).offer(20).accept()
        val owner = requireNotNull(g.distributor)
        val rival = 1 - owner
        val gifted = g.assign(rival).assign(rival)
        assertEquals(Phase.FINISHED, gifted.phase)
        assertEquals(20, gifted.balances[owner])
        assertEquals(g.pool.drop(3), gifted.rosters[owner])
        val bought = g.assign(owner).assign(owner).assign(owner)
        assertEquals(Phase.FINISHED, bought.phase)
        assertEquals(17, bought.balances[owner])
        assertEquals(g.pool.drop(4), bought.rosters[rival].drop(1))
    }

    @Test fun binRastgeleOyunButceKontenjanVeHavuzuKorur() {
        val rng = Random(2026)
        repeat(1_000) { seed ->
            var g = game(rng.nextInt(1, 1000), rng.nextInt(1, 11), seed)
            while (g.phase != Phase.FINISHED) {
                val previous = g
                val oldBalances = g.balances
                val variant = g.phase
                val next = when (variant) {
                    Phase.AUCTION -> if (g.canSell && (!g.canBid || rng.nextBoolean())) {
                        g.accept()
                    } else {
                        g.offer(rng.nextInt(g.minimum, oldBalances[g.turn] + 1))
                    }
                    Phase.SHARED, Phase.DISTRIBUTION -> g.assign(rng.nextInt(2))
                    Phase.FINISHED -> error("Oyun zaten bitti")
                }
                assertEquals(previous.revision + 1, next.revision)
                assertTrue(next.revision <= (next.budget + 1) * next.pool.size)
                assertTrue(next.index >= previous.index)
                val balances = next.balances
                val rosters = next.rosters
                val expectedPrice = when {
                    next.index == previous.index -> 0
                    variant == Phase.AUCTION -> previous.high
                    variant == Phase.SHARED -> 0
                    previous.current in rosters[requireNotNull(previous.distributor)] -> 1
                    else -> 0
                }
                assertEquals(expectedPrice, oldBalances.sum() - balances.sum())
                for (p in 0..1) {
                    assertTrue(balances[p] in 0..oldBalances[p])
                    assertTrue(rosters[p].size <= next.capacity)
                    assertEquals(previous.rosters[p], rosters[p].take(previous.rosters[p].size))
                }
                val acquired = rosters.flatten()
                assertEquals(next.index, acquired.size)
                assertEquals(next.pool.take(next.index).toSet(), acquired.toSet())
                g = next
            }
            assertEquals(g.pool.size, g.index)
            assertTrue(g.rosters.all { it.size == g.capacity })
        }
    }
}
