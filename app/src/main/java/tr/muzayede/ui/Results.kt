package tr.muzayede.ui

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

import android.content.Intent
import java.text.SimpleDateFormat
import java.util.Date

private fun date(time: Long) = SimpleDateFormat("d MMM yyyy  •  HH:mm",Locale("tr")).format(Date(time))

@Composable
private fun Scores(round: Round) {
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
            Caption("Jüri puanları",modifier=Modifier.weight(1.8f))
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
fun Result(s: MuzayedeState, round: Round, vm: MuzayedeViewModel) {
    val g = round.game
    val winner = round.winner
    val gap = kotlin.math.abs(round.scores[0]-round.scores[1])
    val context = LocalContext.current
    val canPlay = !s.archived && !s.fromBoard
    val series = s.board
    val title = if(winner == null) "Berabere!" else g.names[winner]+" kazandı!"
    fun share() {
        val body=buildString {
            appendLine("Müzayede • " + g.category)
            appendLine(title)
            repeat(2) { i ->
                appendLine(g.names[i]+" ("+round.scores[i]+"/100)")
                appendLine(g.rosters[i].joinToString(", "))
            }
            append(if (round.verdict.online) "Yapay zekâ jürisi" else "Çevrimdışı otomatik değerlendirme")
        }
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type="text/plain"
            putExtra(Intent.EXTRA_TEXT,body)
        }, "Sonucu paylaş"))
    }
    Box(Modifier.fillMaxSize()) {
        Screen {
            Header(if(s.archived || s.fromBoard) "Tur sonucu" else "Büyük final",vm::back) {
                TinyButton(Glyph.Share,"Sonucu paylaş",onClick=::share)
            }
            Text(g.category, color=Mist,fontSize=16.sp,textAlign=TextAlign.Center)
            MuzayedeArt(Modifier.height(134.dp).fillMaxWidth(),trophy=true)
            Text(title,color=Gold,fontSize=30.sp,lineHeight=34.sp,fontWeight=FontWeight.Black,textAlign=TextAlign.Center)
            Gap(4)
            Text(if(gap>0) "$gap puan farkla" else "İki kadro da aynı puanı aldı",
                color=Paper,fontWeight=FontWeight.Bold)
            Gap(14)
            Caption(if(round.verdict.online) "Yapay zekâ jürisi" else "Çevrimdışı otomatik değerlendirme", Lilac)
            Gap(10)
            Scores(round)
            if(round.automatic>0) {
                Gap(10)
                val recipient = g.sales.last().player
                Hint("Kontenjan dolunca kalan " + round.automatic + " ürün ücretsiz aktarıldı. Alan oyuncu " + g.names[recipient] + ".")
            }
            repeat(2) { i ->
                val review=round.verdict.reviews[i]
                Gap(14)
                BoxCard(border=team(i).copy(.48f)) {
                    Text(g.names[i],color=team(i),fontSize=21.sp,fontWeight=FontWeight.Black)
                    Gap(9)
                    g.rosters[i].forEach { name ->
                        Text("•  $name",color=Paper,fontSize=15.sp,lineHeight=22.sp)
                    }
                    Gap(13)
                    HorizontalDivider(color=Edge)
                    Gap(12)
                    Caption("Güçlü yön",Green)
                    Gap(4)
                    Hint(review.strength)
                    Gap(10)
                    Caption("Geliştirebileceğin yön",Gold)
                    Gap(4)
                    Hint(review.weakness)
                    Gap(13)
                    Text(review.comment,color=Paper,fontStyle=FontStyle.Italic,fontWeight=FontWeight.Medium)
                }
            }
            Gap(20)
            when {
                s.fromBoard -> Action("Seri tablosu", icon=Glyph.Cup,onClick=vm::back)
                s.archived -> Action("Geçmişe dön",onClick=vm::back)
                series != null -> {
                    Action("Seri tablosu   " + series.wins.joinToString(" – "),icon=Glyph.Cup,onClick=vm::board)
                    Gap(10)
                    Action(if(s.session?.tieBreak == true) "Final turu" else "Sonraki tur",color=Paper,dark=true) {
                        vm.setup(true,true)
                    }
                }
                canPlay -> {
                    Action("Yeni Oyun",icon=Glyph.Play) { vm.setup(false) }
                    Gap(10)
                    Action("Ana menü",color=Paper,dark=true) { vm.open(Page.HOME) }
                }
            }
        }
        if(canPlay || (!s.archived && s.session == null)) Confetti(Modifier.fillMaxSize())
    }
}

@Composable
fun Tournament(s: MuzayedeState, series: Series, vm: MuzayedeViewModel) {
    val active = s.session?.series != null && !s.archived
    val champion = series.champion
    var confirm by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Screen {
            Header(if(active) "Seri tablosu" else "Turnuva sonucu",vm::back)
            if(!active) {
                MuzayedeArt(Modifier.height(119.dp).fillMaxWidth(),trophy=true)
                Text(when {
                    series.rounds.isEmpty() -> "Tur tamamlanmadı"
                    champion == null -> "Seri berabere!"
                    else -> "Şampiyon " + series.names[champion] + "!"
                },color=Gold,fontSize=27.sp,fontWeight=FontWeight.Black,textAlign=TextAlign.Center)
                Gap(14)
            }
            BoxCard {
                Caption("Galibiyet sayısı",modifier=Modifier.align(Alignment.CenterHorizontally))
                Gap(9)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    repeat(2) { i ->
                        if(i==1) Text("–",color=Mist,fontSize=24.sp)
                        Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                            Text(series.names[i],color=team(i),fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                            Text(series.wins[i].toString(),color=Paper,fontSize=38.sp,fontWeight=FontWeight.Black)
                            Hint("En iyi tur  "+series.best[i])
                        }
                    }
                }
            }
            Gap(16)
            if(active) {
                Action(if(s.session?.tieBreak==true) "Final turunu başlat" else "Sonraki tur",icon=Glyph.Play) { vm.setup(true,true) }
                Gap(7)
                Action("Turnuvayı sonlandır",color=Lilac,dark=true, icon=Glyph.Cup) { confirm=true }
            } else if(!s.archived && champion==null && series.rounds.isNotEmpty()) {
                Action("Final turu oyna",icon=Glyph.Cup) { vm.tieBreak() }
            }
            Label("Oynanan turlar  •  " + series.rounds.size)
            series.rounds.forEachIndexed { index, round ->
                BoxCard(Modifier.clickable { vm.detail(round) }) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text((index+1).toString()+".  "+round.game.category,color=Paper,fontWeight=FontWeight.Bold)
                            Gap(4)
                            Hint(round.winner?.let { series.names[it]+" kazandı" } ?: "Berabere")
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(round.scores.joinToString(" – "),fontWeight=FontWeight.ExtraBold,color=Gold,fontSize=17.sp)
                        Mark(Glyph.Next,Mist,17)
                    }
                }
                Gap(9)
            }
            TextButton(vm::back) { Text(if(s.archived) "Geçmişe dön" else "Ana menü") }
        }
        if(!active && !s.archived && champion!=null) Confetti(Modifier.fillMaxSize())
    }
    if(confirm) Confirm("Turnuvayı sonlandır?", "Seri skoru kaydedilecek. Beraberlik varsa bir final turu daha oynayabilirsin.",
        "Sonlandır",{confirm=false},vm::endSeries)
}

@Composable
fun History(s: MuzayedeState, vm: MuzayedeViewModel) {
    var tournaments by rememberSaveable { mutableStateOf(false) }
    val entries=s.history.filter { (it.series!=null)==tournaments }
    Screen {
        Header("Geçmiş",vm::back)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf("Maçlar","Turnuvalar").forEachIndexed { i, label ->
                Action(label,Modifier.weight(1f),dark=(i==1)!=tournaments) { tournaments=i==1 }
            }
        }
        Gap(17)
        if(entries.isEmpty()) {
            Gap(36)
            Mark(Glyph.Clock,Lilac,49)
            Gap(13)
            Text("Henüz kayıt yok",color=Paper,fontWeight=FontWeight.Bold)
            Gap(6)
            Hint("Tamamlanan " + (if(tournaments) "turnuvalar" else "maçlar") + " burada görünür.")
        }
        entries.forEach { e ->
            val names=e.series?.names ?: requireNotNull(e.round).game.names
            val points=e.series?.wins ?: requireNotNull(e.round).scores
            BoxCard(Modifier.clickable { vm.record(e) }) {
                Caption(date(e.id))
                Gap(8)
                Text(e.round?.game?.category ?: (e.series?.rounds?.size.toString() + " turluk seri"),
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
