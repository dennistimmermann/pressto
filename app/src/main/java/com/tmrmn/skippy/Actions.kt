package com.tmrmn.skippy

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent

// What a double tap, triple tap or long press does: Android's global actions or media keys, apart from the previous app and
// opening one. Prefs keep the index, so new actions go at the end once released.
enum class Action(val title:Int, val global:Int=0, val media:Int=0) {
    PlayPause(R.string.play_pause,media=KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE),
    Play(R.string.play,media=KeyEvent.KEYCODE_MEDIA_PLAY),
    Pause(R.string.pause,media=KeyEvent.KEYCODE_MEDIA_PAUSE),
    Next(R.string.next_track,media=KeyEvent.KEYCODE_MEDIA_NEXT),
    PreviousTrack(R.string.previous_track,media=KeyEvent.KEYCODE_MEDIA_PREVIOUS),
    Lock(R.string.lock_screen,AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN),
    Screenshot(R.string.screenshot,AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT),
    Notifications(R.string.notifications,AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS),
    QuickSettings(R.string.quick_settings,AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS),
    PreviousApp(R.string.previous_app),
    OpenApp(R.string.open_app);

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

// The app that trigger's action is about, or null: the one to open, or the preferred player.
fun Context.picked(t:Trigger) = if(action(t)==Action.OpenApp) prefs.getString(t.open,null)?.takeIf { packageManager.getLaunchIntentForPackage(it)!=null } else preferred(t)

// All but the media keys (Media). A failed action does nothing.
fun AccessibilityService.perform(t:Trigger) {
    val a=action(t)
    when {
        a==Action.OpenApp -> picked(t)?.let { runCatching { startActivity(packageManager.getLaunchIntentForPackage(it)) } }
        // Recents twice is Android's quick switch. The second right after the first works on Pixels (measured in Kinn).
        a==Action.PreviousApp -> {
            performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
            Handler(Looper.getMainLooper()).postDelayed({ performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS) },50)
        }
        else -> performGlobalAction(a.global)
    }
}
