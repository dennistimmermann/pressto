package com.tmrmn.pressto

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// The settings, all that Android's backup takes (res/xml/data_extraction_rules.xml); local holds what belongs to this phone.
val Context.prefs:SharedPreferences get() {
    tick.intValue // so whatever a page reads here, it reads again on a change
    return getSharedPreferences("pressto",0)
}
val Context.local get() = getSharedPreferences("local",0)
fun Context.on() = prefs.getBoolean("on",true)
// The entry a pref holds, by its name. Through all, as getString would throw on a number, which prefs once held.
fun <E:Enum<E>> Context.pick(key:String, entries:List<E>, default:E) = entries.find { it.name==prefs.all[key] } ?: default

// Apps in which Pressto leaves the buttons alone: by default cameras and clocks, where they are the shutter or snooze an alarm.
fun Context.offApps():Set<String> = prefs.getStringSet("offApps",null)
    ?: listOf(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA,AlarmClock.ACTION_SHOW_ALARMS)
        .flatMap { packageManager.queryIntentActivities(Intent(it),0) }.map { it.activityInfo.packageName }.toSet()

// How quickly the next tap must follow, in ms.
fun Context.gap() = prefs.getInt("gap",Timing.gap)

// How long the buttons stay Android's after changing the volume, in s; by default as long as its volume panel shows.
fun Context.pause() = prefs.getInt("pause",3)

// Whether Side Note's pages are open, which keeps the note out.
var staged=false
    set(new) { field=new; ButtonService.live?.stage() }

// Set while onboarding's last page is open: it gets every press of a volume button, and nothing else happens.
var trying:(()->Unit)?=null

// Gets the volume buttons before Android does. A button it takes never reaches Android or an app: Pressto sets the volume itself
// once Taps knows that it was nothing that runs an action.
class ButtonService:AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {
    companion object {
        // While it is on; same process as the pages, so no binding.
        var live by mutableStateOf<ButtonService?>(null); private set
    }
    private val handler=Handler(Looper.getMainLooper())
    private val taps=Taps(::gap,{ key,times -> used(trigger(key,times)) },::wait,::step) { key,times -> run(trigger(key,times)) }
    private val note by lazy { SideNote(this) }
    private val media by lazy { Media(this) { if(!yielded) note.show(it) } }
    private lateinit var torch:Torch
    private val due=Runnable { taps.due(SystemClock.uptimeMillis()) }
    // The buttons whose press Pressto took, so it takes their release too, whatever changed in between.
    private val taken=mutableSetOf<Int>()
    private var app:String?=null
    private var off=emptySet<String>()
    // Until when the buttons are Android's, as the volume was just changed (pause); every press in that time extends it.
    private var quiet=0L
    // The volume panel opened since the last action, so that action's song stays away too.
    private var yielded=false

    override fun onServiceConnected() {
        prefs.registerOnSharedPreferenceChangeListener(this)
        off=offApps()
        torch=Torch(this)
        live=this
        stage()
    }

    override fun onKeyEvent(e:KeyEvent):Boolean {
        val b=Button.entries.firstOrNull { it.key==e.keyCode } ?: return false
        // By when it was pressed, however long the button was held.
        if(e.downTime<quiet) extend()
        if(e.action==KeyEvent.ACTION_UP) return taken.remove(b.key).also { if(it) taps.up(b.key,e.eventTime) }
        if(e.repeatCount>0) return b.key in taken

        trying?.let {
            taken+=b.key
            it()
            return true
        }

        val plain=Trigger.entries.none { it.button==b && used(it) }
        // Ringing and calls keep Android's own buttons.
        if(!on() || !Setup.consented(this) || plain || app in off || SystemClock.uptimeMillis()<quiet || audio.mode!=AudioManager.MODE_NORMAL) {
            taps.flush()
            if(plain) extend()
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
    private fun run(t:Trigger) {
        val a=action(t)
        yielded=false
        vibration(t).effect?.let(::vibrate)
        if(sideNote() && a!=Action.Screenshot && can(a)) note.show(line(t)) else note.hide()
        media.stop()
        if(a.media!=0) media.press(a,preferred(t)) else perform(t,torch)
    }

    // Those that switch between two say which it will be, Open app which app.
    private fun line(t:Trigger):Line {
        val a=action(t)
        if(a==Action.ShowNote) return media.now() ?: Line(getString(R.string.nothing_playing),icon=a.icon)
        media.plays(a)?.let { return Line(getString(if(it) R.string.play else R.string.pause),playing=it) }

        val app=if(a==Action.OpenApp) picked(t) else null
        val (title,icon)=when {
            a==Action.Mute -> if(audio.isStreamMute(AudioManager.STREAM_MUSIC)) R.string.unmute to R.drawable.ic_volume_up else R.string.mute to R.drawable.ic_volume_off
            a==Action.Ring && audio.ringerMode==AudioManager.RINGER_MODE_NORMAL -> R.string.vibrate to R.drawable.ic_vibration
            a==Action.Ring && audio.ringerMode==AudioManager.RINGER_MODE_VIBRATE -> R.string.ring to R.drawable.ic_ring_volume
            else -> a.title to a.icon
        }
        return Line(app?.let { packageManager.getApplicationInfo(it,0).loadLabel(packageManager).toString() } ?: getString(title),icon=icon)
    }

    private fun extend() { quiet=SystemClock.uptimeMillis()+pause()*1000 }

    // As the button would have: Android picks the stream, or the device that plays, and shows its volume panel.
    private fun step(key:Int, times:Int) = repeat(times) {
        extend()
        audio.adjustVolume(if(key==Button.Up.key) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI or AudioManager.FLAG_PLAY_SOUND or AudioManager.FLAG_VIBRATE)
    }

    // The volume panel, which Side Note makes room for: Android tells when it opens, not when it closes.
    // The app in front: windows that aren't an activity (the keyboard, the volume panel, dialogs) don't count.
    override fun onAccessibilityEvent(e:AccessibilityEvent) {
        val name=ComponentName(e.packageName?.toString() ?: return,e.className?.toString() ?: return)
        if(name.packageName=="com.android.systemui" && name.className.contains("volume",true)) {
            yielded=true
            note.dodge()
        }
        if(runCatching { packageManager.getActivityInfo(name,0) }.isSuccess) app=name.packageName
    }

    override fun onSharedPreferenceChanged(p:SharedPreferences, key:String?) {
        if(key=="offApps") off=offApps()
        if(!on()) taps.flush()
        // Another side or style needs a new window.
        if(key=="sideNoteLeft" || key=="sideNoteStyle") note.hide()
        if(key=="song" || key?.startsWith("sideNote")==true) stage()
    }

    // Keeps the note out, as it is set, while its pages are open: with the song, or a made-up one.
    fun stage() {
        val out=staged && sideNote()
        note.rest=if(out) ::sample else null
        if(out) note.show(sample()) else if(staged) note.hide()
    }
    private fun sample() = if(song()) media.now() ?: Line(getString(R.string.sample_title),getString(R.string.sample_artist),true,length=3) { 1 }
        else action(Trigger.Up).let { Line(getString(it.title),icon=it.icon) }

    // Side Note's edge, as the phone is held now.
    val edge get()=note.side()

    // Plays Side Note's part of the arrival and returns its edge, or null with Android's animations off.
    fun arrive():Int? {
        if(!ValueAnimator.areAnimatorsEnabled()) return null

        note.arrive(Line(getString(R.string.hello))) {
            Arrival.ends=note.ends()
            handler.postDelayed({ Arrival.thock(this) },Arrival.drop)
        }
        Arrival.build(this)
        return edge
    }

    // Turned, the buttons are at another edge.
    override fun onConfigurationChanged(c:Configuration) {
        super.onConfigurationChanged(c)
        note.hide()
        stage()
    }

    override fun onInterrupt() {}

    // Not only once destroyed: without its connection to Android the service can't show the note any more.
    override fun onUnbind(i:Intent?):Boolean {
        handler.removeCallbacksAndMessages(null)
        media.stop()
        // Switched off right away, it may never have connected.
        if(::torch.isInitialized) torch.stop()
        live=null
        note.hide()
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        return super.onUnbind(i)
    }
}
