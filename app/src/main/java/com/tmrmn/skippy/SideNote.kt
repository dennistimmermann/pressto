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
import android.view.Display
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.core.animation.doOnEnd
import kotlin.math.min

// Side Note's switch and its height: the middle's distance from the top of the upright screen, in % (its page has both).
fun Context.sideNote() = prefs.getBoolean("sideNote",true)
// By default halfway, near a Pixel 11 Pro's volume buttons (47); Android doesn't tell where they are.
fun Context.sideNoteAt() = prefs.getInt("sideNoteAt",50)
val sideNoteRange = 10..90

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
        const val longest=260f  // the text, cut off beyond
        const val picture=26f   // the cover
        const val corner=5f     // its corners
        const val gap=8f        // between it and the text
    }
    private val wm=c.getSystemService(WindowManager::class.java)
    private val display=c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    // Not density: bitmaps and canvases have their own, which would win in their extensions.
    private val scale=resources.displayMetrics.density
    private val black=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.BLACK }
    private val white=TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color=Color.WHITE; textAlign=Paint.Align.CENTER; typeface=Typeface.create("variable-title-small",Typeface.NORMAL) }
    private val path=Path()
    private var text=""
    private var cover:Bitmap?=null
    private var rotation=Surface.ROTATION_0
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
    fun show(name:String, art:Bitmap?=null, long:Boolean=false) {
        hide()
        rotation=display.rotation
        set(name,art)
        old=length
        val thick=(depth*1.3f*scale).toInt()
        val upright=rotation==Surface.ROTATION_0 || rotation==Surface.ROTATION_180
        // The edge with the buttons turns with the phone.
        val edge=when(rotation) {
            Surface.ROTATION_90 -> Gravity.TOP
            Surface.ROTATION_180 -> Gravity.LEFT
            Surface.ROTATION_270 -> Gravity.BOTTOM
            else -> Gravity.RIGHT
        }
        wm.addView(this,LP(if(upright) thick else LP.MATCH_PARENT,if(upright) LP.MATCH_PARENT else thick,LP.TYPE_ACCESSIBILITY_OVERLAY,
            LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT).apply {
            gravity=edge
            setFitInsetsTypes(0)
            layoutInDisplayCutoutMode=LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        })
        animator=animate(0f,1f,out,OvershootInterpolator(),{ shown=it })
        linger(if(long) read else stay)
    }

    // Shows a song in the action's place, or pops out with it if the note is gone.
    fun swap(name:String, art:Bitmap?) {
        if(parent==null || leaving) return show(name,art,true)
        val before=text
        old=long()
        set(name,art)
        // Only its cover came later: the text stays.
        fades=text!=before
        swapping?.cancel()
        swapping=animate(0f,1f,turn,DecelerateInterpolator(),{ swapped=it })
        linger(read)
    }

    // While its height is set: moves it there and keeps it, instead of popping it out anew.
    fun move(name:String) {
        if(parent==null || leaving) return show(name)
        invalidate()
        linger(stay)
    }

    private fun linger(ms:Long) {
        removeCallbacks(leave)
        postDelayed(leave,ms)
    }

    private fun long() = old+(length-old)*swapped

    private fun set(name:String, art:Bitmap?) {
        white.textSize=size*scale*resources.configuration.fontScale
        text=TextUtils.ellipsize(name,white,longest*scale,TextUtils.TruncateAt.END).toString()
        cover=art
        length=white.measureText(text)+2*(flare+round+pad)*scale+art.space
    }
    private val Bitmap?.space get() = if(this==null) 0f else (picture+gap)*scale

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

    // Drawn as if the bezel were at the top and started at the end that is up when the phone is upright, then turned to its edge.
    override fun onDraw(canvas:Canvas) {
        when(rotation) {
            Surface.ROTATION_0 -> { canvas.translate(width.toFloat(),0f); canvas.rotate(90f) }
            Surface.ROTATION_180 -> { canvas.translate(0f,height.toFloat()); canvas.rotate(-90f) }
            Surface.ROTATION_270 -> { canvas.translate(width.toFloat(),height.toFloat()); canvas.rotate(180f) }
        }
        val edge=maxOf(width,height).toFloat()
        val long=long()
        canvas.translate((edge*context.sideNoteAt()/100-long/2).coerceIn(0f,maxOf(0f,edge-long)),0f)
        val deep=depth*scale*shown.coerceAtLeast(0f)
        // It widens as it comes out.
        path.rewind()
        path.bulge(long,long*min(1f,.5f+.5f*shown),deep,flare*scale,round*scale)
        canvas.drawPath(path,black)

        canvas.clipPath(path)
        val middle=deep-depth*scale/2
        // Bottom edge: turned back upright.
        if(rotation==Surface.ROTATION_270) canvas.rotate(180f,long/2,middle)
        white.alpha=if(fades) (255*swapped).toInt() else 255
        val space=cover.space
        canvas.drawText(text,(long+space)/2,middle-(white.ascent()+white.descent())/2,white)
        cover?.let { canvas.art(it,(long-length)/2+(flare+round+pad)*scale,middle) }
    }

    // The cover before the text, its corners rounded, upright as the phone is held.
    private fun Canvas.art(b:Bitmap, start:Float, middle:Float) {
        val half=picture*scale/2
        translate(start+half,middle)
        if(rotation==Surface.ROTATION_0) rotate(-90f) else if(rotation==Surface.ROTATION_180) rotate(90f)
        clipPath(Path().apply { addRoundRect(-half,-half,half,half,corner*scale,corner*scale,Path.Direction.CW) })
        // Its middle square: some covers are wide.
        val side=min(b.width,b.height)
        val left=(b.width-side)/2
        val top=(b.height-side)/2
        drawBitmap(b,Rect(left,top,left+side,top+side),RectF(-half,-half,half,half),white)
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
