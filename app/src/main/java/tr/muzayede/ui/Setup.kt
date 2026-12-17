package tr.muzayede.ui

import tr.muzayede.R

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
private fun Field(value: String, label: String, modifier: Modifier = Modifier, tint: Color = Gold,
                  lines: Int = 1, change: (String) -> Unit) {
    OutlinedTextField(value, change, modifier, label = { Text(label, fontSize = 14.sp) },
        singleLine = lines == 1, minLines = if (lines == 1) 1 else 4, maxLines = lines,
        shape = RoundedCornerShape(15.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = tint, unfocusedBorderColor = tint.copy(.43f),
            focusedLabelColor = tint, unfocusedLabelColor = tint,
            focusedContainerColor = tint.copy(.06f), unfocusedContainerColor = tint.copy(.04f)))
}

@Composable
private fun SelectCategory(all: List<Category>, selected: Category?, close: () -> Unit, pick: (Category) -> Unit) {
    val ui = LocalCopy.current
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(query, all, ui.locale) {
        all.filter { it.title.lowercase(ui.locale).contains(query.trim().lowercase(ui.locale)) }
    }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.widthIn(max=560.dp).fillMaxWidth(.94f).fillMaxHeight(.86f)) {
            BoxCard(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ui(R.string.pick_category), Modifier.weight(1f), color=Paper, fontWeight=FontWeight.Bold,fontSize=22.sp)
                    TinyButton(Glyph.Cross,ui(R.string.close),onClick=close)
                }
                Gap(8)
                Field(query,ui(R.string.search_categories),Modifier.fillMaxWidth()) { query = it.take(100) }
                Gap(14)
                Caption(ui.quantity(R.plurals.categories_count, filtered.size, filtered.size))
                Gap(6)
                LazyColumn(Modifier.weight(1f)) {
                    items(filtered, key = { it.title }) { item ->
                        Row(Modifier.fillMaxWidth().clickable { pick(item) }.padding(vertical=15.dp,horizontal=2.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(item.title,Modifier.weight(1f),color=if(item==selected) Gold else Paper)
                            if (item == selected) Mark(Glyph.Check,Gold)
                        }
                        HorizontalDivider(color=Edge)
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineCategories(all: List<Category>, selected: Category?, choose: (Category) -> Unit) {
    val ui = LocalCopy.current
    var filter by rememberSaveable { mutableStateOf("") }
    val filtered = remember(filter, all, ui.locale) {
        all.filter { it.title.lowercase(ui.locale).contains(filter.trim().lowercase(ui.locale)) }
    }
    Field(filter, ui(R.string.search_categories), Modifier.fillMaxWidth()) { filter = it.take(100) }
    Gap(8)
    Caption(ui.quantity(R.plurals.categories_count, filtered.size, filtered.size))
    Gap(6)
    LazyColumn(Modifier.fillMaxWidth().height(219.dp)) {
        items(filtered, key = { it.title }) { item ->
            Row(Modifier.fillMaxWidth().clickable { choose(item) }
                .padding(vertical=11.dp, horizontal=4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(item.title, Modifier.weight(1f), color = if (item == selected) Gold else Paper)
                if (item == selected) Mark(Glyph.Check, Gold, 20)
            }
            HorizontalDivider(color = Edge)
        }
    }
}

@Composable
fun SetupScreen(s: MuzayedeState, vm: ArenaController) {
    val ui = LocalCopy.current
    val cfg = s.setup
    var choose by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val count = cfg.capacity*2
    val custom = cfg.preset == null
    val series = s.session?.series?.takeIf { cfg.continuing }
    AdaptiveScreen { wide ->
        Header(when {
            cfg.tieBreak || cfg.continuing && s.session?.tieBreak == true -> ui(R.string.tie_round)
            series != null && series.roundLimit > 0 ->
                ui(R.string.round_progress, series.rounds.size + 1, series.roundLimit)
            cfg.continuing -> ui(R.string.new_round)
            cfg.tournament -> ui(R.string.new_series)
            else -> ui(R.string.new_match)
        }, vm::back) { SoundButton(s.options) }
        val players: @Composable () -> Unit = {
            if (!cfg.continuing) {
                Caption(ui(R.string.players), modifier=Modifier.fillMaxWidth())
                Gap(6)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(2) { i ->
                        Field(cfg.names[i],ui(R.string.player_field, i + 1),Modifier.weight(1f),team(i)) { value ->
                            vm.edit(cfg.copy(names = cfg.names.toMutableList().apply { set(i,value.take(20)) }))
                        }
                    }
                }
                Label(ui(R.string.each))
                BoxCard(pad=13) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(ui(R.string.budget),Modifier.weight(1f),color=Paper,fontWeight=FontWeight.Bold)
                        Stepper(cfg.budget,1,999,ui(R.string.budget)) { vm.edit(cfg.copy(budget=it)) }
                    }
                    Gap(10)
                    HorizontalDivider(color=Edge)
                    Gap(10)
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(ui(R.string.slots),Modifier.weight(1f),color=Paper,fontWeight=FontWeight.Bold)
                        Stepper(cfg.capacity,1,10,ui(R.string.slots)) { vm.edit(cfg.copy(capacity=it)) }
                    }
                }
            } else {
                BoxCard {
                    Text(cfg.names.joinToString("  •  "), color=Paper,fontWeight=FontWeight.Bold)
                    Hint(ui.quantity(R.plurals.per_player, cfg.capacity, cfg.budget, cfg.capacity))
                }
            }
        }
        val category: @Composable () -> Unit = {
            if (wide) {
                Caption(ui(R.string.category), modifier = Modifier.fillMaxWidth())
                Gap(8)
            } else Label(ui(R.string.category))
            BoxCard(border=Gold.copy(.5f),bg=Gold.copy(.07f),pad=0) {
                Row(Modifier.fillMaxWidth().clickable { choose=true }.padding(16.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Caption(ui.quantity(R.plurals.preset_count, s.categories.size, s.categories.size), Gold)
                        Gap(4)
                        Text(cfg.preset?.title ?: ui(R.string.pick_preset), color=Paper, fontSize=18.sp,fontWeight=FontWeight.Bold)
                    }
                    Mark(Glyph.Next,Gold)
                }
                if (cfg.tournament && !cfg.continuing) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Gold.copy(.2f))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(ui(R.string.series_rounds), color = Paper, fontWeight = FontWeight.Bold)
                            Hint("2 – 99")
                        }
                        Stepper(cfg.roundLimit, 2, 99, ui(R.string.series_rounds)) {
                            vm.edit(cfg.copy(roundLimit = it))
                        }
                    }
                }
            }
            Gap(8)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Action(ui(R.string.random_pick),Modifier.weight(1f),Lilac,Glyph.Dice,enabled=s.categories.isNotEmpty(),dark=true) {
                    s.categories.filter { it != cfg.preset }.randomOrNull()?.let {
                        vm.edit(cfg.copy(preset=it, manual=""))
                    }
                }
                Action(ui(R.string.manual),Modifier.weight(1.12f),if(custom) Gold else Paper,Glyph.Edit,dark=true) {
                    vm.edit(cfg.copy(preset=null))
                }
            }
            if (custom) {
                Gap(8)
                Field(cfg.title,ui(R.string.category_name),Modifier.fillMaxWidth()) { vm.edit(cfg.copy(title=it.take(100))) }
                Gap(8)
                Field(cfg.manual,ui(R.string.one_per_line),Modifier.fillMaxWidth(),lines=7) {
                    vm.edit(cfg.copy(manual=it.take(9000)))
                }
                Gap(6)
                val manualCount = cfg.manual.lines().distinctBy { it.key(s.options.language) }
                    .distinctBy { it.key() }.count { it.isNotBlank() }
                Hint(ui(R.string.manual_count, manualCount, count) + " " +
                    if (s.options.endpoint.isBlank()) ui.quantity(R.plurals.enter_items, count, count)
                    else ui(R.string.ai_items))
            }
        }
        val start: @Composable () -> Unit = {
            Gap(20)
            Hint(ui.quantity(R.plurals.setup_summary, count, count))
            Gap(10)
            Action(when {
                cfg.tieBreak -> ui(R.string.start_tie)
                cfg.tournament -> ui(R.string.start_round)
                else -> ui(R.string.start_match)
            },icon=Glyph.Play) {
                if (!cfg.continuing && s.session != null) confirm = true else vm.start()
            }
        }
        if (wide) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    players()
                    if (cfg.continuing) {
                        Gap(20)
                        MuzayedeArt(Modifier.fillMaxWidth().height(160.dp), trophy = true)
                    }
                    start()
                }
                Column(Modifier.weight(1.1f)) {
                    category()
                    if (!custom) {
                        Gap(14)
                        InlineCategories(s.categories, cfg.preset) { vm.edit(cfg.copy(preset=it, manual="")) }
                    }
                }
            }
        } else {
            players()
            category()
            start()
        }
    }
    if (choose) SelectCategory(s.categories,cfg.preset,{choose=false}) {
        vm.edit(cfg.copy(preset=it,manual=""))
        choose=false
    }
    if (confirm) Confirm(ui(R.string.replace_match), ui(R.string.replace_explanation),
        ui(R.string.replace_confirm), {confirm=false},vm::start)
}

@Composable
fun Settings(s: MuzayedeState, vm: ArenaController) {
    var language by rememberSaveable { mutableStateOf(s.options.language) }
    val preview = rememberCopy(language)
    CompositionLocalProvider(LocalCopy provides preview) {
        SettingsForm(s.options, vm, language) { language = it }
    }
}

@Composable
private fun SettingsForm(options: Options, vm: ArenaController, language: String, choose: (String) -> Unit) {
    val ui = LocalCopy.current
    var endpoint by rememberSaveable { mutableStateOf(options.endpoint) }
    val validAddress = Moderator.validEndpoint(endpoint.trim())
    Screen {
        Header(ui(R.string.settings), vm::back)
        Caption(ui(R.string.language), modifier = Modifier.fillMaxWidth())
        Gap(8)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("en" to "English", "tr" to "Türkçe").forEach { (code, title) ->
                val selected = language == code
                Action(title, Modifier.weight(1f), if (selected) Gold else Paper,
                    icon = if (selected) Glyph.Check else null, dark = !selected) { choose(code) }
            }
        }
        Gap(8)
        Hint(ui(R.string.language_note), Modifier.fillMaxWidth())
        Gap(16)
        BoxCard { SoundSwitches(options, vm) }
        Label(ui(R.string.offline_mode))
        Hint(ui(R.string.offline_summary), Modifier.fillMaxWidth())
        Label(ui(R.string.moderator))
        BoxCard {
            Field(endpoint,ui(R.string.server_address),Modifier.fillMaxWidth()) { endpoint=it.take(300) }
            if (!validAddress) {
                Gap(8)
                Hint(ui(R.string.bad_url), color = Pink)
            }
            Gap(10)
            Hint(ui(R.string.server_privacy))
        }
        Gap(20)
        Action(ui(R.string.save),icon=Glyph.Check,enabled=validAddress) {
            vm.saveOptions(options.copy(endpoint = endpoint.trim(), language = language))
        }
        Gap(24)
        Caption("Müzayede   ·   " + tr.muzayede.BuildConfig.VERSION_NAME)
    }
}

@Composable
internal fun SoundPanel(options: Options, vm: ArenaController, close: () -> Unit) {
    val ui = LocalCopy.current
    val title = ui(R.string.sound_settings)
    val focus = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Ink.copy(.80f)),
        contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { close() } })
        BoxCard(Modifier.padding(14.dp).widthIn(max = 380.dp).verticalScroll(rememberScrollState())
            .semantics { paneTitle = title }.focusRequester(focus).focusGroup()
            .pointerInput(Unit) { detectTapGestures { } }, border = Gold.copy(.4f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), color = Paper, fontWeight = FontWeight.ExtraBold,
                    fontSize = 21.sp, lineHeight = 25.sp)
                TinyButton(Glyph.Cross, ui(R.string.close), onClick = close)
            }
            Gap(8)
            SoundSwitches(options, vm)
            Gap(12)
            Action(ui(if (options.audible) R.string.mute_all else R.string.unmute_all),
                icon = if (options.audible) Glyph.Mute else Glyph.Sound) {
                vm.updateSound(options.toggleMute())
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun SoundSwitches(options: Options, vm: ArenaController) {
    val ui = LocalCopy.current
    val audio = options.audio && !options.muted
    val music = options.music && !options.muted
    AudioSwitch(ui(R.string.music), Glyph.Music, music) {
        vm.updateSound(options.copy(music = it, audio = audio, muted = false))
    }
    HorizontalDivider(color = Edge)
    AudioSwitch(ui(R.string.sound_effects), Glyph.Sound, audio) {
        vm.updateSound(options.copy(audio = it, music = music, muted = false))
    }
}

@Composable
private fun AudioSwitch(label: String, icon: Glyph, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(enabled, role = androidx.compose.ui.semantics.Role.Switch,
        onValueChange = change).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Mark(icon, if (enabled) Gold else Mist)
        Spacer(Modifier.width(12.dp))
        Text(label, Modifier.weight(1f), color = Paper, fontWeight = FontWeight.Bold)
        Switch(enabled, onCheckedChange = null)
    }
}

@Composable
fun Rules(vm: ArenaController) = Screen {
    val ui = LocalCopy.current
    Header(ui(R.string.rules), vm::back)
    val rules = listOf(
        ui(R.string.build_roster) to ui(R.string.rule_1),
        ui(R.string.bid_in_turn) to ui(R.string.rule_2),
        ui(R.string.confirm_sale) to ui(R.string.rule_3),
        ui(R.string.full_lineup) to ui(R.string.rule_4),
        ui(R.string.budget_edge) to ui(R.string.rule_5),
        ui(R.string.judge_series) to ui(R.string.rule_6)
    )
    rules.forEachIndexed { i, (name,body) ->
        BoxCard {
            Text((i+1).toString()+".  "+name, color = Gold, fontWeight = FontWeight.ExtraBold,fontSize=18.sp)
            Gap(6)
            Hint(body)
        }
        Gap(10)
    }
    Action(ui(R.string.got_it),icon=Glyph.Check,onClick=vm::back)
}
