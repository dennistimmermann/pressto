package com.tmrmn.skippy

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// The arrival, from Kinn, is how Side Note shows the first time: as onboarding ends, else over the page that follows once
// Accessibility is on (App); five taps on About's Version play it again. Side Note accelerates in while the vibration builds
// up; as it lands the confetti flies, then, after drop in silence, a deep thock. The page jumps out of the way meanwhile and
// drops back with the thock. Times in ms, real ones whatever Android's animator scale.
object Arrival {
    const val pause=150L            // a press knocking on the page; the arrival follows the second
    const val fade=1000L            // the button fading out
    const val arrival=1600L         // Side Note's slide-in, the build-up
    const val drop=80L              // the silence between it and the reveal, the confetti already flying
    const val reveal=arrival+drop
    const val settle=400L           // Settings sliding in after Skip, before it
    const val stay=1000L            // onboarding's last page stays this long after the reveal
    const val burst=500L            // the confetti shooting out
    const val confetti=burst+2100L  // then drifting down
    private const val height=48     // how far the page lifts, dp
    private const val nudge=.06f    // how far of that a press knocks it, about 3 dp
    private const val step=40L      // one level of the build-up without an envelope
    private const val peak=.35f     // the build-up's strength at its end; low, so the reveal stands out
    private const val rumble=60f    // the sweep's start, Hz (the Pixel 11 Pro's motor: 131 by itself, 50 to 165 possible)

    // Side Note's edge (SideNote.edge).
    private var edge=0
    private var lifted by mutableFloatStateOf(0f)
    // Where Side Note begins and ends along its edge while the confetti flies, in px.
    var ends by mutableStateOf<Pair<Float,Float>?>(null)

    // Whether it is still to come. Interrupted, it plays again.
    fun due(c:Context) = ButtonService.live!=null && Setup.done(c) && !c.local.getBoolean("arrived",false)

    // Returns stay after the reveal, or at once when the arrival is skipped.
    suspend fun play(c:Context) {
        edge=ButtonService.live?.arrive() ?: return
        try { frames(reveal+stay) { lifted=lift(it) } } finally { lifted=0f }
        c.local.edit().putBoolean("arrived",true).apply()
    }

    // A press of a volume button knocks on the page from its side.
    suspend fun knock(c:Context) {
        edge=ButtonService.live?.edge ?: return
        c.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        try { frames(pause) { lifted=nudge*sin(PI.toFloat()*min(it/pause,1f)) } } finally { lifted=0f }
    }

    // Moves the page away from Side Note's edge.
    fun GraphicsLayerScope.makeRoom() {
        val d=lifted*height.dp.toPx()
        when(edge) { 0 -> translationX=-d; 1 -> translationY=d; 2 -> translationX=d; else -> translationY=-d }
    }

    // The page's lift ms after the start: up to 1, decelerating, as Side Note slides in, held, then swinging back to 0.
    private fun lift(ms:Float):Float {
        val left=(1-ms/arrival).coerceAtLeast(0f)
        val s=(ms-reveal)/1000
        return if(s<0) 1-left*left*left else exp(-7*s)*cos(9*s)
    }

    // The build-up: where the motor's frequency can be set (Android 16), a sweep from a low rumble to the motor's own frequency,
    // which makes it stronger by itself (12 times on the Pixel 11 Pro), so the strength set stays about the same. Else at the
    // motor's own frequency, growing up to peak; nothing without control over the strength.
    fun build(c:Context) {
        val vibrator=c.getSystemService(Vibrator::class.java)
        if(Build.VERSION.SDK_INT>=36 && vibrator.areEnvelopeEffectsSupported()) {
            val own=vibrator.resonantFrequency
            val low=max(rumble,vibrator.frequencyProfile?.minFrequencyHz ?: rumble)
            c.vibrate(VibrationEffect.WaveformEnvelopeBuilder().addControlPoint(.4f,low,20)
                .addControlPoint(peak,own,arrival-20).addControlPoint(0f,own,20).build())
        } else if(vibrator.hasAmplitudeControl()) {
            // Two levels short: the Pixel 8's motor took about 80 ms to wind down, which swallowed the drop.
            val count=(arrival/step).toInt()-2
            fun strength(t:Float) = .1f+.9f*t*t
            c.vibrate(VibrationEffect.createWaveform(LongArray(count) { step },IntArray(count) { (255*peak*strength(it.toFloat()/count)).roundToInt() },-1))
        }
    }

    // The reveal: a click with a deep thud under it, or a heavy click where the motor has no thud.
    fun thock(c:Context) {
        val hits=intArrayOf(VibrationEffect.Composition.PRIMITIVE_CLICK,VibrationEffect.Composition.PRIMITIVE_THUD)
        c.vibrate(if(c.getSystemService(Vibrator::class.java).areAllPrimitivesSupported(*hits)) VibrationEffect.startComposition().apply { hits.forEach { addPrimitive(it) } }.compose()
            else VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
    }
}

// Calls frame with the ms passed, up to ms, in real time: Compose's own animations follow Android's animator scale.
suspend fun frames(ms:Long, frame:(Float)->Unit) {
    val start=withFrameNanos { it }
    do {
        val passed=withFrameNanos { (it-start)/1e6f }
        frame(passed)
    } while(passed<ms)
}

// A duration Android's animator scale stretches back to ms; only while animations are on (the scale isn't 0).
fun unscaled(ms:Long) = (ms/ValueAnimator.getDurationScale()).toLong()

// Kinn's streamers, the same ones every time: how far each flies from its end of Side Note (x along the edge, y away from it),
// its spin in degrees, its size in dp and its colour.
// Noted (Graphics.kt) draws them too.
class Streamer(val first:Boolean, val x:Float, val y:Float, val spin:Float, val w:Float, val h:Float, val colour:Color)
private val colours = listOf(0xFFF5532E,0xFF415F91,0xFFE8B400,0xFF8E4A63,0xFFFFFFFF).map { Color(it) }
val streamers = Random(7).let { r -> List(40) { i ->
    fun f(a:Float, b:Float) = a+(b-a)*r.nextFloat()
    Streamer(i%2==0,f(30f,200f),f(120f,320f),f(180f,900f),f(6f,9f),f(12f,18f),colours[i%colours.size])
} }

// Over every page, so it flies on as Settings follows: rounded streamers shoot out of Side Note's two ends, apart and into the
// screen, then drift down and fade.
@Composable
fun Confetti() {
    val (from,to) = Arrival.ends ?: return
    var ms by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { try { frames(Arrival.confetti) { ms=it } } finally { Arrival.ends=null } }

    val edge = ButtonService.live?.edge ?: return
    Canvas(Modifier.fillMaxSize()) {
        val rise = min(ms/Arrival.burst,1f).let { 1-(1-it)*(1-it)*(1-it) }
        val fall = ((ms-Arrival.burst)/(Arrival.confetti-Arrival.burst)).coerceIn(0f,1f)
        for(s in streamers) {
            val out = s.x*(.8f*rise+.2f*fall)
            val wobble = 10*sin(fall*12+s.spin)*fall
            // Along the edge and away from it, then turned to the edge; the drop is always down the screen.
            val a = (if(s.first) from-out.dp.toPx() else to+out.dp.toPx())+wobble.dp.toPx()
            val d = s.y.dp.toPx()*rise
            val (x,y) = when(edge) { 0 -> size.width-d to a; 1 -> a to d; 2 -> d to a; else -> a to size.height-d }
            val middle = Offset(x,y+160.dp.toPx()*fall*fall)
            val shape = Size(s.w.dp.toPx(),s.h.dp.toPx())
            rotate(s.spin*ms/Arrival.confetti,middle) {
                drawRoundRect(s.colour,middle-Offset(shape.width/2,shape.height/2),shape,CornerRadius(shape.width/2),alpha=1-fall*fall*fall)
            }
        }
    }
}
