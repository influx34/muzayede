package tr.muzayede.judge

import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Test

class DrawTest {
    private val assets = File("../app/src/main/assets")
    private val model = requireNotNull(LineupModel.load(File(assets, "judge.bin").readBytes()))
    private val all = listOf("categories.json", "categories_en.json").flatMap {
        Json.decodeFromString<List<Category>>(File(assets, it).readText())
    }

    @Test fun everyBackupAndEveryLivePoolIsPlayable() = runBlocking {
        check(all.size == 210)
        for ((index, cat) in all.withIndex()) {
            val moderator = Moderator(null, Random(553231 + index), cat.language, model)
            val judge = requireNotNull(model.scorer(cat))
            for (size in 2..10) {
                val backup = FairDraw.backup(cat, size, judge)
                check(backup.size == size * 2 && backup.toSet().size == backup.size)
                var previous = emptySet<String>()
                repeat(3) {
                    val pool = moderator.plan(cat.title, cat, emptyList(), 2*size, previous).pool
                    check(pool.size == size*2 && pool.distinct().size == pool.size)
                    check(FairDraw.viable(pool, judge))
                    if (size == 2) {
                        val margins = (1..3).map { i ->
                            val pair = listOf(pool[0], pool[i])
                            val r = moderator.judge(cat, listOf(pair, pool - pair.toSet())).reviews
                            r[0].total - r[1].total
                        }
                        check(margins.count { it == 0 } == 1) { "${cat.title}: $pool" }
                    }
                    previous = pool.toSet()
                }
            }
        }
    }

    @Test fun breakfastCounterexampleUsesActualCatalogAndEitherSeat() {
        val cat = all.single { it.title == "Kahvaltı menüsü" }
        val m = Moderator(null, language = "tr", model = model)
        val a = listOf("Menemen", "Sıcak simit", "Beyaz peynir", "Vişne reçeli", "Kokoreç")
        val b = listOf("Sucuklu yumurta", "Mıhlama", "Siyah zeytin", "Avokado ezmesi", "Lahmacun")
        val r = m.judge(cat, listOf(a,b))
        check(r.onDevice && r.reviews.map { it.total } == listOf(85,80))
        check(r.reviews == m.judge(cat, listOf(b.reversed(),a.reversed())).reviews.reversed())
    }

    @Test fun positionAudit() = runBlocking {
        val extended = System.getenv("MUZAYEDE_DRAW_AUDIT") == "1"
        val trials = if (extended) 1000 else 32
        val report = StringBuilder("category,language,position,top,regular,surprise,wildcard,distinct_items\n")
        for ((index, cat) in all.withIndex()) {
            val moderator = Moderator(null, Random(191919 + index), cat.language, model)
            val groups = cat.groups.flatMapIndexed { i, g -> g.map { it to i } }.toMap()
            val counts = Array(10) { IntArray(4) }
            val seen = Array(10) { mutableSetOf<String>() }
            var previous = emptySet<String>()
            repeat(trials) {
                val pool = moderator.plan(cat.title, cat, emptyList(), 10, previous).pool
                check(pool.none { it in previous } && pool.distinct().size == 10)
                check(cat.groups.all { g -> pool.count { it in g } in 2..3 })
                pool.forEachIndexed { pos, item ->
                    counts[pos][groups.getValue(item)]++
                    seen[pos].add(item)
                }
                previous = pool.toSet()
            }
            for (pos in counts.indices) {
                check(seen[pos].size >= if (extended) 32 else 6) { "${cat.title}, $pos" }
                if (extended) check(counts[pos].all { it in 160..340 })
                report.append("$index,${cat.language},${pos+1},${counts[pos].joinToString(",")},${seen[pos].size}\n")
            }
        }
        if (extended) File("build/reports/positions.csv").apply {
            parentFile.mkdirs()
            writeText(report.toString())
        }
    }
}
