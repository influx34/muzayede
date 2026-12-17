package tr.muzayede.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import tr.muzayede.R
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.annotation.PluralsRes
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

/** Resolve in-app language independently of the system locale and the current Activity. */
class Copy(context: Context, language: String) {
    val locale = Locale.forLanguageTag(language)
    private val resources = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply { setLocale(this@Copy.locale) }
    ).resources

    operator fun invoke(@StringRes id: Int, vararg args: Any): String =
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)

    fun quantity(@PluralsRes id: Int, count: Int, vararg args: Any): String =
        resources.getQuantityString(id, count, *args)
}

val LocalCopy = staticCompositionLocalOf<Copy> { error("Language provider missing") }

@Composable
fun rememberCopy(language: String): Copy {
    val context = LocalContext.current
    return remember(context, language) { Copy(context, language) }
}

@Composable
fun rememberShare(ui: Copy): (String) -> Unit {
    val context = LocalContext.current
    return { body ->
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, body)
        }, ui(R.string.share)))
    }
}

@Composable
fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)
