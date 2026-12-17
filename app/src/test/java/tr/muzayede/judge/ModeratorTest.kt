package tr.muzayede.judge

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.muzayede.engine.Engine
import tr.muzayede.engine.Phase
import kotlin.random.Random

class ModeratorTest {
    private val breakfast = Category(
        "Kahvaltı menüsü",
        listOf(
            listOf("Menemen", "Çay", "Peynir", "Simit", "Bal", "Sucuk", "Reçel", "Domates"),
            listOf("Omlet", "Kaymak", "Zeytin", "Börek", "Krep", "Süt", "Muz", "Lor"),
            listOf("Çorba", "Pilav", "Mantı", "Çikolata", "Avokado", "Tost", "Turşu", "Armut"),
            listOf("Lahmacun", "Hamsi tava", "Kebap", "Döner", "Kokoreç", "Sarma", "Pide", "Paça")
        ),
        listOf(Criterion("Kahvaltıya uygunluk", 30), Criterion("Lezzet", 30),
            Criterion("Çeşitlilik", 20), Criterion("Menü bütünlüğü", 20))
    )
    private val offline = Moderator(null, Random(26))
    private val rosters = listOf(listOf("Omlet", "Süt"), listOf("Bal", "Çay"))

    @Test fun rule15_noBudgetSpendIdentityOrHistoryInJudgement() = runBlocking {
        fun finished(budget: Int, price: Int, names: List<String>): tr.muzayede.engine.Game {
            val game = Engine.start(names, budget, 1, breakfast.title, listOf("Menemen", "Kokoreç"), Random(8))
            val bid = Engine.bid(game, price, game.revision)
            return Engine.sell(bid, bid.revision)
        }
        val first = finished(10, 10, listOf("Oyuncu 1", "Oyuncu 2"))
        val second = finished(100, 3, listOf("Deniz", "Ece"))
        assertEquals(Phase.FINISHED, first.phase)
        assertEquals(Phase.FINISHED, second.phase)
        assertNotEquals(first.balances, second.balances)
        assertEquals(first.rosters, second.rosters)
        assertEquals(offline.judge(breakfast, first.rosters), offline.judge(breakfast, second.rosters))
        val fake = FakeAI()
        val online = Moderator(fake)
        online.judge(breakfast, first.rosters)
        online.judge(breakfast, second.rosters)
        assertEquals(fake.requests.first(), fake.requests.last())
        val request = Json.encodeToString(fake.requests.first())
        listOf("Oyuncu 1", "Oyuncu 2", "budget", "price", "wins", "sales", "groups").forEach {
            assertFalse(request.contains(it))
        }
    }

    @Test fun balancedPoolSelectsAllNewNamesBeforeReusingAny() = runBlocking {
        for (count in 2..20 step 2) {
            val first = offline.plan(breakfast.title, breakfast, emptyList(), count, emptySet())
            val next = offline.plan(breakfast.title, breakfast, emptyList(), count, first.pool.toSet())
            assertFalse(first.online)
            assertEquals(count, first.pool.toSet().size)
            assertEquals(count, next.pool.toSet().size)
            assertEquals(minOf(32, count * 2), (first.pool + next.pool).toSet().size)
            if (count >= 4) {
                assertTrue(breakfast.groups.all { group -> first.pool.any { it in group } })
            }
        }
    }

    @Test fun offlineIsIndependentOfRosterOrderAndSide() = runBlocking {
        val a = offline.judge(breakfast, rosters)
        val b = offline.judge(breakfast, rosters.map { it.reversed() }.reversed())
        assertFalse(a.online)
        assertEquals(a.reviews, b.reviews.reversed())
        assertTrue(a.reviews[1].total > a.reviews[0].total)
        a.reviews.forEach { review -> assertTrue(review.total in 0..100) }
    }

    @Test fun onlineIsAnonymousAndSideIndependent() = runBlocking {
        val fake = FakeAI()
        val moderator = Moderator(fake)
        val a = moderator.judge(breakfast, rosters)
        val b = moderator.judge(breakfast, rosters.map { it.reversed() }.reversed())
        assertTrue(a.online && b.online)
        assertEquals(fake.requests.first(), fake.requests.last())
        assertEquals(a.reviews, b.reviews.reversed())
        assertEquals(90, a.reviews[1].total)
    }

    @Test fun invalidAiCannotPoisonPoolOrScores() = runBlocking {
        val invalid = object : FakeAI() {
            override suspend fun plan(request: PoolRequest) =
                PoolResponse(List(4) { listOf("Aynı ürün") }, breakfast.criteria)
            override suspend fun judge(request: JudgeRequest) =
                JudgeResponse(List(2) { Review(listOf(31, 30, 20, 19), "A", "B", "C") })
        }
        val moderator = Moderator(invalid)
        val plan = moderator.plan(breakfast.title, breakfast, emptyList(), 4, emptySet())
        assertFalse(plan.online)
        assertEquals(4, plan.pool.distinct().size)
        assertEquals(offline.judge(breakfast, rosters), moderator.judge(breakfast, rosters))
    }

    @Test fun customPlanUsesServerOrManualNames() = runBlocking {
        val plan = Moderator(FakeAI()).plan("Yemek", null, emptyList(), 4, emptySet())
        assertTrue(plan.online)
        assertEquals(4, plan.pool.size)
        val names = listOf("İncir", "incir", "Kek", "Çorba", "Su")
        val a = offline.plan("Yemek", null, names, 4, emptySet())
        val b = offline.plan("Yemek", null, names.drop(1).plus("İncir"), 4, emptySet())
        assertFalse(a.online)
        assertEquals(4, a.pool.size)
        val lists = listOf(a.pool.take(2), a.pool.takeLast(2))
        assertEquals(offline.judge(a.category, lists), offline.judge(b.category, lists))
    }

    @Test fun insufficientCustomChoicesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { offline.plan("Meyve", null, listOf("İncir", " incir "), 2, emptySet()) }
        }
    }

    @Test fun cancellationIsPropagated() {
        val fake = object : FakeAI() {
            override suspend fun judge(request: JudgeRequest): JudgeResponse = throw CancellationException()
        }
        assertThrows(CancellationException::class.java) {
            runBlocking { Moderator(fake).judge(breakfast, rosters) }
        }
    }

    @Test fun endpointMustBeSecureOrDisabled() {
        assertTrue(Moderator.validEndpoint(""))
        assertTrue(Moderator.validEndpoint("https://example.org/muzayede"))
        listOf("http://example.org", "https://", "https://user:pass@host", "https://example.org/api?key=123",
            "https://example.org/#a", "file:///tmp/example").forEach {
            assertFalse(Moderator.validEndpoint(it))
        }
    }

    private open inner class FakeAI : AIService {
        val requests = mutableListOf<JudgeRequest>()
        override suspend fun plan(request: PoolRequest) =
            PoolResponse(breakfast.groups.map { it.take(1) }, breakfast.criteria)

        override suspend fun judge(request: JudgeRequest): JudgeResponse {
            requests.add(request)
            return JudgeResponse(listOf(
                Review(listOf(25, 25, 20, 20), "Kadro", "Renk", "Tatlı"),
                Review(listOf(20, 20, 15, 10), "Uyum", "Denge", "Tuzlu")
            ))
        }
    }
}
