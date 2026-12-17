package tr.muzayede.ui

import androidx.compose.runtime.*
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.util.Locale
import tr.muzayede.Message
import tr.muzayede.Quantity
import tr.muzayede.R

class Copy(language: String) {
    val locale: Locale = Locale.forLanguageTag(language)
    val turkish get() = locale.language == "tr"

    operator fun invoke(id: Message, vararg args: Any): String {
        val value = when {
            id === R.string.share -> if (turkish) "Sonucu kopyala" else "Copy results"
            id === R.string.rule_1 -> if (turkish) id.tr.replace("Bir telefonu", "Aynı bilgisayarı")
                else id.en.replace("one phone", "one computer")
            id === R.string.rule_3 -> if (turkish) id.tr.replace("dokunur", "tıklar")
                else id.en.replace("tap SELL", "click SELL")
            turkish -> id.tr
            else -> id.en
        }
        return if (args.isEmpty()) value else String.format(locale, value, *args)
    }

    fun quantity(id: Quantity, count: Int, vararg args: Any) =
        invoke(if (count == 1) id.one else id.other, *args)
}

val LocalCopy = staticCompositionLocalOf<Copy> { error("Language provider missing") }

@Composable
fun rememberCopy(language: String): Copy = remember(language) { Copy(language) }

val LocalNotice = staticCompositionLocalOf<(String) -> Unit> { {} }

@Composable
fun rememberShare(ui: Copy): (String) -> Unit {
    val notice = LocalNotice.current
    return { body ->
        val success = runCatching {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(body), null)
        }.isSuccess
        notice(when {
            success && ui.turkish -> "Sonuç panoya kopyalandı"
            success -> "Results copied to clipboard"
            ui.turkish -> "Pano kullanılamıyor"
            else -> "Clipboard unavailable"
        })
    }
}

class DesktopBack { var action: (() -> Unit)? = null }
val LocalDesktopBack = staticCompositionLocalOf { DesktopBack() }

@Composable
fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    val registry = LocalDesktopBack.current
    SideEffect { registry.action = if (enabled) onBack else null }
}
