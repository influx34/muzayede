package tr.muzayede.analysis

import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Test
import tr.muzayede.engine.Engine
import tr.muzayede.engine.Game
import tr.muzayede.engine.Phase
import tr.muzayede.engine.Round
import tr.muzayede.engine.Series
import tr.muzayede.judge.Category
import tr.muzayede.judge.LineupModel
import tr.muzayede.judge.LocalJudge
import tr.muzayede.judge.Moderator

/**
 * Opt in with MUZAYEDE_SIMULATION=1. The inputs are the real catalogs and
 * offline judge. This is a test of symmetric bidding policies, not user data.
 */
class BalanceSimulation {
    private companion object {
        const val SEED = 712_367
        const val TOURNAMENTS = 10_000 // per language
        const val ROUNDS = 5
        const val BUDGET = 20
        const val SLOTS = 5
        val names = listOf("Player 1", "Player 2")
    }

    @Test
    fun simulateTenThousandTournaments() {
        if (System.getenv("MUZAYEDE_SIMULATION").orEmpty() !in listOf("1", "live")) return
        val module = listOf(File("."), File("app")).first { File(it, "src/main/assets").isDirectory }
        // The frozen draw reproduces the original training schedule; live runs use all safeguards.
        val live = System.getenv("MUZAYEDE_SIMULATION") == "live"
        val reports = File(module, if (live) "build/reports/live" else "build/reports/simulation").apply { mkdirs() }
        val asset = File(module, "src/main/assets/${LineupModel.FILE}")
        val model = if (asset.exists()) requireNotNull(LineupModel.load(asset.readBytes())) else null
        val baseline = mutableListOf("category,series,score_a,score_b")
        val sampled = mutableSetOf<Int>()
        val all = Stats()
        val totals = mutableListOf<String>()
        val categories = mutableListOf<String>()
        // One row per match. No names, prices, bids, scores or prior results enter the training data.
        val examples = StringBuilder("catalog,series,category,a,b\n")
        val prefix = mutableListOf(Stats.header(true))
        runBlocking {
            listOf("tr" to "categories.json", "en" to "categories_en.json").forEachIndexed { langIndex, pair ->
                val (lang, file) = pair
                val catalog = Json.decodeFromString<List<Category>>(
                    File(module, "src/main/assets/$file").readText()
                )
                val byTitle = catalog.associate { it.title to Stats() }
                check(byTitle.size == 105 && catalog.size == byTitle.size)
                check(catalog.all { it.language == lang })
                val total = Stats()
                val ids = catalog.mapIndexed { i, cat -> cat.title to (i + langIndex * catalog.size) }.toMap()
                val itemIds = catalog.associate { cat ->
                    cat.title to cat.groups.flatten().sorted().withIndex().associate { it.value to it.index }
                }
                // Separate streams prevent auction length from influencing the
                // next draw, the opening player or the tournament schedule.
                val base = SEED + langIndex * 100
                val schedule = Random(base)
                val moderator = Moderator(null, Random(base + 1), lang, if (live) model else null)
                val judge = Moderator(null, language = lang, model = model)
                val openers = Random(base + 2)
                val preferences = Random(base + 3)
                val tactics = Random(base + 4)
                val recent = mutableMapOf<String, Set<String>>()
                var order = emptyList<Category>()

                // Shuffled blocks of 105 guarantee 5 distinct categories per
                // tournament and 476 or 477 rounds per category.
                check(catalog.size % ROUNDS == 0)
                repeat(TOURNAMENTS) { t ->
                    var series = Series(names, BUDGET, SLOTS)
                    repeat(ROUNDS) { r ->
                        val position = (t * ROUNDS + r) % catalog.size
                        if (position == 0) order = catalog.shuffled(schedule)
                        val cat = order[position]
                        val previous = recent[cat.title].orEmpty()
                        val plan = moderator.plan(cat.title, cat, emptyList(), 2 * SLOTS, previous)
                        check(!plan.online && plan.pool.size == 2 * SLOTS)
                        check(plan.pool.toSet().size == plan.pool.size)
                        check(plan.pool.none { it in previous })
                        recent[cat.title] = plan.pool.toSet()
                        val start = Engine.start(names, BUDGET, SLOTS, cat.title, plan.pool, openers)
                        val played = play(start, preferences, tactics)
                        val items = itemIds.getValue(cat.title)
                        examples.append("$lang,$t,${ids.getValue(cat.title)}")
                        played.game.rosters.forEach { lineup ->
                            examples.append(',').append(lineup.map { items.getValue(it) }.sorted().joinToString(" "))
                        }
                        examples.append('\n')
                        // Retain an isolated reference for evaluating the old rules on the
                        // same 210 direct comparisons. The trainer never reads this file.
                        val categoryId = ids.getValue(cat.title)
                        if (t >= 9234 && sampled.add(categoryId)) {
                            val scores = played.game.rosters.map { LocalJudge.review(cat, it.sorted()).total }
                            baseline.add("$categoryId,$t,${scores.joinToString(",")}")
                        }
                        val verdict = judge.judge(plan.category, played.game.rosters)
                        check(verdict.onDevice == (model != null))
                        check(!verdict.online && verdict.reviews.size == 2)
                        verdict.reviews.forEach { review ->
                            check(review.total in 0..100 && review.scores.size == cat.criteria.size)
                            check(review.scores.indices.all { review.scores[it] in 0..cat.criteria[it].weight })
                        }
                        val id = (langIndex * TOURNAMENTS + t).toLong() * ROUNDS + r + 1
                        val round = Round(played.game, verdict, id, cat.criteria, played.automatic)
                        series = series.add(round)
                        check(series.rounds.size == r + 1)
                        byTitle.getValue(cat.title).record(round, start.starter, played)
                        total.record(round, start.starter, played)
                        all.record(round, start.starter, played)
                    }
                    check(series.rounds.map { it.game.category }.toSet().size == ROUNDS)
                    check(series.wins == List(2) { seat -> series.rounds.count { it.winner == seat } })
                    total.finishSeries(series)
                    all.finishSeries(series)
                    if (t == 4999) prefix.add(total.row(lang))
                }
                check(total.rounds == TOURNAMENTS * ROUNDS && total.series == TOURNAMENTS)
                totals.add(total.row(lang))
                byTitle.forEach { (title, stats) ->
                    check(stats.rounds in 476..477)
                    categories.add(stats.row(lang, title))
                }
            }
        }
        check(all.rounds == 100_000 && all.series == 20_000 && categories.size == 210)
        File(reports, "lineups.csv").writeText(examples.toString())
        check(sampled.size == 210)
        File(reports,"reference.csv").writeText(baseline.joinToString("\n", postfix = "\n"))
        File(reports, "first5000.csv").writeText(prefix.joinToString("\n", postfix = "\n"))
        totals.add(all.row("all"))
        File(reports, "aggregate.csv").writeText((listOf(Stats.header(true)) + totals).joinToString("\n", postfix = "\n"))
        File(reports, "categories.csv").writeText((listOf(Stats.header(false)) + categories).joinToString("\n", postfix = "\n"))
    }

    private data class Played(
        val game: Game, val automatic: Int, val distribution: Int,
        val shared: Int, val auctions: Int, val bids: Int
    )

    private fun play(start: Game, preferences: Random, tactics: Random): Played {
        var game = start
        var automatic = 0
        var distribution = 0
        var shared = 0
        var auctions = 0
        var bids = 0
        val slots = IntArray(2) { SLOTS }
        val money = IntArray(2) { BUDGET }
        while (game.phase != Phase.FINISHED) {
            val index = game.index
            check(index in start.pool.indices && game.current == start.pool[index])
            check(game.starter == (start.starter + index) % 2 && game.high == 0)
            // Independent private taste per lot. No tier, future item or
            // predicted judge score is available to either simulated player.
            val taste = IntArray(2) { preferences.nextInt(-4, 5) }
            val target: Int
            val price: Int
            when (game.phase) {
                Phase.AUCTION -> {
                    auctions++
                    val limit = IntArray(2) { p ->
                        val fairShare = money[p] / slots[p]
                        if (taste[p] == 4 && tactics.nextInt(5) == 0) money[p]
                        else (fairShare + taste[p]).coerceIn(1, money[p])
                    }
                    // Each bid raises the price, bounded by the original budget.
                    while (game.canBid && game.minimum <= limit[game.turn]) {
                        val bid = game.minimum + tactics.nextInt(minOf(3, limit[game.turn] - game.minimum + 1))
                        val old = game
                        game = Engine.bid(old, bid, old.revision)
                        check(game.high == bid && game.high > old.high && game.high <= BUDGET)
                        check(game.index == index && game.turn == 1 - old.turn && game.canSell)
                        check(game.balances == old.balances)
                        bids++
                    }
                    target = checkNotNull(game.leader)
                    price = game.high
                    game = Engine.sell(game, game.revision)
                }
                Phase.DISTRIBUTION -> {
                    distribution++
                    val chooser = checkNotNull(game.distributor)
                    target = if (taste[chooser] >= 0) chooser else 1 - chooser
                    price = if (target == chooser) 1 else 0
                    game = Engine.give(game, target, game.revision)
                }
                Phase.SHARED -> {
                    shared++
                    target = when {
                        slots[0] == slots[1] -> tactics.nextInt(2)
                        slots[0] > slots[1] -> 0
                        else -> 1
                    }
                    price = 0
                    game = Engine.give(game, target, game.revision)
                }
                Phase.FINISHED -> error("Unexpected terminal state")
            }

            check(game.index > index && game.pool == start.pool)
            check(game.sales[index].player == target && game.sales[index].price == price)
            slots[target]--
            money[target] -= price
            if (slots[target] == 0) {
                check(game.phase == Phase.FINISHED)
                automatic = game.index - index - 1
                check(automatic == slots[1 - target])
                check(game.sales.drop(index + 1).all { it.player == 1 - target && it.price == 0 })
                slots[1 - target] = 0
            } else check(game.index == index + 1)
            check(money.all { it >= 0 } && game.balances == money.toList())
            check(slots.all { it >= 0 } && slots.sum() + game.index == 2 * SLOTS)
        }
        check(game.rosters.all { it.size == SLOTS })
        check(game.rosters.flatten().toSet() == start.pool.toSet())
        check(auctions + distribution + shared + automatic == 2 * SLOTS)
        return Played(game, automatic, distribution, shared, auctions, bids)
    }

    private class Stats {
        var rounds = 0
        var series = 0
        private val openingWins = IntArray(3) // first bidder, other player, tie
        private val seatWins = IntArray(3) // seat 1, seat 2, tie
        private val seriesWins = IntArray(3)
        private var seatOneOpens = 0
        private var firstPoints = 0
        private var secondPoints = 0
        private var margins = 0
        private var close = 0
        private var auctions = 0
        private var bids = 0
        private var automatic = 0
        private var distribution = 0
        private var shared = 0
        private var distributionRounds = 0
        private var sharedRounds = 0

        fun record(round: Round, opener: Int, played: Played) {
            rounds++
            if (opener == 0) seatOneOpens++
            val winner = round.winner
            openingWins[when (winner) { null -> 2; opener -> 0; else -> 1 }]++
            seatWins[winner ?: 2]++
            val scores = round.scores
            val margin = abs(scores[0] - scores[1])
            if (margin <= 3) close++
            margins += margin
            firstPoints += scores[opener]
            secondPoints += scores[1 - opener]
            auctions += played.auctions
            bids += played.bids
            automatic += played.automatic
            distribution += played.distribution
            shared += played.shared
            if (played.distribution > 0) distributionRounds++
            if (played.shared > 0) sharedRounds++
        }

        fun finishSeries(value: Series) {
            series++
            seriesWins[value.champion ?: 2]++
        }

        private fun mean(sum: Int, count: Int = rounds) =
            String.format(Locale.ROOT, "%.5f", sum.toDouble() / count)

        fun row(language: String, title: String? = null): String {
            check(rounds == seatWins.sum() && rounds == openingWins.sum())
            check(auctions + automatic + distribution + shared == rounds * 2 * SLOTS)
            check(seriesWins.sum() == series)
            val row = mutableListOf<Any>(language)
            if (title != null) row.add("\"" + title.replace("\"", "\"\"") + "\"")
            row.addAll(listOf(rounds, openingWins[0], openingWins[1], openingWins[2],
                seatOneOpens, seatWins[0], seatWins[1], mean(firstPoints), mean(secondPoints),
                mean(firstPoints + secondPoints, 2 * rounds), mean(margins), close, close - openingWins[2],
                bids, auctions, automatic, distribution, shared, distributionRounds, sharedRounds))
            if (title == null) row.addAll(listOf(series, seriesWins[0], seriesWins[1], seriesWins[2]))
            return row.joinToString(",")
        }

        companion object {
            fun header(aggregate: Boolean) = "language," + (if (aggregate) "" else "category,") +
                "rounds,opener_wins,other_wins,round_ties,seat1_opens,seat1_wins,seat2_wins," +
                "mean_opener_score,mean_other_score,mean_score,mean_abs_margin," +
                "close_rounds_0_to_3,close_decisions_1_to_3,bids,auction_sales,automatic_items," +
                "distribution_items,shared_items,distribution_rounds,shared_rounds" +
                (if (aggregate) ",series,seat1_series_wins,seat2_series_wins,series_ties" else "")
        }
    }
}
