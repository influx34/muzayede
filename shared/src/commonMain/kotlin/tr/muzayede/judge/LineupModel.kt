package tr.muzayede.judge

import okio.Buffer
import okio.ByteString.Companion.toByteString
import okio.IOException
import kotlin.math.roundToInt

/**
 * Small category-specific multi-output regressions. Only catalog IDs, shared roles and
 * fitted coefficients ship on the device. Neither the training games nor a runtime
 * model provider are needed. The digest binds each row to a specific catalog revision.
 */
class LineupModel private constructor(private val entries: Map<List<Byte>, Weights>) {
    private class Weights(val roles: IntArray, val scores: Array<IntArray>) {
        val roleCount = roles.distinct().size
    }

    companion object {
        const val FILE = "judge.bin"
        private const val MAGIC = 0x4d5a4a31 // MZJ1
        private const val ITEMS = 32
        private const val OUTPUTS = 4
        private const val SCALE = 8192.0
        private const val KEY_SIZE = 16

        private fun digest(bytes: ByteArray): ByteArray =
            bytes.toByteString().sha256().toByteArray()

        /** A missing, truncated or incompatible asset must leave offline play available. */
        fun load(bytes: ByteArray): LineupModel? = try {
            require(bytes.size > 38)
            val body = bytes.copyOfRange(0, bytes.size - 32)
            require(digest(body).contentEquals(bytes.copyOfRange(body.size, bytes.size)))
            val input = Buffer().write(body)
            require(input.readInt() == MAGIC)
            val count = input.readShort().toInt() and 0xffff
            require(count > 0)
            val entries = mutableMapOf<List<Byte>, Weights>()
            repeat(count) {
                val key = input.readByteArray(KEY_SIZE.toLong()).toList()
                val roles = IntArray(ITEMS) { input.readByte().toInt() and 0xff }
                require(roles.all { it < 26 } && roles.distinct().size >= 2)
                val weights = Array(OUTPUTS) { IntArray(ITEMS + 2) { input.readShort().toInt() } }
                require(entries.put(key, Weights(roles, weights)) == null)
            }
            require(input.exhausted())
            LineupModel(entries)
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    internal fun scorer(category: Category): Scorer? {
        if (category.groups.size != 4 || category.groups.any { it.size != 8 }) return null
        if (category.criteria.size != OUTPUTS) return null
        val items = category.groups.flatten().sorted()
        val fields = listOf(category.language, category.title) +
            category.criteria.flatMap { listOf(it.name, it.weight.toString()) } + items
        val key = digest(fields.joinToString("\u0000").encodeToByteArray()).take(KEY_SIZE)
        val model = entries[key] ?: return null
        return Scorer(category, items, model.roles, model.roleCount, model.scores)
    }

    internal class Scorer(
        private val category: Category,
        val items: List<String>,
        private val roles: IntArray,
        private val roleCount: Int,
        private val weights: Array<IntArray>
    ) {
        fun strength(id: Int) = category.criteria.indices.sumOf { j -> weights[j][id] * category.criteria[j].weight }

        fun total(picks: List<Int>) = predict(picks).sum().roundToInt()

        fun predict(picks: List<Int>): List<Double> {
            val n = picks.size
            val counts = IntArray(26)
            var duplicates = 0
            for (id in picks) duplicates += counts[roles[id]]++
            val coverage = counts.count { it > 0 }.toDouble() / minOf(n, roleCount)
            val spread = if (n == 1) 1.0 else 1.0 - 2.0 * duplicates / (n * (n - 1))
            return category.criteria.mapIndexed { j, criterion ->
                val w = weights[j]
                val average = picks.sumOf { w[it] }.toDouble() / n
                val raw = (average + (coverage - 1) * w[ITEMS] + (spread - 1) * w[ITEMS + 1]) / SCALE
                raw.coerceIn(0.0, 1.0) * criterion.weight
            }
        }
    }

    /** Score both sides with the same model, or let the caller handle both together. */
    fun review(category: Category, lineups: List<List<String>>): Verdict? {
        if (lineups.size != 2) return null
        val scorer = scorer(category) ?: return null
        val items = scorer.items
        val reviews = lineups.map { lineup ->
            val picks = lineup.map { items.binarySearch(it) }.sorted()
            if (picks.size !in 1..10 || picks.first() < 0 || picks.distinct().size != picks.size) return null
            val predicted = scorer.predict(picks)
            // Round once, then assign the outstanding points to the largest fractions.
            val scores = predicted.map { it.toInt() }.toMutableList()
            val extra = predicted.sum().roundToInt() - scores.sum()
            val byFraction = scores.indices.sortedByDescending { predicted[it] - scores[it] }
            byFraction.take(extra).forEach { scores[it]++ }
            // Highlight the largest weighted contribution. ID order breaks ties consistently.
            val best = picks.maxBy(scorer::strength)
            LocalJudge.describe(category, scores, items[best])
        }
        return Verdict(reviews, online = false, onDevice = true)
    }
}
