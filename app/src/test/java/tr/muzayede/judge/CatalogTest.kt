package tr.muzayede.judge

import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogTest {
    private fun load(name: String) = sequenceOf("src/main/assets", "app/src/main/assets")
        .map { File(it, name) }.first { it.isFile }
        .let { Json.decodeFromString<List<Category>>(it.readText()) }

    @Test fun everyPresetSupportsEveryCapacityAndHasValidScores() = runBlocking {
        checkPresets(load("categories.json"), "tr")
        checkPresets(load("categories_en.json"), "en")
    }

    private suspend fun checkPresets(catalog: List<Category>, language: String) {
        assertEquals(105, catalog.size)
        assertEquals(catalog.size, catalog.distinctBy { it.title.key(language) }.size)
        val moderator = Moderator(null, Random(17), language)
        catalog.forEach { category ->
            val title = category.title
            assertEquals(title, language, category.language)
            assertTrue(title, title.validLabel(100))
            assertTrue(title, category.criteria.validCriteria(language))
            assertEquals(title, 4, category.groups.size)
            val products = category.groups.flatten()
            assertTrue(title, category.groups.all { it.size == 8 } && products.all { it.validLabel(90) })
            assertEquals(title, products.size, products.distinctBy { it.key(language) }.size)
            for (capacity in 1..10) {
                val plan = moderator.plan(title, category, emptyList(), 2 * capacity, emptySet())
                assertEquals(title, capacity * 2, plan.pool.size)
                assertEquals(title, plan.pool.size, plan.pool.toSet().size)
                val verdict = moderator.judge(category, plan.pool.chunked(capacity))
                assertFalse(verdict.online)
                assertEquals(title, 2, verdict.reviews.size)
                verdict.reviews.forEach { review ->
                    assertEquals(title, category.criteria.size, review.scores.size)
                    review.scores.forEachIndexed { i, points ->
                        assertTrue(title, points in 0..category.criteria[i].weight)
                    }
                    assertTrue(title, review.total in 0..100)
                    assertTrue(title, review.strength.isNotBlank() && review.weakness.isNotBlank())
                    assertTrue(title, review.comment.isNotBlank())
                }
            }
        }
    }
}
