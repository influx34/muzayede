package tr.muzayede.judge

import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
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
            MessageDigest.getInstance("SHA-256").digest(bytes)

        /** A missing, truncated or incompatible asset must leave offline play available. */
        fun load(stream: InputStream): LineupModel? = try {
            val bytes = stream.use { it.readBytes() }
            require(bytes.size > 38)
            val body = bytes.copyOfRange(0, bytes.size - 32)
            require(digest(body).contentEquals(bytes.copyOfRange(body.size, bytes.size)))
            val input = DataInputStream(body.inputStream())
            require(input.readInt() == MAGIC)
            val count = input.readUnsignedShort()
            require(count > 0)
            val entries = mutableMapOf<List<Byte>, Weights>()
            repeat(count) {
                val key = ByteArray(KEY_SIZE).also { input.readFully(it) }.toList()
                val roles = IntArray(ITEMS) { input.readUnsignedByte() }
                require(roles.all { it < 26 } && roles.distinct().size >= 2)
                val weights = Array(OUTPUTS) { IntArray(ITEMS + 2) { input.readShort().toInt() } }
                require(entries.put(key, Weights(roles, weights)) == null)
            }
            require(input.read() == -1)
            LineupModel(entries)
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** Score both sides with the same model, or let the caller handle both together. */
    internal fun review(category: Category, lineups: List<List<String>>): Verdict? {
        if (category.groups.size != 4 || category.groups.any { it.size != 8 }) return null
        if (category.criteria.size != OUTPUTS || lineups.size != 2) return null
        val items = category.groups.flatten().sorted()
        val fields = listOf(category.language, category.title) +
            category.criteria.flatMap { listOf(it.name, it.weight.toString()) } + items
        val key = digest(fields.joinToString("\u0000").toByteArray()).take(KEY_SIZE)
        val model = entries[key] ?: return null
        val reviews = lineups.map { lineup ->
            val picks = lineup.map { items.binarySearch(it) }.sorted()
            if (picks.size !in 1..10 || picks.first() < 0 || picks.distinct().size != picks.size) return null
            val n = picks.size
            val counts = IntArray(26)
            var duplicates = 0
            for (id in picks) duplicates += counts[model.roles[id]]++
            val coverage = counts.count { it > 0 }.toDouble() / minOf(n, model.roleCount)
            val spread = if (n == 1) 1.0 else 1.0 - 2.0 * duplicates / (n * (n - 1))
            val predicted = category.criteria.mapIndexed { j, criterion ->
                val w = model.scores[j]
                val average = picks.sumOf { w[it] }.toDouble() / n
                val raw = (average + (coverage - 1) * w[ITEMS] + (spread - 1) * w[ITEMS + 1]) / SCALE
                raw.coerceIn(0.0, 1.0) * criterion.weight
            }
            // Round once, then assign the outstanding points to the largest fractions.
            val scores = predicted.map { it.toInt() }.toMutableList()
            val extra = predicted.sum().roundToInt() - scores.sum()
            val byFraction = scores.indices.sortedByDescending { predicted[it] - scores[it] }
            byFraction.take(extra).forEach { scores[it]++ }
            // Highlight the largest weighted contribution. ID order breaks ties consistently.
            val best = picks.maxBy { id ->
                category.criteria.indices.sumOf { j -> model.scores[j][id] * category.criteria[j].weight }
            }
            LocalJudge.describe(category, scores, items[best])
        }
        return Verdict(reviews, online = false, onDevice = true)
    }
}
