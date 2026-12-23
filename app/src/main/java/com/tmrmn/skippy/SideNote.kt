package com.tmrmn.skippy

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateUtils
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.core.animation.doOnEnd
import androidx.core.graphics.withTranslation
import kotlin.math.min

// Side Note's switch and its height: the middle's distance from the top of the upright screen, in % (its page has both).
fun Context.sideNote() = prefs.getBoolean("sideNote",true)
// By default halfway, near a Pixel 11 Pro's volume buttons (47); Android doesn't tell where they are.
fun Context.sideNoteAt() = prefs.getInt("sideNoteAt",50)
val sideNoteRange = 10..90
// Which side of the upright phone it is on; Android doesn't tell that of the buttons either. Flipped, its text reads the other way.
fun Context.sideNoteLeft() = prefs.getBoolean("sideNoteLeft",false)
fun Context.sideNoteFlip() = prefs.getBoolean("sideNoteFlip",false)

// What Side Note shows: an action's name, or a song. playing: the ▶ or ⏸ before it, null for none; position in ms, read as it is drawn.
class Line(val text:String, val playing:Boolean?=null, val cover:Bitmap?=null, val length:Long=0, val position:()->Long={ 0 })

// Side Note, the action's name or the song after a double tap: it bulges out of the screen's edge beside the volume buttons, black as the bezel and with
// corners that flow into it, stays a moment and slips back. Takes no touches. Sizes in dp, times in ms.
class SideNote(c:Context): View(c) {
    private companion object {
        const val depth=36f     // how far it comes out
        const val flare=14f     // the corners flowing into the bezel
        const val round=20f     // its own corners
        const val pad=8f        // beside the text, between the corners
        const val size=15f      // the text, in sp
        const val out=350L
        const val stay=1100L    // from the start of coming out to going back
        const val back=200L
        const val read=2500L    // as stay, for a song and until it comes
        const val turn=250L     // from the action's name to the song
        const val tick=250L     // between looks at the time
        const val longest=260f  // the text, cut off beyond
        const val picture=26f   // the cover
        const val corner=5f     // its corners
        const val symbol=12f    // play or pause
        const val gap=8f        // between these, the text and the time
    }
    private val wm=c.getSystemService(WindowManager::class.java)
    private val display=c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    // Not density: bitmaps and canvases have their own, which would win in their extensions.
    private val scale=resources.displayMetrics.density
    private val black=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.BLACK }
    private val white=TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color=Color.WHITE; fontFeatureSettings="tnum"; typeface=Typeface.create("variable-title-small",Typeface.NORMAL) }
    private val path=Path()
    private var line=Line("")
    private var text=""
    // The edge it is on, as Android's screen is turned: 0 right, 1 top, 2 left, 3 bottom.
    private var edge=0
    // Its length along the edge, and what it had before a swap.
    private var length=0f
    private var old=0f
    // 0 in the bezel, 1 fully out; a little more as it overshoots.
    private var shown=0f
    // From 0 to 1 while the song takes the action's place.
    private var swapped=1f
    private var fades=false
    private var animator:ValueAnimator?=null
    private var swapping:ValueAnimator?=null
    private var leaving=false
    private val leave=Runnable { leaving=true; animator=animate(shown,0f,back,AccelerateInterpolator(),{ shown=it }) { hide() } }

    // The window takes the whole edge, so the note can grow and move without it.
    fun show(l:Line, long:Boolean=false) {
        hide()
        // The edge with the buttons turns with the phone; Android counts its rotations the same way.
        edge=(display.rotation+if(context.sideNoteLeft()) 2 else 0)%4
        set(l)
        old=length
        val thick=(depth*1.3f*scale).toInt()
        val upright=edge%2==0
        wm.addView(this,LP(if(upright) thick else LP.MATCH_PARENT,if(upright) LP.MATCH_PARENT else thick,LP.TYPE_ACCESSIBILITY_OVERLAY,
            LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT).apply {
            gravity=listOf(Gravity.RIGHT,Gravity.TOP,Gravity.LEFT,Gravity.BOTTOM)[edge]
            setFitInsetsTypes(0)
            layoutInDisplayCutoutMode=LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        })
        animator=animate(0f,1f,out,OvershootInterpolator(),{ shown=it })
        linger(if(long) read else stay)
    }

    // Shows a song in the action's place, or pops out with it if the note is gone.
    fun swap(l:Line) {
        if(parent==null || leaving) return show(l,true)
        val before=text
        old=long()
        set(l)
        // Only its cover came later: the text stays.
        fades=text!=before
        swapping?.cancel()
        swapping=animate(0f,1f,turn,DecelerateInterpolator(),{ swapped=it })
        linger(read)
    }

    // While its page sets it: moves or turns it and keeps it, instead of popping it out anew.
    fun move(l:Line) {
        if(parent==null || leaving) return show(l)
        invalidate()
        linger(stay)
    }

    private fun linger(ms:Long) {
        removeCallbacks(leave)
        postDelayed(leave,ms)
    }

    private fun long() = old+(length-old)*swapped

    private fun set(l:Line) {
        line=l
        white.textSize=size*scale*resources.configuration.fontScale
        text=TextUtils.ellipsize(l.text,white,longest*scale,TextUtils.TruncateAt.END).toString()
        // As wide as the time gets, so it stays put.
        val time=if(l.length>0) white.measureText(time(l.length))+gap*scale else 0f
        length=2*(flare+round+pad)*scale+(if(l.cover!=null) (picture+gap)*scale else 0f)+(if(l.playing!=null) (symbol+gap)*scale else 0f)+white.measureText(text)+time
    }
    private fun time(at:Long) = "${clock(at)} / ${clock(line.length)}"
    private fun clock(ms:Long) = DateUtils.formatElapsedTime(ms/1000).removePrefix("0")

    fun hide() {
        leaving=false
        removeCallbacks(leave)
        listOf(animator,swapping).forEach { it?.run { removeAllListeners(); cancel() } }
        shown=0f
        swapped=1f
        if(parent!=null) wm.removeViewImmediate(this)
    }

    private fun animate(from:Float, to:Float, ms:Long, curve:TimeInterpolator, step:(Float)->Unit, end:()->Unit={}) = ValueAnimator.ofFloat(from,to).apply {
        duration=ms
        interpolator=curve
        addUpdateListener { step(it.animatedValue as Float); invalidate() }
        doOnEnd { end() }
        start()
    }

    // Drawn as if the bezel were at the top, then turned to its edge.
    override fun onDraw(canvas:Canvas) {
        val turn=listOf(90f,0f,-90f,180f)[edge]
        when(edge) {
            0 -> canvas.translate(width.toFloat(),0f)
            2 -> canvas.translate(0f,height.toFloat())
            3 -> canvas.translate(width.toFloat(),height.toFloat())
        }
        canvas.rotate(turn)
        val whole=maxOf(width,height).toFloat()
        val long=long()
        // Drawing starts at the phone's top on its right side, at its bottom on the left.
        val at=context.sideNoteAt().let { if(context.sideNoteLeft()) 100-it else it }
        canvas.translate((whole*at/100-long/2).coerceIn(0f,maxOf(0f,whole-long)),0f)
        val deep=depth*scale*shown.coerceAtLeast(0f)
        // It widens as it comes out.
        path.rewind()
        path.bulge(long,long*min(1f,.5f+.5f*shown),deep,flare*scale,round*scale)
        canvas.drawPath(path,black)

        canvas.clipPath(path)
        val middle=deep-depth*scale/2
        // Lying, the text is always upright; along a side it can be flipped.
        val over=edge==3 || edge%2==0 && context.sideNoteFlip()
        if(over) canvas.rotate(180f,long/2,middle)
        canvas.translate((long-length)/2+(flare+round+pad)*scale,middle)
        canvas.content(-turn-if(over) 180f else 0f)
    }

    // One after the other from 0, centred on the line; upright: the turn that makes the pictures upright as the phone is held.
    private fun Canvas.content(upright:Float) {
        var x=0f
        fun picture(size:Float, draw:Canvas.(Float)->Unit) {
            val half=size*scale/2
            withTranslation(x+half,0f) { rotate(upright); draw(half) }
            x+=(size+gap)*scale
        }
        val base=-(white.ascent()+white.descent())/2
        white.alpha=if(fades) (255*swapped).toInt() else 255
        line.cover?.let { picture(picture) { half -> cover(it,half) } }
        line.playing?.let { picture(symbol) { half -> symbol(it,half) } }
        drawText(text,x,base,white)
        if(line.length<=0) return

        x+=white.measureText(text)+gap*scale
        white.alpha=white.alpha*6/10
        drawText(time(line.position().coerceIn(0,line.length)),x,base,white)
        postInvalidateDelayed(tick)
    }

    private fun Canvas.cover(b:Bitmap, half:Float) {
        clipPath(Path().apply { addRoundRect(-half,-half,half,half,corner*scale,corner*scale,Path.Direction.CW) })
        // Its middle square: some covers are wide.
        val side=min(b.width,b.height)
        val left=(b.width-side)/2
        val top=(b.height-side)/2
        drawBitmap(b,Rect(left,top,left+side,top+side),RectF(-half,-half,half,half),white)
    }

    private fun Canvas.symbol(playing:Boolean, half:Float) {
        if(playing) drawPath(Path().apply { moveTo(-half*.7f,-half); lineTo(half,0f); lineTo(-half*.7f,half); close() },white)
        else for(x in listOf(-half*.8f,half*.2f)) drawRect(x,-half,x+half*.6f,half,white)
    }
}

private const val circle=.5523f // a quarter circle as a cubic curve

// A bulge deep into the screen from a bezel at the top, wide of full across and centred: flare is the radius of the corners that
// flow into the bezel, round that of its own. While shallow both share the depth.
fun Path.bulge(full:Float, wide:Float, deep:Float, flare:Float, round:Float) {
    val share=min(1f,deep/(flare+round))
    val a=flare*share
    val b=round*share
    val start=(full-wide)/2
    val end=full-start
    moveTo(start,0f)
    cubicTo(start+circle*a,0f,start+a,a-circle*a,start+a,a)
    lineTo(start+a,deep-b)
    cubicTo(start+a,deep-b+circle*b,start+a+b-circle*b,deep,start+a+b,deep)
    lineTo(end-a-b,deep)
    cubicTo(end-a-b+circle*b,deep,end-a,deep-b+circle*b,end-a,deep-b)
    lineTo(end-a,a)
    cubicTo(end-a,a-circle*a,end-circle*a,0f,end,0f)
    close()
}
