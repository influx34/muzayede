package tr.muzayede.judge

import kotlinx.serialization.Serializable
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import tr.muzayede.localizedLowercase

@Serializable
data class Criterion(val name: String, val weight: Int)

/** The hidden groups are available only to the draw and the offline judge. */
@Serializable
data class Category(
    val title: String,
    val groups: List<List<String>>,
    val criteria: List<Criterion>,
    val language: String = "tr"
)

@Serializable
data class Plan(val category: Category, val pool: List<String>, val online: Boolean)

@Serializable
data class Review(val scores: List<Int>) {
    val total: Int get() = scores.sum()

    /** Compare earned fractions, so 14/20 outranks 17/30. Read only the saved scores. */
    fun highlights(criteria: List<Criterion>): Highlights {
        if (criteria.size != scores.size || criteria.isEmpty() || criteria.any { it.weight <= 0 }) {
            return Highlights("—", "—")
        }
        val ratios = scores.indices.map { scores[it].toDouble() / criteria[it].weight }
        val high = ratios.max()
        val low = ratios.min()
        fun describe(value: Double) = ratios.indices.filter { ratios[it] == value }
            .joinToString("\n") { i -> criteria[i].name + " · " + scores[i] + "/" + criteria[i].weight }
        return Highlights(if (high == 0.0) "—" else describe(high), if (high == low) "—" else describe(low))
    }
}

@Serializable
data class Highlights(val strength: String, val weakness: String)

@Serializable
data class Verdict(
    val reviews: List<Review>,
    val online: Boolean,
    // Older saves used deterministic rules for every offline score.
    val onDevice: Boolean = false
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PoolRequest(val title: String, val count: Int, @EncodeDefault val language: String = "tr")

@Serializable
data class PoolResponse(val groups: List<List<String>>, val criteria: List<Criterion>)

fun interface AIService {
    suspend fun plan(request: PoolRequest): PoolResponse
}

private val whitespace = Regex("\\s+")
fun String.clean() = trim().replace(whitespace, " ")
fun String.key(language: String = "tr") = clean().localizedLowercase(language)
fun String.validLabel(max: Int) =
    isNotBlank() && length <= max && none { it.isISOControl() || it in '\u202a'..'\u202e' }

fun List<Criterion>.validCriteria(language: String = "tr") =
    size == 4 && all { it.name.validLabel(64) && it.weight in 1..97 } &&
        distinctBy { it.name.key(language) }.size == 4 && sumOf { it.weight } == 100
