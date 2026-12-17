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

import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.zIndex
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

enum class BidKey { Raise, Lower, Bid, Sell }

class BidShortcuts {
    var invoke: ((BidKey) -> Unit)? = null
}
val LocalBidShortcuts = staticCompositionLocalOf<BidShortcuts?> { null }

@Composable
fun Play(s: MuzayedeState, game: Game, vm: ArenaController) {
    val ui = LocalCopy.current
    val soundPanel = LocalSoundPanel.current
    val series = s.session?.series
    val match = s.session?.match ?: return
    val index = match.visibleIndex
    val pending = match.pending
    val sale = pending?.let { game.sales[it] }
    val recipient = sale?.player
    val moving = sale != null
    val automatic = match.autoNumber > 0
    val player = game.turn
    val color = team(player)
    val auction = game.phase == Phase.AUCTION
    val shared = game.phase == Phase.SHARED
    var end by remember { mutableStateOf(false) }
    val count = index+1
    val total = game.pool.size
    if (game.phase == Phase.FINISHED && !moving) {
        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
            Action(ui(R.string.view_verdict),onClick=vm::resume)
        }
        return
    }
    val scroll = rememberScrollState()
    val flight = remember(index, pending) { Animatable(0f) }
    val reveal = remember(index) { Animatable(0f) }
    var source by remember { mutableStateOf(Offset.Zero) }
    val targets = remember { mutableStateMapOf<Int, Offset>() }
    LaunchedEffect(index) {
        reveal.animateTo(1f,tween(230,easing=LinearOutSlowInEasing))
    }
    LaunchedEffect(match.id, pending, s.error) {
        if (!moving || s.error != null) return@LaunchedEffect
        if (scroll.value > 0) scroll.animateScrollTo(0, tween(220))
        delay(if (automatic) 1000 else 155)
        flight.animateTo(1f, tween(660, easing=FastOutSlowInEasing))
        delay(130)
        // Land this item only once. Don't reveal the next item behind the sound controls.
        snapshotFlow { soundPanel.value }.first { !it }
        vm.arrived(match)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 890.dp
        val compactTitle = series != null && maxWidth < 420.dp
        val lotHeight = if (wide) (maxHeight * .28f).coerceIn(142.dp, 234.dp) else 108.dp
        Column(Modifier.fillMaxSize().verticalScroll(scroll, enabled=!moving).padding(horizontal=if (wide) 30.dp else 14.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            Gap(if (wide) 26 else 9)
            Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                TinyButton(Glyph.Back,ui(R.string.save_exit),onClick=vm::back)
                Column(Modifier.weight(1f).padding(horizontal=11.dp)) {
                    Caption(when {
                        series == null -> ui(R.string.item_number, count, total)
                        s.session.tieBreak -> ui(R.string.tie_round) + "   •   " + ui(R.string.item_number, count, total)
                        series.roundLimit > 0 -> ui(R.string.round_progress, series.rounds.size + 1, series.roundLimit) +
                            "   •   " + ui(R.string.item_number, count, total)
                        else -> ui(R.string.series_number, series.rounds.size + 1, count, total)
                    }, Gold)
                    if (!compactTitle) Text(game.category,color=Paper,fontWeight=FontWeight.Bold,
                        fontSize=if (wide) 24.sp else 17.sp,lineHeight=if (wide) 29.sp else 21.sp)
                }
                if (series != null) {
                    TinyButton(Glyph.Cup, ui(R.string.end_series), Gold, enabled = !moving) { end = true }
                    Spacer(Modifier.width(6.dp))
                }
                SoundButton(s.options)
            }
            if (compactTitle) {
                Gap(6)
                Text(game.category, Modifier.fillMaxWidth(), color=Paper, fontWeight=FontWeight.Bold,
                    fontSize=17.sp, lineHeight=21.sp, textAlign=TextAlign.Center)
            }
            Gap(if (wide) 20 else 11)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                repeat(total) { i ->
                    val fill by animateColorAsState(when { i < index -> Green; i == index -> Gold; else -> Edge },
                        tween(270),label="Item progress")
                    Box(Modifier.weight(1f).height(4.dp).background(fill,CircleShape))
                }
            }
            Gap(if (wide) 28 else 14)
            val lot: @Composable () -> Unit = {
                val shape = RoundedCornerShape(22.dp)
                Box(Modifier.fillMaxWidth().zIndex(2f).onGloballyPositioned {
                    source = it.positionInRoot() + Offset(it.size.width/2f,it.size.height/2f)
                }.graphicsLayer {
                    val p = flight.value
                    val diff = (recipient?.let { targets[it] } ?: source) - source
                    translationX = diff.x * p
                    translationY = diff.y * p - 32.dp.toPx()*sin(Math.PI.toFloat()*p) + (1f-reveal.value)*10.dp.toPx()
                    rotationZ = (if (recipient==0) -1 else 1)*5f*sin(Math.PI.toFloat()*p)
                    scaleX = (1f - .93f*p) * (.94f + .06f*reveal.value)
                    scaleY = scaleX
                    alpha = reveal.value * (1f - ((p-.90f)*10f).coerceIn(0f,1f))
                }.heightIn(min=lotHeight).clip(shape)
                    .background(Brush.linearGradient(listOf(Color(0xFF302639),Color(0xFF413022),Color(0xFF2B2335))))
                    .border(1.dp,Gold.copy(.54f),shape).padding(17.dp),
                    contentAlignment=Alignment.Center) {
                    val item = game.pool[index]
                    val sz = when { item.length>44 -> 22; item.length>24 -> 26; wide -> 36; else -> 32 }
                    Text(item, Modifier.testTag("current"), color=Gold, fontWeight=FontWeight.Black,
                        fontSize=sz.sp,lineHeight=(sz+5).sp,textAlign=TextAlign.Center)
                }
            }
            val controls: @Composable () -> Unit = {
                if (sale != null) {
                    val intro = remember(index) { Animatable(0f) }
                    LaunchedEffect(index) { intro.animateTo(1f,tween(175)) }
                    BoxCard(Modifier.graphicsLayer {
                        alpha=intro.value
                        translationY = 9.dp.toPx()*(1f-intro.value)
                    }, border = team(sale.player).copy(.46f)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Mark(if(automatic) Glyph.Next else Glyph.Check, Green,28)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                val heading = when {
                                    automatic -> ui(R.string.transfer, match.autoNumber, match.automatic)
                                    sale.price > 0 -> ui(R.string.sold)
                                    else -> ui(R.string.free_transfer)
                                }
                                Text(heading,color=Green,fontWeight=FontWeight.Bold,fontSize=16.sp)
                                Gap(4)
                                Text(game.names[sale.player] + "  ·  " +
                                    (if(sale.price==0) ui(R.string.free) else ui.quantity(R.plurals.amount, sale.price, sale.price)),
                                    color=team(sale.player),fontWeight=FontWeight.ExtraBold,fontSize=21.sp)
                            }
                        }
                    }
                } else if (auction) {
                    AuctionControls(game,vm)
                } else {
                    BoxCard {
                        Caption(if(shared) ui(R.string.joint_choice) else ui(R.string.allocation), if(shared) Gold else color)
                        Gap(4)
                        Text(if(shared) ui(R.string.recipient) else ui(R.string.chooses, game.names[player]),
                            fontSize=21.sp, fontWeight=FontWeight.ExtraBold,color=Paper)
                        Gap(5)
                        Hint(if(shared) ui(R.string.no_funds)
                            else ui(R.string.opponent_empty, game.names[1-player]))
                    }
                    Gap(10)
                    if (shared) {
                        repeat(2) { i ->
                            Action(ui(R.string.gift, game.names[i]),color=team(i)) { vm.give(game,i) }
                            Gap(8)
                        }
                    } else {
                        Action(ui(R.string.take), color=color) { vm.give(game,player) }
                        Gap(8)
                        Action(ui(R.string.give),color=Paper,dark=true) { vm.give(game,1-player) }
                    }
                }
            }
            val playerCard: @Composable (Int, Modifier) -> Unit = { i, modifier ->
                PlayerCard(game, i, if (moving) i == recipient else !shared && player==i,
                    modifier, index, recipient==i, flight, wide) { targets[i] = it }
            }
            if (wide) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    playerCard(0, Modifier.weight(1f).fillMaxHeight())
                    // Keep the center column above both cards during the entire transfer.
                    Column(Modifier.weight(1.52f).zIndex(2f)) {
                        lot()
                        Gap(18)
                        controls()
                    }
                    playerCard(1, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                lot()
                Gap(13)
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    repeat(2) { i -> playerCard(i, Modifier.weight(1f).fillMaxHeight()) }
                }
                Gap(14)
                controls()
            }
            if (series != null && !moving) {
                Gap(12)
                TextButton({end=true}) {
                    Mark(Glyph.Cup,Gold,17)
                    Spacer(Modifier.width(8.dp))
                    Text(ui(R.string.series_end, series.wins.joinToString(" – ")),color=Mist)
                }
            }
            Gap(16)
        }
    }
    if (end) Confirm(ui(R.string.end_title), ui(R.string.end_during),
        ui(R.string.end_action),{end=false},vm::endSeries)
}

@Composable
private fun PlayerCard(game: Game, i: Int, active: Boolean, modifier: Modifier,
                       index: Int, incoming: Boolean, flight: Animatable<Float, AnimationVector1D>,
                       wide: Boolean, onTarget: (Offset) -> Unit) {
    val ui = LocalCopy.current
    val color=team(i)
    val visible = game.sales.take(index)
    val roster = visible.mapIndexedNotNull { n, award -> game.pool[n].takeIf { award.player==i } }
    val balance = game.budget - visible.sumOf { if(it.player==i) it.price else 0 }
    val bid=game.bids[i]
    val shape=RoundedCornerShape(19.dp)
    val line by animateColorAsState(if(active) color else Edge, label="Turn")
    Column(modifier.clip(shape).background(Panel)
        .background(Brush.verticalGradient(listOf(color.copy(if(active) .17f else .06f),Color.Transparent)))
        .border(if(active) 2.dp else 1.dp,line,shape).padding(if (wide) 20.dp else 12.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).background(color,CircleShape))
            Spacer(Modifier.width(6.dp))
            Text(game.names[i],color=color,fontWeight=FontWeight.ExtraBold,fontSize=if (wide) 23.sp else 18.sp,lineHeight=if (wide) 26.sp else 21.sp)
        }
        Gap(7)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Mark(Glyph.Coin,Gold,18)
            Spacer(Modifier.width(4.dp))
            RollingText("$balance",Paper,if (wide) 32 else 24)
            Spacer(Modifier.width(5.dp))
            Text(ui.quantity(R.plurals.points, balance),color=Mist,fontSize=12.sp)
        }
        Gap(6)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Row(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                repeat(game.capacity) { n ->
                    val target = n == roster.size
                    val slot = if (target) Modifier.onGloballyPositioned {
                        onTarget(it.positionInRoot()+Offset(it.size.width/2f,it.size.height/2f))
                    } else Modifier
                    Box(Modifier.weight(1f).height(6.dp).then(slot)
                        .graphicsLayer {
                            val bounce = if (incoming && target) ((flight.value-.74f)*4f).coerceIn(0f,1f) else 0f
                            scaleY = 1f + 1.6f*sin(Math.PI.toFloat()*bounce)
                        }.background(when {
                            n<roster.size -> color
                            incoming && target -> Gold
                            else -> Color(0xFF42465F)
                        },CircleShape))
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(roster.size.toString()+"/"+game.capacity,color=Mist,fontSize=12.sp,fontWeight=FontWeight.Bold)
        }
        Gap(if (wide) 20 else 8)
        if (roster.isEmpty()) Hint(ui(R.string.empty_lineup))
        roster.forEach { item ->
            val appear = remember(item) { Animatable(0f) }
            LaunchedEffect(item) { appear.animateTo(1f,tween(300)) }
            Text("•  "+item,Modifier.graphicsLayer {
                alpha=appear.value
                translationY = -7.dp.toPx()*(1f-appear.value)
            },color=Paper,fontSize=if (wide) 16.sp else 13.sp,lineHeight=if (wide) 21.sp else 17.sp)
            Gap(if (wide) 7 else 2)
        }
        Spacer(Modifier.weight(1f))
        Gap(9)
        HorizontalDivider(color=Edge)
        Gap(7)
        Text(ui(R.string.last_bid, if(bid>0) "$bid" else "—"),color=if(bid>0) color else Mist,
            fontSize=13.sp,fontWeight=FontWeight.SemiBold,lineHeight=17.sp)
    }
}

@Composable
private fun AuctionControls(game: Game, vm: ArenaController) {
    val ui = LocalCopy.current
    val current=game.turn
    val color=team(current)
    val leader=game.leader
    var amount by rememberSaveable(game.revision) { mutableIntStateOf(game.minimum) }
    val keys = LocalBidShortcuts.current
    if (keys != null && !LocalSoundPanel.current.value) DisposableEffect(game, keys) {
        val command: (BidKey) -> Unit = { key ->
            when (key) {
                BidKey.Raise -> if (game.canBid && amount < game.balances[current]) amount++
                BidKey.Lower -> if (amount > game.minimum) amount--
                BidKey.Bid -> if (game.canBid) vm.bid(game, amount)
                BidKey.Sell -> if (game.canSell) vm.sell(game)
            }
        }
        keys.invoke = command
        onDispose { if (keys.invoke === command) keys.invoke = null }
    }
    BoxCard(pad=13) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Caption(ui(R.string.top_bid))
                Gap(4)
                RollingText(if(leader == null) ui(R.string.no_bids) else game.names[leader] + "  ·  " + ui.quantity(R.plurals.amount, game.high, game.high),
                    if (leader == null) Paper else team(leader),16)
            }
            Mark(Glyph.Gavel,if (leader==null) Mist else Gold,26)
        }
        Gap(11)
        HorizontalDivider(color=Edge)
        Gap(11)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Caption(ui(R.string.up_next),color)
                RollingText(game.names[current],Paper,17)
            }
            if(game.canBid) Stepper(amount,game.minimum,game.balances[current],ui(R.string.bid),tint=color) { amount=it }
            else Hint(ui(R.string.short_funds),Modifier.weight(1.2f),Gold)
        }
    }
    Gap(12)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Action(ui(R.string.place_bid),Modifier.weight(1.22f),color,enabled=game.canBid) { vm.bid(game,amount) }
        Action(ui(R.string.sell),Modifier.weight(1f),Green,Glyph.Gavel,enabled=game.canSell) { vm.sell(game) }
    }
    if (keys != null) {
        Gap(14)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for ((key, label) in listOf("↑ ↓" to R.string.bid, "Enter" to R.string.place_bid, "S" to R.string.sell)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(key, Modifier.background(Edge, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp), color = Paper, fontSize = 12.sp)
                    Spacer(Modifier.width(5.dp))
                    Text(ui(label), color = Mist, fontSize = 12.sp)
                }
            }
        }
    }
}
