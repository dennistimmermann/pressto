@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.tmrmn.skippy

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// Sub-pages opened from Settings: Volume up and Volume down (ButtonPage) with their Action, Preferred app and Vibration, Timing, Side Note, Off in selected apps and About; the permission page
// is in Permissions.kt.

val Button.icon get() = if(this==Button.Up) R.drawable.ic_volume_up else R.drawable.ic_volume_down

private class App(val name:String, val pkg:String, val icon:ImageBitmap)

// An app's launcher icon, px across; an adaptive icon draws in the system's mask shape.
private fun Context.app(info:ActivityInfo, px:Int) = App(info.loadLabel(packageManager).toString(),info.packageName,
    Bitmap.createBitmap(px,px,Bitmap.Config.ARGB_8888).also { info.loadIcon(packageManager).apply { setBounds(0,0,px,px) }.draw(Canvas(it)) }.asImageBitmap())

private fun Context.launcherApps(want:(String)->Boolean={ true }):List<App> {
    val px = (40*resources.displayMetrics.density).toInt()
    return packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
        .map { it.activityInfo }.filter { it.packageName!=packageName && want(it.packageName) }.distinctBy { it.packageName }
        .map { app(it,px) }.sortedBy { it.name.lowercase() }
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
        item {
            TextField(query,{ query=it },Modifier.fillMaxWidth().padding(vertical=12.dp),placeholder={ Text(string(R.string.search_apps)) },singleLine=true,
                leadingIcon={ Icon(painterResource(R.drawable.ic_search),null) },
                trailingIcon={ if(query.isNotEmpty()) IconButton({ query="" }) { Icon(painterResource(R.drawable.ic_close),string(R.string.clear_search)) } },
                shape=RoundedCornerShape(28.dp),
                colors=TextFieldDefaults.colors(focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent))
        }
        val shown = apps?.filter { it.name.contains(query.trim(),true) }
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
private fun Loading() = Box(Modifier.fillMaxWidth().padding(24.dp),Alignment.Center) { LoadingIndicator() }

private val centred = Modifier.fillMaxWidth().wrapContentWidth()

// Radio rows with a summary (0 for none).
@Composable
private fun Choices(options:List<Pair<Int,Int>>, selected:Int, pick:(Int)->Unit) =
    Section(null,*options.mapIndexed { i,(title,summary) -> @Composable { s:ListItemShapes ->
        SegmentedListItem(selected=i==selected,onClick={ pick(i) },shapes=s,modifier=radio,leadingContent={ RadioButton(i==selected,null,mute) },
            supportingContent=if(summary==0) null else { { Text(string(summary)) } },colors=rowColors()) { Text(string(title)) }
    } }.toTypedArray(),modifier=Modifier.selectableGroup())

// "Volume up" and "Volume down": the button's action, the app a media action starts when nothing plays, and vibration, each with its list. Plain volume
// runs nothing that could vibrate.
@Composable
fun ButtonPage(b:Button) {
    val c = context()
    val action = c.action(b)
    val vibration = c.vibration(b)

    Screen(string(b.title)) {
        item { Press(b,centred) }
        item {
            val app = c.preferred(b)?.let { c.packageManager.run { getApplicationLabel(getApplicationInfo(it,0)).toString() } }
            Section(null,*listOfNotNull<@Composable (ListItemShapes)->Unit>(
                { Link(it,R.drawable.ic_touch_app,string(R.string.action),string(action.title),if(b==Button.Up) Page.UpAction else Page.DownAction) },
                if(action.media==0) null else { { Link(it,R.drawable.ic_music_note,string(R.string.preferred),app ?: string(R.string.none),if(b==Button.Up) Page.UpApp else Page.DownApp) } },
                { Link(it,R.drawable.ic_vibration,string(R.string.vibration),string(vibration.title),if(b==Button.Up) Page.UpVibration else Page.DownVibration,action!=Action.Volume) },
            ).toTypedArray())
        }
        item { Note(string(R.string.double_note)) }
    }
}

// A button's "Action": what a double tap does.
@Composable
fun ActionPage(b:Button) {
    val c = context()
    val picked = c.action(b)

    Screen(string(R.string.action)) {
        item {
            Choices(Action.entries.map { it.title to if(it==Action.Volume) R.string.volume_summary else 0 },picked.ordinal) {
                c.prefs.edit().putInt(b.pref,it).apply()
            }
        }
    }
}

// A button's "Preferred app": the player its media action starts when nothing plays.
@Composable
fun PlayerPage(b:Button) {
    val c = context()
    val picked = c.preferred(b)
    val apps by produceState<List<App>?>(null) { value = withContext(Dispatchers.IO) { val players = c.players(); c.launcherApps { it in players } } }

    Screen(string(R.string.preferred)) {
        item { Note(string(R.string.preferred_note)) }
        val shown = apps
        if(shown==null) item { Loading() }
        else item {
            Section(null,*(listOf<App?>(null)+shown).map { a -> @Composable { s:ListItemShapes ->
                val on = a?.pkg==picked
                SegmentedListItem(selected=on,onClick={ c.prefs.edit().putString(b.app,a?.pkg).apply() },shapes=s,modifier=radio,leadingContent={ RadioButton(on,null,mute) },
                    supportingContent=if(a!=null) null else { { Text(string(R.string.none_summary)) } },
                    trailingContent=a?.let { { Image(it.icon,null,Modifier.size(40.dp)) } },colors=rowColors()) { Text(a?.name ?: string(R.string.none)) }
            } }.toTypedArray(),modifier=Modifier.selectableGroup())
        }
        if(!c.access()) item { Section(null,{ Item(it,R.drawable.ic_music_note,string(R.string.access),string(R.string.access_resume),c::openAccess) }) }
    }
}

// A button's "Vibration": each plays as it is picked.
@Composable
fun VibrationPage(b:Button) {
    val c = context()
    val picked = c.vibration(b)

    Screen(string(R.string.vibration)) {
        item {
            Choices(Vibration.entries.map { it.title to 0 },picked.ordinal) {
                c.prefs.edit().putInt(b.vibration,it).apply()
                c.vibrate(Vibration.entries[it])
            }
        }
        item { Note(string(R.string.vibration_note,string(b.title))) }
    }
}

// "Side Note": its switch and height, disabled while off; the real note shows as either changes (ButtonService).
@Composable
fun NotePage() {
    val c = context()
    val on = c.sideNote()
    val at = c.sideNoteAt()
    val left = c.sideNoteLeft()

    Screen(string(R.string.side_note)) {
        item { Noted(on,at,left,centred) }
        item { MainSwitch(string(R.string.use_side_note),on) { c.prefs.edit().putBoolean("sideNote",it).apply() } }
        // Its side, as Kinn's light and dark.
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(R.string.left,R.string.right).forEachIndexed { i,title ->
                    SegmentedButton(left==(i==0),{ c.prefs.edit().putBoolean("sideNoteLeft",i==0).apply() },SegmentedButtonDefaults.itemShape(i,2),enabled=on) { Text(string(title)) }
                }
            }
        }
        item { Adjust(string(R.string.position),at,sideNoteRange,stringResource(R.string.percent,at),string(R.string.top) to string(R.string.bottom),enabled=on) { c.prefs.edit().putInt("sideNoteAt",it).apply() } }
        item {
            val song = c.song()
            Section(null,{ PrefSwitch(it,R.drawable.ic_text_rotate_vertical,string(R.string.flip),"sideNoteFlip",c.sideNoteFlip(),enabled=on) },{ SwitchRow(it,R.drawable.ic_music_note,string(R.string.song),song,string(R.string.song_summary),on) { v ->
                c.prefs.edit().putBoolean("song",v).apply()
                if(v && !c.access()) c.openAccess()
            } })
        }
        item { Note(string(R.string.side_note_note)) }
    }
}

// "Timing": how quickly to tap, whether to wait for a third press, and the pause after changing the volume.
@Composable
fun TimingPage() {
    val c = context()

    Screen(string(R.string.timing)) {
        item { Press(Button.Up,centred) }
        item { Adjust(string(R.string.gap),c.gap(),100..400,stringResource(R.string.ms,c.gap()),string(R.string.quick) to string(R.string.relaxed)) { c.prefs.edit().putInt("gap",it).apply() } }
        item { Section(null,{ PrefSwitch(it,R.drawable.ic_touch_app,string(R.string.third),"third",c.third(),string(R.string.third_summary)) }) }
        item {
            val pause = c.pause()
            Adjust(string(R.string.hold_off),pause,0..5,if(pause==0) string(R.string.off) else stringResource(R.string.seconds,pause),
                string(R.string.off) to stringResource(R.string.seconds,5),string(R.string.hold_off_summary),steps=4) { c.prefs.edit().putInt("pause",it).apply() }
        }
        item { Note(string(R.string.timing_note)) }
    }
}

// A number's card, as Kinn's: title and value, the slider, and its ends' names below; steps as Slider's (stops between the ends).
@Composable
private fun Adjust(title:String, value:Int, range:IntRange, shown:String, ends:Pair<String,String>, summary:String?=null, enabled:Boolean=true, steps:Int=0, change:(Int)->Unit) {
    val colors = MaterialTheme.colorScheme
    // The thumb follows the finger itself; saved values snap to whole ones.
    var drag by remember { mutableStateOf<Float?>(null) }
    Surface(shape=RoundedCornerShape(28.dp),color=colors.surfaceBright) {
        Column(Modifier.padding(18.dp).alpha(if(enabled) 1f else .38f),Arrangement.spacedBy(12.dp)) {
            Row {
                Text(title,Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge)
                Text(shown,color=colors.primary,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.bodyLarge)
            }
            if(summary!=null) Text(summary,color=colors.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium)
            Slider(drag ?: value.toFloat(),{ drag=it; it.roundToInt().let { v -> if(v!=value) change(v) } },
                Modifier.semantics { contentDescription=title; stateDescription=shown },enabled,
                valueRange=range.first.toFloat()..range.last.toFloat(),steps=steps,onValueChangeFinished={ drag=null })
            Row {
                Text(ends.first,Modifier.weight(1f),colors.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                Text(ends.second,color=colors.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}

// Third-party parts Skippy ships (THIRD_PARTY_NOTICES.md): title, notice, and licence name and text; each opens its notice
// with the licence text. Their texts stay English (legal notices), so they are untranslatable resources.
private val apacheLicence = R.string.apache to R.raw.apache
private val notices = listOf(
    Triple(R.string.notice_symbols,R.string.notice_symbols_text,apacheLicence),
    Triple(R.string.notice_androidx,R.string.notice_androidx_text,apacheLicence),
    Triple(R.string.notice_kotlin,R.string.notice_kotlin_text,apacheLicence),
    Triple(R.string.notice_unbounded,R.string.notice_unbounded_text,R.string.ofl to R.raw.ofl),
)

@Composable
fun AboutPage() {
    val c = context()
    // Title and text of the licence dialog, when open.
    var open by remember { mutableStateOf<Pair<String,String>?>(null) }
    // Joins hard-wrapped lines so the text reflows; blank lines stay.
    fun raw(id:Int) = c.resources.openRawResource(id).bufferedReader().use { it.readText() }.replace(Regex("(?<!\\n)\\n(?!\\n)[ \\t]*")," ")

    Screen(string(R.string.about)) {
        item {
            Section(null,
                { Item(it,null,string(R.string.version),stringResource(R.string.version_build,c.version,c.build)) },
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
