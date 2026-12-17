package tr.muzayede.judge

import kotlinx.serialization.Serializable
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import java.util.Locale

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
data class Review(
    val scores: List<Int>,
    val strength: String,
    val weakness: String,
    val comment: String
) {
    // The app calculates totals and the winner independently.
    val total: Int get() = scores.sum()
}

@Serializable
data class Verdict(val reviews: List<Review>, val online: Boolean)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PoolRequest(val title: String, val count: Int, @EncodeDefault val language: String = "tr")

@Serializable
data class PoolResponse(val groups: List<List<String>>, val criteria: List<Criterion>)

/** No player names, acquisition order, prices, balances or history enter this request. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class JudgeRequest(
    val title: String,
    val criteria: List<Criterion>,
    val rosters: List<List<String>>,
    @EncodeDefault val language: String = "tr"
)

@Serializable
data class JudgeResponse(val reviews: List<Review>)

interface AIService {
    suspend fun plan(request: PoolRequest): PoolResponse
    suspend fun judge(request: JudgeRequest): JudgeResponse
}

private val tr = Locale("tr", "TR")
private val whitespace = Regex("\\s+")
internal fun String.clean() = trim().replace(whitespace, " ")
internal fun String.key(language: String = "tr") = clean().lowercase(if (language == "en") Locale.ENGLISH else tr)
internal fun String.validLabel(max: Int) =
    isNotBlank() && length <= max && none { it.isISOControl() || it in '\u202a'..'\u202e' }

internal fun List<Criterion>.validCriteria(language: String = "tr") =
    size == 4 && all { it.name.validLabel(64) && it.weight in 1..97 } &&
        distinctBy { it.name.key(language) }.size == 4 && sumOf { it.weight } == 100
