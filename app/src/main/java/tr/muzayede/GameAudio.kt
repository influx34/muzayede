package tr.muzayede

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Serialize media and focus calls off the UI thread, including on devices without audio. */
internal class GameAudio(private val context: Context) {
    private val thread = HandlerThread("MuzayedeAudio").apply { start() }
    private val handler = Handler(thread.looper)
    private val manager by lazy { context.getSystemService(AudioManager::class.java) }
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()

    // Only these two flags are written from the activity thread.
    private var lastMusic = false
    private var lastEffects = false

    private val tracks = mutableMapOf<Int, AudioTrack>()
    private var focus: AudioFocusRequest? = null
    private var focused = false
    private var musicWanted = false
    private var lastEffectEnd = 0L
    private val releaseTransient = Runnable { if (!musicWanted) abandon() }

    fun update(music: Boolean, effects: Boolean, gavel: Boolean = false, victory: Boolean = false) {
        if (music == lastMusic && effects == lastEffects && !gavel && !victory) return
        lastMusic = music
        lastEffects = effects
        handler.post {
            val changeMusic = music != musicWanted
            musicWanted = music
            if (!effects) stopEffects()
            if (changeMusic || !music && !effects) {
                pauseMusic()
                abandon()
                if (music) startMusic()
            }
            if (effects && (gavel || victory) && (focused || !music && requestFocus(false))) {
                if (gavel) playEffect(R.raw.gavel)
                if (victory) playEffect(R.raw.victory)
                if (!music) {
                    handler.removeCallbacks(releaseTransient)
                    handler.postAtTime(releaseTransient, lastEffectEnd)
                }
            }
        }
    }

    private fun requestFocus(loop: Boolean): Boolean {
        if (focus != null) return focused
        val gain = if (loop) AudioManager.AUDIOFOCUS_GAIN else AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
        val request = AudioFocusRequest.Builder(gain).setAudioAttributes(attributes)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener({ change ->
                if (focus?.focusGain == gain) {
                    focused = change == AudioManager.AUDIOFOCUS_GAIN
                    if (focused) {
                        if (musicWanted) startMusic()
                    } else {
                        pauseMusic()
                        stopEffects()
                        if (change == AudioManager.AUDIOFOCUS_LOSS) abandon()
                    }
                }
            }, handler).build()
        focused = runCatching { manager?.requestAudioFocus(request) }.getOrNull() ==
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (focused) focus = request
        return focused
    }

    private fun abandon() {
        handler.removeCallbacks(releaseTransient)
        val request = focus
        focused = false
        focus = null
        if (request != null) runCatching { manager?.abandonAudioFocusRequest(request) }
    }

    private fun startMusic() {
        val music = track(R.raw.music) ?: return
        if (requestFocus(true)) runCatching { music.play() }.onFailure { abandon() }
    }

    private fun pauseMusic() {
        runCatching { tracks[R.raw.music]?.pause() }
    }

    private fun playEffect(id: Int) {
        val clip = track(id) ?: return
        runCatching {
            clip.stop()
            clip.setPlaybackHeadPosition(0)
            clip.play()
            val duration = 1000L * clip.bufferSizeInFrames / clip.sampleRate
            lastEffectEnd = maxOf(lastEffectEnd, SystemClock.uptimeMillis() + duration + 100)
        }
    }

    private fun stopEffects() {
        tracks.forEach { (id, clip) -> if (id != R.raw.music) runCatching { clip.stop() } }
    }

    // These three bundled files use a canonical 44-byte PCM WAV header. The hardware
    // loop ends exactly at the last sample, avoiding a timer and a restart gap.
    private fun track(id: Int): AudioTrack? = tracks[id] ?: runCatching {
        val wav = context.resources.openRawResource(id).use { it.readBytes() }
        val header = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        val size = header.getInt(40)
        require(header.getInt(0) == 0x46464952 && header.getInt(36) == 0x61746164)
        require(header.getShort(20).toInt() == 1 && header.getShort(22).toInt() == 1)
        require(header.getShort(34).toInt() == 16 && size == wav.size - 44 && size % 2 == 0)
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setSampleRate(header.getInt(24)).build()
        val clip = AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(size).build()
        try {
            check(clip.write(wav, 44, size) == size)
            if (id == R.raw.music) check(clip.setLoopPoints(0, size / 2, -1) == AudioTrack.SUCCESS)
            tracks[id] = clip
            clip
        } catch (failure: Exception) {
            clip.release()
            throw failure
        }
    }.getOrNull()

    fun close() {
        handler.post {
            abandon()
            tracks.values.forEach { runCatching { it.release() } }
            tracks.clear()
            thread.quitSafely()
        }
    }
}
