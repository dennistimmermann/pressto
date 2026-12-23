package com.tmrmn.skippy

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent

// What a double tap does. Volume is Android's own: the button isn't intercepted at all, so it has no delay. The others are
// Android's global actions or media keys, apart from the previous app and opening one. Prefs keep the index, so new actions
// go at the end.
enum class Action(val title:Int, val global:Int=0, val media:Int=0) {
    Volume(R.string.volume_action),
    PlayPause(R.string.play_pause,media=KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE),
    Next(R.string.next_track,media=KeyEvent.KEYCODE_MEDIA_NEXT),
    PreviousTrack(R.string.previous_track,media=KeyEvent.KEYCODE_MEDIA_PREVIOUS),
    Lock(R.string.lock_screen,AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN),
    Screenshot(R.string.screenshot,AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT),
    Notifications(R.string.notifications,AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS),
    QuickSettings(R.string.quick_settings,AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS),
    PreviousApp(R.string.previous_app),
    OpenApp(R.string.open_app),
}

// The volume buttons; pref keeps the Action's index, vibration the Vibration's, app the preferred app's package, open that of
// the app Open app opens.
enum class Button(val pref:String, val key:Int, val title:Int, val default:Action) {
    Up("up",KeyEvent.KEYCODE_VOLUME_UP,R.string.volume_up,Action.Next),
    Down("down",KeyEvent.KEYCODE_VOLUME_DOWN,R.string.volume_down,Action.PreviousTrack);

    val vibration = pref+"Vibration"
    val app = pref+"App"
    val open = pref+"Open"
}
fun Context.action(b:Button) = Action.entries.getOrNull(prefs.getInt(b.pref,b.default.ordinal)) ?: b.default

// The app that button's action is about, or null: the one to open, or the preferred player.
fun Context.picked(b:Button) = if(action(b)==Action.OpenApp) prefs.getString(b.open,null)?.takeIf { packageManager.getLaunchIntentForPackage(it)!=null } else preferred(b)

// All but the media keys (Media). A failed action does nothing.
fun AccessibilityService.perform(b:Button) {
    val a=action(b)
    when {
        a==Action.OpenApp -> picked(b)?.let { runCatching { startActivity(packageManager.getLaunchIntentForPackage(it)) } }
        // Recents twice is Android's quick switch. The second right after the first works on Pixels (measured in Kinn).
        a==Action.PreviousApp -> {
            performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
            Handler(Looper.getMainLooper()).postDelayed({ performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS) },50)
        }
        else -> performGlobalAction(a.global)
    }
}
