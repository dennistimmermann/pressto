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
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import androidx.core.animation.doOnEnd
import androidx.core.graphics.withTranslation
import kotlin.math.abs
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
        const val font=15f      // the text, in sp
        const val out=350L
        const val stay=1100L    // from the start of coming out to going back
        const val back=200L
        const val read=2500L    // as stay, for a song and until it comes
        const val blend=100L    // fading its text out or in
        const val grow=150L     // to another length, between the two
        const val tick=250L     // between looks at the time
        const val longest=260f  // the text, cut off beyond
        const val picture=26f   // the cover
        const val corner=5f     // its corners
        const val symbol=12f    // play or pause
        const val gap=8f        // between these, the text, the progress and the time
        const val track=48f     // the progress
        const val thin=2.5f
        const val bead=4f       // its dot
    }
    private val wm=c.getSystemService(WindowManager::class.java)
    private val display=c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    // Not density: bitmaps and canvases have their own, which would win in their extensions.
    private val scale=resources.displayMetrics.density
    private val black=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.BLACK }
    private val white=TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color=Color.WHITE; fontFeatureSettings="tnum"; typeface=Typeface.create("variable-title-small",Typeface.NORMAL) }
    private val path=Path()
    // The edge it is on, as Android's screen is turned: 0 right, 1 top, 2 left, 3 bottom.
    private var edge=0
    // What it shows, and what it turns into once that has faded out; the same while nothing changes.
    private var content=Content(Line(""))
    private var next=content
    private var alpha=1f
    // Its length along the edge.
    private var size=0f
    // 0 in the bezel, 1 fully out; a little more as it overshoots.
    private var shown=0f
    private var animator:ValueAnimator?=null
    private var fading:ValueAnimator?=null
    private var sizing:ValueAnimator?=null
    private var leaving=false
    private val leave=Runnable { leaving=true; animator=animate(animator,shown,0f,back,AccelerateInterpolator(),{ shown=it }) { hide() } }

    // Pops out with it, or turns into it if already out: the old text fades out, the note grows or shrinks, the new one fades in.
    fun show(l:Line, long:Boolean=false) {
        val new=Content(l)
        if(parent==null) open()
        else if(leaving) {
            leaving=false
            animator=animate(animator,shown,1f,out,OvershootInterpolator(),{ shown=it })
        }
        when {
            // Nothing to see yet.
            shown==0f -> { content=new; next=new; size=new.length }
            // Only its pictures or time changed; it may have begun to fade out for another.
            new.text==content.text -> {
                if(next!==content) fade(1f)
                content=new
                next=new
                resize()
            }
            // Already fading out for it.
            new.text==next.text -> next=new
            else -> {
                next=new
                // Its end would fade the old text back in.
                drop(sizing)
                fade(0f) { content=next; resize() }
            }
        }
        // Its page may have moved or turned it.
        invalidate()
        removeCallbacks(leave)
        postDelayed(leave,if(long) read else stay)
    }

    private fun resize() { sizing=animate(sizing,size,content.length,grow,DecelerateInterpolator(),{ size=it }) { fade(1f) } }
    private fun fade(to:Float, end:()->Unit={}) { fading=animate(fading,alpha,to,(blend*abs(to-alpha)).toLong(),LinearInterpolator(),{ alpha=it },end) }

    // The window takes the whole edge, so the note can grow and move without it.
    private fun open() {
        // The edge with the buttons turns with the phone; Android counts its rotations the same way.
        edge=(display.rotation+if(context.sideNoteLeft()) 2 else 0)%4
        val thick=(depth*1.3f*scale).toInt()
        val upright=edge%2==0
        wm.addView(this,LP(if(upright) thick else LP.MATCH_PARENT,if(upright) LP.MATCH_PARENT else thick,LP.TYPE_ACCESSIBILITY_OVERLAY,
            LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT).apply {
            gravity=listOf(Gravity.RIGHT,Gravity.TOP,Gravity.LEFT,Gravity.BOTTOM)[edge]
            setFitInsetsTypes(0)
            layoutInDisplayCutoutMode=LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        })
        animator=animate(null,0f,1f,out,OvershootInterpolator(),{ shown=it })
    }

    // A line as it is drawn: its text cut to fit, and the note's length for it.
    private inner class Content(val line:Line) {
        val text:String
        val length:Float
        init {
            white.textSize=font*scale*resources.configuration.fontScale
            text=TextUtils.ellipsize(line.text,white,longest*scale,TextUtils.TruncateAt.END).toString()
            // As wide as the time gets, so it stays put.
            val time=if(line.length>0) white.measureText(clock(line.length))+(gap+track+gap)*scale else 0f
            length=2*(flare+round+pad)*scale+(if(line.cover!=null) (picture+gap)*scale else 0f)+(if(line.playing!=null) (symbol+gap)*scale else 0f)+white.measureText(text)+time
        }
    }
    private fun clock(ms:Long) = DateUtils.formatElapsedTime(ms/1000).removePrefix("0")

    fun hide() {
        leaving=false
        removeCallbacks(leave)
        listOf(animator,fading,sizing).forEach(::drop)
        shown=0f
        alpha=1f
        if(parent!=null) wm.removeViewImmediate(this)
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
        // Drawing starts at the phone's top on its right side, at its bottom on the left.
        val at=context.sideNoteAt().let { if(context.sideNoteLeft()) 100-it else it }
        canvas.translate((whole*at/100-size/2).coerceIn(0f,maxOf(0f,whole-size)),0f)
        val deep=depth*scale*shown.coerceAtLeast(0f)
        // It widens as it comes out.
        path.rewind()
        path.bulge(size,size*min(1f,.5f+.5f*shown),deep,flare*scale,round*scale)
        canvas.drawPath(path,black)

        canvas.clipPath(path)
        val middle=deep-depth*scale/2
        // Lying, the text is always upright; along a side it can be flipped.
        val over=edge==3 || edge%2==0 && context.sideNoteFlip()
        if(over) canvas.rotate(180f,size/2,middle)
        canvas.translate((size-content.length)/2+(flare+round+pad)*scale,middle)
        canvas.draw(content,-turn-if(over) 180f else 0f)
    }

    // One after the other from 0, centred on the line; upright: the turn that makes the cover upright as the phone is held.
    private fun Canvas.draw(c:Content, upright:Float) {
        val line=c.line
        var x=0f
        white.alpha=(255*alpha).toInt()
        line.cover?.let {
            val half=picture*scale/2
            withTranslation(x+half,0f) { rotate(upright); cover(it,half) }
            x+=(picture+gap)*scale
        }
        line.playing?.let {
            val half=symbol*scale/2
            withTranslation(x+half,0f) { symbol(it,half) }
            x+=(symbol+gap)*scale
        }
        val base=-(white.ascent()+white.descent())/2
        drawText(c.text,x,base,white)
        if(line.length<=0) return

        x+=white.measureText(c.text)+gap*scale
        val at=line.position().coerceIn(0,line.length)
        progress(x,at.toFloat()/line.length)
        drawText(clock(at),x+(track+gap)*scale,base,white)
        postInvalidateDelayed(tick)
    }

    // How far the song is: a line, bright up to its dot.
    private fun Canvas.progress(x:Float, part:Float) {
        val dot=x+track*scale*part
        val high=thin*scale/2
        val bright=white.alpha
        white.alpha=bright*35/100
        drawRoundRect(x,-high,x+track*scale,high,high,high,white)
        white.alpha=bright
        drawRoundRect(x,-high,dot,high,high,high,white)
        drawCircle(dot,0f,bead*scale,white)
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
