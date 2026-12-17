package tr.muzayede.ui

import android.content.Context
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
