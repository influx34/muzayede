package tr.muzayede

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.junit.rules.ExternalResource
import kotlinx.coroutines.runBlocking
import tr.muzayede.data.*
import tr.muzayede.engine.*
import tr.muzayede.judge.Category
import tr.muzayede.judge.Criterion

@RunWith(AndroidJUnit4::class)
class MuzayedeDeviceTest {
    @get:Rule(order = 0) val language = object : ExternalResource() {
        private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
        private lateinit var original: Options
        override fun before() = runBlocking {
            MuzayedeStore(context).use {
                original = it.options()
                it.preferences(Options(language = "tr"))
            }
        }
        override fun after() = runBlocking {
            MuzayedeStore(context).use { it.preferences(original) }
        }
    }
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Test fun persistedSessionPreservesTurnPoolAndBids() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val category = Category("Kahvaltı",emptyList(),listOf(Criterion("Lezzet",100)))
        val game = Engine.start(listOf("Bora","Gül"),20,2,category.title,listOf("Çay","Simit","Bal","Muz"))
        val state = Session(12L,Match(12L,Engine.bid(game,4,0),category))
        val name = "persistence-test.db"
        MuzayedeStore(context,name).use { it.save(state,newPool=game) }
        MuzayedeStore(context,name).use {
            assertEquals(state,it.restore())
            assertEquals(game.pool.toSet(),it.recent(category.title))
        }
        context.deleteDatabase(name)
    }

    private fun button(label: String, substring: Boolean = false): SemanticsNodeInteraction {
        val ready = hasText(label, substring = substring) and hasClickAction() and isEnabled()
        compose.waitUntil(20_000) { compose.onAllNodes(ready).fetchSemanticsNodes().size == 1 }
        return compose.onNode(ready)
    }

    private fun tap(label: String) {
        button(label).performScrollTo().performClick()
    }

    private fun waitText(label: String) {
        compose.waitUntil(30_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitHome() {
        waitText("Yeni Oyun")
        compose.waitUntil(15000) { compose.onAllNodesWithText("Müzayede…").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun musicAndEffectsAreIndependentAndRemembered() {
        waitHome()
        compose.onNodeWithText("2 OYUNCU").assertDoesNotExist()
        tap("Ayarlar")
        button("Müzik").assertIsOn().performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Müzik") and isOff()).fetchSemanticsNodes().size == 1 }
        button("Ses efektleri").assertIsOn()
        tap("Kaydet")
        waitHome()
        compose.activityRule.scenario.recreate()
        waitHome()
        tap("Ayarlar")
        button("Müzik").assertIsOff()
        button("Ses efektleri").assertIsOn()
        tap("Kaydet")
        waitHome()
    }

    @Test fun soundPanelPreservesPendingAmountAndLiveTournamentBid() {
        waitHome()
        tap("Yeni Turnuva")
        button("Turu Başlat")
        tap("Turu Başlat")
        button("Teklif Ver")
        repeat(2) { compose.onNodeWithContentDescription("Teklif artır").performScrollTo().performClick() }
        fun icon(label: String) {
            compose.waitUntil(10_000) {
                compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().size == 1
            }
            compose.onNodeWithContentDescription(label).performClick()
        }
        icon("Ses ayarları")
        button("Müzik").assertIsOn().performClick()
        button("Müzik").assertIsOff()
        button("Ses efektleri").assertIsOn()
        button("Tüm sesleri kapat").performClick()
        button("Tüm sesleri aç").performClick()
        button("Müzik").assertIsOff()
        button("Ses efektleri").assertIsOn()
        icon("Kapat")
        tap("Teklif Ver")
        button("SAT")
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val session = MuzayedeStore(context).use { requireNotNull(it.restore()) }
        assertEquals(3, session.match!!.game.high)
        assertNotNull(session.series)
        icon("Ses ayarları")
        button("Müzik").assertIsOff()
        button("Ses efektleri").performClick()
        icon("Kapat")
        button("SAT")
        compose.activityRule.scenario.recreate()
        button("SAT")
        icon("Ses ayarları")
        button("Müzik").assertIsOff()
        button("Ses efektleri").assertIsOff()
        assertEquals(session, MuzayedeStore(context).use { it.restore() })
        icon("Kapat")
        icon("Turnuvayı sonlandır")
        button("Sonlandır").performClick()
        waitText("Turnuva sonucu")
    }

    @Test fun changingLanguageSwitchesCatalogAndOfflineResults() {
        waitHome()
        tap("Ayarlar")
        tap("English")
        tap("Save")
        waitText("New game")
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        runBlocking {
            MuzayedeStore(context).use {
                assertEquals("en", it.options().language)
                assertEquals(105, it.categories("en").size)
                assertEquals(105, it.categories("tr").size)
            }
        }
        compose.activityRule.scenario.recreate()
        tap("New game")
        tap("Breakfast menu")
        waitText("Search categories")
        compose.onNodeWithText("Kahvaltı menüsü").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close").performClick()
        repeat(4) { compose.onNodeWithContentDescription("Decrease Slots").performScrollTo().performClick() }
        tap("Start game")
        tap("Place bid")
        tap("SELL")
        waitText("Final results")
        compose.onNodeWithText("OFFLINE • TRAINED JUDGE").assertExists()
        tap("Main menu")
        tap("Settings")
        tap("Türkçe")
        tap("Kaydet")
        waitHome()
        tap("Yeni Oyun")
        waitText("Kahvaltı menüsü")
        compose.onNodeWithText("Breakfast menu").assertDoesNotExist()
    }

    private fun sellFirstBid() {
        button("Teklif Ver")
        compose.onNodeWithText("SAT").assertIsNotEnabled()
        tap("Teklif Ver")
        tap("SAT")
    }

    @Test fun aConfiguredGeneratorCannotChangePresetScoring() {
        waitHome()
        tap("Ayarlar")
        compose.onNodeWithText("Klasik").assertDoesNotExist()
        compose.onNodeWithText("İsteğe bağlı HTTPS sunucusu").performScrollTo()
            .performTextInput("https://example.invalid")
        tap("Kaydet")
        waitHome()
        tap("Yeni Oyun")
        waitText("Oyunu Başlat")
        repeat(4) { compose.onNodeWithContentDescription("Kontenjan azalt").performScrollTo().performClick() }
        tap("Oyunu Başlat")
        sellFirstBid()
        waitText("Büyük final")
        compose.onNodeWithText("ÇEVRİMDIŞI • EĞİTİLMİŞ JÜRİ").assertExists()
    }

    @Test fun firstBidAllowsSaleAndOneSlotTriggersFinal() {
        waitHome()
        tap("Yeni Oyun")
        waitText("Oyunu Başlat")
        repeat(4) { compose.onNodeWithContentDescription("Kontenjan azalt").performScrollTo().performClick() }
        tap("Oyunu Başlat")
        sellFirstBid()
        waitText("Büyük final")
        compose.onNodeWithText("ÇEVRİMDIŞI • EĞİTİLMİŞ JÜRİ").assertExists()
        compose.onNodeWithText("Kontenjan dolunca kalan 1 ürün",substring=true).assertExists()
    }

    @Test fun zeroBudgetDistributionThenJointDecision() {
        waitHome()
        tap("Yeni Oyun")
        waitText("Oyunu Başlat")
        repeat(19) { compose.onNodeWithContentDescription("Bütçe azalt").performScrollTo().performClick() }
        repeat(2) { compose.onNodeWithContentDescription("Kontenjan azalt").performScrollTo().performClick() }
        tap("Oyunu Başlat")
        button("Teklif Ver")
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val start = MuzayedeStore(context).use { requireNotNull(it.restore()?.match) }
        val first = start.game.turn
        val pool = start.game.pool
        sellFirstBid()
        tap("Rakibime ücretsiz ver  ·  0 puan")
        // The next item number can appear before the transfer ends. Wait for an enabled action.
        waitText("ÜRÜN 3 / 6")
        tap("Kendime al  ·  1 puan")
        waitText("Ürün kime gitsin?")

        // Give the fourth item to the first buyer to trigger two free transfers.
        val choice = button(start.game.names[first] + "  ·  Ücretsiz").performScrollTo()
        compose.waitForIdle()
        val clock = compose.mainClock
        clock.autoAdvance = false
        try {
            choice.performClick()
            for (number in 1..2) {
                val progress = hasText("Otomatik aktarım $number / 2", substring = true, ignoreCase = true)
                // Advance manually to inspect both transfers before the final screen.
                compose.waitUntil(20_000) {
                    clock.advanceTimeBy(64L)
                    compose.onAllNodes(progress).fetchSemanticsNodes().isNotEmpty()
                }
                val actions = hasText("Teklif Ver") or hasText("SAT") or
                    hasText("Ücretsiz", substring = true, ignoreCase = true) or
                    hasText("Kendime al", substring = true)
                compose.onAllNodes(actions and hasClickAction() and isEnabled()).assertCountEquals(0)
                compose.onNodeWithText("Büyük final").assertDoesNotExist()
                MuzayedeStore(context).use { db ->
                    val match = requireNotNull(db.restore()?.match)
                    assertEquals(start.id, match.id)
                    assertEquals(3 + number, match.pending)
                    assertEquals(pool, match.game.pool)
                }
            }
        } finally {
            clock.autoAdvance = true
        }
        waitText("Büyük final")
        MuzayedeStore(context).use { db ->
            assertNull(db.restore())
            val round = requireNotNull(db.history().first { it.id == start.id && it.round != null }.round)
            assertEquals(2, round.automatic)
            assertTrue(round.verdict.onDevice)
            assertEquals(listOf(0, 0), round.game.balances)
            assertEquals(listOf(pool[0], pool[1], pool[3]), round.game.rosters[first])
            assertEquals(listOf(pool[2], pool[4], pool[5]), round.game.rosters[1 - first])
        }
    }

    @Test fun twoRoundsAndTournamentArchive() {
        waitHome()
        tap("Yeni Turnuva")
        waitText("Turu Başlat")
        repeat(4) { compose.onNodeWithContentDescription("Kontenjan azalt").performScrollTo().performClick() }
        repeat(2) { index ->
            if (index == 1) tap("Sonraki tur")
            waitText("Turu Başlat")
            tap("Turu Başlat")
            sellFirstBid()
            waitText("Büyük final")
        }
        button("Seri tablosu", substring = true).performScrollTo().performClick()
        waitText("OYNANAN TURLAR  •  2")
        tap("Turnuvayı sonlandır")
        button("Sonlandır").performClick()
        waitText("Turnuva sonucu")
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        MuzayedeStore(context).use { db ->
            assertNull(db.restore())
            val series = db.history().first { it.series != null }.series!!
            assertEquals(2,series.rounds.size)
            assertEquals(2,series.rounds.map { it.game.category }.distinct().size)
            assertEquals(series.rounds.count { it.winner != null },series.wins.sum())
        }
    }
}
