package com.tmrmn.pressto

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent

// What a double tap, triple tap or long press does, with its symbol for Side Note: Android's global actions or media keys, apart from the few perform() names. Prefs keep the index, so new actions go at the end once released.
enum class Action(val title:Int, val icon:Int, val global:Int=0, val media:Int=0) {
    PlayPause(R.string.play_pause,R.drawable.ic_play_pause,media=KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE),
    Play(R.string.play,R.drawable.ic_play_arrow,media=KeyEvent.KEYCODE_MEDIA_PLAY),
    Pause(R.string.pause,R.drawable.ic_pause,media=KeyEvent.KEYCODE_MEDIA_PAUSE),
    Next(R.string.next_track,R.drawable.ic_skip_next,media=KeyEvent.KEYCODE_MEDIA_NEXT),
    PreviousTrack(R.string.previous_track,R.drawable.ic_skip_previous,media=KeyEvent.KEYCODE_MEDIA_PREVIOUS),
    Mute(R.string.mute_unmute,R.drawable.ic_volume_off),
    Ring(R.string.ring_vibrate,R.drawable.ic_ring_volume),
    Flashlight(R.string.flashlight,R.drawable.ic_flashlight_on),
    Lock(R.string.lock_screen,R.drawable.ic_lock,AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN),
    Screenshot(R.string.screenshot,R.drawable.ic_screenshot,AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT),
    Notifications(R.string.notifications,R.drawable.ic_notifications,AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS),
    QuickSettings(R.string.quick_settings,R.drawable.ic_toggle_on,AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS),
    PreviousApp(R.string.previous_app,R.drawable.ic_swap_horiz),
    OpenApp(R.string.open_app,R.drawable.ic_grid_view),
    // Only what Side Note shows (ButtonService.line), nothing else.
    ShowNote(R.string.show_note,R.drawable.ic_label);

    // Whether it may start the preferred app.
    val starts get() = media!=0 && this!=Pause
}

// The volume buttons.
enum class Button(val key:Int, val title:Int) { Up(KeyEvent.KEYCODE_VOLUME_UP,R.string.volume_up), Down(KeyEvent.KEYCODE_VOLUME_DOWN,R.string.volume_down) }

// What runs an action: a button pressed twice, three times, or once and held (taps 1). pref keeps the Action's index, vibration
// the Vibration's, app the preferred app's package, open that of the app Open app opens, on whether it is used.
enum class Trigger(val button:Button, val taps:Int, val pref:String, val default:Action) {
    // In the order shown.
    UpLong(Button.Up,1,"upLong",Action.PlayPause), DownLong(Button.Down,1,"downLong",Action.PlayPause),
    Up(Button.Up,2,"up",Action.Next), Down(Button.Down,2,"down",Action.PreviousTrack),
    UpTriple(Button.Up,3,"upTriple",Action.PlayPause), DownTriple(Button.Down,3,"downTriple",Action.PlayPause);

    val vibration = pref+"Vibration"
    val app = pref+"App"
    val open = pref+"Open"
    val on = pref+"On"
}
fun trigger(key:Int, taps:Int) = Trigger.entries.first { it.button.key==key && it.taps==taps }
fun Context.action(t:Trigger) = Action.entries.getOrNull(prefs.getInt(t.pref,t.default.ordinal)) ?: t.default
// Only double taps are on by default: a triple tap delays the double one, and a long press takes the place of changing the volume.
fun Context.used(t:Trigger) = prefs.getBoolean(t.on,t.taps==2)

// Whether it can do anything as Pressto is set: Show Side Note needs the song there.
fun Context.can(a:Action) = a!=Action.ShowNote || sideNote() && song()

// The app that trigger's action is about, or null: the one to open, or the preferred player.
fun Context.picked(t:Trigger) = if(action(t)==Action.OpenApp) prefs.getString(t.open,null)?.takeIf { packageManager.getLaunchIntentForPackage(it)!=null } else preferred(t)

val Context.audio get() = getSystemService(AudioManager::class.java)

// Android tells whether the flashlight is on only to a callback, and first right after it is registered.
class Torch(c:Context):CameraManager.TorchCallback() {
    private val cameras=c.getSystemService(CameraManager::class.java)
    private val id=runCatching { cameras.cameraIdList.firstOrNull {
        val has=cameras.getCameraCharacteristics(it)
        has[CameraCharacteristics.FLASH_INFO_AVAILABLE]==true && has[CameraCharacteristics.LENS_FACING]==CameraCharacteristics.LENS_FACING_BACK
    } }.getOrNull()
    private var on=false

    init { cameras.registerTorchCallback(this,Handler(Looper.getMainLooper())) }

    override fun onTorchModeChanged(camera:String, enabled:Boolean) { if(camera==id) on=enabled }
    fun toggle() { id?.let { cameras.setTorchMode(it,!on) } }
    fun stop() = cameras.unregisterTorchCallback(this)
}

// All but the media keys (Media). A failed action does nothing, such as the flashlight while the camera is in use.
fun AccessibilityService.perform(t:Trigger, torch:Torch) {
    val a=action(t)
    when {
        a==Action.OpenApp -> picked(t)?.let { runCatching { startActivity(packageManager.getLaunchIntentForPackage(it)) } }
        a==Action.Mute -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_TOGGLE_MUTE,0)
        // Leaving Mute would need access to Do Not Disturb, so there it fails.
        a==Action.Ring -> runCatching { audio.ringerMode=if(audio.ringerMode==AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL }
        a==Action.Flashlight -> runCatching { torch.toggle() }
        // Recents twice is Android's quick switch. The second right after the first works on Pixels (measured in Kinn).
        a==Action.PreviousApp -> {
            performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
            Handler(Looper.getMainLooper()).postDelayed({ performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS) },50)
        }
        else -> performGlobalAction(a.global)
    }
}
