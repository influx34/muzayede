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
                    assertTrue(title, review.strength.contains("points"))
                    assertTrue(title, review.weakness.isNotBlank())
                    assertTrue(title, items.any { review.comment.contains(it) })
                }
            }
        }
    }

    @Test fun englishPlayerAndPickOrderDoNotChangeScoresOrComments() = runBlocking {
        val offline = Moderator("", "en")
        val rosters = listOf(listOf("Eggs","Toast"),listOf("Lasagna","Avocado"))
        val original = offline.judge(english, rosters)
        val swapped = offline.judge(english, rosters.map { it.reversed() }.reversed())
        assertEquals(original.reviews, swapped.reviews.reversed())
        assertTrue(original.reviews[0].total > original.reviews[1].total)
        assertTrue(original.reviews.all { "judges" in it.comment })
    }

    @Test fun languageSurvivesSerializationAndLegacyCategoriesRemainPlayable() {
        val tr = english.copy(language = "tr")
        val legacyJson = Json.encodeToString(tr)
        assertFalse(legacyJson.contains("language"))
        assertEquals("tr", Json.decodeFromString<Category>(legacyJson).language)
        assertEquals(english, Json.decodeFromString<Category>(Json.encodeToString(english)))
        assertTrue(Json.encodeToString(PoolRequest("Tema", 4)).contains("\"language\":\"tr\""))
        assertTrue(Json.encodeToString(JudgeRequest("Tema", tr.criteria, emptyList())).contains("\"language\":\"tr\""))
    }

    @Test fun customEnglishListDeduplicatesCapitalIAndUsesEnglishFeedback() = runBlocking {
        val offline = Moderator("", "en")
        val items = listOf("Ice cream", "ICE CREAM", "ice  cream", "Cake", "Pie", "Pudding")
        val plan = offline.plan("Favorite treats", null, items, 4, emptySet())
        assertEquals(4, plan.category.groups.single().size)
        assertEquals("en", plan.category.language)
        assertEquals("Theme match", plan.category.criteria.first().name)
        val verdict = offline.judge(plan.category, plan.pool.chunked(2))
        assertTrue(verdict.reviews.all { it.strength.contains("points") })
        val failure = assertThrows(IllegalArgumentException::class.java) {
            runBlocking { offline.plan("Favorite treats", null, items, 6, emptySet()) }
        }
        assertTrue(failure.message.orEmpty().contains("6 unique items"))
    }

    @Test fun presetAndSavedLanguageOverrideTheCurrentInterfaceForBothRequests() = runBlocking {
        val requests = mutableListOf<String>()
        val service = object : AIService {
            override suspend fun plan(request: PoolRequest): PoolResponse {
                requests.add(request.language)
                return PoolResponse(english.groups, english.criteria)
            }
            override suspend fun judge(request: JudgeRequest): JudgeResponse {
                requests.add(request.language)
                throw java.io.IOException("Offline")
            }
        }
        val moderator = Moderator(service, language = "tr")
        val plan = moderator.plan(english.title, english, emptyList(), 4, emptySet())
        assertTrue(plan.online)
        val verdict = moderator.judge(plan.category, plan.pool.chunked(2))
        assertFalse(verdict.online)
        assertTrue(verdict.reviews.all { it.comment.contains("judges") })
        assertEquals(listOf("en", "en"), requests)
    }
}
