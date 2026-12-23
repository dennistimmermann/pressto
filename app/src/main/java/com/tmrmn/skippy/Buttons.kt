package com.tmrmn.skippy

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.view.accessibility.AccessibilityEvent

// The settings, all that Android's backup takes (res/xml/data_extraction_rules.xml); local holds what belongs to this phone.
val Context.prefs get() = getSharedPreferences("skippy",0)
val Context.local get() = getSharedPreferences("local",0)
fun Context.on() = prefs.getBoolean("on",true)

// Apps in which Skippy leaves the buttons alone: by default the camera apps, whose shutter they are.
fun Context.offApps():Set<String> = prefs.getStringSet("offApps",null)
    ?: packageManager.queryIntentActivities(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),0).map { it.activityInfo.packageName }.toSet()

class ButtonService:AccessibilityService() {
    override fun onAccessibilityEvent(e:AccessibilityEvent) {}
    override fun onInterrupt() {}
}
