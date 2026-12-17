package tr.muzayede.judge

import java.io.InputStream
import java.io.IOException

fun LineupModel.Companion.load(stream: InputStream): LineupModel? = try {
    stream.use { load(it.readBytes()) }
} catch (_: IOException) {
    null
}
