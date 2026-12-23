package com.tmrmn.skippy

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager

// How the phone vibrates as a double tap runs its action, each button its own (Button.vibration). Prefs keep the index, so new
// ones go at the end. The first four are the phone's own effects, tuned to its motor; times in ms.
enum class Vibration(val title:Int, val effect:VibrationEffect?) {
    None(R.string.none,null),
    Tick(R.string.tick,VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)),
    Click(R.string.click,VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)),
    Thud(R.string.thud,VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)),
    Double(R.string.twice,VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)),
    Triple(R.string.triple,VibrationEffect.createWaveform(longArrayOf(0,20,80,20,80,20),-1)),
    Rise(R.string.rise,VibrationEffect.createWaveform(LongArray(6) { 40 },intArrayOf(20,45,80,125,185,255),-1)),
}
fun Context.vibration(b:Button) = Vibration.entries.getOrElse(prefs.getInt(b.vibration,0)) { Vibration.None }

// As feedback of a hardware button, so it follows Android's own vibration settings.
fun Context.vibrate(v:Vibration) = v.effect?.let {
    getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(it,VibrationAttributes.createForUsage(VibrationAttributes.USAGE_HARDWARE_FEEDBACK))
}
