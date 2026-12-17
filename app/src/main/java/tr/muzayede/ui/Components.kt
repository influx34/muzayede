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
import androidx.compose.ui.platform.LocalContext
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

import androidx.activity.compose.BackHandler
import kotlinx.coroutines.delay

@Composable
fun MuzayedeApp(s: MuzayedeState, vm: MuzayedeViewModel) {
    val ui = LocalCopy.current
    MaterialTheme(colorScheme = darkColorScheme(
        primary = Gold, onPrimary = Ink, secondary = Lilac, onSecondary = Ink, background = Ink,
        surface = Panel, onSurface = Paper, onSurfaceVariant = Mist, outline = Edge, surfaceContainerHigh = Panel
    )) {
        BackHandler(s.page != Page.HOME || s.loading != null) { vm.back() }
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF191932),Ink,Color(0xFF0B0C18)))
        ).windowInsetsPadding(WindowInsets.safeDrawing).imePadding(), contentAlignment = Alignment.TopCenter) {
            val content = Modifier.widthIn(max = 600.dp).fillMaxSize()
            Box(content) {
                AnimatedContent(targetState = s, contentKey = { it.page }, label = "Screen",
                    transitionSpec = {
                        val back = targetState.page == Page.HOME || targetState.page == Page.HISTORY
                        val enter = when (targetState.page) {
                            Page.RESULT -> scaleIn(initialScale=.92f, animationSpec=tween(370))
                            else -> slideInHorizontally(tween(285)) { if (back) -it/8 else it/8 }
                        }
                        (enter + fadeIn(tween(220,65))) togetherWith
                            (fadeOut(tween(145)) + slideOutHorizontally(tween(210)) { if(back) it/10 else -it/10 })
                    }) { page ->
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

@Composable fun TinyButton(icon: Glyph, description: String, tint: Color = Paper, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(46.dp).semantics { contentDescription = description }
        .background(Panel, CircleShape).border(1.dp, Edge, CircleShape)) { Mark(icon, tint, 21) }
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
fun Home(s: MuzayedeState, vm: MuzayedeViewModel) {
    val ui = LocalCopy.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 680.dp || s.session != null
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min=maxHeight)
            .padding(horizontal = 24.dp,vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly) {
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).background(Blue, CircleShape))
                    Spacer(Modifier.width(4.dp))
                    Box(Modifier.size(9.dp).background(Pink, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Caption(ui(R.string.two_players))
                }
                TinyButton(if (s.options.audio) Glyph.Sound else Glyph.Mute,
                    if (s.options.audio) ui(R.string.sound_off) else ui(R.string.sound_on)) {
                    vm.saveOptions(s.options.copy(audio = !s.options.audio))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                MuzayedeArt(Modifier.fillMaxWidth().height(if (compact) 149.dp else 206.dp))
                val titleSize = ((this@BoxWithConstraints.maxWidth.value - 48) / 5.45f).coerceIn(33f,68f)
                val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                Text("MÜZAYEDE", color = Gold, fontSize = (titleSize / scale).sp,
                    lineHeight = ((titleSize + 10) / scale).sp, letterSpacing = (-1).sp,
                    fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 1)
                Gap(5)
                Hint(ui(R.string.tagline))
            }
            Gap(12)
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
    }
}
