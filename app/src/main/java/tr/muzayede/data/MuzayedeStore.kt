package tr.muzayede.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tr.muzayede.engine.Game
import tr.muzayede.engine.Round
import tr.muzayede.engine.Series
import tr.muzayede.judge.Category
import java.util.Locale

private val Context.preferences by preferencesDataStore("tercihler")
private val audioKey = booleanPreferencesKey("ses")
private val urlKey = stringPreferencesKey("moderator")
private val languageKey = stringPreferencesKey("language")

fun initialLanguage() = if (Locale.getDefault().language == "tr") "tr" else "en"

data class Options(
    val audio: Boolean = true,
    val endpoint: String = "",
    val language: String = initialLanguage()
)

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

data class Record(val id: Long, val round: Round? = null, val series: Series? = null)

/** Update the active session and its history in one transaction. */
class MuzayedeStore(private val context: Context, name: String = "muzayede.db") :
    SQLiteOpenHelper(context, name, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE current_game (id INTEGER PRIMARY KEY, body TEXT NOT NULL)")
        db.execSQL("CREATE TABLE results (id INTEGER NOT NULL, kind INTEGER NOT NULL, body TEXT NOT NULL, PRIMARY KEY(id,kind))")
        db.execSQL("CREATE TABLE recent (title TEXT PRIMARY KEY, body TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    suspend fun options(): Options {
        val p = context.preferences.data.first()
        return Options(p[audioKey] ?: true, p[urlKey] ?: "",
            p[languageKey]?.takeIf { it == "en" || it == "tr" } ?: initialLanguage())
    }

    suspend fun preferences(options: Options) {
        context.preferences.edit {
            it[audioKey] = options.audio
            it[urlKey] = options.endpoint
            it[languageKey] = options.language
        }
    }

    fun categories(language: String): List<Category> {
        val file = if (language == "en") "categories_en.json" else "categories.json"
        return context.assets.open(file).bufferedReader().use {
            Json.decodeFromString<List<Category>>(it.readText()).also { catalog ->
                check(catalog.isNotEmpty() && catalog.all { row -> row.language == language })
            }
        }
    }

    fun restore(): Session? =
        readableDatabase.rawQuery("SELECT body FROM current_game WHERE id=1", null).use {
            if (it.moveToFirst()) Json.decodeFromString<Session>(it.getString(0)) else null
        }

    fun recent(title: String): Set<String> =
        readableDatabase.rawQuery("SELECT body FROM recent WHERE title=?", arrayOf(title)).use {
            if (it.moveToFirst()) Json.decodeFromString<Set<String>>(it.getString(0)) else emptySet()
        }

    fun history(): List<Record> = buildList {
        readableDatabase.rawQuery("SELECT id, kind, body FROM results ORDER BY id DESC", null).use {
            while (it.moveToNext()) {
                val id = it.getLong(0)
                val body = it.getString(2)
                add(if (it.getInt(1) == 0) Record(id, round = Json.decodeFromString<Round>(body))
                    else Record(id, series = Json.decodeFromString<Series>(body)))
            }
        }
    }

    fun save(active: Session?, round: Round? = null, ended: Series? = null, newPool: Game? = null) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (active == null) db.delete("current_game", null, null)
            else db.execSQL("INSERT OR REPLACE INTO current_game VALUES(1,?)", arrayOf(Json.encodeToString(active)))
            if (round != null) db.execSQL("INSERT OR REPLACE INTO results VALUES(?,0,?)",
                arrayOf(round.time, Json.encodeToString(round)))
            if (ended != null) db.execSQL("INSERT OR REPLACE INTO results VALUES(?,1,?)",
                arrayOf(ended.rounds.firstOrNull()?.time ?: System.currentTimeMillis(),
                    Json.encodeToString(ended)))
            if (newPool != null) db.execSQL("INSERT OR REPLACE INTO recent VALUES(?,?)",
                arrayOf(newPool.category, Json.encodeToString(newPool.pool)))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
