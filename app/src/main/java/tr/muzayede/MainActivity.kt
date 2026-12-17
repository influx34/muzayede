package tr.muzayede

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import tr.muzayede.ui.*

class MainActivity : ComponentActivity() {
    private val model by viewModels<MuzayedeViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(0xFF0D0E1C.toInt())
        )
        lifecycleScope.launch {
            val sound = GameAudio(applicationContext)
            try {
                repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    // Each resume starts at the current counters, never replaying old sales or wins.
                    val state = model.controller.state
                    var sale = state.value.soundEvent
                    var win = state.value.victoryEvent
                    try {
                        state.collect { s ->
                            val enabled = s.categories.isNotEmpty() && !s.options.muted
                            sound.update(
                                music = enabled && s.options.music,
                                effects = enabled && s.options.audio,
                                gavel = s.soundEvent > sale,
                                victory = s.victoryEvent > win
                            )
                            sale = s.soundEvent
                            win = s.victoryEvent
                        }
                    } finally {
                        sound.update(music = false, effects = false)
                    }
                }
            } finally {
                sound.close()
            }
        }
        setContent {
            val state by model.controller.state.collectAsStateWithLifecycle()
            val copy = remember(state.options.language) {
                Copy(this@MainActivity, state.options.language)
            }
            CompositionLocalProvider(LocalCopy provides copy) {
                MuzayedeApp(state, model.controller)
            }
        }
    }
}
