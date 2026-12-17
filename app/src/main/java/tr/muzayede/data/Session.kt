package tr.muzayede.data

import java.util.Locale
import kotlinx.serialization.Serializable
import tr.muzayede.engine.*
import tr.muzayede.judge.Category
import tr.muzayede.judge.LineupModel

fun initialLanguage() = if (Locale.getDefault().language == "tr") "tr" else "en"

@Serializable
data class Options(
    val audio: Boolean = true,
    val endpoint: String = "",
    val language: String = initialLanguage(),
    val music: Boolean = audio,
    val muted: Boolean = false
) {
    val audible: Boolean get() = !muted && (music || audio)

    fun toggleMute(): Options = when {
        audible -> copy(muted = true)
        music || audio -> copy(muted = false)
        else -> copy(audio = true, music = true, muted = false)
    }
}

@Serializable
data class Match(
    val id: Long,
    val game: Game,
    val category: Category,
    val automatic: Int = 0,
    // Save the whole sale atomically and track animation progress separately.
    val pending: Int? = null
) {
    init {
        require(pending == null || pending in 0 until game.index)
    }

    val autoNumber: Int get() = pending?.let { it - (game.index - automatic) + 1 } ?: 0
    val visibleIndex: Int get() = pending ?: game.index
    fun arrived(): Match = if (pending == null) this
        else copy(pending = (pending + 1).takeIf { it < game.index })
}

@Serializable
data class Session(
    val id: Long,
    val match: Match? = null,
    val series: Series? = null,
    val tieBreak: Boolean = false
)

@Serializable
data class Record(val id: Long, val round: Round? = null, val series: Series? = null)

/** Android uses a SQLite transaction. Desktop commits one versioned snapshot. */
interface GameStore {
    suspend fun options(): Options
    suspend fun preferences(options: Options)
    fun categories(language: String): List<Category>
    fun model(): LineupModel?
    fun restore(): Session?
    fun recent(title: String): Set<String>
    fun history(): List<Record>
    fun save(active: Session?, round: Round? = null, ended: Series? = null, newPool: Game? = null)
}
