package tr.muzayede

import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tr.muzayede.ui.*
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private val model by viewModels<MuzayedeViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(0xFF0D0E1C.toInt())
        )
        setContent {
            val state by model.controller.state.collectAsStateWithLifecycle()
            val gavel = remember { Gavel() }
            DisposableEffect(gavel) {
                gavel.load(applicationContext)
                onDispose { gavel.close() }
            }
            var lastEvent by remember { mutableLongStateOf(state.soundEvent) }
            LaunchedEffect(state.soundEvent) {
                if (state.soundEvent > lastEvent && state.options.audio)
                    gavel.play()
                lastEvent = state.soundEvent
            }
            val copy = remember(state.options.language) {
                Copy(this@MainActivity, state.options.language)
            }
            CompositionLocalProvider(LocalCopy provides copy) {
                MuzayedeApp(state, model.controller)
            }
        }
    }
}

// Audio services can stall during boot. Serialize native calls off the UI thread.
private class Gavel {
    private val worker = Executors.newSingleThreadExecutor()
    private var pool: SoundPool? = null
    private var sound = 0
    @Volatile private var ready = false

    fun load(context: android.content.Context) = worker.execute {
        try {
            val effects = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            ).build()
            pool = effects
            effects.setOnLoadCompleteListener { _, _, status -> ready = status == 0 }
            sound = effects.load(context, R.raw.gavel, 1)
        } catch (_: RuntimeException) {
            ready = false
        }
    }

    fun play() {
        if (ready) worker.execute {
            try {
                pool?.play(sound, .82f, .82f, 1, 0, 1f)
            } catch (_: RuntimeException) {
                ready = false
            }
        }
    }

    fun close() {
        ready = false
        worker.execute { pool?.release() }
        worker.shutdown()
    }
}
