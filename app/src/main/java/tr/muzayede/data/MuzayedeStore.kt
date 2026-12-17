package tr.muzayede.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

import tr.muzayede.engine.Game
import tr.muzayede.engine.Round
import tr.muzayede.engine.Series
import tr.muzayede.judge.Category
import tr.muzayede.judge.LineupModel

private val Context.preferences by preferencesDataStore("tercihler")
private val audioKey = booleanPreferencesKey("ses")
private val musicKey = booleanPreferencesKey("music")
private val muteKey = booleanPreferencesKey("muted")
private val urlKey = stringPreferencesKey("moderator")
private val languageKey = stringPreferencesKey("language")

/** Update the active session and its history in one transaction. */
class MuzayedeStore(private val context: Context, name: String = "muzayede.db") :
    SQLiteOpenHelper(context, name, null, 1), GameStore {
    override fun model(): LineupModel? = try {
        LineupModel.load(context.assets.open(LineupModel.FILE).use { it.readBytes() })
    } catch (_: java.io.IOException) {
        null
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE current_game (id INTEGER PRIMARY KEY, body TEXT NOT NULL)")
        db.execSQL("CREATE TABLE results (id INTEGER NOT NULL, kind INTEGER NOT NULL, body TEXT NOT NULL, PRIMARY KEY(id,kind))")
        db.execSQL("CREATE TABLE recent (title TEXT PRIMARY KEY, body TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    override suspend fun options(): Options {
        val p = context.preferences.data.first()
        return Options(p[audioKey] ?: true, p[urlKey] ?: "",
            p[languageKey]?.takeIf { it == "en" || it == "tr" } ?: initialLanguage(),
            music = p[musicKey] ?: p[audioKey] ?: true, muted = p[muteKey] ?: false)
    }

    override suspend fun preferences(options: Options) {
        context.preferences.edit {
            it[audioKey] = options.audio
            it[musicKey] = options.music
            it[muteKey] = options.muted
            it[urlKey] = options.endpoint
            it[languageKey] = options.language
        }
    }

    override fun categories(language: String): List<Category> {
        val file = if (language == "en") "categories_en.json" else "categories.json"
        return context.assets.open(file).bufferedReader().use {
            Json.decodeFromString<List<Category>>(it.readText()).also { catalog ->
                check(catalog.isNotEmpty() && catalog.all { row -> row.language == language })
            }
        }
    }

    override fun restore(): Session? =
        readableDatabase.rawQuery("SELECT body FROM current_game WHERE id=1", null).use {
            if (it.moveToFirst()) savedGameJson.decodeFromString<Session>(it.getString(0)) else null
        }

    override fun recent(title: String): Set<String> =
        readableDatabase.rawQuery("SELECT body FROM recent WHERE title=?", arrayOf(title)).use {
            if (it.moveToFirst()) Json.decodeFromString<Set<String>>(it.getString(0)) else emptySet()
        }

    override fun history(): List<Record> = buildList {
        readableDatabase.rawQuery("SELECT id, kind, body FROM results ORDER BY id DESC", null).use {
            while (it.moveToNext()) {
                val id = it.getLong(0)
                val body = it.getString(2)
                add(if (it.getInt(1) == 0) Record(id, round = savedGameJson.decodeFromString<Round>(body))
                    else Record(id, series = savedGameJson.decodeFromString<Series>(body)))
            }
        }
    }

    override fun save(active: Session?, round: Round?, ended: Series?, newPool: Game?) {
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

// Results written before 1.3 also contained pre-rendered feedback. Only their scores matter.
internal val savedGameJson = Json { ignoreUnknownKeys = true }
