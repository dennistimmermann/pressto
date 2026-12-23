package com.tmrmn.skippy

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent

// What a double tap does. Volume is Android's own: the button isn't intercepted at all, so it has no delay. The others are
// Android's global actions or media keys, apart from the assistant and the previous app. Prefs keep the index, so new actions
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
    Power(R.string.power_menu,AccessibilityService.GLOBAL_ACTION_POWER_DIALOG),
    Split(R.string.split_screen,AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN),
    Assistant(R.string.assistant),
    PreviousApp(R.string.previous_app),
}

// The volume buttons; pref keeps the Action's index, vibration the Vibration's.
enum class Button(val pref:String, val vibration:String, val key:Int, val title:Int, val default:Action) {
    Up("up","upVibration",KeyEvent.KEYCODE_VOLUME_UP,R.string.volume_up,Action.Next),
    Down("down","downVibration",KeyEvent.KEYCODE_VOLUME_DOWN,R.string.volume_down,Action.PreviousTrack),
}
fun Context.action(b:Button) = Action.entries.getOrNull(prefs.getInt(b.pref,b.default.ordinal)) ?: b.default

// A failed action does nothing.
fun AccessibilityService.perform(a:Action) {
    when {
        a.media!=0 -> getSystemService(AudioManager::class.java).run { listOf(KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP).forEach { dispatchMediaKeyEvent(KeyEvent(it,a.media)) } }
        a==Action.Assistant -> runCatching { startActivity(Intent(Intent.ACTION_ASSIST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        // Recents twice is Android's quick switch. The second right after the first works on Pixels (measured in Kinn).
        a==Action.PreviousApp -> {
            performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
            Handler(Looper.getMainLooper()).postDelayed({ performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS) },50)
        }
        else -> performGlobalAction(a.global)
    }
}
