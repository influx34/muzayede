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
    private val catalog = sequenceOf("src/main/assets", "app/src/main/assets")
        .map { File(it, "categories.json") }.first { it.isFile }
        .let { Json.decodeFromString<List<Category>>(it.readText()) }

    @Test fun everyPresetSupportsEveryCapacityAndHasValidScores() = runBlocking {
        assertTrue(catalog.size >= 100)
        assertEquals(catalog.size, catalog.distinctBy { it.title.key() }.size)
        val moderator = Moderator(null, Random(17))
        catalog.forEach { category ->
            val title = category.title
            assertTrue(title, title.validLabel(100))
            assertTrue(title, category.criteria.validCriteria())
            assertEquals(title, 4, category.groups.size)
            val products = category.groups.flatten()
            assertTrue(title, products.size >= 28 && products.all { it.validLabel(90) })
            assertEquals(title, products.size, products.distinctBy { it.key() }.size)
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
