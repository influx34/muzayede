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

class MainActivity : ComponentActivity() {
    private val model by viewModels<MuzayedeViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(0xFF0D0E1C.toInt())
        )
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val effects = remember {
                SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                ).build()
            }
            val sound = remember { effects.load(this@MainActivity, R.raw.gavel, 1) }
            var lastEvent by remember { mutableLongStateOf(state.soundEvent) }
            LaunchedEffect(state.soundEvent) {
                if (state.soundEvent > lastEvent && state.options.audio)
                    effects.play(sound, .82f, .82f, 1, 0, 1f)
                lastEvent = state.soundEvent
            }
            DisposableEffect(effects) { onDispose { effects.release() } }
            val copy = remember(state.options.language) {
                Copy(this@MainActivity, state.options.language)
            }
            CompositionLocalProvider(LocalCopy provides copy) {
                MuzayedeApp(state, model)
            }
        }
    }
}
