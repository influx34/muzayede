package tr.muzayede.judge

import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class EnglishModeratorTest {
    private val english = Category(
        "Breakfast menu",
        listOf(listOf("Eggs"), listOf("Toast"), listOf("Avocado"), listOf("Lasagna")),
        listOf(Criterion("Breakfast fit", 30), Criterion("Flavor", 30),
            Criterion("Variety", 20), Criterion("Menu balance", 20)),
        "en"
    )

    @Test fun allEnglishCategoriesCanBePlayedAtEveryCapacity() = runBlocking {
        val catalog = sequenceOf("src/main/assets", "app/src/main/assets")
            .map { File(it, "categories_en.json") }.first { it.isFile }
            .let { Json.decodeFromString<List<Category>>(it.readText()) }
        assertEquals(105, catalog.size)
        assertEquals(catalog.size, catalog.distinctBy { it.title.key("en") }.size)
        val judge = Moderator(null, Random(21), "en")
        catalog.forEach { category ->
            val title = category.title
            assertEquals(title, "en", category.language)
            assertTrue(title, title.validLabel(100))
            assertTrue(title, category.criteria.validCriteria("en"))
            assertEquals(title, listOf(8,8,8,8), category.groups.map { it.size })
            val items = category.groups.flatten()
            assertTrue(title, items.all { it.validLabel(90) })
            assertEquals(title, 32, items.distinctBy { it.key("en") }.size)
            assertEquals(title, 32, items.distinctBy { it.key() }.size)
            for (capacity in 1..10) {
                val plan = judge.plan(title, category, emptyList(), 2 * capacity, emptySet())
                assertEquals(title, 2 * capacity, plan.pool.distinct().size)
                assertEquals(title, "en", plan.category.language)
                val verdict = judge.judge(category, plan.pool.chunked(capacity))
                assertFalse(title, verdict.online)
                assertEquals(title, 2, verdict.reviews.size)
                verdict.reviews.forEach { review ->
                    assertEquals(title, 4, review.scores.size)
                    assertTrue(title, review.scores.indices.all { review.scores[it] in 0..category.criteria[it].weight })
                    assertTrue(title, review.total in 0..100)
                    val info = review.highlights(category.criteria)
                    assertTrue(title, info.strength.isNotBlank())
                    assertTrue(title, info.weakness.isNotBlank())
                }
            }
        }
    }

    @Test fun englishPlayerAndPickOrderDoNotChangeScoring() = runBlocking {
        val offline = Moderator("", "en")
        val rosters = listOf(listOf("Eggs","Toast"),listOf("Lasagna","Avocado"))
        val original = offline.judge(english, rosters)
        val swapped = offline.judge(english, rosters.map { it.reversed() }.reversed())
        assertEquals(original.reviews, swapped.reviews.reversed())
        assertTrue(original.reviews[0].total > original.reviews[1].total)
        assertTrue(original.reviews.all { it.highlights(english.criteria).strength.contains("/") })
    }

    @Test fun languageSurvivesSerializationAndLegacyCategoriesRemainPlayable() {
        val tr = english.copy(language = "tr")
        val legacyJson = Json.encodeToString(tr)
        assertFalse(legacyJson.contains("language"))
        assertEquals("tr", Json.decodeFromString<Category>(legacyJson).language)
        assertEquals(english, Json.decodeFromString<Category>(Json.encodeToString(english)))
        assertTrue(Json.encodeToString(PoolRequest("Tema", 4)).contains("\"language\":\"tr\""))
    }

    @Test fun customEnglishListDeduplicatesCapitalIAndUsesEnglishFeedback() = runBlocking {
        val offline = Moderator("", "en")
        val items = listOf("Ice cream", "ICE CREAM", "ice  cream", "Cake", "Pie", "Pudding")
        val plan = offline.plan("Favorite treats", null, items, 4, emptySet())
        assertEquals(4, plan.category.groups.single().size)
        assertEquals("en", plan.category.language)
        assertEquals("Theme match", plan.category.criteria.first().name)
        val verdict = offline.judge(plan.category, plan.pool.chunked(2))
        assertTrue(verdict.reviews.all { it.highlights(plan.category.criteria).strength.contains("/") })
        val failure = assertThrows(IllegalArgumentException::class.java) {
            runBlocking { offline.plan("Favorite treats", null, items, 6, emptySet()) }
        }
        assertTrue(failure.message.orEmpty().contains("6 unique items"))
    }

    @Test fun generatorOnlyReceivesCustomCategories() = runBlocking {
        val requests = mutableListOf<PoolRequest>()
        val moderator = Moderator(AIService { request ->
            requests.add(request)
            PoolResponse(english.groups, english.criteria)
        }, language = "en")
        val preset = moderator.plan(english.title,english,emptyList(),4,emptySet())
        assertFalse(preset.online)
        val plan = moderator.plan("Dinner",null,emptyList(),4,emptySet())
        assertTrue(plan.online)
        val verdict = moderator.judge(plan.category,plan.pool.chunked(2))
        assertFalse(verdict.online)
        assertEquals(listOf(PoolRequest("Dinner",4,"en")),requests)
    }
}
