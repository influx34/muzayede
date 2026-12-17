package tr.muzayede.judge

import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class LineupModelTest {
    private val root = listOf(File("."), File("..")).first { File(it, "app/src/main/assets").isDirectory }
    private val assets = File(root,"app/src/main/assets")
    private val catalog = listOf("categories.json", "categories_en.json").flatMap {
        Json.decodeFromString<List<Category>>(File(assets,it).readText())
    }
    private val file = File(assets,LineupModel.FILE)
    private val model = requireNotNull(LineupModel.load(file.inputStream()))

    @Test fun trainerAndKotlinAgreeOnAllCatalogs() {
        val expected = File(root,"training/parity.csv").readLines().drop(1)
        assertEquals(420,expected.size)
        expected.chunked(2).forEachIndexed { index, lines ->
            val cat = catalog[index]
            val sorted = cat.groups.flatten().sorted()
            val rows = lines.map { it.split(",") }
            val picks = rows.map { row ->
                assertEquals(index,row[0].toInt())
                row[1].split(" ").map { sorted[it.toInt()] }
            }
            val result = requireNotNull(model.review(cat,picks))
            assertTrue(result.onDevice && !result.online)
            result.reviews.forEachIndexed { i, review ->
                assertEquals(cat.title,rows[i][2],review.scores.joinToString(" "))
            }
        }
    }

    @Test fun allCapacitiesAreBoundedAndIndependentOfSeatOrderAndHiddenTiers() = runBlocking {
        val random = Random(995)
        for (category in catalog) {
            val moderator = Moderator(null,random,category.language,model)
            for (capacity in 1..10) {
                val pool = category.groups.flatten().shuffled(random).take(2*capacity)
                val picks = pool.chunked(capacity)
                val result = moderator.judge(category,picks)
                assertTrue(category.title, result.onDevice && !result.online)
                val swapped = moderator.judge(category.copy(groups=category.groups.flatten()
                    .shuffled(random).chunked(8)), picks.reversed().map { it.reversed() })
                assertEquals(result.reviews,swapped.reviews.reversed())
                for (i in 0..1) {
                    val review = result.reviews[i]
                    assertTrue(review.total in 0..100)
                    assertTrue(review.scores.size == 4)
                    assertTrue(review.scores.indices.all { review.scores[it] in 0..category.criteria[it].weight })
                    assertFalse(Json.encodeToString(review).contains("comment"))
                }
            }
        }
    }

    @Test fun scoresAreBlindToPriorWinsAndAuctionPrices() = runBlocking {
        val cat = catalog[1]
        val sides = listOf(listOf("Menemen","Demli çay","Sıcak simit","Beyaz peynir","Siyah zeytin"),
            listOf("Kokoreç","Sarımsaklı mantı","İskender kebap","Acılı çiğ köfte","Hamsi tava"))
        val gamePool = sides[0].zip(sides[1]).flatMap { listOf(it.first,it.second) }
        val moderator = Moderator("", "tr",model)
        suspend fun play(budget:Int, bid:Int): Verdict {
            var g = tr.muzayede.engine.Engine.start(listOf("A","B"),budget,5,cat.title,gamePool,Random(23))
            while (g.canBid) {
                g = tr.muzayede.engine.Engine.bid(g,bid,g.revision)
                g = tr.muzayede.engine.Engine.sell(g,g.revision)
            }
            return moderator.judge(cat,g.rosters)
        }
        val verdict = play(20,1)
        assertTrue(verdict.onDevice)
        assertEquals(verdict,play(999,37))
        val reviews = moderator.judge(cat,sides).reviews
        assertTrue(reviews[0].total > reviews[1].total)
        assertEquals(verdict, Json.decodeFromString<Verdict>(Json.encodeToString(verdict)))
        assertFalse(Json.decodeFromString<Verdict>("""{"reviews":[],"online":false}""").onDevice)
    }

    @Test fun corruptionUnknownItemsAndCustomListsFallBackForBothSeats() = runBlocking {
        val bytes = file.readBytes()
        assertNull(LineupModel.load(bytes.copyOf(100).inputStream()))
        bytes[123] = (bytes[123].toInt() xor 3).toByte()
        assertNull(LineupModel.load(bytes.inputStream()))
        val cat=catalog[105]
        val picks = cat.groups.first().take(4).chunked(2)
        val moderator=Moderator("", "en", model)
        assertFalse(moderator.judge(cat.copy(title = "New"), picks).onDevice)
        val altered=cat.criteria.mapIndexed { i,c -> if(i==0)c.copy(name="Changed") else c }
        assertFalse(moderator.judge(cat.copy(criteria=altered), picks).onDevice)
        assertFalse(moderator.judge(cat,listOf(picks[0],listOf("New","Newer"))).onDevice)
        val custom=moderator.plan(cat.title,null,cat.groups.flatten(),4,emptySet())
        assertFalse(moderator.judge(custom.category,picks).onDevice)
        val unavailable = object: AIService {
            override suspend fun plan(request: PoolRequest): PoolResponse = throw java.io.IOException()
        }
        assertTrue(Moderator(unavailable,language = "en",model = model).judge(cat,picks).onDevice)
        assertFalse(Moderator("", "en").judge(cat,picks).onDevice)
    }
}
