package com.tmrmn.pressto

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.view.Display
import android.view.Gravity
import android.view.RoundedRectBlurRegion
import android.view.SurfaceView
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.core.animation.doOnEnd
import androidx.core.graphics.withTranslation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// Side Note's switch and its height: the middle's distance from the top of the upright screen, in % (its page has both).
fun Context.sideNote() = prefs.getBoolean("sideNote",true)
// By default halfway, near a Pixel 11 Pro's volume buttons (47); Android doesn't tell where they are.
fun Context.sideNoteAt() = prefs.getInt("sideNoteAt",50)
val sideNoteRange = 10..90
// Which side of the upright phone it is on; Android doesn't tell that of the buttons either. Flipped, its text reads the other way.
fun Context.sideNoteLeft() = prefs.getBoolean("sideNoteLeft",false)
fun Context.sideNoteFlip() = prefs.getBoolean("sideNoteFlip",false)
// Its corners' radius in dp, and how long it stays in ms.
fun Context.sideNoteRadius() = prefs.getInt("sideNoteRadius",18)
fun Context.sideNoteTime() = prefs.getInt("sideNoteTime",2000)
// Its look: a pill as the volume panel of the Android the phone runs (panel()), or a bulge out of the bezel. Pref "sideNoteStyle" keeps the name (pick()).
enum class Style(val title:Int) { Android(R.string.android), Bezel(R.string.bezel) }
fun Context.style() = pick("sideNoteStyle",Style.entries,Style.Android)

// What Side Note shows: an action's name, or a song with its artist. playing: ▶ or ⏸, null for none; icon: the action's symbol, 0 for none;
// position in ms, read as it is drawn.
class Line(val title:String, val artist:String?=null, val playing:Boolean?=null, val cover:Bitmap?=null, val length:Long=0, val icon:Int=0, val position:()->Long={ 0 }) {
    val text = listOfNotNull(title,artist).joinToString(" · ")
    val song = artist!=null || cover!=null || length>0
}

// Side Note, the action's name or the song after a double tap: it bulges out of the screen's edge beside the volume buttons, by default black as the bezel, with
// corners that flow into it, stays a moment and slips back; or, as Android's volume panel, a pill floating beside the edge with a round
// button before its text. Takes no touches. Sizes in dp, times in ms.
class SideNote(c:Context): View(c) {
    companion object {
        const val depth=36f     // how far it comes out
        const val deeper=46f    // as depth, for a song
        const val pad=10f       // between the curve at its ends and what it shows
        const val clear=5f      // how close to its outer edge that gets
        const val font=15f      // the text, in sp
        const val small=12f     // the artist
        const val out=350L
        const val back=200L
        const val blend=100L    // fading its text out or in
        const val grow=150L     // to another length, between the two
        const val tick=250L     // between looks at the time
        const val longest=260f  // the text, cut off beyond
        const val picture=34f   // the cover
        const val corner=6f     // its corners
        const val symbol=12f    // play or pause
        const val blank=50      // the tile in its place, in the text's colour
        const val shade=110     // over the cover, under play or pause
        const val gap=8f        // between these and the text
        const val thin=2.5f     // the progress, under the text
        const val under=6.5f    // its middle, from the note's edge
        const val lift=4f       // the text, moved up for it
        const val least=60f     // its shortest, however short the text
        const val dim=30        // the progress's rest, in % of the text's opacity
        // Android's style, all but float growing with a large font as a song's depth does (tall):
        val float=if(Build.VERSION.SDK_INT>=37) 8f else 12f // off the screen's edge, and its ends
        const val across=60f    // the pill; its ends are round
        const val button=40f    // across, before the text
        const val inset=10f     // from the pill's end to it
        const val space=12f     // between it and the text
        const val after=22f     // from the text to the pill's end
        const val icon=24f      // the action's symbol on it
        const val glyph=14f     // play or pause on it
        // The progress, as Material 3's wavy progress indicator.
        const val track=4f      // its line, and the dot at its end
        const val split=4f      // between the played part and the rest
        const val swing=3f      // how far its wave goes up and down while the song plays
        const val wave=40f      // the length of one
        const val lap=1000L     // how long that takes to pass
        const val ebb=500f      // the wave rising, or flattening once paused
        val waves=.1f..<.95f    // it is flat at the song's beginning and end
        const val floor=10.5f   // its middle, from the pill's inner edge
        const val raise=5f      // the text, moved up for it
        const val blur=6f       // the shadow, as the pill floats
        const val shadow=60     // its opacity, of 255
        const val frost=23f     // how blurred the screen is behind it, from Android 17

        // How far it reaches into the screen once out, at a font scale.
        fun reach(pill:Boolean, font:Float) = if(pill) float+across*maxOf(1f,font) else deeper*maxOf(1f,font)
    }
    private val wm=c.getSystemService(WindowManager::class.java)
    private val display=c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    // Not density: bitmaps and canvases have their own, which would win in their extensions.
    private val scale=resources.displayMetrics.density
    private val face=Typeface.create("variable-title-small",Typeface.NORMAL)
    private val bold=Typeface.create(face,600,false)
    // As scale, for what grows with a large font: a song's depth, its cover, and play or pause.
    private val tall get()=scale*maxOf(1f,resources.configuration.fontScale)
    private val radius get()=context.sideNoteRadius()*scale
    private val ground=Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink=TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { typeface=face }
    private val shine=Paint(Paint.ANTI_ALIAS_FLAG)
    private val bar=Paint(Paint.ANTI_ALIAS_FLAG).apply { style=Paint.Style.STROKE; strokeCap=Paint.Cap.ROUND; strokeJoin=Paint.Join.ROUND }
    // How high Android's wave is, 0 flat to 1, and when it was last drawn.
    private var swell=1f
    private var seen=0L
    // Android's button and its symbol, and the progress's rest (rail).
    private val accent=Paint(Paint.ANTI_ALIAS_FLAG)
    private val mark=Paint(Paint.ANTI_ALIAS_FLAG)
    private var rail=0
    // Android's style, set as it opens.
    private var pill=false
    // Blurs the screen behind the pill (Context.blurs), and the window's view: with it below the note, else just the note.
    private var glass:SurfaceView?=null
    private var host:View=this
    private val path=Path()
    // The edge it is on, as Android's screen is turned: 0 right, 1 top, 2 left, 3 bottom.
    private var edge=0
    // What it shows, and what it turns into once that has faded out; the same while nothing changes.
    private var content=Content(Line(""))
    private var next=content
    private var alpha=1f
    // Its length along the edge, and how far it comes out.
    private var size=0f
    private var deep=0f
    // 0 in the bezel, 1 fully out; a little more as it overshoots.
    private var shown=0f
    private var animator:ValueAnimator?=null
    private var fading:ValueAnimator?=null
    private var sizing:ValueAnimator?=null
    private var leaving=false
    // While set, it turns into this instead of leaving: its pages keep it out.
    var rest:(()->Line)?=null
        set(new) {
            field=new
            removeCallbacks(leave)
            if(parent!=null) post(leave)
        }
    private val leave:Runnable=Runnable { rest?.let { return@Runnable show(it()) }; leaving=true; animator=animate(animator,shown,0f,back,AccelerateInterpolator(),{ shown=it }) { hide() } }

    // Pops out with it, or turns into it if already out: the old text fades out, the note grows or shrinks, the new one fades in.
    fun show(l:Line) {
        if(parent==null) open()
        else if(leaving) {
            leaving=false
            animator=animate(animator,shown,1f,out,OvershootInterpolator(),{ shown=it })
        }
        val new=Content(l)
        when {
            // Nothing to see yet.
            shown==0f -> { content=new; next=new; size=new.length; deep=new.depth }
            // Only its pictures or time changed; it may have begun to fade out for another.
            new.line.text==content.line.text -> {
                if(next!==content) fade(1f)
                content=new
                next=new
                resize()
            }
            // Already fading out for it.
            new.line.text==next.line.text -> next=new
            else -> {
                next=new
                // Its end would fade the old text back in.
                drop(sizing)
                fade(0f) { content=next; resize() }
            }
        }
        if(pill) context.panel(blur=glass!=null && context.blurs()).let { ground.color=it.ground; ink.color=it.ink; accent.color=it.accent; mark.color=it.mark; rail=it.track }
        else {
            val (back,front)=context.colours()
            ground.color=back
            ink.color=front
            rail=front
        }
        // Its pages may have moved, turned or coloured it.
        invalidate()
        removeCallbacks(leave)
        postDelayed(leave,context.sideNoteTime().toLong())
    }

    private fun resize() {
        val long=size
        val far=deep
        sizing=animate(sizing,0f,1f,grow,DecelerateInterpolator(),{ size=long+(content.length-long)*it; deep=far+(content.depth-far)*it }) { fade(1f) }
    }
    private fun fade(to:Float, end:()->Unit={}) { fading=animate(fading,alpha,to,(blend*abs(to-alpha)).toLong(),LinearInterpolator(),{ alpha=it },end) }

    // How it shows once onboarding is over (Arrival): slowly, speeding up; end as it lands.
    fun arrive(l:Line, end:()->Unit) {
        hide()
        show(l)
        animator=animate(animator,0f,1f,unscaled(Arrival.arrival),AccelerateInterpolator(),{ shown=it },end)
        removeCallbacks(leave)
        postDelayed(leave,Arrival.reveal+context.sideNoteTime())
    }

    // The edge with the buttons turns with the phone; Android counts its rotations the same way.
    fun side() = (display.rotation+if(context.sideNoteLeft()) 2 else 0)%4

    // Where it begins and ends along its edge, from the screen's top or left.
    fun ends() = maxOf(width,height).let { val from=start(); if(edge>1) it-from-size to it-from else from to from+size }

    // Where it begins as it is drawn: from the phone's top on its right side, from its bottom on the left.
    private fun start():Float {
        val whole=maxOf(width,height).toFloat()
        val at=context.sideNoteAt().let { if(context.sideNoteLeft()) 100-it else it }
        // Android's keeps off the screen's ends as off its edge, where it fits.
        val off=if(pill) min(float*scale,maxOf(0f,(whole-size)/2)) else 0f
        return (whole*at/100-size/2).coerceIn(off,maxOf(off,whole-size-off))
    }

    // The window takes the whole edge, so the note can grow and move without it; deep enough for its overshoot and shadow.
    private fun open() {
        edge=side()
        pill=context.style()==Style.Android
        swell=1f
        glass=if(pill && context.blurs()) SurfaceView(context).apply { holder.setFormat(PixelFormat.TRANSLUCENT) } else null
        host=glass?.let { FrameLayout(context).apply { addView(it); addView(this@SideNote,LP.MATCH_PARENT,LP.MATCH_PARENT) } } ?: this
        // See-through, its own shadow would show in it.
        if(pill && glass==null) ground.setShadowLayer(blur*scale,0f,0f,Color.argb(shadow,0,0,0)) else ground.clearShadowLayer()
        val thick=((reach(pill,resources.configuration.fontScale)+if(pill) blur else 0f)*1.3f*scale).toInt()
        val upright=edge%2==0
        wm.addView(host,LP(if(upright) thick else LP.MATCH_PARENT,if(upright) LP.MATCH_PARENT else thick,LP.TYPE_ACCESSIBILITY_OVERLAY,
            LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT).apply {
            gravity=listOf(Gravity.RIGHT,Gravity.TOP,Gravity.LEFT,Gravity.BOTTOM)[edge]
            setFitInsetsTypes(0)
            layoutInDisplayCutoutMode=LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        })
        glass?.let { host.viewTreeObserver.addOnPreDrawListener(Frost(it)) }
        animator=animate(null,0f,1f,out,OvershootInterpolator(),{ shown=it })
    }

    // Keeps the blur where the pill is drawn; only on a change, as setting it asks for another frame.
    @RequiresApi(37)
    private inner class Frost(val glass:SurfaceView):ViewTreeObserver.OnPreDrawListener {
        private var last=RectF()
        override fun onPreDraw():Boolean {
            val now=RectF(0f,low-deep,size,low).also { place().mapRect(it) }
            if(now==last) return true

            last=now
            glass.setBlurRegions(listOf(RoundedRectBlurRegion(now,FloatArray(8) { deep/2 },1f,frost*scale)))
            return true
        }
    }

    // A line as it is drawn: its text cut to fit, and the note's length for it.
    private inner class Content(val line:Line) {
        val title=cut(line.title,false)
        val artist=cut(line.artist.orEmpty(),true)
        // Of the longest, with the progress.
        val wide=maxOf(measure(title,false),measure(artist,true),if(line.length>0) least*scale else 0f)
        val depth=when { pill -> across*tall; line.song -> deeper*tall; else -> SideNote.depth*scale }
        // Bezel's play or pause sits on a song's cover, else before the action's name.
        val apart=!pill && line.playing!=null && !line.song
        // Android's button shows the cover, play or pause, or else the action's symbol, a song's a note.
        val sign=if(line.playing!=null || line.cover!=null) 0 else if(line.song) R.drawable.ic_music_note else line.icon
        val round=pill && (line.song || line.playing!=null || sign!=0)
        val drawn=if(pill && sign!=0) context.getDrawable(sign) else null
        private val inner=wide+if(pill) (if(round) (button+space)*tall else 0f)
            else (if(line.song) picture*tall+gap*scale else 0f)+(if(apart) symbol*tall+gap*scale else 0f)
        private val bend=Bend(radius,depth)
        // Android's from its end to the button or the text; Bezel's long enough for its curves, however short the text.
        private val head=(if(round) inset else after)*tall
        val length=if(pill) head+inner+after*tall else maxOf(inner+2*(bend.at(clear*scale)+pad*scale),4*bend.reach)
        val start=if(pill) head else (length-inner)/2

        // The pen for the title or, below it, the artist.
        fun pen(second:Boolean) = ink.apply {
            textSize=(if(second) small else font)*scale*resources.configuration.fontScale
            typeface=if(line.song && !second) bold else face
        }
        private fun measure(s:String, second:Boolean) = pen(second).measureText(s)
        private fun cut(s:String, second:Boolean) = TextUtils.ellipsize(s,pen(second),longest*scale,TextUtils.TruncateAt.END).toString()
    }

    // Leaves early, unless its pages keep it out.
    fun dodge() {
        if(parent==null || leaving || rest!=null) return

        removeCallbacks(leave)
        leave.run()
    }

    fun hide() {
        leaving=false
        removeCallbacks(leave)
        listOf(animator,fading,sizing).forEach(::drop)
        shown=0f
        alpha=1f
        if(parent==null) return

        wm.removeViewImmediate(host)
        (host as? FrameLayout)?.removeAllViews()
    }

    // Stops it without its end.
    private fun drop(a:ValueAnimator?) { a?.run { removeAllListeners(); cancel() } }

    // Takes the place of old.
    private fun animate(old:ValueAnimator?, from:Float, to:Float, ms:Long, curve:TimeInterpolator, step:(Float)->Unit, end:()->Unit={}):ValueAnimator {
        drop(old)
        return ValueAnimator.ofFloat(from,to).apply {
            duration=ms
            interpolator=curve
            addUpdateListener { step(it.animatedValue as Float); invalidate() }
            doOnEnd { end() }
            start()
        }
    }

    private val turn get()=listOf(90f,0f,-90f,180f)[edge]

    // From a bezel at the top, with the note beginning at 0, to its edge.
    private fun place() = Matrix().apply {
        setTranslate(if(edge==0 || edge==3) width.toFloat() else 0f,if(edge>1) height.toFloat() else 0f)
        preRotate(turn)
        preTranslate(start(),0f)
    }

    // Its inner edge. Android's floats in from beyond the screen's edge, its shadow too.
    private val low get()=if(pill) (float*scale+deep+blur*scale)*shown-blur*scale else deep*shown.coerceAtLeast(0f)

    // Drawn as if the bezel were at the top; Bezel's widens as it comes out.
    override fun onDraw(canvas:Canvas) {
        canvas.concat(place())
        path.rewind()
        if(pill) path.addRoundRect(0f,low-deep,size,low,deep/2,deep/2,Path.Direction.CW) else path.bulge(size,size*min(1f,.5f+.5f*shown),low,radius)
        canvas.drawPath(path,ground)

        canvas.clipPath(path)
        val middle=low-deep/2
        // Lying, the text is always upright; along a side it can be flipped.
        val over=edge==3 || edge%2==0 && context.sideNoteFlip()
        if(over) canvas.rotate(180f,size/2,middle)
        canvas.translate((size-content.length)/2+content.start,middle)
        canvas.draw(content,-turn-if(over) 180f else 0f)
    }

    // One after the other from 0, centred on the line; upright: the turn that makes the cover upright as the phone is held.
    private fun Canvas.draw(c:Content, upright:Float) {
        val line=c.line
        var x=0f
        ink.alpha=(255*alpha).toInt()
        shine.color=Color.argb(ink.alpha,255,255,255)
        if(c.round) {
            val half=button*tall/2
            withTranslation(x+half,0f) { rotate(upright); button(c,half) }
            x+=(button+space)*tall
        }
        if(line.song && !pill) {
            val half=picture*tall/2
            withTranslation(x+half,0f) { rotate(upright); cover(line.cover,half,line.playing!=null,corner*tall) }
            // White, whatever the text's colour, as the cover is darkened for it.
            line.playing?.let { withTranslation(x+half,0f) { symbol(it,symbol*tall/2,if(line.cover!=null) shine else ink) } }
            x+=picture*tall+gap*scale
        }
        if(c.apart) {
            val half=symbol*tall/2
            withTranslation(x+half,0f) { symbol(line.playing!!,half,ink) }
            x+=symbol*tall+gap*scale
        }
        var y=-(height(c,false)+if(c.artist.isEmpty()) 0f else height(c,true))/2-if(line.length>0) (if(pill) raise else lift)*tall else 0f
        listOf(c.title,c.artist).forEachIndexed { i,text ->
            if(text.isEmpty()) return@forEachIndexed

            val pen=c.pen(i==1)
            if(i==1) pen.alpha=ink.alpha*3/4
            drawText(text,x,y-pen.ascent(),pen)
            y+=height(c,i==1)
        }
        if(line.length>0) progress(c,x)
        ink.alpha=(255*alpha).toInt()
    }
    private fun height(c:Content, second:Boolean) = c.pen(second).run { descent()-ascent() }

    // How far the song is, under its text from x: a line in the rail's colour (Bezel's dimmed), the text's or Android's accent up to there.
    // Android's is a wave while the song plays, apart from the rest, which ends in a dot.
    private fun Canvas.progress(c:Content, x:Float) {
        val line=c.line
        val y=c.depth/2-(if(pill) floor else under)*tall
        val half=(if(pill) track else thin)*tall/2
        val from=x+half
        val to=x+c.wide-half
        val opaque=(255*alpha).toInt()
        val share=line.position().coerceIn(0,line.length).toFloat()/line.length
        val end=from+(to-from)*share
        val rest=if(pill) end+2*half+split*tall else end
        bar.strokeWidth=2*half
        bar.color=rail
        bar.alpha=if(pill) opaque else opaque*dim/100
        if(rest<to) drawLine(rest,y,to,y,bar)
        bar.color=if(pill) accent.color else ink.color
        bar.alpha=opaque
        if(pill) drawPoint(to,y,bar)
        val moves=pill && ripple(line.playing==true && share in waves)
        if(moves) drawPath(wave(from,end,y),bar) else drawLine(from,y,end,y,bar)
        if(moves && ValueAnimator.areAnimatorsEnabled()) invalidate() else postInvalidateDelayed(tick)
    }

    // Lets the wave rise or flatten a bit further; whether there is one.
    private fun ripple(playing:Boolean):Boolean {
        val now=SystemClock.uptimeMillis()
        // It is drawn more rarely while flat.
        val by=min(now-seen,32L)/ebb
        seen=now
        swell=if(playing) min(1f,swell+by) else maxOf(0f,swell-by)
        return swell>0
    }

    private fun wave(from:Float, end:Float, y:Float) = Path().apply {
        val phase=(SystemClock.uptimeMillis()%lap).toFloat()/lap
        fun high(x:Float) = y+swing*tall*swell*sin(2*PI.toFloat()*((x-from)/(wave*tall)+phase))
        moveTo(from,high(from))
        var x=from
        while(x<end) {
            x=min(x+tall,end)
            lineTo(x,high(x))
        }
    }

    // Android's button, centred on 0: the cover, darkened under play or pause, or the accent with play, pause or the symbol.
    private fun Canvas.button(c:Content, half:Float) {
        val line=c.line
        accent.alpha=ink.alpha
        mark.alpha=ink.alpha
        if(line.cover!=null) cover(line.cover,half,line.playing!=null,half) else drawCircle(0f,0f,half,accent)
        line.playing?.let { symbol(it,glyph*tall/2,if(line.cover!=null) shine else mark) }
        c.drawn?.run {
            val side=(icon*tall/2).toInt()
            setBounds(-side,-side,side,side)
            setTint(mark.color)
            draw(this@button)
        }
    }

    // A song without one gets a plain tile; round: its corners.
    private fun Canvas.cover(b:Bitmap?, half:Float, dark:Boolean, round:Float) {
        clipPath(Path().apply { addRoundRect(-half,-half,half,half,round,round,Path.Direction.CW) })
        if(b==null) return drawColor(ink.color and 0xFFFFFF or ((blank*alpha).toInt() shl 24))

        // Its middle square: some covers are wide.
        val side=min(b.width,b.height)
        val left=(b.width-side)/2
        val top=(b.height-side)/2
        drawBitmap(b,Rect(left,top,left+side,top+side),RectF(-half,-half,half,half),ink)
        if(dark) drawColor(Color.argb((shade*alpha).toInt(),0,0,0))
    }

    private fun Canvas.symbol(playing:Boolean, half:Float, pen:Paint) {
        if(playing) drawPath(Path().apply { moveTo(-half*.7f,-half); lineTo(half,0f); lineTo(-half*.7f,half); close() },pen)
        else for(x in listOf(-half*.8f,half*.2f)) drawRect(x,-half,x+half*.6f,half,pen)
    }
}

// One end of the bulge: an arc that leaves the bezel and one that turns into the outer edge, both of this radius. With room they
// are quarter circles with a straight line between; else each turns only as far as fits, and they meet on a slant.
private class Bend(val radius:Float, val deep:Float) {
    val turn=acos((1-deep/(2*maxOf(radius,.01f))).coerceAtLeast(0f))
    // How far along the bezel each arc goes.
    val reach=radius*sin(turn)
    // Where the outer arc is, from the bulge's end, this far from the outer edge.
    fun at(off:Float) = 2*reach-sqrt(radius*radius-(radius-min(off,radius*(1-cos(turn)))).pow(2))
}

// A bulge deep into the screen from a bezel at the top, wide of full across and centred, with corners of radius (Bend).
fun Path.bulge(full:Float, wide:Float, deep:Float, radius:Float) {
    val bend=Bend(radius,deep)
    val turn=Math.toDegrees(bend.turn.toDouble()).toFloat()
    val r=radius
    val across=maxOf(wide,4*bend.reach)
    val start=(full-across)/2
    val end=start+across
    fun arc(x:Float, y:Float, from:Float, by:Float) = arcTo(x-r,y-r,x+r,y+r,from,by,false)

    moveTo(start,0f)
    arc(start,r,270f,turn)
    arc(start+2*bend.reach,deep-r,90+turn,-turn)
    arc(end-2*bend.reach,deep-r,90f,-turn)
    arc(end,r,270-turn,turn)
    close()
}
