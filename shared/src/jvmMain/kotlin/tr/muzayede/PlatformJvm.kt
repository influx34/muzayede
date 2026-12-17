package tr.muzayede

import java.net.URI
import tr.muzayede.judge.AIService
import tr.muzayede.judge.HttpsAIService

internal actual fun currentTime(): Long = System.currentTimeMillis()
internal actual fun validHttpsEndpoint(value: String): Boolean {
    val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return false
    return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() &&
        uri.userInfo == null && uri.query == null && uri.fragment == null && (uri.port == -1 || uri.port in 1..65535)
}
internal actual fun generator(endpoint: String): AIService? = HttpsAIService(endpoint)
