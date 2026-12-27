package com.tmrmn.pressto

import android.animation.ValueAnimator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp

// The pages' header picture, drawn on a Canvas in theme colour roles, in Kinn's style.

// A decorative 300 dp square: a rounded backdrop, drawn in 300 units.
@Composable
private fun Art(modifier:Modifier, draw:DrawScope.(ColorScheme,Boolean)->Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    Canvas(modifier.size(300.dp)) {
        scale(size.width/300,Offset.Zero) {
            clipPath(Path().apply { addRoundRect(RoundRect(0f,20f,300f,280f,CornerRadius(40f))) }) {
                drawRect(colors.surfaceContainerHigh,Offset(0f,20f),Size(300f,260f))
                draw(colors,dark)
            }
        }
    }
}

// A picture's own clock in seconds, 0 while off: a picture is not a UI transition, so it ignores Android's animator scale.
@Composable
private fun clock(on:Boolean):Float {
    var t by remember { mutableFloatStateOf(0f) }
    if(on) LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while(true) withFrameNanos { t = (it-start)/1e9f }
    } else t = 0f
    return t
}

private const val cycle = 2.4f
// The presses' start, in seconds into a cycle.
private val starts = listOf(.3f,.55f,.8f)

// The pictures' phone from the front: its body, on top of what sits at its edges, and a screen with two cards.
private fun DrawScope.phone(colors:ColorScheme, dark:Boolean) {
    val body = Path().apply { addRoundRect(RoundRect(100f,38f,200f,262f,CornerRadius(22f))) }
    drawPath(body,Color.Black)
    if(dark) drawPath(body,colors.outline,style=Stroke(1.5f))
    drawRoundRect(colors.primaryContainer,Offset(106f,44f),Size(88f,212f),CornerRadius(16f))
    val card = if(dark) colors.surfaceContainerHighest else colors.surfaceContainerLowest
    listOf(58f to 40f,104f to 24f).forEach { (y,h) -> drawRoundRect(card,Offset(114f,y),Size(72f,h),CornerRadius(8f)) }
}

// "Side Note": the phone with the note, a line for its text, out at its height (%), or in the bezel while off; in the Android style a
// pill with its button, floating in from beyond the screen's edge.
@Composable
fun Noted(on:Boolean, at:Int, left:Boolean, modifier:Modifier=Modifier) {
    val out by animateFloatAsState(if(on) 1f else 0f)
    // As deep as the real one is at 36 dp.
    val radius = context().sideNoteRadius()*19/36f
    val night = isSystemInDarkTheme()
    val pill = context().style()==Style.Android
    val (ground,ink,accent) = (if(pill) context().panel(night).run { listOf(ground,ink,accent) } else context().colours(night).let { (g,i) -> listOf(g,i,i) }).map(::Color)
    Art(modifier) { colors,dark ->
        phone(colors,dark)
        // As the note on a real screen: drawn from a bezel at the top, turned to its edge.
        translate(if(left) 106f else 194f,44+212*at/100f+if(left) 30 else -30) { rotate(if(left) -90f else 90f,Offset.Zero) {
            if(pill) clipRect(-20f,0f,80f,40f) { translate(0f,30*out-26) {
                drawRoundRect(ground,Offset(-4f,0f),Size(68f,22f),CornerRadius(11f))
                drawCircle(accent,7f,Offset(7f,11f))
                drawRoundRect(ink,Offset(19f,9.5f),Size(28f,3f),CornerRadius(1.5f))
            } }
            else {
                drawPath(Path().apply { asAndroidPath().bulge(60f,60f,19*out,radius) },ground)
                drawRoundRect(ink.copy(out),Offset(20f,8f),Size(20f,3f),CornerRadius(1.5f))
            }
        } }
    }
}

// A phone from the front with its volume buttons on the right edge: one button is pressed quickly, taps times, or once and held (taps 1), each press with a
// ring, then the skip symbol shows on the screen. button: which one, or null for each in turn; still, while Android's
// animations are off, a press with its ring and the symbol.
@Composable
fun Press(button:Button?, modifier:Modifier=Modifier, taps:Int=2) {
    val presses = starts.take(taps)
    val still = !ValueAnimator.areAnimatorsEnabled()
    val t = clock(!still)
    val s = t%cycle
    val pressed = button ?: Button.entries[(t/cycle).toInt()%2]
    fun ramp(from:Float, to:Float) = ((s-from)/(to-from)).coerceIn(0f,1f)
    val dip = if(still) 1f else presses.maxOf { val up=it+if(taps==1) .8f else .1f; ramp(it,it+.06f)*(1-ramp(up,up+.08f)) }
    val rings = if(still) listOf(.35f) else presses.map { ramp(it,it+.6f) }.filter { it>0f && it<1f }
    val symbol = if(still) 1f else (presses.last()+if(taps==1) .5f else .3f).let { ramp(it,it+.15f) }*(1-ramp(2f,2.25f))

    Art(modifier) { colors,dark ->
        // The buttons first, so the body covers the part pushed in.
        Button.entries.forEach { b ->
            val top = if(b==Button.Up) 88f else 126f
            val d = if(b==pressed) dip else 0f
            drawRoundRect(lerp(colors.outline,colors.primary,d),Offset(196f-4*d,top),Size(9f,30f),CornerRadius(3f))
        }
        phone(colors,dark)

        val y = if(pressed==Button.Up) 103f else 141f
        rings.forEach { p -> drawCircle(colors.primary,6+26*p,Offset(207f,y),.7f*(1-p),Stroke(2.5f)) }

        // The skip symbol, a double chevron, growing in.
        if(symbol>0f) scale(.7f+.3f*symbol,Offset(150f,170f)) {
            drawCircle(colors.primary,26f,Offset(150f,170f),symbol)
            for(x in listOf(144f,156f)) drawPath(Path().apply { moveTo(x-5,160f); lineTo(x+5,170f); lineTo(x-5,180f) },colors.onPrimary,symbol,
                Stroke(4f,cap=StrokeCap.Round,join=StrokeJoin.Round))
        }
    }
}
