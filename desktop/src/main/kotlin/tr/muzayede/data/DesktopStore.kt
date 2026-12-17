package tr.muzayede.data

import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tr.muzayede.engine.Game
import tr.muzayede.engine.Round
import tr.muzayede.engine.Series
import tr.muzayede.judge.Category
import tr.muzayede.judge.LineupModel

private fun defaultDirectory(): Path {
    val home = Path.of(System.getProperty("user.home"))
    val os = System.getProperty("os.name").lowercase()
    val root = when {
        os.startsWith("windows") -> System.getenv("LOCALAPPDATA")?.let { Path.of(it) }
            ?: home.resolve("AppData/Local")
        os.startsWith("mac") -> home.resolve("Library/Application Support")
        else -> home.resolve(".local/share")
    }
    return root.resolve("Muzayede")
}

@Serializable
private data class Snapshot(
    val revision: Long = 0,
    val options: Options = Options(),
    val session: Session? = null,
    val recent: Map<String, Set<String>> = emptyMap(),
    val history: List<Record> = emptyList()
)

/**
 * Each bid or animation checkpoint commits a full snapshot by same-volume rename.
 * An older window cannot silently overwrite a more recent saved game.
 */
class DesktopStore(private val directory: Path = defaultDirectory()) : GameStore {
    private val file = directory.resolve("game-v1.json")
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private var data = Snapshot()

    private fun read() = if (Files.exists(file)) json.decodeFromString<Snapshot>(Files.readString(file))
        else Snapshot()

    private fun commit(next: Snapshot) {
        Files.createDirectories(directory)
        FileChannel.open(directory.resolve("game.lock"), CREATE, WRITE).use { channel ->
            channel.lock().use {
                check(data.revision == read().revision) { "Another window updated this game" }
                val nextRevision = next.copy(revision = data.revision + 1)
                val stage = Files.createTempFile(directory, "game-", ".tmp")
                try {
                    Files.writeString(stage, json.encodeToString(nextRevision))
                    try {
                        Files.move(stage, file, ATOMIC_MOVE, REPLACE_EXISTING)
                    } catch (_: AtomicMoveNotSupportedException) {
                        Files.move(stage, file, REPLACE_EXISTING)
                    }
                    data = nextRevision
                } finally {
                    Files.deleteIfExists(stage)
                }
            }
        }
    }

    override suspend fun options(): Options = withContext(Dispatchers.IO) {
        data = read()
        data.options
    }

    override suspend fun preferences(options: Options) = withContext(Dispatchers.IO) {
        commit(data.copy(options = options))
    }

    override fun restore() = data.session
    override fun recent(title: String) = data.recent[title].orEmpty()
    override fun history() = data.history

    override fun save(active: Session?, round: Round?, ended: Series?, newPool: Game?) {
        var records = data.history
        if (round != null) {
            records = listOf(Record(round.time, round = round)) +
                records.filterNot { it.id == round.time && it.round != null }
        }
        if (ended != null && ended.rounds.isNotEmpty()) {
            val id = ended.rounds.first().time
            records = listOf(Record(id, series = ended)) +
                records.filterNot { it.id == id && it.series != null }
        }
        val recent = if (newPool == null) data.recent
            else data.recent + (newPool.category to newPool.pool.toSet())
        commit(data.copy(session = active, recent = recent, history = records))
    }

    override fun categories(language: String): List<Category> {
        val source = if (language == "tr") "categories.json" else "categories_en.json"
        val text = requireNotNull(javaClass.getResourceAsStream("/assets/$source"))
            .bufferedReader().use { it.readText() }
        return Json.decodeFromString<List<Category>>(text).also { entries ->
            check(entries.isNotEmpty() && entries.all { it.language == language })
        }
    }

    override fun model(): LineupModel? = javaClass.getResourceAsStream("/assets/" + LineupModel.FILE)
        ?.use { LineupModel.load(it.readBytes()) }
}
