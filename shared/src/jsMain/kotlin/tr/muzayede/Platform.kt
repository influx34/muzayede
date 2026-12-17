package tr.muzayede

import tr.muzayede.judge.AIService

internal actual fun currentTime(): Long = kotlin.js.Date.now().toLong()
// The installable web version works entirely on device, including custom lists.
internal actual fun validHttpsEndpoint(value: String) = false
internal actual fun generator(endpoint: String): AIService? = null
