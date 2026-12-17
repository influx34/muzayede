package tr.muzayede.engine

import kotlin.random.Random

/**
 * Android ve arayüzden bağımsız iki kişilik oyun motoru.
 * Her işlem, düğmenin gösterildiği andaki sürüm numarasını taşır. Eski bir
 * ekrandan gelen ikinci dokunuş aynı ürünü tekrar satamaz veya dağıtamaz.
 */
object Engine {
    fun start(
        names: List<String>,
        budget: Int,
        capacity: Int,
        category: String,
        pool: List<String>,
        random: Random = Random.Default
    ): Game = Game(
        names = names.map { it.trim() },
        budget = budget,
        capacity = capacity,
        category = category.trim(),
        pool = pool.map { it.trim() },
        firstStarter = random.nextInt(2)
    )

    fun bid(game: Game, amount: Int, revision: Int): Game {
        if (revision != game.revision || !game.canBid) return game
        val player = game.turn
        if (amount !in game.minimum..game.balances[player]) return game
        return game.copy(
            bids = List(2) { if (it == player) amount else game.bids[it] },
            revision = revision + 1
        )
    }

    fun sell(game: Game, revision: Int): Game {
        if (revision != game.revision || !game.canSell) return game
        return award(game, game.leader ?: return game, game.high)
    }

    fun give(game: Game, to: Int, revision: Int): Game {
        if (revision != game.revision || to !in 0..1) return game
        val price = when (game.phase) {
            Phase.DISTRIBUTION -> if (to == game.distributor) 1 else 0
            Phase.SHARED -> 0
            else -> return game
        }
        return award(game, to, price)
    }

    private fun award(game: Game, player: Int, price: Int): Game {
        val sales = game.sales.toMutableList()
        sales.add(Sale(player, price))
        // Kontenjan, bütçe kuralından önce gelir. Aktarım aynı işlemde biter.
        if (sales.count { it.player == player } == game.capacity) {
            repeat(game.pool.size - sales.size) { sales.add(Sale(1 - player, 0)) }
        }
        return game.copy(
            sales = sales,
            bids = listOf(0, 0),
            revision = game.revision + 1
        )
    }
}
