@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
package tr.muzayede

import kotlinx.serialization.*
import kotlinx.serialization.json.*
import kotlin.coroutines.*
import kotlin.io.encoding.Base64
import tr.muzayede.engine.*
import tr.muzayede.judge.*

private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
private var model: LineupModel? = null

@Serializable
private data class Start(
    val names: List<String>,
    val budget: Int,
    val capacity: Int,
    val category: Category? = null,
    val language: String,
    val title: String = "",
    val manual: List<String> = emptyList(),
    val avoid: Set<String> = emptySet()
)

@Serializable
private data class Started(val game: Game, val category: Category)

// The web client exposes only the two offline paths. Neither can suspend.
private fun offlinePlan(request: Start): Plan {
    var completed: Result<Plan>? = null
    val plan = suspend {
        Moderator(null, language = request.language, model = model)
            .plan(request.title, request.category, request.manual, request.capacity * 2, request.avoid)
    }
    plan.startCoroutine(object : Continuation<Plan> {
        override val context = EmptyCoroutineContext
        override fun resumeWith(result: Result<Plan>) { completed = result }
    })
    return checkNotNull(completed).getOrThrow()
}

private fun action(name: String, payload: String): String {
    val data = json.parseToJsonElement(payload).jsonObject
    if (name == "init") {
        model = requireNotNull(LineupModel.load(Base64.decode(data.getValue("base64").jsonPrimitive.content)))
        return "true"
    }
    checkNotNull(model)
    if (name == "planStart") {
        val request = json.decodeFromJsonElement<Start>(data)
        val plan = offlinePlan(request)
        val game = Engine.start(request.names, request.budget, request.capacity, plan.category.title, plan.pool)
        return json.encodeToString(Started(game, plan.category))
    }
    if (name == "highlights") {
        val review = json.decodeFromJsonElement<Review>(data.getValue("review"))
        val criteria = json.decodeFromJsonElement<List<Criterion>>(data.getValue("criteria"))
        return json.encodeToString(review.highlights(criteria))
    }
    val game = json.decodeFromJsonElement<Game>(data.getValue("game"))
    if (name == "judge") {
        require(game.phase == Phase.FINISHED)
        val cat = json.decodeFromJsonElement<Category>(data.getValue("category"))
        require(game.category == cat.title)
        return json.encodeToString(Moderator(null, language = cat.language, model = model).judge(cat, game.rosters))
    }
    val revision = data.getValue("revision").jsonPrimitive.int
    val next = when (name) {
        "bid" -> Engine.bid(game, data.getValue("amount").jsonPrimitive.int, revision)
        "sell" -> Engine.sell(game, revision)
        "take" -> Engine.give(game, requireNotNull(game.distributor), revision)
        "give" -> Engine.give(game, 1 - requireNotNull(game.distributor), revision)
        "share" -> {
            require(game.phase == Phase.SHARED)
            Engine.give(game, data.getValue("player").jsonPrimitive.int, revision)
        }
        else -> error("Unknown action")
    }
    return json.encodeToString(next)
}

fun main() {
    js("globalThis").muzayede = ::action
}
