package tr.muzayede.engine

import kotlinx.serialization.Serializable
import java.util.Locale

enum class Phase { AUCTION, DISTRIBUTION, SHARED, FINISHED }

/** Each sale corresponds to the item at the same index. Automatic transfers cost zero. */
@Serializable
internal data class Sale(val player: Int, val price: Int)

/**
 * The initial pool, sales and open bids are authoritative. Compute lineups
 * and balances directly from them so reloading cannot change the draw or balances.
 */
@Serializable
@ConsistentCopyVisibility
data class Game internal constructor(
    val names: List<String>,
    val budget: Int,
    val capacity: Int,
    val category: String,
    val pool: List<String>,
    private val firstStarter: Int,
    internal val sales: List<Sale> = emptyList(),
    val bids: List<Int> = listOf(0, 0),
    val revision: Int = 0
) {
    val index: Int get() = sales.size
    val current: String? get() = pool.getOrNull(index)
    val starter: Int get() = (firstStarter + index) % 2

    val balances: List<Int>
        get() = List(2) { player ->
            budget - sales.sumOf { if (it.player == player) it.price else 0 }
        }

    val rosters: List<List<String>>
        get() = List(2) { player ->
            sales.mapIndexedNotNull { i, sale -> pool[i].takeIf { sale.player == player } }
        }

    val phase: Phase
        get() {
            if (index == pool.size) return Phase.FINISHED
            val left = balances
            return when {
                left[0] == 0 && left[1] == 0 -> Phase.SHARED
                left[0] == 0 || left[1] == 0 -> Phase.DISTRIBUTION
                else -> Phase.AUCTION
            }
        }

    val distributor: Int?
        get() = if (phase == Phase.DISTRIBUTION) balances.indexOfFirst { it > 0 } else null

    val high: Int get() = maxOf(bids[0], bids[1])
    val minimum: Int get() = high + 1
    val leader: Int? get() = if (high == 0) null else bids.indexOf(high)
    val turn: Int get() = distributor ?: leader?.let { 1 - it } ?: starter
    val canSell: Boolean get() = phase == Phase.AUCTION && high > 0
    val canBid: Boolean get() = phase == Phase.AUCTION && balances[turn] >= minimum

    init {
        require(names.size == 2 && names.none { it.isBlank() })
        require(category.isNotBlank() && budget in 1..999 && capacity in 1..10)
        require(pool.size == 2 * capacity && pool.none { it.isBlank() })
        val turkish = Locale("tr", "TR")
        require(pool.distinctBy { it.trim().lowercase(turkish) }.size == pool.size)
        require(firstStarter in 0..1 && revision >= 0)

        // Replay sales to validate the rules that applied at each step, even on restore.
        val remaining = intArrayOf(budget, budget)
        val slots = intArrayOf(capacity, capacity)
        for ((player, price) in sales) {
            require(player in 0..1 && slots[player] > 0)
            require(price in 0..remaining[player])
            val other = 1 - player
            when {
                slots[other] == 0 || remaining[player] == 0 -> require(price == 0)
                remaining[other] == 0 -> require(price == 1)
                else -> require(price >= 1)
            }
            slots[player]--
            remaining[player] -= price
        }
        require(slots.all { it > 0 } || slots.all { it == 0 })
        require(bids.size == 2 && bids.indices.all { bids[it] in 0..remaining[it] })
        if (high > 0) {
            require(phase == Phase.AUCTION && bids[0] != bids[1] && bids[starter] > 0)
        }
    }
}
