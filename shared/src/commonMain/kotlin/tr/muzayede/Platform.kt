package tr.muzayede

import tr.muzayede.judge.AIService

internal expect fun currentTime(): Long
internal expect fun validHttpsEndpoint(value: String): Boolean
internal expect fun generator(endpoint: String): AIService?

internal fun String.localizedLowercase(language: String): String =
    if (language == "tr") replace('I', 'ı').replace('İ', 'i').lowercase() else lowercase()
