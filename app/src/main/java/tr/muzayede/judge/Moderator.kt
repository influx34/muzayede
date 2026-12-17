package tr.muzayede.judge

import kotlinx.coroutines.CancellationException
import java.net.URI
import kotlin.random.Random

/**
 * Bir turda yalnızca başta ve sonda çağrılır. Satış aşamasında servis çağrısı yoktur.
 * Boş veya geçersiz bağlantı bilgisi ağ katmanını tamamen devre dışı bırakır.
 */
class Moderator(
    private val service: AIService?,
    private val random: Random = Random.Default
) {
    constructor(endpoint: String) : this(
        endpoint.trim().trimEnd('/').takeIf { it.isNotEmpty() && validEndpoint(it) }
            ?.let { HttpsAIService(it) }
    )

    companion object {
        fun validEndpoint(value: String): Boolean {
            if (value.isBlank()) return true
            val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return false
            return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() &&
                uri.userInfo == null && uri.query == null && uri.fragment == null &&
                (uri.port == -1 || uri.port in 1..65535)
        }
    }

    suspend fun plan(
        title: String,
        preset: Category?,
        manual: List<String>,
        count: Int,
        avoid: Set<String>
    ): Plan {
        val name = (preset?.title ?: title).clean()
        require(name.validLabel(100)) { "1–100 karakterlik bir kategori adı yaz." }
        require(count in 2..20 && count % 2 == 0) { "Her oyuncu için 1–10 yer seç." }
        val used = avoid.mapTo(hashSetOf()) { it.key() }
        val input = manual.map { it.clean() }.filter { it.isNotEmpty() }.distinctBy { it.key() }
        if (preset == null && input.isNotEmpty()) {
            require(input.all { it.validLabel(90) }) { "Her seçenek en fazla 90 karakter olabilir." }
            require(input.size >= count) {
                "Bu tur için $count farklı seçenek gerekli. ${input.size} tanesi hazır."
            }
            // Elle girilen sıranın puana etkisi yok. Tek bir ortak liste kullanılır.
            val category = Category(name, listOf(input.sorted()), LocalJudge.customCriteria)
            return Plan(category, draw(category.groups, count, used), false)
        }

        val online = tryAI {
            // Geçmişi paylaşmadan, yerel seçim için gerekirse fazladan aday iste.
            val requested = maxOf(4, count + if (used.isEmpty()) 0 else 8)
            val response = plan(PoolRequest(name, requested))
            val groups = response.groups.map { group -> group.map { it.clean() } }
            val items = groups.flatten()
            require(groups.size == 4 && groups.all { it.isNotEmpty() })
            require(groups.maxOf { it.size } - groups.minOf { it.size } <= 1)
            require(items.size == requested && items.all { it.validLabel(90) })
            require(items.distinctBy { it.key() }.size == requested)
            require(response.criteria.validCriteria())
            val category = Category(name, groups, preset?.criteria ?: response.criteria)
            Plan(category, draw(groups, count, used), true)
        }
        if (online != null) return online
        requireNotNull(preset) {
            if (service == null)
                "Çevrimdışı oynamak için $count farklı seçenek yaz veya hazır bir kategori seç."
            else
                "Moderatöre ulaşılamadı. $count farklı seçenek yazabilir veya hazır kategori seçebilirsin."
        }
        return Plan(preset, draw(preset.groups, count, used), false)
    }

    suspend fun judge(category: Category, rosters: List<List<String>>): Verdict {
        require(rosters.size == 2 && rosters[0].isNotEmpty() && rosters[0].size == rosters[1].size)
        require(category.criteria.validCriteria())
        // Teklif sırası veya ekran tarafı değişse bile aynı iki liste aynı istek olur.
        val anonymous = rosters.map { roster -> roster.sortedBy { it.key() } }
        val order = anonymous.indices.sortedBy { anonymous[it].joinToString("\n") { item -> item.key() } }
        return tryAI {
            val result = judge(JudgeRequest(category.title, category.criteria, order.map { anonymous[it] }))
            require(result.reviews.size == 2)
            result.reviews.forEach { review ->
                require(review.scores.size == category.criteria.size)
                require(review.scores.indices.all { review.scores[it] in 0..category.criteria[it].weight })
                require(review.strength.validLabel(220) && review.weakness.validLabel(220))
                require(review.comment.validLabel(300))
            }
            Verdict(anonymous.indices.map { result.reviews[order.indexOf(it)] }, true)
        } ?: Verdict(anonymous.map { LocalJudge.review(category, it) }, false)
    }

    private suspend fun <T> tryAI(block: suspend AIService.() -> T): T? {
        val source = service ?: return null
        return try {
            source.block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Ağ ve biçim hataları puansız bir final veya kaybolan oyun yaratmamalı.
            null
        }
    }

    private fun draw(groups: List<List<String>>, count: Int, used: Set<String>): List<String> {
        val choices = groups.map { group ->
            group.shuffled(random).sortedBy { it.key() in used }.toMutableList()
        }
        val drawn = IntArray(groups.size)
        val selected = mutableListOf<String>()
        // En az dört yer varsa her gruba bir yer. Sonra yeni seçeneklere öncelik ver.
        while (selected.size < count) {
            val i = choices.indices.filter { choices[it].isNotEmpty() }.shuffled(random)
                .minWithOrNull(
                    compareBy<Int> { if (count >= groups.size && drawn[it] == 0) 0 else 1 }
                        .thenBy { choices[it].first().key() in used }
                        .thenBy { drawn[it] }
                ) ?: error("Kategori havuzunda yeterli seçenek yok.")
            selected.add(choices[i].removeAt(0))
            drawn[i]++
        }
        return selected.shuffled(random)
    }
}
