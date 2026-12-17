package tr.muzayede.judge

import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Keep provider credentials on the server and use Android's TLS verification. */
internal class HttpsAIService(private val base: String) : AIService {
    override suspend fun plan(request: PoolRequest): PoolResponse =
        Json.decodeFromString(post("/plan", Json.encodeToString(request)))

    override suspend fun judge(request: JudgeRequest): JudgeResponse =
        Json.decodeFromString(post("/judge", Json.encodeToString(request)))

    private suspend fun post(path: String, payload: String): String = withContext(Dispatchers.IO) {
        val connection = URL(base + path).openConnection() as HttpsURLConnection
        try {
            val bytes = payload.toByteArray(Charsets.UTF_8)
            connection.apply {
                requestMethod = "POST"
                doOutput = true
                useCaches = false
                instanceFollowRedirects = false
                connectTimeout = 4_000
                readTimeout = 18_000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setFixedLengthStreamingMode(bytes.size)
            }
            connection.outputStream.use { it.write(bytes) }
            require(connection.responseCode == 200)
            require(connection.contentType?.substringBefore(';')?.trim().equals("application/json", true))
            connection.inputStream.use { source ->
                val output = ByteArrayOutputStream()
                val chunk = ByteArray(4096)
                while (true) {
                    val size = source.read(chunk)
                    if (size == -1) break
                    require(output.size() + size <= 48 * 1024)
                    output.write(chunk, 0, size)
                }
                output.toString("UTF-8")
            }
        } finally {
            connection.disconnect()
        }
    }
}
