package tr.muzayede.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import tr.muzayede.R
import tr.muzayede.data.DesktopStore
import tr.muzayede.data.GameStore
import tr.muzayede.data.Options
import tr.muzayede.engine.Phase
import tr.muzayede.ui.*

class DesktopTest {
    @get:Rule val folder = TemporaryFolder()
    private fun store() = DesktopStore(folder.root.toPath())

    private suspend fun ArenaController.waitUntil(done: (MuzayedeState) -> Boolean): MuzayedeState {
        val ready = withTimeout(10_000L) {
            state.first { it.error != null || (it.loading == null && done(it)) }
        }
        assertNull(ready.error)
        return ready
    }

    @Test fun languageResourcesAndSavedSettings() = runBlocking {
        val db = store()
        assertEquals(105, db.categories("tr").size)
        assertEquals(105, db.categories("en").size)
        assertNotNull(db.model())
        assertEquals("Ürün 2 / 8", Copy("tr")(R.string.item_number, 2, 8))
        assertEquals("1 pt", Copy("en").quantity(R.plurals.amount, 1, 1))
        assertEquals("9 pts", Copy("en").quantity(R.plurals.amount, 9, 9))
        val options = Options(false, "", "tr")
        db.preferences(options)
        assertEquals(options, store().options())
    }

    @Test fun audioPreferencesSurviveRestartAndMutePreservesTheMix() = runBlocking {
        val old = kotlinx.serialization.json.Json.decodeFromString<Options>("""{"audio":false}""")
        assertFalse(old.audible)
        val musicOnly = Options(audio = false, music = true)
        val db = store()
        db.options()
        db.preferences(musicOnly.toggleMute())
        val prefs = store().options()
        assertFalse(prefs.audible)
        assertEquals(musicOnly, prefs.toggleMute())
    }

    @Test fun adjustingMusicDuringTransferNeverDropsArrivalOrChangesTheBid() = runBlocking {
        val db = store()
        val saving = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val delayedStore = object : GameStore by db {
            override suspend fun preferences(options: Options) {
                saving.complete(Unit)
                withTimeout(5_000L) { resume.await() }
                db.preferences(options)
            }
        }
        val c = ArenaController(delayedStore, this, ::Copy)
        c.waitUntil { it.categories.isNotEmpty() }
        c.setup(true)
        c.start()
        val g = c.waitUntil { it.page == Page.PLAY }.session!!.match!!.game
        c.bid(g, 3)
        val bid = c.waitUntil { it.session?.match?.game?.canSell == true }.session!!.match!!.game
        c.sell(bid)
        val sale = c.waitUntil { it.session?.match?.pending == 0 }
        c.updateSound(sale.options.copy(music = false))
        withTimeout(5_000L) { saving.await() }
        assertFalse(c.state.value.options.music)
        assertTrue(c.state.value.options.audio)
        c.arrived(sale.session!!.match!!)
        resume.complete(Unit)
        val next = c.waitUntil { it.session?.match?.pending == null }
        assertEquals(Page.PLAY, next.page)
        assertEquals(1L, next.soundEvent)
        assertEquals(sale.session.match!!.game, next.session!!.match!!.game)
        assertEquals(3, next.session.match!!.game.sales.single().price)
        val reopened = store()
        assertEquals(next.options, reopened.options())
        assertEquals(next.session, reopened.restore())
    }

    @Test fun secondWindowCannotClobberANewerSave() = runBlocking {
        val writer = store()
        val other = store()
        writer.options()
        other.options()
        writer.preferences(Options(false, "", "en"))
        val stale = runCatching { other.preferences(Options(true, "", "tr")) }
        assertTrue(stale.exceptionOrNull() is IllegalStateException)
        assertEquals(Options(false, "", "en"), store().options())
    }

    @Test fun saveResumeAndCompleteTournamentWithOfflineJudge() = runBlocking {
        val first = ArenaController(store(), this, ::Copy)
        first.waitUntil { it.categories.isNotEmpty() }
        first.setup(true)
        first.start()
        val game = first.waitUntil { it.page == Page.PLAY }.session!!.match!!.game
        first.bid(game, 1)
        val after = first.waitUntil { it.session?.match?.game?.canSell == true }
        val second = ArenaController(store(), this, ::Copy)
        assertEquals(after.session, second.waitUntil { it.page == Page.PLAY }.session)
        repeat(32) {
            val s = second.state.value
            val match = s.session?.match ?: return@repeat
            val g = match.game
            when {
                match.pending != null -> second.arrived(match)
                g.canSell -> second.sell(g)
                g.phase == Phase.AUCTION -> second.bid(g, 1)
                else -> error("Unexpected phase")
            }
            second.waitUntil { it.session?.match != match }
        }
        val round = second.waitUntil { it.page == Page.RESULT }.round!!
        val expected = if (round.winner != null) 1L else 0L
        assertEquals(expected, second.state.value.victoryEvent)
        assertEquals(round.game.sales.count { it.price > 0 }.toLong(), second.state.value.soundEvent)
        assertTrue(round.verdict.onDevice)
        second.endSeries()
        second.waitUntil { it.session == null }
        assertEquals(expected * 2, second.state.value.victoryEvent)
        second.detail(round)
        assertEquals(expected * 2, second.state.value.victoryEvent)
        val saved = store()
        saved.options()
        assertNull(saved.restore())
        assertEquals(round, saved.history().single { it.round != null }.round)
        assertEquals(listOf(round), saved.history().single { it.series != null }.series!!.rounds)
        assertEquals(game.pool.toSet(), saved.recent(game.category))
    }

    @Suppress("DEPRECATION")
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test fun renderWideAndNarrowDesktop() = runBlocking {
        val controller = ArenaController(store(), this, ::Copy)
        val start = controller.waitUntil { it.categories.isNotEmpty() }
        controller.setup(false)
        val setup = controller.state.value
        controller.start()
        val play = controller.waitUntil { it.page == Page.PLAY }
        val outputs = File("build/reports/ui").apply { mkdirs() }
        for (page in listOf(start, setup, play)) for (width in listOf(1120, 510)) {
            val scene = ImageComposeScene(width = width, height = 700) {
                CompositionLocalProvider(
                    LocalCopy provides rememberCopy(page.options.language),
                    LocalBidShortcuts provides BidShortcuts(),
                    LocalDesktop provides true
                ) { MuzayedeApp(page, controller) }
            }
            try {
                scene.render(0L).close()
                scene.render(100_000_000L).close()
                scene.render(800_000_000L).use { image ->
                    image.encodeToData()!!.use { png ->
                        assertTrue(png.size > 1000)
                        File(outputs, page.page.name + "-" + width + ".png").writeBytes(png.bytes)
                    }
                }
            } finally {
                scene.close()
            }
        }
    }

    @Test fun scheduledTieAndOnlyOneExtraRoundSurviveRestarts() = runBlocking {
        suspend fun open(): ArenaController = ArenaController(store(), this, ::Copy).also {
            it.waitUntil { ready -> ready.categories.isNotEmpty() }
        }
        suspend fun finishTie(c: ArenaController) {
            c.edit(c.state.value.setup.copy(preset = null, title = "Rivers", manual = "Nile\nEuphrates"))
            c.start()
            val g = c.waitUntil { it.page == Page.PLAY }.session!!.match!!.game
            c.bid(g, 1)
            val b = c.waitUntil { it.session?.match?.game?.canSell == true }.session!!.match!!.game
            c.sell(b)
            repeat(2) { step ->
                val m = c.waitUntil { it.session?.match?.pending == step }.session!!.match!!
                c.arrived(m)
            }
            val end = c.waitUntil { it.page == Page.RESULT || it.page == Page.SERIES }
            assertEquals(null, end.round!!.winner)
            assertEquals(0L, end.victoryEvent)
        }
        var c = open()
        c.setup(true)
        assertEquals(5, c.state.value.setup.roundLimit)
        c.edit(c.state.value.setup.copy(roundLimit = 2, capacity = 1))
        finishTie(c)
        assertEquals(Page.RESULT, c.state.value.page)
        c.setup(true, true)
        assertEquals(2, c.state.value.setup.roundLimit)
        finishTie(c)
        assertEquals(Page.SERIES, c.state.value.page)
        c = open()
        assertTrue(c.state.value.board!!.canBreakTie)
        c.setup(true, true)
        assertEquals(Page.SERIES, c.state.value.page)
        c.breakTie()
        assertTrue(c.state.value.setup.tieBreak)
        c.back()
        c.breakTie()
        finishTie(c)
        val board = c.state.value.board!!
        assertTrue(board.extraPlayed && !board.canBreakTie)
        assertEquals(3, board.rounds.size)
        assertNull(c.state.value.session)
        c.breakTie()
        assertEquals(Page.SERIES, c.state.value.page)
        val disk = store()
        disk.options()
        assertNull(disk.restore())
        assertEquals(board, disk.history().single { it.series != null }.series)
    }
}
