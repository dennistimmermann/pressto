@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.tmrmn.pressto

import android.animation.ValueAnimator
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max

// Onboarding, shown as Page.Welcome until it was finished once: Welcome, the Accessibility step, then Ready, or Missing without
// Accessibility. Re-read on every tick, so the step shows as done when the user comes back from Android's settings.
@Composable
fun Onboarding() {
    val c = context()
    // 0 Welcome, 1 the step, 2 Ready. The step shows, done or not, and moves on only by its button.
    var at by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(at>0) { at-- }

    when {
        at==0 -> Welcome { at=1 }
        at==1 -> StepPage(listOf(true,true)) { at=2 }
        Setup.done(c) -> Ready()
        else -> Missing { at=1 }
    }
}

// The Accessibility step, in onboarding with its progress and next, or standalone (progress null, Page.Agree), which returns
// once the step is done. In onboarding a done step says so and waits for "Next".
@Composable
fun StepPage(progress:List<Boolean>?=null, next:()->Unit={}) {
    val c = context()
    val nav = LocalNav.current
    val done = Setup.done(c)
    val only = Setup.consentOnly(c)
    // Already on, agreeing is all that's left: straight on to the next step.
    val agree = { Setup.consent(c); if(only) next() else Setup.open(c) }
    val later = if(progress==null) nav::back else next
    val header:@Composable ColumnScope.()->Unit = { Header(R.drawable.ic_shield,string(R.string.accessibility),string(R.string.access_text)) }
    if(progress==null) LaunchedEffect(done) { if(done) nav.back() }

    if(progress!=null && done) Flow(progress,string(R.string.next),next,art=header) {
        OnNotice(string(R.string.access_on))
        Uses()
    }
    else Flow(progress,string(if(only) R.string.agree_continue else R.string.agree_open),agree,string(R.string.not_now),later,art=header) {
        if(only) OnNotice(string(R.string.access_on))
        Uses()
    }
}

@Composable
private fun Welcome(start:()->Unit) = Flow(listOf(true,false),string(R.string.get_started),start,art={
    Lockup(44.dp,32.sp,Modifier.align(Alignment.CenterHorizontally).padding(top=28.dp))
    Press(null,Modifier.align(Alignment.CenterHorizontally).padding(top=8.dp,bottom=4.dp))
}) {
    Header(null,string(R.string.welcome_title),string(R.string.welcome_text))
}

// The last page: two presses of a volume button, however far apart, knock on it and set off the arrival (Arrival.kt), then Settings
// follows, at once with Android's animations off. After Skip the arrival plays over Settings (App). No action runs.
@Composable
private fun Ready() {
    val c = context()
    val nav = LocalNav.current
    // Saved, so a rotation midway plays the arrival again instead of asking for more presses.
    var presses by rememberSaveable { mutableIntStateOf(0) }
    val arriving = presses>1
    var fade by remember { mutableFloatStateOf(1f) }
    val leave = { Setup.finish(c); nav.reset(Page.Settings) }
    BackHandler(arriving) {}
    LifecycleResumeEffect(Unit) {
        trying={ if(presses<2) presses++ }
        onPauseOrDispose { trying=null }
    }
    if(presses>0) LaunchedEffect(presses) {
        if(arriving) launch { frames(Arrival.fade) { fade=(1-it/Arrival.fade).coerceAtLeast(0f) } }
        Arrival.knock(c)
        if(!arriving) return@LaunchedEffect

        Setup.finish(c)
        Arrival.play(c)
        leave()
    }

    Flow(null,null,{},string(R.string.skip),{ if(!arriving) leave() },{ fade },art={
        Header(null,string(R.string.ready))
        Text(string(listOf(R.string.press,R.string.press_again,R.string.press_done)[presses]),Modifier.padding(horizontal=4.dp).semantics { liveRegion=LiveRegionMode.Polite },
            color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.headlineSmall)
    }) {
        Dots(presses,Modifier.weight(1f))
    }
}

// A field of dots showing how many presses are left, then a tick, while gold fills it from the middle: half of it with each press.
@Composable
private fun Dots(presses:Int, modifier:Modifier) = BoxWithConstraints(modifier.fillMaxWidth().clearAndSetSemantics {},Alignment.Center) {
    val colors = MaterialTheme.colorScheme
    val dots = remember { dots() }
    var from by remember { mutableIntStateOf(presses) }
    var to by remember { mutableIntStateOf(presses) }
    var ms by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(presses) {
        if(from==presses) return@LaunchedEffect

        ms=0f
        to=presses
        try { if(ValueAnimator.areAnimatorsEnabled()) frames(FILL) { ms=it } } finally { from=presses }
    }

    Canvas(Modifier.size(min(320.dp,min(maxWidth,maxHeight)))) {
        val cell = size.width/(2*FIELD+1)
        for(dot in dots) {
            fun lit(state:Int) = dot.far<FIELD*state/2f+state
            fun radius(state:Int) = max(if(lit(state)) .31f else .14f,if(dot.cover[state]>.12f) .14f+.36f*dot.cover[state] else 0f)
            fun colour(state:Int) = when {
                dot.cover[state]>.3f -> if(lit(state)) plum else colors.onSurface
                lit(state) -> gold
                else -> colors.outlineVariant
            }
            // Springs a little past its new size, the outer dots later.
            val t = ((ms-30*dot.far)/420).coerceAtLeast(0f)
            val moved = if(from==to) 1f else 1-exp(-6*t)*cos(7*t)
            drawCircle(lerp(colour(from),colour(to),moved.coerceIn(0f,1f)),cell*(radius(from)+(radius(to)-radius(from))*moved).coerceAtLeast(0f),
                center+Offset(dot.x*cell,dot.y*cell))
        }
    }
}

private const val FIELD = 11    // the field's radius, in dots
private const val FILL = 1000L  // until the last dot has settled, ms

// Where a dot sits from the middle, in dots, and how much of the 2, the 1 and the tick covers it, 0 to 1.
private class Dot(val x:Int, val y:Int, val cover:List<Float>) { val far = hypot(x.toFloat(),y.toFloat()) }

private fun dots():List<Dot> {
    val cell = 8
    val side = (2*FIELD+1)*cell
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface=Typeface.create(Typeface.DEFAULT,800,false)
        textSize=16.8f*cell
        strokeCap=Paint.Cap.ROUND
        strokeJoin=Paint.Join.ROUND
    }
    val signs = listOf("2","1",null).map { digit ->
        val bitmap = createBitmap(side,side)
        val canvas = android.graphics.Canvas(bitmap).apply { translate(side/2f,side/2f) }
        if(digit!=null) {
            val box = Rect().also { paint.getTextBounds(digit,0,1,it) }
            canvas.drawText(digit,-box.exactCenterX(),-box.exactCenterY(),paint)
        } else {
            canvas.scale(cell.toFloat(),cell.toFloat())
            paint.style=Paint.Style.STROKE
            paint.strokeWidth=2.3f
            canvas.drawPath(android.graphics.Path().apply { moveTo(-5f,.4f); lineTo(-1.6f,3.8f); lineTo(5.1f,-3.7f) },paint)
        }
        bitmap
    }

    return (-FIELD..FIELD).flatMap { y -> (-FIELD..FIELD).map { x -> x to y } }.filter { (x,y) -> hypot(x.toFloat(),y.toFloat())<FIELD+.3f }.map { (x,y) ->
        Dot(x,y,signs.map { sign ->
            val pixels = IntArray(cell*cell).also { sign.getPixels(it,0,cell,(x+FIELD)*cell,(y+FIELD)*cell,cell,cell) }
            pixels.sumOf { it ushr 24 }/(255f*pixels.size)
        })
    }
}

// The last page without Accessibility; Turn on goes back to its step.
@Composable
private fun Missing(back:()->Unit) {
    val c = context()
    val nav = LocalNav.current
    val colors = MaterialTheme.colorScheme
    Flow(null,string(R.string.settings),{ Setup.finish(c); nav.reset(Page.Settings) },art={
        Header(R.drawable.ic_shield,string(R.string.off_title),string(R.string.access_text))
    }) {
        Notice(string(R.string.accessibility),string(R.string.access_off),colors.errorContainer,colors.onErrorContainer,string(R.string.turn_on),back)
    }
}

// Full-screen step layout: progress segments, scrolling content, buttons at the bottom. art (the picture, or the title) leads
// the content; in landscape it takes the left half and the content with the buttons the right. fade is the secondary button's alpha.
@Composable
private fun Flow(progress:List<Boolean>?, primary:String?, onPrimary:()->Unit, secondary:String?=null, onSecondary:()->Unit={}, fade:()->Float={ 1f },
                 art:@Composable ColumnScope.()->Unit, content:@Composable ColumnScope.()->Unit) {
    val colors = MaterialTheme.colorScheme
    val main:@Composable (Modifier)->Unit = { m -> if(primary!=null) Button(onPrimary,m.heightIn(min=56.dp)) { Text(primary,textAlign=TextAlign.Center) } }
    val other = Modifier.graphicsLayer { alpha=fade() }
    val buttons:@Composable ColumnScope.()->Unit = {
        main(Modifier.fillMaxWidth())
        if(secondary!=null) TextButton(onSecondary,other.fillMaxWidth().heightIn(min=48.dp)) { Text(secondary,textAlign=TextAlign.Center) }
    }
    // Side by side, as in Pixel's setup: the dismissive action left, the main one right.
    val row:@Composable ColumnScope.()->Unit = {
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
            if(secondary!=null) TextButton(onSecondary,other.weight(1f).heightIn(min=56.dp)) { Text(secondary,textAlign=TextAlign.Center) } else Spacer(Modifier.weight(1f))
            main(Modifier.weight(1f))
        }
    }
    // A Surface, so texts without a colour of their own (the titles) get the theme's instead of black.
    Surface(Modifier.fillMaxSize(),color=colors.surfaceContainer,contentColor=colors.onSurface) { BoxWithConstraints(Modifier.safeDrawingPadding().padding(20.dp,24.dp,20.dp,20.dp)) {
        val wide = maxWidth>maxHeight
        Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(progress!=null) Row(Modifier.padding(top=8.dp),Arrangement.spacedBy(6.dp)) {
                progress.forEach { Box(Modifier.weight(1f).height(4.dp).background(if(it) colors.primary else colors.surfaceContainerHighest,CircleShape)) }
            }
            if(wide) Row(Modifier.weight(1f).padding(top=24.dp),Arrangement.spacedBy(32.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),Arrangement.spacedBy(12.dp),content=art)
                Column(Modifier.weight(1f).fillMaxHeight(),Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),Arrangement.spacedBy(12.dp),content=content)
                    row()
                }
            }
            else {
                // Full width, so centred content is centred on screen.
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),Arrangement.spacedBy(12.dp)) { art(); content() }
                buttons()
            }
        }
    } }
}

@Composable
private fun Header(icon:Int?, title:String, text:String?=null) = Column(Modifier.padding(4.dp,4.dp,4.dp,0.dp),Arrangement.spacedBy(14.dp)) {
    val colors = MaterialTheme.colorScheme
    if(icon!=null) Box(Modifier.size(64.dp).background(colors.secondaryContainer,RoundedCornerShape(20.dp)),Alignment.Center) {
        Icon(painterResource(icon),null,Modifier.size(32.dp),colors.onSecondaryContainer)
    }
    Text(title,Modifier.semantics { heading() },style=MaterialTheme.typography.displaySmall)
    if(text!=null) Text(text,color=colors.onSurfaceVariant,style=MaterialTheme.typography.bodyLarge)
}
