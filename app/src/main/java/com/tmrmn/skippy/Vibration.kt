package com.tmrmn.skippy

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager

// Steps of ms to strength (0 to 255).
private fun wave(vararg steps:Pair<Int,Int>) =
    VibrationEffect.createWaveform(LongArray(steps.size) { steps[it].first.toLong() },IntArray(steps.size) { steps[it].second },-1)

// How the phone vibrates as a double or triple tap runs its action, each its own (Trigger.vibration). They differ in rhythm and swell:
// single buzzes of different strength feel alike. Prefs keep the index, so new ones go at the end once released.
enum class Vibration(val title:Int, val effect:VibrationEffect?) {
    None(R.string.none,null),
    Heartbeat(R.string.heartbeat,wave(30 to 150,90 to 0,45 to 255,330 to 0,30 to 150,90 to 0,45 to 255)),
    Gallop(R.string.gallop,wave(20 to 130,60 to 0,20 to 130,60 to 0,40 to 255,150 to 0,20 to 130,60 to 0,20 to 130,60 to 0,40 to 255)),
    // Shave and a haircut, two bits.
    Knock(R.string.knock,wave(25 to 255,175 to 0,25 to 160,75 to 0,25 to 160,75 to 0,25 to 255,175 to 0,25 to 200,375 to 0,25 to 255,175 to 0,25 to 255)),
    Double(R.string.twice,wave(20 to 255,100 to 0,20 to 255)),
    Triple(R.string.triple,wave(20 to 255,80 to 0,20 to 255,80 to 0,20 to 255)),
    Rise(R.string.rise,wave(60 to 20,60 to 45,60 to 80,60 to 125,60 to 185,60 to 255)),
    Fall(R.string.fall,wave(60 to 255,60 to 185,60 to 125,60 to 80,60 to 45,60 to 20)),
    Bounce(R.string.bounce,wave(40 to 255,220 to 0,30 to 190,150 to 0,25 to 130,95 to 0,20 to 90,55 to 0,15 to 65,30 to 0,15 to 45)),
    Purr(R.string.purr,wave(70 to 30,70 to 70,70 to 110,70 to 70,70 to 30,70 to 70,70 to 110,70 to 70,70 to 30,70 to 70,70 to 110,70 to 70,70 to 30)),
    // Whistles up, bursts and crackles.
    Firework(R.string.firework,wave(50 to 15,50 to 30,50 to 50,50 to 75,50 to 100,180 to 0,90 to 255,110 to 0,
        12 to 120,45 to 0,10 to 80,70 to 0,12 to 140,35 to 0,10 to 60,80 to 0,10 to 90,60 to 0,10 to 40)),
    // Chuffs in fours, faster and faster.
    Train(R.string.train,wave(35 to 220,155 to 0,25 to 110,145 to 0,25 to 110,130 to 0,25 to 110,115 to 0,
        35 to 240,100 to 0,25 to 120,85 to 0,25 to 120,70 to 0,25 to 120,60 to 0,
        35 to 255,50 to 0,25 to 130,45 to 0,25 to 130,40 to 0,25 to 130)),
}
fun Context.vibration(t:Trigger) = Vibration.entries.getOrElse(prefs.getInt(t.vibration,0)) { Vibration.None }

// As feedback of a hardware button, so it follows Android's own vibration settings.
fun Context.vibrate(v:Vibration) = v.effect?.let {
    getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(it,VibrationAttributes.createForUsage(VibrationAttributes.USAGE_HARDWARE_FEEDBACK))
}
