package com.tmrmn.skippy

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import android.view.animation.AccelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.core.animation.doOnEnd
import kotlin.math.min

// Side Note's switch and its height: the middle's distance from the top of the upright screen, in % (its page has both).
fun Context.sideNote() = prefs.getBoolean("sideNote",true)
// By default halfway, near a Pixel 11 Pro's volume buttons (47); Android doesn't tell where they are.
fun Context.sideNoteAt() = prefs.getInt("sideNoteAt",50)
val sideNoteRange = 10..90

// Side Note, the action's name after a double tap: it bulges out of the screen's edge beside the volume buttons, black as the bezel and with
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
    }
    private val wm=c.getSystemService(WindowManager::class.java)
    private val display=c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    private val density=resources.displayMetrics.density
    private val black=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.BLACK }
    private val white=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.WHITE; textAlign=Paint.Align.CENTER; typeface=Typeface.create("variable-title-small",Typeface.NORMAL) }
    private val path=Path()
    private var text=""
    private var rotation=Surface.ROTATION_0
    // 0 in the bezel, 1 fully out; a little more as it overshoots.
    private var shown=0f
    private var animator:ValueAnimator?=null
    private var leaving=false
    private val leave=Runnable { leaving=true; animate(0f,back) { hide() } }

    fun show(name:String) {
        hide()
        text=name
        white.textSize=size*density*resources.configuration.fontScale
        rotation=display.rotation
        val length=(white.measureText(text)+2*(flare+round+pad)*density).toInt()
        val thick=(depth*1.3f*density).toInt()
        val upright=rotation==Surface.ROTATION_0 || rotation==Surface.ROTATION_180
        // The edge with the buttons turns with the phone; place() measures from the corner that is top right when held upright.
        val corner=when(rotation) {
            Surface.ROTATION_90 -> Gravity.TOP or Gravity.LEFT
            Surface.ROTATION_180 -> Gravity.BOTTOM or Gravity.LEFT
            Surface.ROTATION_270 -> Gravity.BOTTOM or Gravity.RIGHT
            else -> Gravity.TOP or Gravity.RIGHT
        }
        wm.addView(this,place(LP(if(upright) thick else length,if(upright) length else thick,LP.TYPE_ACCESSIBILITY_OVERLAY,
            LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT).apply {
            gravity=corner
            setFitInsetsTypes(0)
            layoutInDisplayCutoutMode=LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }))
        animate(1f,out) {}
        postDelayed(leave,stay)
    }

    // While its height is set: moves it there and keeps it, instead of popping it out anew.
    fun move(name:String) {
        if(parent==null || leaving) return show(name)
        wm.updateViewLayout(this,place(layoutParams as LP))
        removeCallbacks(leave)
        postDelayed(leave,stay)
    }

    private fun place(p:LP) = p.apply {
        val screen=wm.currentWindowMetrics.bounds
        fun at(edge:Int, length:Int) = (edge*context.sideNoteAt()/100-length/2).coerceIn(0,edge-length)
        if(height>width) y=at(screen.height(),height) else x=at(screen.width(),width)
    }

    fun hide() {
        leaving=false
        removeCallbacks(leave)
        animator?.run { removeAllListeners(); cancel() }
        shown=0f
        if(parent!=null) wm.removeViewImmediate(this)
    }

    private fun animate(to:Float, ms:Long, end:()->Unit) {
        animator=ValueAnimator.ofFloat(shown,to).apply {
            duration=ms
            interpolator=if(to>0) OvershootInterpolator() else AccelerateInterpolator()
            addUpdateListener { shown=it.animatedValue as Float; invalidate() }
            doOnEnd { end() }
            start()
        }
    }

    // Drawn as if the bezel were at the top, then turned to its edge.
    override fun onDraw(canvas:Canvas) {
        when(rotation) {
            Surface.ROTATION_0 -> { canvas.translate(width.toFloat(),0f); canvas.rotate(90f) }
            Surface.ROTATION_180 -> { canvas.translate(0f,height.toFloat()); canvas.rotate(-90f) }
            Surface.ROTATION_270 -> { canvas.translate(width.toFloat(),height.toFloat()); canvas.rotate(180f) }
        }
        val full=maxOf(width,height).toFloat()
        val deep=depth*density*shown.coerceAtLeast(0f)
        // It widens as it comes out.
        path.rewind()
        path.bulge(full,full*min(1f,.5f+.5f*shown),deep,flare*density,round*density)
        canvas.drawPath(path,black)

        canvas.clipPath(path)
        val middle=deep-depth*density/2
        // Bottom edge: the text turned back upright.
        if(rotation==Surface.ROTATION_270) canvas.rotate(180f,full/2,middle)
        canvas.drawText(text,full/2,middle-(white.ascent()+white.descent())/2,white)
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
