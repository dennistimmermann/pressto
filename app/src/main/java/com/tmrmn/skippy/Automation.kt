package com.tmrmn.skippy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// Sets "Use Skippy", as its switch does; null flips it.
fun Context.turn(on:Boolean?) = prefs.edit().putBoolean("on",on ?: !on()).apply()

// Broadcasts from automation apps (Tasker's Send Intent, adb). Exported without a permission: it reads nothing, returns nothing
// and can only switch Skippy on or off, so any other action is ignored.
class Automation:BroadcastReceiver() {
    override fun onReceive(context:Context, intent:Intent) = when(intent.action) {
        "com.tmrmn.skippy.action.ON" -> context.turn(true)
        "com.tmrmn.skippy.action.OFF" -> context.turn(false)
        "com.tmrmn.skippy.action.TOGGLE" -> context.turn(null)
        else -> Unit
    }
}
