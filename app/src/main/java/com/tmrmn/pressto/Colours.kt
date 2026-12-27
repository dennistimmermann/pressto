package com.tmrmn.pressto

import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.R.color as system
import android.view.ContextThemeWrapper
import android.view.WindowManager
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.core.graphics.ColorUtils
import com.google.android.material.R as M
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions
import com.google.android.material.color.MaterialColors
import kotlin.math.abs
import kotlin.math.min

// Material roles (public theme attributes) a "Wallpaper colours" swatch takes its colours from. Material's dynamic colours
// expose no fixed roles for a seed, so these are roles whose tones don't depend on the seed (tones in comments).
private object Role {
    val dark = M.attr.colorOnPrimary to android.R.attr.colorPrimary  // ground 20, ink 80: calmer than the container pair (a content-based seed's own tone)
    val light = M.attr.colorPrimaryInverse to M.attr.colorOnSurface  // ground 80, ink 10
    // The swatch's lower right quadrant; the top half is the ground and the lower left the ink, so it shows what the note gets.
    val accent = M.attr.colorTertiaryContainer
    const val apart = 15f    // seeds closer in hue (degrees) are one swatch
}

// A swatch of "Wallpaper colours" in light or dark mode: the note's (ground, ink) and its quadrants' colours.
class Swatch(val look:Pair<Int,Int>, val shown:List<Int>)
// By dark mode, with what they were computed from; a new wallpaper or system theme changes the key.
private val computed = HashMap<Boolean,Pair<List<Any?>,List<Swatch>>>()

// The first swatch is the system's own theme (Material's dynamic colours without a seed, so it matches exactly); then one
// per distinct seed of the wallpaper, through Material's content-based dynamic colours.
fun Context.swatches(dark:Boolean):List<Swatch> {
    val wallpaper = getSystemService(WallpaperManager::class.java).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
    val system = getColor(android.R.color.system_accent1_500)
    val key = listOf(wallpaper,system)
    computed[dark]?.takeIf { it.first==key }?.let { return it.second }

    fun hue(c:Int) = FloatArray(3).also { ColorUtils.colorToM3HCT(c,it) }[0]
    val seeds = wallpaper?.run { listOfNotNull(primaryColor,secondaryColor,tertiaryColor) }.orEmpty().map { it.toArgb() }
        .fold(listOf(system)) { kept,s -> if(kept.all { abs(hue(it)-hue(s)).let { d -> min(d,360-d) }>=Role.apart }) kept+s else kept }.drop(1)
    val mode = Configuration(resources.configuration).apply {
        uiMode = uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or if(dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO }
    val base = ContextThemeWrapper(createConfigurationContext(mode),M.style.Theme_Material3_DayNight)
    val (ground,ink) = if(dark) Role.dark else Role.light
    return (listOf(null)+seeds).map { seed ->
        val c = DynamicColors.wrapContextIfAvailable(base,DynamicColorsOptions.Builder().apply { seed?.let { setContentBasedSource(it) } }.build())
        fun role(attr:Int) = MaterialColors.getColor(c,attr,0)
        Swatch(role(ground) to role(ink),listOf(role(ground),role(ink),role(Role.accent)))
    }.also { computed[dark] = key to it }
}

// Whether the swatches show dark mode: pref "sideNoteMode" 0 follows the system (dark), 1 light, 2 dark.
fun Context.swatchDark(dark:Boolean) = when(prefs.getInt("sideNoteMode",0)) { 1 -> false; 2 -> true; else -> dark }

// Side Note's ground and ink (its text and symbols). Pref "sideNoteColours": 0 white on black, 1 the wallpaper colours' swatch at
// pref "sideNoteSeed" (the system's theme when out of range), 2 custom from each part's "<part>Hue" (°), "<part>Sat" and
// "<part>Light" (%) prefs.
val parts = listOf("sideNoteGround" to R.string.ground,"sideNoteInk" to R.string.ink)
val hsl = listOf("Hue","Sat","Light")
fun Context.colours(dark:Boolean=resources.configuration.isNightModeActive):Pair<Int,Int> = when(prefs.getInt("sideNoteColours",0)) {
    1 -> swatches(swatchDark(dark)).let { it.getOrElse(prefs.getInt("sideNoteSeed",0)) { _ -> it[0] } }.look
    2 -> parts.map { (part) -> hsl.map { prefs.getInt(part+it,0) }.let { (h,s,l) -> ColorUtils.HSLToColor(floatArrayOf(h.toFloat(),s/100f,l/100f)) } }
        .let { (ground,ink) -> ground to ink }
    else -> Color.BLACK to Color.WHITE
}

// Side Note's colours in the Android style, the system's own from the wallpaper as its volume panel has them: the ground, the text, the
// button and its symbol, the progress's rest. From Android 17 its ground is see-through over a blur, or where Android can't blur, such as
// in battery saver, SystemUI's solid colours for that (volume_dialog_view_background_blur_fallback).
// Its opacity is measured on Android 17 QPR2.
class Panel(val ground:Int, val ink:Int, val accent:Int, val mark:Int, val track:Int)
fun Context.panel(dark:Boolean=resources.configuration.isNightModeActive, blur:Boolean=false):Panel {
    fun pick(light:Int, night:Int) = getColor(if(dark) night else light)
    val ground = when {
        blur -> ColorUtils.setAlphaComponent(pick(system.system_accent1_100,system.system_accent1_800),if(dark) 179 else 230)
        Build.VERSION.SDK_INT>=37 -> pick(system.system_accent1_200,system.system_accent1_800)
        else -> pick(system.system_surface_light,system.system_surface_dark)
    }
    return Panel(ground,pick(system.system_on_surface_light,system.system_on_surface_dark),pick(system.system_primary_light,system.system_primary_dark),
        pick(system.system_on_primary_light,system.system_on_primary_dark),pick(system.system_surface_container_highest_light,system.system_surface_container_highest_dark))
}

@ChecksSdkIntAtLeast(api=37)
fun Context.blurs() = Build.VERSION.SDK_INT>=37 && getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled
