package com.tmrmn.skippy

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.MediaStore
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

// The settings, all that Android's backup takes (res/xml/data_extraction_rules.xml); local holds what belongs to this phone.
val Context.prefs:SharedPreferences get() {
    tick.intValue // so whatever a page reads here, it reads again on a change
    return getSharedPreferences("skippy",0)
}
val Context.local get() = getSharedPreferences("local",0)
fun Context.on() = prefs.getBoolean("on",true)

// Apps in which Skippy leaves the buttons alone: by default cameras and clocks, where they are the shutter or snooze an alarm.
fun Context.offApps():Set<String> = prefs.getStringSet("offApps",null)
    ?: listOf(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA,AlarmClock.ACTION_SHOW_ALARMS)
        .flatMap { packageManager.queryIntentActivities(Intent(it),0) }.map { it.activityInfo.packageName }.toSet()

// How quickly the second tap must follow, in ms, and whether a third one makes it no double (Taps).
fun Context.gap() = prefs.getInt("gap",Timing.gap)
fun Context.third() = prefs.getBoolean("third",true)

// Android's volume panel closes this long after the last press.
private const val shown=3000L

// Gets the volume buttons before Android does. A button it takes never reaches Android or an app: Skippy sets the volume itself
// once Taps knows that it was no double tap.
class ButtonService:AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {
    private val handler=Handler(Looper.getMainLooper())
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val taps=Taps(::gap,::third,::wait,::step) { key -> run(Button.entries.first { it.key==key }) }
    private val note by lazy { SideNote(this) }
    private val due=Runnable { taps.due(SystemClock.uptimeMillis()) }
    // The buttons whose press Skippy took, so it takes their release too, whatever changed in between.
    private val taken=mutableSetOf<Int>()
    private var app:String?=null
    private var off=emptySet<String>()
    // Until when Android's volume panel shows. Android only tells that it opens; from then on every press keeps it open.
    private var panel=0L

    override fun onServiceConnected() {
        prefs.registerOnSharedPreferenceChangeListener(this)
        off=offApps()
    }

    override fun onKeyEvent(e:KeyEvent):Boolean {
        val b=Button.entries.firstOrNull { it.key==e.keyCode } ?: return false
        // Pressed while it showed, so it still does, however long the button was held.
        extend(e.downTime)
        if(e.action==KeyEvent.ACTION_UP) return taken.remove(b.key).also { if(it) taps.up(b.key,e.eventTime) }
        if(e.repeatCount>0) return b.key in taken

        // Ringing, calls and the volume panel keep Android's own buttons.
        if(!on() || !Setup.consented(this) || action(b)==Action.Volume || app in off || open() || audio.mode!=AudioManager.MODE_NORMAL) {
            taps.flush()
            return false
        }
        taken+=b.key
        taps.down(b.key,e.eventTime)
        return true
    }

    private fun wait(at:Long?) {
        handler.removeCallbacks(due)
        if(at!=null) handler.postAtTime(due,at)
    }

    // A screenshot would show the note, and has Android's own animation.
    private fun run(b:Button) {
        val a=action(b)
        vibrate(vibration(b))
        if(sideNote() && a!=Action.Screenshot) note.show(getString(a.title)) else note.hide()
        perform(a)
    }

    private fun open() = SystemClock.uptimeMillis()<panel
    private fun extend(pressed:Long) { if(pressed<panel) panel=SystemClock.uptimeMillis()+shown }

    // As the button would have: Android picks the stream, or the device that plays, and shows its volume panel.
    private fun step(key:Int, times:Int) = repeat(times) {
        extend(SystemClock.uptimeMillis())
        audio.adjustVolume(if(key==Button.Up.key) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI or AudioManager.FLAG_PLAY_SOUND or AudioManager.FLAG_VIBRATE)
    }

    // The app in front: windows that aren't an activity (the keyboard, the volume panel, dialogs) don't count.
    override fun onAccessibilityEvent(e:AccessibilityEvent) {
        // VolumeDialog on Android 17, VolumeDialogImpl's before.
        if(e.packageName=="com.android.systemui" && e.className?.contains("VolumeDialog")==true) panel=SystemClock.uptimeMillis()+shown
        val name=ComponentName(e.packageName?.toString() ?: return,e.className?.toString() ?: return)
        if(runCatching { packageManager.getActivityInfo(name,0) }.isSuccess) app=name.packageName
    }

    override fun onSharedPreferenceChanged(p:SharedPreferences, key:String?) {
        if(key=="offApps") off=offApps()
        if(!on()) taps.flush()
        // Its page shows it as it is set.
        if(key=="sideNote" || key=="sideNoteAt") if(sideNote()) note.move(getString(action(Button.Up).title)) else note.hide()
    }

    // Turned, the buttons are at another edge.
    override fun onConfigurationChanged(c:Configuration) {
        super.onConfigurationChanged(c)
        note.hide()
    }

    override fun onInterrupt() {}

    // Not only once destroyed: without its connection to Android the service can't show the note any more.
    override fun onUnbind(i:Intent?):Boolean {
        handler.removeCallbacksAndMessages(null)
        note.hide()
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        return super.onUnbind(i)
    }
}
