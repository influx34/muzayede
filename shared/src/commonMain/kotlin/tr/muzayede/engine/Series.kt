package tr.muzayede.engine

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import tr.muzayede.judge.Verdict

/** Round IDs remain stable across saves. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Round(
    val game: Game,
    val verdict: Verdict,
    @EncodeDefault val time: Long = tr.muzayede.currentTime(),
    val criteria: List<tr.muzayede.judge.Criterion> = emptyList(),
    val automatic: Int = 0
) {
    init {
        require(verdict.reviews.size == 2)
        require(verdict.reviews.all { review ->
            review.scores.isNotEmpty() && review.scores.all { it >= 0 } &&
                review.scores.sumOf { it.toLong() } <= 100L
        })
    }

    val scores: List<Int> get() = verdict.reviews.map { it.total }
    val winner: Int? get() = leadingPlayer(scores)
}

/** Keep tied rounds in history without awarding a win. */
@Serializable
data class Series(
    val names: List<String>,
    val budget: Int,
    val capacity: Int,
    val rounds: List<Round> = emptyList(),
    // Zero retains the open-ended format of games saved before scheduling.
    val roundLimit: Int = 0
) {
    init {
        require(names.size == 2 && names.none { it.isBlank() })
        require(budget in 1..999 && capacity in 1..10)
        require(roundLimit == 0 || roundLimit in 2..99)
        if (roundLimit != 0) {
            require(rounds.size <= roundLimit + 1)
            if (extraPlayed) {
                val regulation = rounds.take(roundLimit)
                require(regulation.count { it.winner == 0 } == regulation.count { it.winner == 1 })
            }
        }
        require(rounds.distinctBy { it.time }.size == rounds.size)
        require(rounds.all { accepts(it) })
    }

    val wins: List<Int>
        get() = List(2) { player -> rounds.count { it.winner == player } }

    val best: List<Int>
        get() = List(2) { player -> rounds.maxOfOrNull { it.scores[player] } ?: 0 }

    val champion: Int? get() = leadingPlayer(wins)

    val atLimit: Boolean get() = roundLimit > 0 && rounds.size >= roundLimit
    val extraPlayed: Boolean get() = atLimit && rounds.size > roundLimit
    val canBreakTie: Boolean get() = atLimit && !extraPlayed && champion == null

    fun add(round: Round): Series {
        if (atLimit && !canBreakTie) return this
        if (rounds.any { it.time == round.time } || !accepts(round)) return this
        return copy(rounds = rounds + round)
    }

    private fun accepts(round: Round): Boolean = with(round.game) {
        phase == Phase.FINISHED && names == this@Series.names &&
            budget == this@Series.budget && capacity == this@Series.capacity
    }
}

private fun leadingPlayer(totals: List<Int>): Int? = when {
    totals[0] > totals[1] -> 0
    totals[1] > totals[0] -> 1
    else -> null
}
