package com.tmrmn.pressto

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings

// What Pressto needs, Accessibility, and what the user agreed to, without any UI.
object Setup {
    // Bump when the disclosure text changes materially, so users are asked again (Play wants consent to the current text).
    const val disclosure = 1

    fun done(c:Context) = consented(c) && enabled(c)

    // Onboarding is over once finished, or with nothing left to do; access lost later never starts it again (Settings says
    // what is missing). A newer disclosure opens Agree alone (Main).
    fun onboarded(c:Context) = c.local.getBoolean("onboarded",false) || done(c)
    fun finish(c:Context) = c.local.edit().putBoolean("onboarded",true).apply()

    // Accessibility already on but no consent to the current text (e.g. enabled over adb, or the text changed): onboarding,
    // Agree and the permission page ask for consent only ("Agree and continue"), without a trip to Settings.
    fun consentOnly(c:Context) = !consented(c) && enabled(c)

    fun consented(c:Context) = c.local.getInt("consent",0)>=disclosure
    fun consent(c:Context) = c.local.edit().putInt("consent",disclosure).apply()

    // An app can't open its own accessibility-service page (that needs a system permission), so this opens the list
    // with Pressto's entry highlighted; the extras are Settings' own deep-link arguments and are ignored elsewhere.
    fun open(c:Context) = c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        val key=ComponentName(c,ButtonService::class.java).flattenToString()
        putExtra(":settings:fragment_args_key",key)
        putExtra(":settings:show_fragment_args",Bundle().apply { putString(":settings:fragment_args_key",key) })
    })

    // The setting, not AccessibilityManager's list: that one lacks Pressto until Android reconnects the service after an update.
    // On counts even before consent is recorded (onboarding asks for that).
    fun enabled(c:Context) = Settings.Secure.getString(c.contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        .split(':').any { ComponentName.unflattenFromString(it)==ComponentName(c,ButtonService::class.java) }
}
