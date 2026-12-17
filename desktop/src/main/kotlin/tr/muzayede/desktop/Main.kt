package tr.muzayede.desktop

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import java.awt.Dimension
import java.util.concurrent.Executors
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import kotlinx.coroutines.delay
import tr.muzayede.data.DesktopStore
import tr.muzayede.ui.*

@Suppress("DEPRECATION")
fun main() = application {
    val scope = rememberCoroutineScope()
    val controller = remember { ArenaController(DesktopStore(), scope, ::Copy) }
    val s by controller.state.collectAsState()
    val windowState = rememberWindowState(
        position = WindowPosition(Alignment.Center),
        width = 1120.dp, height = 740.dp
    )
    val keys = remember { BidShortcuts() }
    val back = remember { DesktopBack() }
    var previous by remember { mutableStateOf(WindowPlacement.Floating) }
    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "Müzayede",
        icon = painterResource("muzayede.svg"),
        onPreviewKeyEvent = { event ->
            when (event.key) {
                Key.F11 -> {
                    if (event.type == KeyEventType.KeyUp) {
                        if (windowState.placement == WindowPlacement.Fullscreen) windowState.placement = previous
                        else {
                            previous = windowState.placement
                            windowState.placement = WindowPlacement.Fullscreen
                        }
                    }
                    true
                }
                Key.Escape -> {
                    if (event.type == KeyEventType.KeyUp) {
                        if (windowState.placement == WindowPlacement.Fullscreen) windowState.placement = previous
                        else back.action?.invoke()
                    }
                    true
                }
                else -> {
                    val action = when (event.key) {
                        Key.DirectionUp -> BidKey.Raise
                        Key.DirectionDown -> BidKey.Lower
                        Key.Enter -> BidKey.Bid
                        Key.S -> BidKey.Sell
                        else -> null
                    }
                    val handle = keys.invoke
                    if (action == null || handle == null || s.page != Page.PLAY ||
                        s.error != null || s.loading != null || s.session?.match?.pending != null) false
                    else {
                        if (event.type == KeyEventType.KeyUp) handle(action)
                        true
                    }
                }
            }
        }
    ) {
        LaunchedEffect(window) { window.minimumSize = Dimension(420, 520) }
        val gavel = remember { Gavel() }
        DisposableEffect(gavel) { onDispose { gavel.close() } }
        LaunchedEffect(s.soundEvent) { if (s.soundEvent > 0 && s.options.audio) gavel.play() }

        var notice by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(notice) {
            if (notice != null) {
                delay(2200)
                notice = null
            }
        }
        val showNotice = remember { { message: String -> notice = message } }
        CompositionLocalProvider(
            LocalCopy provides rememberCopy(s.options.language),
            LocalNotice provides showNotice,
            LocalDesktopBack provides back,
            LocalBidShortcuts provides keys,
            LocalDesktop provides true
        ) {
            Box(Modifier.fillMaxSize()) {
                MuzayedeApp(s, controller)
                AnimatedVisibility(notice != null, modifier = Modifier.align(Alignment.BottomCenter)) {
                    Text(notice.orEmpty(), color = Paper, modifier = Modifier.padding(24.dp)
                        .background(Edge, RoundedCornerShape(16.dp)).padding(16.dp))
                }
            }
        }
    }
}

/** No audio driver or disconnected output must never block the UI. */
private class Gavel {
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "Gavel").apply { isDaemon = true } }
    private var clip: Clip? = null

    init {
        worker.execute {
            clip = runCatching {
                AudioSystem.getAudioInputStream(javaClass.getResource("/raw/gavel.wav")).use { source ->
                    AudioSystem.getClip().apply { open(source) }
                }
            }.getOrNull()
        }
    }

    fun play() = worker.execute {
        runCatching {
            clip?.apply {
                stop()
                framePosition = 0
                start()
            }
        }
    }

    fun close() {
        worker.execute { clip?.close() }
        worker.shutdown()
    }
}
