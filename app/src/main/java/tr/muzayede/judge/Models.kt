package tr.muzayede.judge

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class Criterion(val name: String, val weight: Int)

/** Gruplar yalnızca seçici ve yerel jüri içindir. Ürün kartına taşınmaz. */
@Serializable
data class Category(
    val title: String,
    val groups: List<List<String>>,
    val criteria: List<Criterion>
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
    // Servisten toplam veya kazanan alınmaz.
    val total: Int get() = scores.sum()
}

@Serializable
data class Verdict(val reviews: List<Review>, val online: Boolean)

@Serializable
data class PoolRequest(val title: String, val count: Int)

@Serializable
data class PoolResponse(val groups: List<List<String>>, val criteria: List<Criterion>)

/** Bu sözleşmede oyuncu adı, alış sırası, fiyat, bütçe ve geçmiş yoktur. */
@Serializable
data class JudgeRequest(
    val title: String,
    val criteria: List<Criterion>,
    val rosters: List<List<String>>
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
internal fun String.key() = clean().lowercase(tr)
internal fun String.validLabel(max: Int) =
    isNotBlank() && length <= max && none { it.isISOControl() || it in '\u202a'..'\u202e' }

internal fun List<Criterion>.validCriteria() =
    size == 4 && all { it.name.validLabel(64) && it.weight in 1..97 } &&
        distinctBy { it.name.key() }.size == 4 && sumOf { it.weight } == 100
