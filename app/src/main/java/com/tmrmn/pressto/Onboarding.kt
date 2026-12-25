@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.tmrmn.pressto

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch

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
        Shapes(presses,Modifier.weight(1f))
    }
}

// A slowly turning shape for each of the two presses, in the confetti's colours: its number, then a tick as the press fills it.
// As large as the room left allows.
@Composable
private fun Shapes(presses:Int, modifier:Modifier) = BoxWithConstraints(modifier.fillMaxWidth().clearAndSetSemantics {},Alignment.Center) {
    val size = min(260.dp,min(maxWidth/1.55f,maxHeight/1.9f))
    val angle by rememberInfiniteTransition().animateFloat(0f,360f,infiniteRepeatable(tween(24_000,easing=LinearEasing)))
    val ground = MaterialTheme.colorScheme.surfaceContainer
    val dark = isSystemInDarkTheme()

    Box(Modifier.size(size*1.55f,size*1.9f)) {
        listOf(MaterialShapes.Cookie12Sided to Alignment.TopStart,MaterialShapes.Cookie6Sided to Alignment.BottomEnd).forEachIndexed { i,(polygon,corner) ->
            val shape = polygon.toShape()
            val colour = palette[i]
            val full by animateFloatAsState(if(i<presses) 1f else 0f,spring(Spring.DampingRatioMediumBouncy,Spring.StiffnessMediumLow))
            Box(Modifier.size(size).align(corner),Alignment.Center) {
                Box(Modifier.fillMaxSize().graphicsLayer { rotationZ=angle }.background(lerp(ground,colour,.3f),shape))
                Text("${i+1}",color=if(dark) lerp(colour,Color.White,.5f) else colour,fontSize=with(LocalDensity.current) { (size*.4f).toSp() },fontFamily=FontFamily.Default,fontWeight=FontWeight.ExtraBold)
                Box(Modifier.fillMaxSize().graphicsLayer { scaleX=full; scaleY=full; rotationZ=angle }.background(colour,shape))
                Icon(painterResource(R.drawable.ic_check),null,Modifier.size(size*.45f).graphicsLayer { scaleX=full; scaleY=full },Color.White)
            }
        }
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
