package tr.muzayede.desktop

import java.util.concurrent.Executors
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip

/** Each window owns its clips. Only the mixer worker touches the native sound device. */
internal class DesktopAudio(private var sale: Long, private var win: Long) {
    private val worker = Executors.newSingleThreadExecutor {
        Thread(it, "MuzayedeAudio").apply { isDaemon = true }
    }
    private val clips = mutableMapOf<String, Clip>()
    private var musicOn = false
    private var effectsOn = false

    fun update(music: Boolean, effects: Boolean, saleEvent: Long, victoryEvent: Long) {
        val gavel = effects && effectsOn && saleEvent > sale
        val victory = effects && effectsOn && victoryEvent > win
        // Consume even muted/background events, so a focus change cannot play them later.
        sale = saleEvent
        win = victoryEvent
        val changeMusic = musicOn != music
        if (!changeMusic && effectsOn == effects && !gavel && !victory) return
        musicOn = music
        effectsOn = effects
        worker.execute {
            if (changeMusic) {
                if (music) {
                    // Clip loops between frame boundaries and resumes from the paused frame.
                    withClip("music") { loop(Clip.LOOP_CONTINUOUSLY) }
                } else stop("music")
            }
            if (!effects) {
                stop("gavel")
                stop("victory")
            }
            if (gavel) once("gavel")
            if (victory) once("victory")
        }
    }

    private fun once(name: String) = withClip(name) {
        stop()
        framePosition = 0
        start()
    }

    private fun stop(name: String) {
        runCatching { clips[name]?.stop() }
    }

    private fun withClip(name: String, action: Clip.() -> Unit) {
        // The system mixer can be absent or disconnected at any time.
        runCatching {
            val clip = clips.getOrPut(name) {
                val url = requireNotNull(javaClass.getResource("/raw/$name.wav"))
                AudioSystem.getAudioInputStream(url).use { source ->
                    val line = AudioSystem.getClip()
                    try {
                        line.open(source)
                        line
                    } catch (failure: Exception) {
                        line.close()
                        throw failure
                    }
                }
            }
            clip.action()
        }.onFailure {
            runCatching { clips.remove(name)?.close() }
        }
    }

    fun close() {
        worker.execute {
            clips.values.forEach { runCatching { it.close() } }
            clips.clear()
        }
        worker.shutdown()
    }
}
