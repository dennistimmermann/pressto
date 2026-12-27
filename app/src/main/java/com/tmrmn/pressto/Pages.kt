@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.tmrmn.pressto

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// Sub-pages opened from Settings: each double tap, triple tap and long press (TriggerPage) with its Action, App and Vibration, Timing, Side Note with its Style, Position, Corners, Colours and Timeout, Off in selected apps and About; the permission page
// is in Permissions.kt.

// Plus and minus: Android's two loudspeakers look the same at the size of a text.
val Button.icon get() = if(this==Button.Up) R.drawable.ic_add else R.drawable.ic_remove

class App(val name:String, val pkg:String, val icon:ImageBitmap)

// An app's launcher icon, px across; an adaptive icon draws in the system's mask shape.
private fun Context.app(info:ActivityInfo, px:Int) = App(info.loadLabel(packageManager).toString(),info.packageName,
    Bitmap.createBitmap(px,px,Bitmap.Config.ARGB_8888).also { info.loadIcon(packageManager).apply { setBounds(0,0,px,px) }.draw(android.graphics.Canvas(it)) }.asImageBitmap())

private fun Context.launcherApps(pkg:String?=null, want:(String)->Boolean={ true }):List<App> {
    val px = (40*resources.displayMetrics.density).toInt()
    return packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg),0)
        .map { it.activityInfo }.filter { it.packageName!=packageName && want(it.packageName) }.distinctBy { it.packageName }
        .map { app(it,px) }.sortedBy { it.name.lowercase() }
}

// The app that trigger's action is about (picked()), to show.
@Composable
fun app(t:Trigger):App? {
    val c = context()
    val pkg = c.picked(t)
    return remember(pkg) { pkg?.let { c.launcherApps(it).firstOrNull() } }
}

// "Off in selected apps": every launcher app with a switch, searchable (pref "offApps", see offApps()).
@Composable
fun AppsPage() {
    val c = context()
    val off = c.offApps()
    // The whole set is written, so the default becomes explicit on the first change; getStringSet's set must not be modified.
    fun set(pkg:String, on:Boolean) = c.prefs.edit().putStringSet("offApps",off.toMutableSet().apply { if(on) add(pkg) else remove(pkg) }).apply()
    val apps by produceState<List<App>?>(null) { value = withContext(Dispatchers.IO) { c.launcherApps() } }
    var query by rememberSaveable { mutableStateOf("") }

    // Rows sit SegmentedGap apart like a Section; the items above them add their own space.
    Screen(string(R.string.off_apps),ListItemDefaults.SegmentedGap) {
        item { Note(string(R.string.apps_note)) }
        item { Search(query) { query=it } }
        val shown = apps.search(query)
        when {
            shown==null -> item { Loading() }
            shown.isEmpty() -> item { Note(string(R.string.no_apps)) }
            else -> items(shown.size,{ shown[it].pkg }) { i ->
                val a = shown[i]
                val checked = a.pkg in off
                SegmentedListItem(checked=checked,onCheckedChange={ v:Boolean -> set(a.pkg,v) },shapes=segment(i,shown.size),modifier=switch,
                    leadingContent={ Image(a.icon,null,Modifier.size(40.dp)) },trailingContent={ Switched(checked) },colors=rowColors()) { Text(a.name) }
            }
        }
    }
}

@Composable
private fun Search(query:String, set:(String)->Unit) =
    TextField(query,set,Modifier.fillMaxWidth().padding(vertical=12.dp),placeholder={ Text(string(R.string.search_apps)) },singleLine=true,
        leadingIcon={ Icon(painterResource(R.drawable.ic_search),null) },
        trailingIcon={ if(query.isNotEmpty()) IconButton({ set("") }) { Icon(painterResource(R.drawable.ic_close),string(R.string.clear_search)) } },
        shape=RoundedCornerShape(28.dp),
        colors=TextFieldDefaults.colors(focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent))
private fun List<App>?.search(query:String) = this?.filter { it.name.contains(query.trim(),true) }

@Composable
private fun Loading() = Box(Modifier.fillMaxWidth().padding(24.dp),Alignment.Center) { LoadingIndicator() }

private val centred = Modifier.fillMaxWidth().wrapContentWidth()

// Radio rows with a summary (0 for none), greyed out where can says no.
@Composable
private fun Choices(options:List<Pair<Int,Int>>, selected:Int, can:(Int)->Boolean={ true }, pick:(Int)->Unit) =
    Section(null,*options.mapIndexed { i,(title,summary) -> @Composable { s:ListItemShapes ->
        SegmentedListItem(selected=i==selected,onClick={ pick(i) },shapes=s,modifier=radio,enabled=can(i),leadingContent={ RadioButton(i==selected,null,mute,can(i)) },
            supportingContent=if(summary==0) null else { { Text(string(summary)) } },colors=rowColors()) { Text(string(title)) }
    } }.toTypedArray(),modifier=Modifier.selectableGroup())

// A double tap, triple tap or long press: its switch, which disables the rest, its action and vibration, and the app Open app opens or a media action starts when nothing plays, each
// with its list.
@Composable
fun TriggerPage(t:Trigger) {
    val c = context()
    val on = c.used(t)
    val action = c.action(t)
    val vibration = c.vibration(t)
    val (use,note) = when(t.taps) {
        2 -> R.string.use_double to R.string.double_note
        3 -> R.string.use_triple to R.string.triple_note
        else -> R.string.use_long to R.string.long_note
    }

    Screen(stringResource(R.string.pair,string(t.button.title),string(t.title))) {
        item { Press(t.button,centred,t.taps) }
        item { MainSwitch(string(use),on) { c.prefs.edit().putBoolean(t.on,it).apply() } }
        item {
            Section(null,
                { Link(it,R.drawable.ic_touch_app,string(R.string.action),string(action.title),t.page(Part.Action),on) },
                { Link(it,R.drawable.ic_vibration,string(R.string.vibration),string(vibration.title),t.page(Part.Vibration),on) },
            )
        }
        if(action.starts || action==Action.OpenApp) item {
            val app = app(t)
            Section(null,{ Link(it,if(action==Action.OpenApp) R.drawable.ic_grid_view else R.drawable.ic_music_note,string(if(action==Action.OpenApp) R.string.app else R.string.preferred),app?.name ?: string(R.string.none),t.page(Part.App),on,app?.icon) })
        }
        item { Note(string(note)) }
    }
}

// "Action": what the trigger does. Open app without an app does nothing, so it asks for one.
@Composable
fun ActionPage(t:Trigger) {
    val c = context()
    val nav = LocalNav.current
    val picked = c.action(t)

    Screen(string(R.string.action)) {
        item {
            Choices(Action.entries.map { it.title to if(c.can(it)) 0 else R.string.show_note_needs },picked.ordinal,{ c.can(Action.entries[it]) }) {
                c.prefs.edit().putString(t.pref,Action.entries[it].name).apply()
                if(Action.entries[it]==Action.OpenApp && c.picked(t)==null) nav.open(t.page(Part.App))
            }
        }
    }
}

// "App", any that Open app can start, with a search, or "Preferred app", the player a media action starts when nothing plays.
@Composable
fun PlayerPage(t:Trigger) {
    val c = context()
    val opens = c.action(t)==Action.OpenApp
    val picked = c.picked(t)
    val apps by produceState<List<App>?>(null) { value = withContext(Dispatchers.IO) { if(opens) c.launcherApps() else { val players = c.players(); c.launcherApps { it in players } } } }
    var query by rememberSaveable { mutableStateOf("") }

    // Rows as in AppsPage.
    Screen(string(if(opens) R.string.app else R.string.preferred),ListItemDefaults.SegmentedGap) {
        item { if(opens) Search(query) { query=it } else Box(Modifier.padding(bottom=12.dp)) { Note(string(R.string.preferred_note)) } }
        // None, for a player, leads the list.
        val shown = if(opens) apps.search(query) else apps?.let { listOf<App?>(null)+it }
        when {
            shown==null -> item { Loading() }
            shown.isEmpty() -> item { Note(string(R.string.no_apps)) }
            else -> items(shown.size,{ shown[it]?.pkg ?: "" }) { i ->
                val a = shown[i]
                val on = a?.pkg==picked
                SegmentedListItem(selected=on,onClick={ c.prefs.edit().putString(if(opens) t.open else t.app,a?.pkg).apply() },shapes=segment(i,shown.size),modifier=radio,leadingContent={ RadioButton(on,null,mute) },
                    supportingContent=if(a!=null) null else { { Text(string(R.string.none_summary)) } },
                    trailingContent=a?.let { { Image(it.icon,null,Modifier.size(40.dp)) } },colors=rowColors()) { Text(a?.name ?: string(R.string.none)) }
            }
        }
        if(!opens && !c.access()) item { Box(Modifier.padding(top=12.dp)) { Section(null,{ Item(it,R.drawable.ic_music_note,string(R.string.access),string(R.string.access_resume),c::openAccess) }) } }
    }
}

// "Vibration": each plays as it is picked.
@Composable
fun VibrationPage(t:Trigger) {
    val c = context()
    val picked = c.vibration(t)

    Screen(string(R.string.vibration)) {
        item {
            Choices(Vibration.entries.map { it.title to 0 },picked.ordinal) {
                c.prefs.edit().putString(t.vibration,Vibration.entries[it].name).apply()
                Vibration.entries[it].effect?.let(c::vibrate)
            }
        }
        item { Note(string(R.string.vibration_note)) }
    }
}

// "Side Note": its switch, its appearance and its behaviour, all disabled while off; the Android style has its own corners and colours. The real
// note stays out while these pages are open (ButtonService).
@Composable
fun NotePage() {
    val c = context()
    val on = c.sideNote()
    val song = c.song()
    val style = c.style()

    Screen(string(R.string.side_note),aside=true) {
        item { Noted(on,c.sideNoteAt(),c.sideNoteLeft(),centred) }
        item { MainSwitch(string(R.string.use_side_note),on) { c.prefs.edit().putBoolean("sideNote",it).apply() } }
        item {
            Section(string(R.string.appearance),*listOfNotNull<@Composable (ListItemShapes)->Unit>(
                { Link(it,R.drawable.ic_style,string(R.string.style),string(style.title),Page.Style,on) },
                { Link(it,R.drawable.ic_mobile,string(R.string.position),stringResource(R.string.place,string(if(c.sideNoteLeft()) R.string.left else R.string.right),c.sideNoteAt()),Page.Place,on) },
                if(style==Style.Bezel) { { Link(it,R.drawable.ic_rounded_corner,string(R.string.corners),stringResource(R.string.dp,c.sideNoteRadius()),Page.Corners,on) } } else null,
                if(style==Style.Bezel) { { Link(it,R.drawable.ic_palette,string(R.string.colours),string(c.colouring()),Page.Colours,on) } } else null,
            ).toTypedArray())
        }
        item {
            Section(string(R.string.behaviour),
                { Link(it,R.drawable.ic_timer,string(R.string.stay),stringResource(R.string.tenths,c.sideNoteTime()/1000f),Page.Timeout,on) },
                { SwitchRow(it,R.drawable.ic_music_note,string(R.string.song),song,string(R.string.song_summary),on) { v ->
                    c.prefs.edit().putBoolean("song",v).apply()
                    if(v && !c.access()) c.openAccess()
                } },
            )
        }
        item { Note(string(R.string.side_note_note)) }
    }
}

// Options side by side, as Kinn's light and dark.
@Composable
private fun Segments(options:List<Int>, selected:Int, pick:(Int)->Unit) = SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
    options.forEachIndexed { i,title -> SegmentedButton(i==selected,{ pick(i) },SegmentedButtonDefaults.itemShape(i,options.size)) { Text(string(title)) } }
}

// Side Note's "Style": its own look, or Android's volume panel's.
@Composable
fun StylePage() {
    val c = context()

    Screen(string(R.string.style),aside=true) {
        item { Noted(true,c.sideNoteAt(),c.sideNoteLeft(),centred) }
        item { Choices(Style.entries.map { it.title to 0 },c.style().ordinal) { c.prefs.edit().putString("sideNoteStyle",Style.entries[it].name).apply() } }
    }
}

// Side Note's "Position": its side and height, and which way its text reads.
@Composable
fun PlacePage() {
    val c = context()
    val at = c.sideNoteAt()
    val left = c.sideNoteLeft()

    Screen(string(R.string.position),aside=true) {
        item { Noted(true,at,left,centred) }
        item { Segments(listOf(R.string.left,R.string.right),if(left) 0 else 1) { c.prefs.edit().putBoolean("sideNoteLeft",it==0).apply() } }
        item {
            Section(null,
                { Adjust(string(R.string.height),at,sideNoteRange,stringResource(R.string.percent,at),string(R.string.top) to string(R.string.bottom),shape=it.shape) { v -> c.prefs.edit().putInt("sideNoteAt",v).apply() } },
                { PrefSwitch(it,R.drawable.ic_text_rotate_vertical,string(R.string.flip),"sideNoteFlip",c.sideNoteFlip()) },
            )
        }
    }
}

// Side Note's "Corners": how round its corners are.
@Composable
fun CornersPage() {
    val c = context()
    val radius = c.sideNoteRadius()

    Screen(string(R.string.corners),aside=true) {
        item { Noted(true,c.sideNoteAt(),c.sideNoteLeft(),centred) }
        item { Adjust(string(R.string.radius),radius,0..48,stringResource(R.string.dp,radius),stringResource(R.string.dp,0) to stringResource(R.string.dp,48)) { c.prefs.edit().putInt("sideNoteRadius",it).apply() } }
    }
}

// Side Note's "Timeout": how long it stays, in tenths of a second.
@Composable
fun TimeoutPage() {
    val c = context()
    val time = c.sideNoteTime()

    Screen(string(R.string.stay),aside=true) {
        item { Noted(true,c.sideNoteAt(),c.sideNoteLeft(),centred) }
        item { Adjust(string(R.string.stay),time/100,10..50,stringResource(R.string.tenths,time/1000f),stringResource(R.string.seconds,1) to stringResource(R.string.seconds,5)) { c.prefs.edit().putInt("sideNoteTime",it*100).apply() } }
    }
}

// The answers to its colours (pref "sideNoteColours", see colours()).
private val colourings = listOf(R.string.standard,R.string.wallpaper_colours,R.string.custom)
private fun Context.colouring() = colourings.getOrElse(prefs.getInt("sideNoteColours",0)) { colourings[0] }
// The answers to the swatches' mode, in the order shown, as pref "sideNoteMode" values (see swatchDark()).
private val swatchModes = listOf(R.string.light to 1,R.string.dark to 2,R.string.system to 0)

// Side Note's "Colours": white on black, the wallpaper colours' swatches in light, dark or the system's mode, or a custom ground and ink.
@Composable
fun ColoursPage() {
    val c = context()
    val prefs = c.prefs
    val mode = prefs.getInt("sideNoteColours",0)
    val swatchMode = prefs.getInt("sideNoteMode",0)
    val swatches = c.swatches(c.swatchDark(isSystemInDarkTheme()))
    val seed = prefs.getInt("sideNoteSeed",0).takeIf { it in swatches.indices } ?: 0
    val values = parts.map { (key) -> hsl.map { prefs.getInt(key+it,0) } }

    Screen(string(R.string.colours),aside=true) {
        item { Noted(true,c.sideNoteAt(),c.sideNoteLeft(),centred) }
        item {
            Choices(colourings.map { it to 0 },mode) {
                if(it==mode) return@Choices
                val e = prefs.edit().putInt("sideNoteColours",it)
                // The first Custom starts from the colours shown now; after that it keeps its own, also while unused.
                if(it==2 && !prefs.contains(parts[0].first+hsl[0])) c.colours().toList().forEachIndexed { i,colour ->
                    val f = FloatArray(3).also { f -> ColorUtils.colorToHSL(colour,f) }
                    listOf(f[0],f[1]*100,f[2]*100).forEachIndexed { j,v -> e.putInt(parts[i].first+hsl[j],v.roundToInt()) }
                }
                e.apply()
            }
        }
        if(mode==1) item { Segments(swatchModes.map { it.first },swatchModes.indexOfFirst { it.second==swatchMode }) { prefs.edit().putInt("sideNoteMode",swatchModes[it].second).apply() } }
        if(mode==1) item { Swatches(swatches.map { it.shown.map(::Color) },seed) { prefs.edit().putInt("sideNoteSeed",it).apply() } }
        if(mode==1) item { Note(string(R.string.colours_note)) }
        if(mode==2) parts.forEachIndexed { i,(key,title) ->
            item { Picker(string(title),values[i]) { j,v -> prefs.edit().putInt(key+hsl[j],v).apply() } }
        }
    }
}

// The wallpaper colours as Pixel's Wallpaper & style shows them: a circle with its primary colour on top, secondary bottom
// left and tertiary bottom right, ringed when selected.
@Composable
private fun Swatches(swatches:List<List<Color>>, selected:Int, pick:(Int)->Unit) {
    val ring = MaterialTheme.colorScheme.primary
    Surface(shape=RoundedCornerShape(28.dp),color=MaterialTheme.colorScheme.surfaceBright) {
        Row(Modifier.fillMaxWidth().padding(12.dp).selectableGroup(),Arrangement.SpaceEvenly) {
            swatches.forEachIndexed { i,(primary,secondary,tertiary) ->
                val name = stringResource(R.string.swatch,i+1)
                Canvas(Modifier.size(64.dp).clip(CircleShape).selectable(i==selected,role=Role.RadioButton) { pick(i) }
                    .semantics { contentDescription=name }) {
                    val r = size.minDimension/2
                    // Selected: a ring with a gap, and the swatch shrinks inside it.
                    val inner = if(i==selected) r-8.dp.toPx() else r-4.dp.toPx()
                    if(i==selected) drawCircle(ring,r-2.dp.toPx(),style=Stroke(2.dp.toPx()))
                    val box = Rect(center,inner)
                    drawArc(primary,180f,180f,true,box.topLeft,box.size)
                    drawArc(secondary,90f,90f,true,box.topLeft,box.size)
                    drawArc(tertiary,0f,90f,true,box.topLeft,box.size)
                }
            }
        }
    }
}

// Custom colour: hue, saturation and lightness in one card, under its title. Each track shows where its slider leads (a
// rainbow, grey to the colour, black through the colour to white), so the ends need no labels.
@Composable
private fun Picker(title:String, values:List<Int>, change:(Int,Int)->Unit) {
    val (h,s,l) = values.map { it.toFloat() }
    fun hsl(h:Float,s:Float,l:Float) = Color.hsl(h.coerceIn(0f,360f),s/100,l/100)
    val tracks = listOf(
        (0..12).map { hsl(it*30f,100f,50f) },
        listOf(hsl(h,0f,l),hsl(h,100f,l)),
        listOf(hsl(h,s,0f),hsl(h,s,50f),hsl(h,s,100f)))
    val titles = listOf(R.string.hue,R.string.saturation,R.string.lightness)
    Surface(shape=RoundedCornerShape(28.dp),color=MaterialTheme.colorScheme.surfaceBright) {
        Column(Modifier.padding(18.dp),Arrangement.spacedBy(4.dp)) {
            Text(title,style=MaterialTheme.typography.titleMedium)
            values.forEachIndexed { i,value ->
                val title = string(titles[i])
                val shown = stringResource(if(i==0) R.string.degrees else R.string.percent,value)
                Row {
                    Text(title,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
                    Text(shown,color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium)
                }
                // Follows the finger itself, as in Adjust.
                var drag by remember { mutableStateOf<Float?>(null) }
                // The gradient is drawn behind a slider whose own track is clear.
                Box(contentAlignment=Alignment.Center) {
                    Box(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(8.dp)).background(Brush.horizontalGradient(tracks[i])))
                    Slider(drag ?: value.toFloat(),{ drag=it; it.roundToInt().let { v -> if(v!=value) change(i,v) } },
                        Modifier.semantics { contentDescription=title; stateDescription=shown },
                        valueRange=0f..if(i==0) 360f else 100f,onValueChangeFinished={ drag=null },
                        colors=SliderDefaults.colors(activeTrackColor=Color.Transparent,inactiveTrackColor=Color.Transparent))
                }
            }
        }
    }
}

// "Timing": the pause after changing the volume, and how quickly to tap.
@Composable
fun TimingPage() {
    val c = context()

    Screen(string(R.string.timing)) {
        item { Press(Button.Up,centred) }
        item {
            val pause = c.pause()
            Adjust(string(R.string.hold_off),pause,0..5,stringResource(R.string.seconds,pause),stringResource(R.string.seconds,0) to stringResource(R.string.seconds,5),steps=4) { c.prefs.edit().putInt("pause",it).apply() }
        }
        item { Adjust(string(R.string.gap),c.gap(),100..400,stringResource(R.string.ms,c.gap()),string(R.string.quick) to string(R.string.relaxed)) { c.prefs.edit().putInt("gap",it).apply() } }
        item { Note(string(R.string.timing_note)) }
    }
}

// A number's card, as Kinn's: title and value, the slider, and its ends' names below; steps as Slider's (stops between the ends).
@Composable
private fun Adjust(title:String, value:Int, range:IntRange, shown:String, ends:Pair<String,String>, steps:Int=0, shape:Shape=RoundedCornerShape(28.dp), change:(Int)->Unit) {
    val colors = MaterialTheme.colorScheme
    // The thumb follows the finger itself; saved values snap to whole ones.
    var drag by remember { mutableStateOf<Float?>(null) }
    Surface(shape=shape,color=colors.surfaceBright) {
        Column(Modifier.padding(18.dp),Arrangement.spacedBy(12.dp)) {
            Row {
                Text(title,Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge)
                Text(shown,color=colors.primary,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.bodyLarge)
            }
            Slider(drag ?: value.toFloat(),{ drag=it; it.roundToInt().let { v -> if(v!=value) change(v) } },
                Modifier.semantics { contentDescription=title; stateDescription=shown },
                valueRange=range.first.toFloat()..range.last.toFloat(),steps=steps,onValueChangeFinished={ drag=null })
            Row {
                Text(ends.first,Modifier.weight(1f),colors.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                Text(ends.second,color=colors.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}

// Third-party parts Pressto ships (THIRD_PARTY_NOTICES.md): title, notice, and licence name and text; each opens its notice
// with the licence text. Their texts stay English (legal notices), so they are untranslatable resources.
private val apacheLicence = R.string.apache to R.raw.apache
private val notices = listOf(
    Triple(R.string.notice_symbols,R.string.notice_symbols_text,apacheLicence),
    Triple(R.string.notice_androidx,R.string.notice_androidx_text,apacheLicence),
    Triple(R.string.notice_material,R.string.notice_material_text,apacheLicence),
    Triple(R.string.notice_kotlin,R.string.notice_kotlin_text,apacheLicence),
    Triple(R.string.notice_manrope,R.string.notice_manrope_text,R.string.ofl to R.raw.ofl),
)

@Composable
fun AboutPage() {
    val c = context()
    // Title and text of the licence dialog, when open.
    var open by remember { mutableStateOf<Pair<String,String>?>(null) }
    // Five taps on Version play the arrival (Arrival.kt).
    var taps by remember { mutableIntStateOf(0) }
    if(taps>=5) LaunchedEffect(Unit) { Arrival.play(c); taps=0 }
    // Joins hard-wrapped lines so the text reflows; blank lines stay.
    fun raw(id:Int) = c.resources.openRawResource(id).bufferedReader().use { it.readText() }.replace(Regex("(?<!\\n)\\n(?!\\n)[ \\t]*")," ")

    Screen(string(R.string.about)) {
        item {
            Section(null,
                { Item(it,null,string(R.string.version),stringResource(R.string.version_build,c.version,c.build),{ taps++ }) },
                { Item(it,null,string(R.string.made_by)) },
            )
        }
        // Debug build only, so not translated: onboarding from the start. Android closes the app.
        if(c.packageName.endsWith(".debug")) item {
            Section(null,{ Item(it,null,"Reset","Deletes all settings and starts onboarding again. Android closes the app.",{
                c.getSystemService(ActivityManager::class.java).clearApplicationUserData()
            }) })
        }
        item {
            Section(string(R.string.acknowledgements),*notices.map { (title,notice,licence) -> @Composable { s:ListItemShapes ->
                val name = string(title)
                val text = string(notice)
                val kind = string(licence.first)
                Item(s,null,name,kind,{ open = name to text+"\n\n"+kind+"\n"+raw(licence.second) })
            } }.toTypedArray())
        }
    }

    val (title,text) = open ?: return
    AlertDialog({ open=null },{ TextButton({ open=null }) { Text(string(R.string.close)) } },title={ Text(title) },
        text={ Text(text,Modifier.verticalScroll(rememberScrollState()),style=MaterialTheme.typography.bodySmall) })
}
