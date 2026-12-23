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
val Context.prefs get() = getSharedPreferences("skippy",0)
val Context.local get() = getSharedPreferences("local",0)
fun Context.on() = prefs.getBoolean("on",true)
// Show the action's name after a double tap (Label).
fun Context.labelled() = prefs.getBoolean("label",true)

// Apps in which Skippy leaves the buttons alone: by default cameras and clocks, where they are the shutter or snooze an alarm.
fun Context.offApps():Set<String> = prefs.getStringSet("offApps",null)
    ?: listOf(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA,AlarmClock.ACTION_SHOW_ALARMS)
        .flatMap { packageManager.queryIntentActivities(Intent(it),0) }.map { it.activityInfo.packageName }.toSet()

// Gets the volume buttons before Android does. A button it takes never reaches Android or an app: Skippy sets the volume itself
// once Taps knows that it was no double tap.
class ButtonService:AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {
    private val handler=Handler(Looper.getMainLooper())
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val taps=Taps(::wait,::step) { key -> run(action(Button.entries.first { it.key==key })) }
    private val label by lazy { Label(this) }
    private val due=Runnable { taps.due(SystemClock.uptimeMillis()) }
    // The buttons whose press Skippy took, so it takes their release too, whatever changed in between.
    private val taken=mutableSetOf<Int>()
    private var app:String?=null
    private var off=emptySet<String>()

    override fun onServiceConnected() {
        prefs.registerOnSharedPreferenceChangeListener(this)
        off=offApps()
    }

    override fun onKeyEvent(e:KeyEvent):Boolean {
        val b=Button.entries.firstOrNull { it.key==e.keyCode } ?: return false
        if(e.action==KeyEvent.ACTION_UP) return taken.remove(b.key).also { if(it) taps.up(b.key,e.eventTime) }
        if(e.repeatCount>0) return b.key in taken

        // Ringing and calls keep Android's own buttons.
        if(!on() || !Setup.consented(this) || action(b)==Action.Volume || app in off || audio.mode!=AudioManager.MODE_NORMAL) {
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

    // A screenshot would show the label, and has Android's own animation.
    private fun run(a:Action) {
        if(labelled() && a!=Action.Screenshot) label.show(getString(a.title)) else label.hide()
        perform(a)
    }

    // As the button would have: Android picks the stream, or the device that plays, and shows its volume panel.
    private fun step(key:Int, times:Int) = repeat(times) {
        audio.adjustVolume(if(key==Button.Up.key) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI or AudioManager.FLAG_PLAY_SOUND or AudioManager.FLAG_VIBRATE)
    }

    // The app in front: windows that aren't an activity (the keyboard, the volume panel, dialogs) don't count.
    override fun onAccessibilityEvent(e:AccessibilityEvent) {
        val name=ComponentName(e.packageName?.toString() ?: return,e.className?.toString() ?: return)
        if(runCatching { packageManager.getActivityInfo(name,0) }.isSuccess) app=name.packageName
    }

    override fun onSharedPreferenceChanged(p:SharedPreferences, key:String?) {
        off=offApps()
        if(!on()) taps.flush()
    }

    // Turned, the buttons are at another edge.
    override fun onConfigurationChanged(c:Configuration) {
        super.onConfigurationChanged(c)
        label.hide()
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        label.hide()
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        super.onDestroy()
    }
}
