package tr.muzayede.judge

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import tr.muzayede.data.savedGameJson

class FeedbackTest {
    private val criteria = listOf(Criterion("Müşteri talebi",30), Criterion("Kazanç potansiyeli",30),
        Criterion("Hizmet dengesi",20), Criterion("Sahile uyum",20))

    @Test fun legacyReviewOnlyUsesScoresAndRelativeWeights() {
        val review = savedGameJson.decodeFromString<Review>(
            """{"scores":[17,18,13,14],"comment":"old","strength":"old","weakness":"old"}"""
        )
        assertEquals(62,review.total)
        assertEquals(Highlights("Sahile uyum · 14/20", "Müşteri talebi · 17/30"), review.highlights(criteria))
        assertEquals("""{"scores":[17,18,13,14]}""", Json.encodeToString(review))
    }

    @Test fun perfectLineupDoesNotInventAWeakness() {
        val review = Review(listOf(30,30,20,20))
        assertEquals("—", review.highlights(criteria).weakness)
        assertEquals(4, review.highlights(criteria).strength.lines().size)
    }
}
