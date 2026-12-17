package tr.muzayede.ui

import tr.muzayede.R

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import tr.muzayede.data.*
import tr.muzayede.engine.*
import tr.muzayede.judge.*
import java.util.Locale

enum class Page { HOME, SETUP, PLAY, RESULT, SERIES, SETTINGS, RULES, HISTORY }

data class Setup(
    val names: List<String> = listOf("", ""),
    val budget: Int = 20,
    val capacity: Int = 5,
    val preset: Category? = null,
    val title: String = "",
    val manual: String = "",
    val tournament: Boolean = false,
    val continuing: Boolean = false,
    val roundLimit: Int = 5,
    val tieBreak: Boolean = false
)

data class MuzayedeState(
    val page: Page = Page.HOME,
    val loading: String? = "Müzayede…",
    val error: String? = null,
    val options: Options = Options(),
    val categories: List<Category> = emptyList(),
    val session: Session? = null,
    val setup: Setup = Setup(),
    val history: List<Record> = emptyList(),
    val round: Round? = null,
    val board: Series? = null,
    val archived: Boolean = false,
    val fromBoard: Boolean = false,
    val soundEvent: Long = 0,
    val victoryEvent: Long = 0
)

class ArenaController(
    private val store: GameStore,
    private val scope: CoroutineScope,
    private val translate: (language: String) -> Copy
) {
    private val offlineModel by lazy { store.model() }
    private val _state = MutableStateFlow(MuzayedeState())
    val state = _state.asStateFlow()
    private val s get() = _state.value
    private var writing = false
    // Desktop persists preferences and matches in one snapshot. Serialize writes without
    // making sound controls consume a bid or a transfer's single arrival callback.
    private val writes = Mutex()
    private val ui get() = translate(s.options.language)

    init { load() }

    // Publish state changes only after the database transaction succeeds.
    private fun runAction(label: String? = null, action: suspend () -> Unit) {
        if (writing) return
        writing = true
        _state.update { it.copy(loading = label, error = null) }
        scope.launch {
            try {
                writes.withLock { action() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val info = if (e is IllegalArgumentException) e.message else null
                _state.update { it.copy(error = info ?: ui(R.string.load_error)) }
            } finally {
                _state.update { it.copy(loading = null) }
                writing = false
            }
        }
    }

    private suspend fun <T> io(block: suspend () -> T) = withContext(Dispatchers.IO) { block() }

    fun load() = runAction("Müzayede…") {
        val options = store.options()
        _state.update { it.copy(options = options) }
        val catalog = io { store.categories(options.language) }
        val active = io { store.restore() }
        _state.update { it.copy(categories = catalog, options = options, session = active) }
        if (active != null) resumeSession(active)
    }

    fun saveOptions(options: Options) = runAction {
        require(Moderator.validEndpoint(options.endpoint)) { ui(R.string.bad_url) }
        val catalog = if (s.options.language == options.language) s.categories
            else io { store.categories(options.language) }
        store.preferences(options)
        _state.update { it.copy(options = options, categories = catalog, page = Page.HOME, setup = Setup()) }
    }

    fun updateSound(options: Options) {
        val next = s.options.copy(audio = options.audio, music = options.music, muted = options.muted)
        if (s.options == next) return
        _state.update { it.copy(options = next) }
        scope.launch {
            try {
                writes.withLock {
                    if (s.options == next) store.preferences(next)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (s.options == next) _state.update { it.copy(error = ui(R.string.load_error)) }
            }
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }
    fun open(page: Page) {
        if (writing) return
        if (page == Page.HISTORY) {
            runAction(ui(R.string.loading_history)) {
                val records = io { store.history() }
                _state.update { it.copy(page = page, history = records, archived = true) }
            }
        } else _state.update { it.copy(page = page, archived = false, fromBoard = false) }
    }

    fun back() {
        if (writing) return
        when (s.page) {
            Page.RESULT -> when {
                s.fromBoard -> _state.update { it.copy(page = Page.SERIES, fromBoard = false) }
                s.archived -> open(Page.HISTORY)
                s.session?.series != null -> board()
                else -> open(Page.HOME)
            }
            Page.SERIES -> open(if (s.archived) Page.HISTORY else Page.HOME)
            Page.SETUP -> if (s.setup.continuing) board() else open(Page.HOME)
            else -> open(Page.HOME)
        }
    }

    fun edit(setup: Setup) = _state.update { it.copy(setup = setup) }

    fun setup(tournament: Boolean, continuing: Boolean = false, tieBreak: Boolean = false) {
        if (writing) return
        val previous = if (continuing) s.session?.series else null
        if (continuing && (previous == null || s.archived || s.session?.match != null)) return
        if (tieBreak && previous?.canBreakTie != true) return
        if (!tieBreak && previous?.atLimit == true) return
        val config = if (previous != null) {
            val others = s.categories.filter { c -> previous.rounds.none { it.game.category == c.title } }
            Setup(previous.names, previous.budget, previous.capacity,
                others.randomOrNull() ?: s.categories.randomOrNull(), tournament = true, continuing = true,
                roundLimit = previous.roundLimit, tieBreak = tieBreak || s.session?.tieBreak == true)
        } else Setup(names = List(2) { ui(R.string.player_default, it + 1) },
            preset = s.categories.firstOrNull { it.title == "Kahvaltı menüsü" || it.title == "Breakfast menu" }
            ?: s.categories.firstOrNull(), tournament = tournament)
        _state.update { it.copy(page = Page.SETUP, setup = config, archived = false) }
    }

    fun start() = runAction(ui(R.string.loading_pool)) {
        if (s.page != Page.SETUP) return@runAction
        val cfg = s.setup
        val previous = s.session.takeIf { cfg.continuing }
        if (cfg.continuing) {
            val series = previous?.series ?: return@runAction
            if (previous.match != null || series.atLimit && !(cfg.tieBreak && series.canBreakTie)) return@runAction
            if (cfg.tieBreak && series.roundLimit != 0 && !series.canBreakTie) return@runAction
        } else if (cfg.tournament) require(cfg.roundLimit in 2..99)
        val names = previous?.series?.names ?: cfg.names.map { it.trim() }.also { players ->
            require(players.all { it.isNotBlank() } && players.distinctBy { it.lowercase(ui.locale) }.size == 2) {
                ui(R.string.distinct_players)
            }
        }
        val title = cfg.preset?.title ?: cfg.title.trim()
        // Built-in catalogs keep their exact item set. The server only fills empty custom lists.
        val endpoint = if (cfg.preset == null && cfg.manual.isBlank()) s.options.endpoint else ""
        val plan = io {
            val moderation = Moderator(endpoint, s.options.language, offlineModel)
            moderation.plan(title, cfg.preset, cfg.manual.lines(), cfg.capacity * 2, store.recent(title))
        }
        val game = Engine.start(names, cfg.budget, cfg.capacity, plan.category.title, plan.pool)
        val series = previous?.series ?: if (cfg.tournament) Series(names, cfg.budget, cfg.capacity, roundLimit = cfg.roundLimit) else null
        val id = maxOf(System.currentTimeMillis(), (series?.rounds?.lastOrNull()?.time ?: 0) + 1)
        val match = Match(id, game, plan.category)
        val active = Session(previous?.id ?: id, match, series, cfg.tieBreak)
        // Keep completed rounds when replacing a tournament with a new game.
        val abandoned = s.session?.series?.takeIf { !cfg.continuing && it.rounds.isNotEmpty() }
        io { store.save(active, ended = abandoned, newPool = game) }
        _state.update { it.copy(session = active, page = Page.PLAY, round = null, board = null,
            archived = false, fromBoard = false) }
    }

    fun resume() = runAction { s.session?.let { resumeSession(it) } }

    private suspend fun resumeSession(session: Session) {
        when {
            session.match == null -> _state.update { it.copy(page = Page.SERIES, board = session.series, archived = false) }
            session.match.pending == null && session.match.game.phase == Phase.FINISHED -> evaluate(session)
            else -> _state.update { it.copy(page = Page.PLAY, archived = false) }
        }
    }

    fun bid(game: Game, amount: Int) = change(game) { Engine.bid(it, amount, game.revision) }
    fun sell(game: Game) = change(game) { Engine.sell(it, game.revision) }
    fun give(game: Game, player: Int) = change(game) { Engine.give(it, player, game.revision) }

    private fun change(rendered: Game, reducer: (Game) -> Game) = runAction {
        val active = s.session ?: return@runAction
        val match = active.match ?: return@runAction
        if (match.pending != null || match.game !== rendered || s.page != Page.PLAY) return@runAction
        val game = reducer(rendered)
        if (game === rendered) return@runAction
        val awarded = game.index > rendered.index
        val updated = active.copy(match = match.copy(game = game,
            pending = rendered.index.takeIf { awarded },
            automatic = (game.index - rendered.index - 1).coerceAtLeast(0)))
        io { store.save(updated) }
        _state.update { it.copy(session = updated,
            soundEvent = it.soundEvent + if (awarded && game.sales[rendered.index].price > 0) 1 else 0) }
    }

    fun arrived(rendered: Match) = runAction {
        val active = s.session ?: return@runAction
        if (s.page != Page.PLAY || active.match !== rendered || rendered.pending == null) return@runAction
        val next = rendered.arrived()
        val updated = active.copy(match = next)
        io { store.save(updated) }
        _state.update { it.copy(session = updated) }
        if (next.pending == null && next.game.phase == Phase.FINISHED) evaluate(updated)
    }

    private suspend fun evaluate(active: Session) {
        val match = requireNotNull(active.match)
        _state.update { it.copy(loading = ui(R.string.judging)) }
        val verdict = io {
            Moderator(null, language = match.category.language, model = offlineModel)
                .judge(match.category, match.game.rosters)
        }
        val round = Round(match.game, verdict, match.id, match.category.criteria, match.automatic)
        val series = active.series?.add(round)
        val showSummary = series != null && (series.atLimit || active.tieBreak)
        val ended = showSummary && series?.canBreakTie != true
        val winner = if (showSummary) series?.champion else round.winner
        val next = if (series == null || ended) null else active.copy(match = null, series = series)
        io { store.save(next, round, series.takeIf { ended }) }
        _state.update { it.copy(session = next, page = if (showSummary) Page.SERIES else Page.RESULT,
            round = round, board = series, fromBoard = false, archived = false,
            victoryEvent = it.victoryEvent + if (winner != null) 1 else 0) }
    }

    fun board() {
        if (!writing) _state.update { it.copy(page = Page.SERIES, board = it.session?.series ?: it.board, archived = false) }
    }

    fun endSeries() = runAction {
        val series = s.session?.series ?: return@runAction
        io { store.save(null, ended = series.takeIf { it.rounds.isNotEmpty() }) }
        _state.update { it.copy(page = Page.SERIES, session = null, board = series, archived = false,
            victoryEvent = it.victoryEvent + if (series.champion != null) 1 else 0) }
    }

    fun breakTie() {
        if (s.page == Page.SERIES && s.session?.series?.canBreakTie == true && !s.archived)
            setup(tournament = true, continuing = true, tieBreak = true)
    }

    fun record(record: Record) {
        _state.update { it.copy(page = if (record.series != null) Page.SERIES else Page.RESULT,
            archived = true, board = record.series, round = record.round, fromBoard = false) }
    }

    fun detail(round: Round) {
        _state.update { it.copy(page = Page.RESULT, round = round, fromBoard = true) }
    }
}
