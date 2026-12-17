package tr.muzayede.judge

import kotlin.random.Random

/** Screen only the unordered set, before the opening player is known. Never move a bid or sale. */
internal object FairDraw {
    fun choose(
        category: Category, count: Int, used: Set<String>,
        scorer: LineupModel.Scorer, random: Random, draw: () -> List<String>
    ): List<String> {
        val slots = count / 2
        val fresh = if (slots == 2) category.groups.map { group ->
            group.filterNot { it.key(category.language) in used }
        }.filter { it.size >= 2 } else emptyList()
        repeat(96) { attempt ->
            // With only four items even the best partner may be unable to offset
            // one outlier. Also sample pairs from two randomly chosen groups.
            val pool = if (slots == 2 && attempt % 2 == 1 && fresh.size >= 2)
                fresh.shuffled(random).take(2).flatMap { it.shuffled(random).take(2) }
            else draw()
            if (viable(pool, scorer)) return pool.shuffled(random)
        }
        // Rare, bounded fallback when avoiding the preceding pool is too restrictive.
        // The fixed search is tested for every shipped model and size.
        return backup(category, slots, scorer).shuffled(random)
    }

    fun backup(category: Category, slots: Int, scorer: LineupModel.Scorer): List<String> {
        val rng = Random(42532)
        repeat(512) {
            val groups = category.groups.shuffled(rng)
            val pool = if (slots == 2) groups.take(2).flatMap { it.shuffled(rng).take(2) }
            else groups.flatMapIndexed { i, group ->
                group.shuffled(rng).take(slots / 2 + if (i < slots % 2 * 2) 1 else 0)
            }
            if (viable(pool, scorer)) return pool
        }
        error("No playable pool for ${category.title} ($slots)")
    }

    /** A witness suffices. Testing the top half and single swaps costs at most 1+n² splits. */
    fun viable(pool: List<String>, scorer: LineupModel.Scorer): Boolean {
        val n = pool.size / 2
        val ids = pool.map { scorer.items.binarySearch(it) }.sortedByDescending(scorer::strength)
        val left = ids.take(n).toMutableList()
        val right = ids.drop(n).toMutableList()
        val winners = mutableSetOf<Int>()
        val losers = mutableSetOf<Int>()
        var ties = 0

        fun compare() {
            val margin = scorer.total(left) - scorer.total(right)
            when {
                margin == 0 -> ties++
                margin > 0 -> { winners.addAll(left); losers.addAll(right) }
                else -> { winners.addAll(right); losers.addAll(left) }
            }
        }
        compare()
        for (i in left.indices.reversed()) {
            for (j in right.indices) {
                val tmp = left[i]
                left[i] = right[j]
                right[j] = tmp
                compare()
                right[j] = left[i]
                left[i] = tmp
                if (winners.size == pool.size && losers.size == pool.size) return true
            }
            // Only three distinct splits exist at size two. If all are decisive,
            // one pick always wins or always loses. Keep a tie and two decisions.
            if (n == 2) return ties == 1
        }
        return false
    }
}
