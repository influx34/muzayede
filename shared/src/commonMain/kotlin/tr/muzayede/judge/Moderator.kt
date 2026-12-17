package tr.muzayede.judge

import kotlinx.coroutines.CancellationException
import tr.muzayede.generator
import tr.muzayede.validHttpsEndpoint
import kotlin.random.Random

/**
 * Network generation is limited to empty custom lists. Judging always stays local.
 * A missing or invalid endpoint leaves the app entirely offline.
 */
class Moderator(
    private val service: AIService?,
    private val random: Random = Random.Default,
    private val language: String = "tr",
    private val model: LineupModel? = null
) {
    constructor(endpoint: String, language: String = "tr", model: LineupModel? = null) : this(
        endpoint.trim().trimEnd('/').takeIf { it.isNotEmpty() && validEndpoint(it) }
            ?.let { generator(it) },
        language = language, model = model
    )

    companion object {
        fun validEndpoint(value: String): Boolean {
            if (value.isBlank()) return true
            return validHttpsEndpoint(value)
        }
    }

    suspend fun plan(
        title: String,
        preset: Category?,
        manual: List<String>,
        count: Int,
        avoid: Set<String>
    ): Plan {
        // Restored and preset rounds keep their original language.
        val lang = preset?.language ?: language
        val english = lang == "en"
        val name = (preset?.title ?: title).clean()
        require(name.validLabel(100)) {
            if (english) "Enter a category name with 1–100 characters." else "1–100 karakterlik bir kategori adı yaz."
        }
        require(count in 2..20 && count % 2 == 0) {
            if (english) "Choose 1–10 slots per player." else "Her oyuncu için 1–10 yer seç."
        }
        val used = avoid.mapTo(hashSetOf()) { it.key(lang) }
        val input = manual.map { it.clean() }.filter { it.isNotEmpty() }
            .distinctBy { it.key(lang) }.distinctBy { it.key() }
        if (preset == null && input.isNotEmpty()) {
            require(input.all { it.validLabel(90) }) {
                if (english) "Each item can have up to 90 characters." else "Her seçenek en fazla 90 karakter olabilir."
            }
            require(input.size >= count) {
                if (english) "This round needs $count unique items. You have ${input.size} so far."
                else "Bu tur için $count farklı seçenek gerekli. ${input.size} tanesi hazır."
            }
            // Manual items have no hidden tiers or positional advantage.
            val category = Category(name, listOf(input.sorted()), LocalJudge.customCriteria(lang), lang)
            return Plan(category, draw(category.groups, count, used, lang), false)
        }

        if (preset != null) {
            val scorer = if (count >= 4) model?.scorer(preset) else null
            val pool = if (scorer == null) draw(preset.groups, count, used, lang)
            else FairDraw.choose(preset, count, used, scorer, random) { draw(preset.groups, count, used, lang) }
            return Plan(preset, pool, false)
        }
        val online = tryAI {
            // Request extra choices when helpful without sharing the previous pool.
            val requested = maxOf(4, count + if (used.isEmpty()) 0 else 8)
            val response = plan(PoolRequest(name, requested, lang))
            val groups = response.groups.map { group -> group.map { it.clean() } }
            val items = groups.flatten()
            require(groups.size == 4 && groups.all { it.isNotEmpty() })
            require(groups.maxOf { it.size } - groups.minOf { it.size } <= 1)
            require(items.size == requested && items.all { it.validLabel(90) })
            require(items.distinctBy { it.key(lang) }.size == requested)
            require(items.distinctBy { it.key() }.size == requested)
            require(response.criteria.validCriteria(lang))
            val category = Category(name, groups, response.criteria, lang)
            Plan(category, draw(groups, count, used, lang), true)
        }
        if (online != null) return online
        throw IllegalArgumentException(when {
            english && service == null -> "To play offline, enter $count unique items or choose a preset category."
            english -> "The generator is unavailable. Enter $count unique items or choose a preset category."
            service == null -> "Çevrimdışı oynamak için $count farklı seçenek yaz veya hazır bir kategori seç."
            else -> "Üreticiye ulaşılamadı. $count farklı seçenek yazabilir veya hazır kategori seçebilirsin."
        })
    }

    fun judge(category: Category, rosters: List<List<String>>): Verdict {
        val lang = category.language
        require(rosters.size == 2 && rosters[0].isNotEmpty() && rosters[0].size == rosters[1].size) {
            if (lang == "en") "Both rosters must be full." else "Her iki kadro da dolu olmalı."
        }
        require(category.criteria.validCriteria(lang)) {
            if (lang == "en") "The judging criteria must add up to 100." else "Jüri ölçütlerinin toplamı 100 olmalı."
        }
        val anonymous = rosters.map { roster -> roster.sortedBy { it.key(lang) } }
        return model?.review(category, anonymous)
            ?: Verdict(anonymous.map { LocalJudge.review(category, it) }, false)
    }

    private suspend fun <T> tryAI(block: suspend AIService.() -> T): T? {
        val source = service ?: return null
        return try {
            source.block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Network and response errors must not prevent a final score.
            null
        }
    }

    private fun draw(groups: List<List<String>>, count: Int, used: Set<String>, lang: String): List<String> {
        val choices = groups.map { group ->
            group.shuffled(random).sortedBy { it.key(lang) in used }.toMutableList()
        }
        val drawn = IntArray(groups.size)
        val selected = mutableListOf<String>()
        // Draw from every available tier first, then prioritize unused items.
        while (selected.size < count) {
            val i = choices.indices.filter { choices[it].isNotEmpty() }.shuffled(random)
                .minWithOrNull(
                    compareBy<Int> { if (count >= groups.size && drawn[it] == 0) 0 else 1 }
                        .thenBy { choices[it].first().key(lang) in used }
                        .thenBy { drawn[it] }
                ) ?: error(if (lang == "en") "Not enough items in this category." else "Kategori havuzunda yeterli seçenek yok.")
            selected.add(choices[i].removeAt(0))
            drawn[i]++
        }
        return selected.shuffled(random)
    }
}
