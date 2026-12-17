package tr.muzayede.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import kotlin.math.*
import kotlin.random.Random

val Ink = Color(0xFF0D0E1C)
val Panel = Color(0xFF1B1D32)
val Edge = Color(0xFF323650)
val Mist = Color(0xFFB2B6D1)
val Paper = Color(0xFFF6F6FF)
val Gold = Color(0xFFFFD05B)
val Green = Color(0xFF58E3A5)
val Blue = Color(0xFF69B0FF)
val Pink = Color(0xFFFF82BA)
val Lilac = Color(0xFFB3A1FF)
fun team(i: Int) = if (i == 0) Blue else Pink

enum class Glyph(val data: String) {
    Play("M7 4 L20 12 7 20Z"),
    Cup("M6 4 H18 V10 Q18 16 12 16 Q6 16 6 10 Z M6 6 H2 Q2 13 7 13 M18 6 H22 Q22 13 17 13 M12 16 V20 M7 21 H17"),
    Clock("M3 11 A9 9 0 1 1 5 18 M3 5 V11 H9 M12 7 V12 L16 14"),
    Book("M12 6 Q8 3 2 5 V19 Q7 17 12 20 Q17 17 22 19 V5 Q16 3 12 6 V20"),
    Back("M20 12 H4 M11 5 L4 12 11 19"),
    Next("M9 5 L16 12 9 19"),
    Plus("M5 12 H19 M12 5 V19"),
    Minus("M5 12 H19"),
    Cross("M5 5 L19 19 M19 5 L5 19"),
    Dice("M5 3 H19 Q21 3 21 5 V19 Q21 21 19 21 H5 Q3 21 3 19 V5 Q3 3 5 3 Z M8 8h.2 M16 8h.2 M12 12h.2 M8 16h.2 M16 16h.2"),
    Check("M4 12 L10 18 L20 6"),
    Music("M9 17 V5 L20 3 V15 M9 17 A3.5 3 0 1 1 2 17 A3.5 3 0 1 1 9 17 M20 15 A3.5 3 0 1 1 13 15 A3.5 3 0 1 1 20 15 M9 9 L20 7"),
    Sound("M3 9 H7 L13 4 V20 L7 15 H3 Z M16 9 Q19 12 16 15 M19 5 Q25 12 19 19"),
    Mute("M3 9 H7 L13 4 V20 L7 15 H3 Z M17 10 L22 15 M22 10 L17 15"),
    Edit("M4 16 L16 4 Q18 2 20 4 Q22 6 20 8 L8 20 3 21 Z M14 6 L18 10"),
    Share("M9 12 A3 3 0 1 1 3 12 A3 3 0 1 1 9 12 M21 5 A3 3 0 1 1 15 5 A3 3 0 1 1 21 5 M21 19 A3 3 0 1 1 15 19 A3 3 0 1 1 21 19 M9 10 L15 6 M9 14 L15 18"),
    Coin("M21 12 A9 9 0 1 1 3 12 A9 9 0 1 1 21 12 M12 8 L15 12 L12 16 L9 12 Z"),
    Gavel("M3 9 L11 2 17 9 9 16 Z M14 12 L21 20 M3 21 H13 M4 7 L11 15 M9 3 L16 11"),
    Sliders("M3 7 H8 M12 7 H21 M3 17 H13 M17 17 H21 M12 7 A2 2 0 1 1 8 7 A2 2 0 1 1 12 7 M17 17 A2 2 0 1 1 13 17 A2 2 0 1 1 17 17")
}

@Composable
fun Mark(glyph: Glyph, color: Color, size: Int = 23) {
    val shape = remember(glyph) { PathParser().parsePathString(glyph.data).toPath() }
    Canvas(Modifier.size(size.dp)) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            drawPath(shape, color, style = if (glyph == Glyph.Play) Fill
                else Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private fun DrawScope.spark(x: Float, y: Float, r: Float, color: Color) {
    drawPath(Path().apply {
        moveTo(x, y-r)
        lineTo(x+r*.23f, y-r*.22f)
        lineTo(x+r*.8f, y)
        lineTo(x+r*.23f, y+r*.22f)
        lineTo(x, y+r)
        lineTo(x-r*.23f, y+r*.22f)
        lineTo(x-r*.8f, y)
        lineTo(x-r*.23f, y-r*.22f)
        close()
    }, color)
}

@Composable
fun MuzayedeArt(modifier: Modifier, trophy: Boolean = false) {
    val motion = rememberInfiniteTransition(label = "Stage")
    val drift by motion.animateFloat(-1f, 1f,
        infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "Light")
    Canvas(modifier) {
        val factor = min(size.width / 340f, size.height / 192f)
        translate((size.width - 340*factor)/2, (size.height-192*factor)/2) {
            scale(factor, pivot = Offset.Zero) {
                val glow = Offset(170f, 100f)
                drawCircle(Brush.radialGradient(listOf(Color(0x804D427E), Color.Transparent), glow, 137f), 137f, glow)
                for (side in listOf(-1,1)) {
                    val hue = if (side < 0) Blue else Pink
                    for (i in 0..2) {
                        val ax = 170f + side * (98 + i*27f)
                        val bx = 170f + side * (5 + i*43f + 4*drift)
                        drawPath(Path().apply {
                            moveTo(ax, 2f); lineTo(bx-40f,170f); lineTo(bx+40f,170f); close()
                        }, Brush.verticalGradient(listOf(Color.Transparent, hue.copy(.105f), Color.Transparent), 0f, 172f))
                    }
                    for (i in 0..3) for (j in 0..2) {
                        val pt = Offset(170f+side*(116+i*8f+j*2), 107f-j*8-i*3)
                        drawCircle(hue.copy((.20f+.08f*j+.08f*drift)), 2.3f, pt)
                    }
                    for (i in 0..2) {
                        val pt = Offset(170f+side*(133+i*11f), 77f-i*4f)
                        drawCircle(Brush.radialGradient(listOf(hue.copy(.48f), Color.Transparent),pt,17f),17f,pt)
                        drawCircle(hue, 3.1f, pt)
                        drawCircle(Paper, 1.7f, pt)
                    }
                }
                drawOval(Brush.radialGradient(listOf(Color(0xFF373862), Color.Transparent), Offset(170f,161f), 155f),
                    Offset(9f,138f),Size(322f,49f))
                for (i in 0..1) {
                    val d = i*17f
                    drawOval(Brush.horizontalGradient(listOf(Blue, Lilac.copy(.18f), Pink), 25f,310f),
                        Offset(25f+d,141f+d/3),Size(290f-2*d,39f-d*.65f),style=Stroke(if(i==0) 1.4f else .6f))
                }
                val metal = listOf(Color(0xFFAA4B16), Color(0xFFFFAA24), Color(0xFFFFEA87),
                    Color(0xFFFFF4C0), Color(0xFFFFC137), Color(0xFFD96B0D), Color(0xFFFFD760))
                fun block(x:Float,y:Float,w:Float,h:Float,r:Float,colors:List<Color> = metal) {
                    drawRoundRect(Brush.horizontalGradient(colors,x,x+w),Offset(x,y),Size(w,h),CornerRadius(r,r))
                }
                val wood = listOf(Color(0xFF422038), Color(0xFF954428), Color(0xFF57243A), Color(0xFF241936))
                block(109f,146f,122f,19f,7f,wood)
                block(107f,155f,126f,6f,3f)
                block(117f,138f,106f,16f,5f)
                block(119f,140f,102f,9f,4f,wood)
                if (trophy) {
                    translate(0f, drift*3) {
                        for (d in listOf(-1,1)) {
                            drawPath(Path().apply {
                                moveTo(170f+d*39,43f)
                                cubicTo(170f+d*98,31f,170f+d*61,94f,170f+d*25,88f)
                            }, Gold,style=Stroke(9f))
                        }
                        block(159f,88f,22f,42f,6f)
                        block(141f,124f,58f,12f,5f)
                        drawPath(Path().apply {
                            moveTo(121f,26f); lineTo(219f,26f)
                            cubicTo(215f,137f,125f,137f,121f,26f); close()
                        },Brush.horizontalGradient(metal,121f,219f))
                        block(116f,22f,108f,12f,5f)
                        spark(170f,64f,22f,Color(0xFFAC5818))
                        spark(169f,62f,21f,Paper)
                    }
                } else {
                    rotate(-36f+drift*2f,Offset(161f,75f)) {
                        block(153f,73f,21f,101f,8f, wood)
                        block(155f,83f,5f,80f,2f,listOf(Color(0xFFEF8C33),Color(0xFFC25822)))
                        block(151f,95f,25f,10f,3f)
                        block(151f,157f,25f,14f,5f)
                        block(112f,37f,102f,57f,10f,wood)
                        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFF69C),Color(0xFFFFB527),Color(0xFFBE540A),
                            Color(0xFFF69114)),37f,94f),Offset(119f,37f),Size(88f,57f),CornerRadius(7f))
                        for (x in listOf(104f,202f)) {
                            block(x,32f,20f,68f,6f)
                            block(x+if(x<150) 22f else -9f,38f,7f,55f,1f)
                        }
                        drawLine(Color(0xFFFFFACD),Offset(136f,43f),Offset(192f,43f),3f,StrokeCap.Round)
                        drawCircle(Color(0xFFC66E14),15f,Offset(163f,66f))
                        drawCircle(Gold,13.5f,Offset(163f,66f),style=Stroke(1.6f))
                        spark(163f,66f,10f,Color(0xFFFFED97))
                    }
                }
                listOf(80f to 74f, 115f to 26f, 241f to 39f, 260f to 111f, 88f to 128f).forEachIndexed { i, p ->
                    spark(p.first,p.second, if(i%2==0) 6f+drift*2 else 10f-drift*2, if(i%2==0) Gold else Paper)
                }
            }
        }
    }
}

@Composable
fun Confetti(modifier: Modifier) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) { time.animateTo(1f,tween(3600,easing=LinearEasing)) }
    Canvas(modifier) {
        if (time.value >= 1f) return@Canvas
        val rng = Random(63)
        val colors = listOf(Pink, Gold, Lilac, Blue, Green)
        repeat(92) { i ->
            val t = time.value * 1.4f - rng.nextFloat()*.38f
            val x = size.width * (rng.nextFloat()+.05f*sin(i+7f*t))
            val y = size.height * (t*t*(.9f+rng.nextFloat())-.05f)
            if (t > 0) rotate(t*390+i*10f, Offset(x,y)) {
                drawRect(colors[i%5].copy(alpha=(1f-time.value*time.value)), Offset(x,y),
                    Size(5.dp.toPx(),(4+5*abs(sin(t*12+i))).dp.toPx()))
            }
        }
    }
}
