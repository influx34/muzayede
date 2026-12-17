package tr.muzayede.ui

import tr.muzayede.R

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tr.muzayede.data.*
import tr.muzayede.engine.*
import tr.muzayede.judge.*
import java.util.Locale

val LocalDesktop = staticCompositionLocalOf { false }
internal val LocalSoundPanel = compositionLocalOf<MutableState<Boolean>> { error("Sound controls missing") }

@Composable
fun MuzayedeApp(s: MuzayedeState, vm: ArenaController) {
    val ui = LocalCopy.current
    MaterialTheme(colorScheme = darkColorScheme(
        primary = Gold, onPrimary = Ink, secondary = Lilac, onSecondary = Ink, background = Ink,
        surface = Panel, onSurface = Paper, onSurfaceVariant = Mist, outline = Edge, surfaceContainerHigh = Panel
    )) {
        val soundPanel = rememberSaveable(s.page) { mutableStateOf(false) }
        PlatformBackHandler(soundPanel.value || s.page != Page.HOME || s.loading != null) {
            if (soundPanel.value) soundPanel.value = false else vm.back()
        }
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF191932),Ink,Color(0xFF0B0C18)))
        ).windowInsetsPadding(WindowInsets.safeDrawing).imePadding(), contentAlignment = Alignment.TopCenter) {
            val desktop = LocalDesktop.current
            if (desktop) Canvas(Modifier.fillMaxSize()) {
                val radius = size.minDimension * .88f
                for (i in 0..1) {
                    val center = androidx.compose.ui.geometry.Offset(size.width * i, size.height * .34f)
                    drawCircle(Brush.radialGradient(listOf(team(i).copy(.086f), Color.Transparent),
                        center, radius), radius, center)
                }
            }
            val content = Modifier.widthIn(max = if (desktop) 1260.dp else 600.dp).fillMaxSize()
                .then(if (soundPanel.value) Modifier.clearAndSetSemantics { } else Modifier)
            CompositionLocalProvider(LocalSoundPanel provides soundPanel) {
                AnimatedContent(targetState = s, modifier = content, contentKey = { it.page }, label = "Screen",
                    transitionSpec = {
                        val back = targetState.page == Page.HOME || targetState.page == Page.HISTORY
                        val enter = when (targetState.page) {
                            Page.RESULT -> scaleIn(initialScale=.92f, animationSpec=tween(370))
                            else -> slideInHorizontally(tween(285)) { if (back) -it/8 else it/8 }
                        }
                        (enter + fadeIn(tween(220,65))) togetherWith
                            (fadeOut(tween(145)) + slideOutHorizontally(tween(210)) { if(back) it/10 else -it/10 })
                    }) { page ->
                    val width = when (page.page) {
                        Page.HOME, Page.PLAY, Page.RESULT -> 1260.dp
                        Page.SETUP -> 1080.dp
                        else -> 660.dp
                    }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = width).fillMaxSize()) {
                            when (page.page) {
                                Page.HOME -> Home(page, vm)
                                Page.SETUP -> SetupScreen(page, vm)
                                Page.PLAY -> page.session?.match?.game?.let { Play(page, it, vm) }
                                Page.RESULT -> page.round?.let { Result(page, it, vm) }
                                Page.SERIES -> page.board?.let { Tournament(page, it, vm) }
                                Page.SETTINGS -> Settings(page, vm)
                                Page.RULES -> Rules(vm)
                                Page.HISTORY -> History(page, vm)
                            }
                        }
                    }
                }
            }
            // Keep the desktop window focused while the player adjusts the mix.
            AnimatedVisibility(soundPanel.value, enter = fadeIn(tween(150)), exit = fadeOut(tween(100))) {
                SoundPanel(s.options, vm) { soundPanel.value = false }
            }
            AnimatedVisibility(s.loading != null, enter = fadeIn(tween(180,110)), exit = fadeOut(tween(120))) {
                Box(Modifier.fillMaxSize().background(Ink.copy(.94f)).clickable(
                    interactionSource = null, indication = null) {}, contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Gold)
                        Gap(18)
                        Text(s.loading.orEmpty(), color = Paper, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (s.error != null) AlertDialog(onDismissRequest = { if (s.categories.isNotEmpty()) vm.clearError() },
                title = { Text(ui(R.string.error_title)) }, text = { Text(s.error) },
                confirmButton = { TextButton(onClick = {
                    vm.clearError()
                    if (s.categories.isEmpty()) vm.load()
                    else if (s.session?.match?.game?.phase == Phase.FINISHED) vm.resume()
                }) { Text(if (s.categories.isEmpty() || s.session?.match?.game?.phase == Phase.FINISHED) ui(R.string.retry) else ui(R.string.ok_button)) } })
        }
    }
}

@Composable fun Gap(h: Int) = Spacer(Modifier.height(h.dp))

@Composable
fun RollingText(value: String, color: Color, size: Int) {
    val tint by animateColorAsState(color, tween(250),label="Value color")
    AnimatedContent(value, label="Value",transitionSpec = {
        (fadeIn(tween(170,45)) + slideInVertically(tween(200)) { it/2 }) togetherWith
            (fadeOut(tween(110)) + slideOutVertically(tween(150)) { -it/2 })
    }) {
        Text(it, color=tint, fontSize=size.sp, lineHeight=(size+4).sp, fontWeight=FontWeight.ExtraBold)
    }
}

@Composable
fun Screen(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(10)
        content()
        Gap(24)
    }
}

@Composable
fun AdaptiveScreen(content: @Composable ColumnScope.(Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        Screen {
            if (wide) Gap(14)
            content(wide)
        }
    }
}

@Composable fun TinyButton(icon: Glyph, description: String, tint: Color = Paper, enabled: Boolean = true,
                           onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(46.dp).semantics { contentDescription = description }
        .background(Panel, CircleShape).border(1.dp, Edge, CircleShape), enabled = enabled) {
        Mark(icon, if (enabled) tint else Mist.copy(.45f), 21)
    }
}

@Composable
internal fun SoundButton(options: Options) {
    val open = LocalSoundPanel.current
    TinyButton(if (options.audible) Glyph.Sound else Glyph.Mute, LocalCopy.current(R.string.sound_settings)) {
        open.value = true
    }
}

@Composable
fun Header(title: String, back: () -> Unit, extra: @Composable () -> Unit = {}) {
    val ui = LocalCopy.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TinyButton(Glyph.Back, ui(R.string.back), onClick = back)
        Text(title, Modifier.weight(1f).padding(horizontal = 12.dp), fontWeight = FontWeight.ExtraBold,
            fontSize = 22.sp, color = Paper, lineHeight = 26.sp)
        extra()
    }
    Gap(20)
}

@Composable fun Caption(text: String, color: Color = Mist, modifier: Modifier = Modifier) {
    val ui = LocalCopy.current
    Text(text.uppercase(ui.locale), modifier, fontWeight = FontWeight.Bold, fontSize = 11.sp,
        lineHeight = 15.sp, color = color, letterSpacing = 1.1.sp)
}

@Composable fun Label(text: String) {
    Gap(17)
    Caption(text, modifier = Modifier.fillMaxWidth())
    Gap(8)
}

@Composable fun Hint(text: String, modifier: Modifier = Modifier, color: Color = Mist) {
    Text(text, modifier, color = color, fontSize = 14.sp, lineHeight = 20.sp)
}

@Composable
fun BoxCard(modifier: Modifier = Modifier, border: Color = Edge, bg: Color = Panel, pad: Int = 16,
            content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(bg).border(1.dp, border, shape)
        .padding(pad.dp), content = content)
}

@Composable
fun Action(label: String, modifier: Modifier = Modifier, color: Color = Gold, icon: Glyph? = null,
           enabled: Boolean = true, dark: Boolean = false, onClick: () -> Unit) {
    val fill by animateColorAsState(if (!enabled) Edge else if (dark) Panel else color,
        tween(240),label="Button color")
    val fg = if (!enabled) Mist.copy(.62f) else if (dark) color else Ink
    val shape = RoundedCornerShape(17.dp)
    val base = if (!enabled || dark) Edge else Color.Black.copy(alpha = .25f).compositeOver(fill)
    Button(onClick = onClick, modifier = modifier.fillMaxWidth().heightIn(min = 56.dp)
        .background(base,shape).padding(bottom = 3.dp),
        contentPadding = PaddingValues(horizontal = 12.dp,vertical = 12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = fill, contentColor = fg,
            disabledContainerColor = fill, disabledContentColor = fg),
        enabled = enabled, shape = shape, border = if (dark) BorderStroke(1.dp,Edge) else null) {
        if (icon != null) {
            Mark(icon, fg, 22)
            Spacer(Modifier.width(9.dp))
        }
        Text(label, color = fg, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, lineHeight = 20.sp,
            textAlign = TextAlign.Center)
    }
}

@Composable
fun Confirm(title: String, text: String, action: String, close: () -> Unit, agree: () -> Unit) {
    val ui = LocalCopy.current
    AlertDialog(onDismissRequest = close, title = { Text(title,fontWeight = FontWeight.Bold) },
        text = { Text(text) }, confirmButton = { Button(onClick = { close(); agree() }) { Text(action) } },
        dismissButton = { TextButton(close) { Text(ui(R.string.cancel_button)) } })
}

@Composable
fun Stepper(value: Int, min: Int, max: Int, name: String, modifier: Modifier = Modifier, tint: Color = Gold,
            change: (Int) -> Unit) {
    val ui = LocalCopy.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        for (delta in listOf(-1, 1)) {
            if (delta == 1) Box(Modifier.widthIn(min=62.dp).padding(horizontal=3.dp),
                contentAlignment=Alignment.Center) { RollingText(value.toString(),Paper,24) }
            val enabled = value+delta in min..max
            IconButton(onClick = { change(value+delta) }, enabled = enabled,
                modifier = Modifier.size(48.dp).semantics {
                    contentDescription = ui(if (delta < 0) R.string.step_down else R.string.step_up, name)
                }.background(if (enabled) tint.copy(.15f) else Edge.copy(.6f), RoundedCornerShape(15.dp))) {
                Mark(if (delta == -1) Glyph.Minus else Glyph.Plus, if (enabled) tint else Mist.copy(.52f))
            }
        }
    }
}

@Composable
fun Home(s: MuzayedeState, vm: ArenaController) {
    val ui = LocalCopy.current
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val wide = maxWidth >= 840.dp
        val compact = maxHeight < 680.dp || s.session != null
        val brand: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val artHeight = when { wide -> 268.dp; compact -> 149.dp; else -> 206.dp }
                MuzayedeArt(Modifier.fillMaxWidth().height(artHeight))
                val titleSize = ((if (wide) this@BoxWithConstraints.maxWidth.value*.46f else this@BoxWithConstraints.maxWidth.value-48) / 5.45f)
                    .coerceIn(33f, if (wide) 84f else 68f)
                val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                Text("MÜZAYEDE", color = Gold, fontSize = (titleSize / scale).sp,
                    lineHeight = ((titleSize + 10) / scale).sp, letterSpacing = (-1).sp,
                    fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 1)
                Gap(5)
                Text(ui(R.string.tagline), color = Mist, fontSize = if (wide) 18.sp else 14.sp)
            }
        }
        if (wide) {
            Row(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 42.dp, vertical = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                Box(Modifier.weight(1.22f)) { brand() }
                BoxCard(Modifier.weight(1f), bg = Panel.copy(.7f), pad = 24) {
                    HomeStatus(s, vm)
                    Gap(24)
                    HomeActions(s, vm)
                    Gap(16)
                    HorizontalDivider(color = Edge)
                    Gap(17)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Caption(ui.quantity(R.plurals.categories_count, s.categories.size, s.categories.size), Lilac)
                        Caption(if (ui.locale.language == "tr") "F11  Tam ekran" else "F11  Full screen")
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min=maxHeight)
                .padding(horizontal = 24.dp,vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly) {
                HomeStatus(s, vm)
                brand()
                Gap(12)
                HomeActions(s, vm)
            }
        }
    }
}

@Composable
private fun HomeStatus(s: MuzayedeState, vm: ArenaController) {
    val ui = LocalCopy.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TinyButton(if (s.options.audible) Glyph.Sound else Glyph.Mute,
            if (s.options.audible) ui(R.string.sound_off) else ui(R.string.sound_on)) {
            vm.updateSound(s.options.toggleMute())
        }
    }
}

@Composable
private fun HomeActions(s: MuzayedeState, vm: ArenaController) {
    val ui = LocalCopy.current
    Column {
        if (s.session != null) {
            Action(if (s.session.series != null) ui(R.string.resume_series) else ui(R.string.resume_match), color = Green, icon = Glyph.Play) { vm.resume() }
            Gap(10)
        }
        Action(ui(R.string.new_match), icon = Glyph.Play) { vm.setup(false) }
        Gap(11)
        Action(ui(R.string.new_series), color = Lilac, icon = Glyph.Cup, dark = true) { vm.setup(true) }
    }
    Gap(10)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        listOf(Triple(Glyph.Book, ui(R.string.rules),Page.RULES), Triple(Glyph.Clock,ui(R.string.history),Page.HISTORY),
            Triple(Glyph.Sliders,ui(R.string.settings),Page.SETTINGS)).forEach { (icon,title,page) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { vm.open(page) }
                .padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Mark(icon,Mist,24)
                Gap(6)
                Text(title,color = Paper, fontSize = 13.sp,lineHeight = 16.sp, textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Medium)
            }
        }
    }
}
