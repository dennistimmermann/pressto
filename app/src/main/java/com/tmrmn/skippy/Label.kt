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

// The action's name after a double tap: it bulges out of the screen's edge beside the volume buttons, black as the bezel and with
// corners that flow into it, stays a moment and slips back. Takes no touches. Sizes in dp, times in ms.
class Label(c:Context): View(c) {
    private companion object {
        const val depth=36f     // how far it comes out
        const val flare=14f     // the corners flowing into the bezel
        const val round=20f     // its own corners
        const val pad=8f        // beside the text, between the corners
        const val size=15f      // the text, in sp
        const val out=350L
        const val stay=1100L    // from the start of coming out to going back
        const val back=200L
        // shortcut: the volume buttons' height as a share of the screen's, from a Pixel 11 Pro, right edge; Android doesn't tell
        // where they are. Make it a setting when Skippy runs on phones that have them elsewhere.
        const val buttons=.36f
        const val circle=.5523f // a quarter circle as a cubic curve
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
    private val leave=Runnable { animate(0f,back) { hide() } }

    fun show(name:String) {
        hide()
        text=name
        white.textSize=size*density*resources.configuration.fontScale
        rotation=display.rotation
        val length=(white.measureText(text)+2*(flare+round+pad)*density).toInt()
        val thick=(depth*1.3f*density).toInt()
        val upright=rotation==Surface.ROTATION_0 || rotation==Surface.ROTATION_180
        val screen=wm.currentWindowMetrics.bounds.let { if(upright) it.height() else it.width() }
        val at=(screen*buttons).toInt()-length/2
        // The edge with the buttons turns with the phone; at is measured from the corner that is top right when held upright.
        val corner=when(rotation) {
            Surface.ROTATION_90 -> Gravity.TOP or Gravity.LEFT
            Surface.ROTATION_180 -> Gravity.BOTTOM or Gravity.LEFT
            Surface.ROTATION_270 -> Gravity.BOTTOM or Gravity.RIGHT
            else -> Gravity.TOP or Gravity.RIGHT
        }
        wm.addView(this,LP(if(upright) thick else length,if(upright) length else thick,LP.TYPE_ACCESSIBILITY_OVERLAY,
            LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT).apply {
            gravity=corner
            if(upright) y=at else x=at
            setFitInsetsTypes(0)
            layoutInDisplayCutoutMode=LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        })
        animate(1f,out) {}
        postDelayed(leave,stay)
    }

    fun hide() {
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
        // It widens as it comes out; while shallow both corners share the depth.
        val wide=full*min(1f,.5f+.5f*shown)
        val share=min(1f,deep/((flare+round)*density))
        val a=flare*density*share
        val b=round*density*share
        val start=(full-wide)/2
        path.rewind()
        path.moveTo(start,0f)
        path.cubicTo(start+circle*a,0f,start+a,a-circle*a,start+a,a)
        path.lineTo(start+a,deep-b)
        path.cubicTo(start+a,deep-b+circle*b,start+a+b-circle*b,deep,start+a+b,deep)
        val end=full-start
        path.lineTo(end-a-b,deep)
        path.cubicTo(end-a-b+circle*b,deep,end-a,deep-b+circle*b,end-a,deep-b)
        path.lineTo(end-a,a)
        path.cubicTo(end-a,a-circle*a,end-circle*a,0f,end,0f)
        path.close()
        canvas.drawPath(path,black)

        canvas.clipPath(path)
        val middle=deep-depth*density/2
        // Bottom edge: the text turned back upright.
        if(rotation==Surface.ROTATION_270) canvas.rotate(180f,full/2,middle)
        canvas.drawText(text,full/2,middle-(white.ascent()+white.descent())/2,white)
    }
}
