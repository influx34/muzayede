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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tr.muzayede.data.*
import tr.muzayede.engine.*
import tr.muzayede.judge.*
import java.util.Locale

import java.text.SimpleDateFormat
import java.util.Date

private fun date(time: Long, locale: Locale) = SimpleDateFormat("d MMM yyyy  •  HH:mm",locale).format(Date(time))

@Composable
private fun Scores(round: Round) {
    val ui = LocalCopy.current
    val g = round.game
    BoxCard {
        repeat(2) { i ->
            val score = round.scores[i]
            val bar = remember { Animatable(0f) }
            LaunchedEffect(score) { bar.animateTo(score / 100f, tween(950)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(g.names[i],Modifier.weight(1f),color=team(i),fontSize=18.sp,fontWeight=FontWeight.ExtraBold)
                Text("$score",fontSize=26.sp,fontWeight=FontWeight.Black,color=Paper)
                Text(" / 100",fontSize=14.sp,color=Mist)
            }
            Gap(5)
            Box(Modifier.fillMaxWidth().height(9.dp).background(Edge,CircleShape)) {
                Box(Modifier.fillMaxWidth(bar.value).fillMaxHeight().background(team(i),CircleShape))
            }
            if (i == 0) Gap(14)
        }
        Gap(19)
        HorizontalDivider(color=Edge)
        Gap(12)
        Row {
            Caption(ui(R.string.jury_scores),modifier=Modifier.weight(1.8f))
            repeat(2) { i ->
                Text(g.names[i],Modifier.weight(1f),color=team(i),textAlign=TextAlign.End,
                    fontSize=13.sp,fontWeight=FontWeight.Bold)
            }
        }
        round.criteria.forEachIndexed { j, item ->
            Gap(11)
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(item.name,Modifier.weight(1.8f),color=Paper,fontSize=14.sp,lineHeight=18.sp)
                repeat(2) { i ->
                    Text(round.verdict.reviews[i].scores[j].toString()+" / "+item.weight,
                        Modifier.weight(1f),color=team(i),textAlign=TextAlign.End,fontSize=14.sp,fontWeight=FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun Result(s: MuzayedeState, round: Round, vm: ArenaController) {
    val ui = LocalCopy.current
    val g = round.game
    val winner = round.winner
    val gap = kotlin.math.abs(round.scores[0]-round.scores[1])
    val shareText = rememberShare(ui)
    val canPlay = !s.archived && !s.fromBoard
    val series = s.board
    val title = if(winner == null) ui(R.string.tie_title) else ui(R.string.winner, g.names[winner])
    val judge = ui(when {
        round.verdict.online -> R.string.ai_judge
        round.verdict.onDevice -> R.string.device_judge
        else -> R.string.offline_judge
    })
    fun share() {
        val body=buildString {
            appendLine("Müzayede • " + g.category)
            appendLine(title)
            repeat(2) { i ->
                appendLine(g.names[i]+" ("+round.scores[i]+"/100)")
                appendLine(g.rosters[i].joinToString(", "))
            }
            append(judge)
        }
        shareText(body)
    }
    Box(Modifier.fillMaxSize()) {
        AdaptiveScreen { wide ->
            Header(if(s.archived || s.fromBoard) ui(R.string.round_result) else ui(R.string.grand_final),vm::back) {
                TinyButton(Glyph.Share,ui(R.string.share),onClick=::share)
                Spacer(Modifier.width(6.dp))
                SoundButton(s.options)
            }
            val podium: @Composable () -> Unit = {
                if (series != null && series.roundLimit > 0) {
                    val number = series.rounds.indexOfFirst { it.time == round.time } + 1
                    if (number > 0) {
                        Caption(if (number > series.roundLimit) ui(R.string.tie_round)
                            else ui(R.string.round_progress, number, series.roundLimit), Lilac)
                        Gap(4)
                    }
                }
                Text(g.category, color=Mist,fontSize=16.sp,textAlign=TextAlign.Center)
                MuzayedeArt(Modifier.height(if (wide) 92.dp else 134.dp).fillMaxWidth(),trophy=true)
                Text(title,color=Gold,fontSize=30.sp,lineHeight=34.sp,fontWeight=FontWeight.Black,textAlign=TextAlign.Center)
                Gap(4)
                Text(if(gap>0) ui.quantity(R.plurals.margin, gap, gap) else ui(R.string.level_score),
                    color=Paper,fontWeight=FontWeight.Bold)
                Gap(14)
                Caption(judge, Lilac)
                Gap(10)
                Scores(round)
                if(round.automatic>0) {
                    Gap(10)
                    val recipient = g.sales.last().player
                    Hint(ui.quantity(R.plurals.auto_summary, round.automatic, round.automatic, g.names[recipient]))
                }
            }
            val card: @Composable (Int, Modifier) -> Unit = { i, modifier ->
                val review = round.verdict.reviews[i].highlights(round.criteria)
                if (!wide) Gap(14)
                BoxCard(modifier, border=team(i).copy(.48f)) {
                    Text(g.names[i],color=team(i),fontSize=21.sp,fontWeight=FontWeight.Black)
                    Gap(9)
                    g.rosters[i].forEach { name ->
                        Text("•  $name",color=Paper,fontSize=15.sp,lineHeight=22.sp)
                    }
                    Gap(13)
                    HorizontalDivider(color=Edge)
                    Gap(12)
                    Caption(ui(R.string.strength),Green)
                    Gap(4)
                    Hint(review.strength)
                    Gap(10)
                    Caption(ui(R.string.weakness),Gold)
                    Gap(4)
                    Hint(review.weakness)
                }
            }

            val actions: @Composable () -> Unit = {
                Gap(20)
                when {
                    s.fromBoard -> Action(ui(R.string.standings), icon=Glyph.Cup,onClick=vm::back)
                    s.archived -> Action(ui(R.string.back_history),onClick=vm::back)
                    series != null -> {
                        Action(ui(R.string.board_score, series.wins.joinToString(" – ")),icon=Glyph.Cup,onClick=vm::board)
                        if (!series.atLimit && s.session != null) {
                            Gap(10)
                            Action(ui(R.string.next_round),color=Paper,dark=true) {
                                vm.setup(true,true)
                            }
                        }
                    }
                    canPlay -> {
                        Action(ui(R.string.new_match),icon=Glyph.Play) { vm.setup(false) }
                        Gap(10)
                        Action(ui(R.string.main_menu),color=Paper,dark=true) { vm.open(Page.HOME) }
                    }
                }
            }
            if (wide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                    card(0, Modifier.weight(1f))
                    Column(Modifier.weight(1.36f), horizontalAlignment = Alignment.CenterHorizontally) {
                        podium()
                        actions()
                    }
                    card(1, Modifier.weight(1f))
                }
            } else {
                podium()
                repeat(2) { card(it, Modifier) }
                actions()
            }
        }
        if (canPlay && winner != null) Confetti(Modifier.fillMaxSize())
    }
}

@Composable
fun Tournament(s: MuzayedeState, series: Series, vm: ArenaController) {
    val ui = LocalCopy.current
    val active = s.session?.series != null && !s.archived
    val summary = !active || series.atLimit
    val champion = series.champion
    var confirm by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Screen {
            Header(if(summary) ui(R.string.series_result) else ui(R.string.standings),vm::back) {
                SoundButton(s.options)
            }
            if(summary) {
                MuzayedeArt(Modifier.height(119.dp).fillMaxWidth(),trophy=true)
                Text(when {
                    series.rounds.isEmpty() -> ui(R.string.no_round)
                    champion == null -> ui(R.string.tie_series)
                    else -> ui(R.string.champion, series.names[champion])
                },color=Gold,fontSize=27.sp,fontWeight=FontWeight.Black,textAlign=TextAlign.Center)
                Gap(14)
            }
            BoxCard {
                val progress = when {
                    series.extraPlayed -> ui(R.string.tie_round)
                    series.roundLimit > 0 -> ui(R.string.round_progress, series.rounds.size, series.roundLimit)
                    else -> null
                }
                Caption(listOfNotNull(ui(R.string.wins), progress).joinToString("   •   "),
                    modifier=Modifier.align(Alignment.CenterHorizontally))
                Gap(9)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    repeat(2) { i ->
                        if(i==1) Text("–",color=Mist,fontSize=24.sp)
                        Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                            Text(series.names[i],color=team(i),fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                            Text(series.wins[i].toString(),color=Paper,fontSize=38.sp,fontWeight=FontWeight.Black)
                            Hint(ui(R.string.best_round, series.best[i]))
                        }
                    }
                }
            }
            Gap(16)
            if(active) {
                when {
                    series.canBreakTie -> {
                        Hint(ui(R.string.tiebreak_hint))
                        Gap(12)
                        Action(ui(R.string.play_tie), icon=Glyph.Cup, onClick=vm::breakTie)
                        Gap(7)
                    }
                    !series.atLimit -> {
                        Action(ui(R.string.next_round),icon=Glyph.Play) { vm.setup(true,true) }
                        Gap(7)
                    }
                }
                Action(ui(R.string.end_series),color=Lilac,dark=true, icon=Glyph.Cup) { confirm=true }
            }
            Label(ui(R.string.played_rounds, series.rounds.size))
            series.rounds.forEachIndexed { index, round ->
                BoxCard(Modifier.clickable { vm.detail(round) }) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            val prefix = if (series.extraPlayed && index == series.rounds.lastIndex)
                                ui(R.string.tie_round) + "  •  " else (index+1).toString()+".  "
                            Text(prefix+round.game.category,color=Paper,fontWeight=FontWeight.Bold)
                            Gap(4)
                            Hint(round.winner?.let { ui(R.string.won_round, series.names[it]) } ?: ui(R.string.tie))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(round.scores.joinToString(" – "),fontWeight=FontWeight.ExtraBold,color=Gold,fontSize=17.sp)
                        Mark(Glyph.Next,Mist,17)
                    }
                }
                Gap(9)
            }
            TextButton(vm::back) { Text(if(s.archived) ui(R.string.back_history) else ui(R.string.main_menu)) }
        }
        if(!active && !s.archived && champion!=null) Confetti(Modifier.fillMaxSize())
    }
    if(confirm) Confirm(ui(R.string.end_title), ui(R.string.end_after),
        ui(R.string.end_action),{confirm=false},vm::endSeries)
}

@Composable
fun History(s: MuzayedeState, vm: ArenaController) {
    val ui = LocalCopy.current
    var tournaments by rememberSaveable { mutableStateOf(false) }
    val entries=s.history.filter { (it.series!=null)==tournaments }
    Screen {
        Header(ui(R.string.history),vm::back)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf(ui(R.string.matches),ui(R.string.tournaments)).forEachIndexed { i, label ->
                Action(label,Modifier.weight(1f),dark=(i==1)!=tournaments) { tournaments=i==1 }
            }
        }
        Gap(17)
        if(entries.isEmpty()) {
            Gap(36)
            Mark(Glyph.Clock,Lilac,49)
            Gap(13)
            Text(ui(R.string.empty_history),color=Paper,fontWeight=FontWeight.Bold)
            Gap(6)
            Hint(ui(if(tournaments) R.string.empty_series else R.string.empty_matches))
        }
        entries.forEach { e ->
            val names=e.series?.names ?: requireNotNull(e.round).game.names
            val points=e.series?.wins ?: requireNotNull(e.round).scores
            BoxCard(Modifier.clickable { vm.record(e) }) {
                Caption(date(e.id, ui.locale))
                Gap(8)
                Text(e.round?.game?.category ?: ui(R.string.series_count, e.series?.rounds?.size ?: 0),
                    color=Paper,fontSize=17.sp,fontWeight=FontWeight.Bold)
                Gap(9)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(names[0],Modifier.weight(1f),color=Blue,fontWeight=FontWeight.Bold)
                    Text(points.joinToString(" – "),Modifier.padding(horizontal=8.dp),
                        color=Gold,fontSize=20.sp,fontWeight=FontWeight.Black)
                    Text(names[1],Modifier.weight(1f),color=Pink,fontWeight=FontWeight.Bold,textAlign=TextAlign.End)
                }
            }
            Gap(11)
        }
    }
}
