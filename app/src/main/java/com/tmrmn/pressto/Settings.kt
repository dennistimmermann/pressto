@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.tmrmn.pressto

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The main screen: sections Gestures, Behaviour, Extras, Permissions and About, under a notice while Pressto's service is off.
@Composable
fun Settings() {
    val c = context()
    val nav = LocalNav.current
    val colors = MaterialTheme.colorScheme
    val service = Setup.enabled(c)
    val apps = c.offApps().size

    Screen(string(R.string.app_name),lockup=true) {
        if(!service) item {
            Notice(string(R.string.off_title),string(R.string.off_text),
                colors.errorContainer,colors.onErrorContainer,string(R.string.turn_on)) { turnOn(c,nav) }
        }
        // The switch only means something while Pressto can run; the notice above says how to fix that first.
        if(service) item { MainSwitch(string(R.string.use),c.on()) { c.turn(it) } }
        item { Gestures() }
        item {
            Section(string(R.string.behaviour),
                { Link(it,R.drawable.ic_timer,string(R.string.timing),string(R.string.timing_summary),Page.Timing) },
                { Link(it,R.drawable.ic_grid_view,string(R.string.off_apps),if(apps==0) string(R.string.none) else pluralStringResource(R.plurals.apps,apps,apps),Page.Apps) },
            )
        }
        item { Section(string(R.string.extras),{ Link(it,R.drawable.ic_label,string(R.string.side_note),onOff(c.sideNote()),Page.Note) }) }
        item {
            Section(string(R.string.permissions),
                { Link(it,R.drawable.ic_shield,string(R.string.accessibility),onOff(service),Page.Access) },
                { Item(it,R.drawable.ic_music_note,string(R.string.access),onOff(c.access()),c::openAccess) },
            )
        }
        item {
            Section(string(R.string.about),
                { Link(it,R.drawable.ic_info,string(R.string.about_app),stringResource(R.string.version_summary,c.version),Page.About) },
            )
        }
    }
}

val Trigger.title get() = when(taps) { 2 -> R.string.double_tap; 3 -> R.string.triple_tap; else -> R.string.long_press }
private val Trigger.icon get() = when(taps) { 2 -> R.drawable.ic_double; 3 -> R.drawable.ic_triple; else -> R.drawable.ic_long }

// "Gestures": a card per gesture that unfolds, each on its own, to the two buttons. A button opens its page, its switch turns
// it on or off; the gesture lists those that are on. The cards sit closer than sections do, as a group.
@Composable
private fun Gestures() = Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
    val c = context()
    Heading(string(R.string.gestures))
    Trigger.entries.groupBy { it.taps }.values.forEach { triggers -> Column {
        // The first starts unfolded, to show what is inside the others.
        var open by rememberSaveable { mutableStateOf(triggers[0]==Trigger.entries[0]) }
        val turn by animateFloatAsState(if(open) 180f else 0f)
        SegmentedListItem({ open=!open },segment(0,if(open) triggers.size+1 else 1),
            Modifier.semantics { if(open) collapse { open=false; true } else expand { open=true; true } },
            leadingContent={ Glyph(triggers[0].icon) },
            // It stays while unfolded, so nothing in this row moves.
            supportingContent={ Summary(triggers.filter { c.used(it) }) },
            trailingContent={ Icon(painterResource(R.drawable.ic_expand),null,Modifier.rotate(turn)) },
            colors=rowColors()) { Title(string(triggers[0].title)) }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top=ListItemDefaults.SegmentedGap),Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                triggers.forEachIndexed { i,t -> Gesture(segment(i+1,triggers.size+1),t) }
            }
        }
    } }
}

// The actions in one line, each after its button's symbol, if wanted, and before the icon of the app it is about.
@Composable
private fun Summary(used:List<Trigger>, symbols:Boolean=true) {
    val c = context()
    val apps = used.map { app(it) }
    val text = buildAnnotatedString {
        used.forEachIndexed { i,t ->
            if(i>0) append(", ")
            if(symbols) {
                appendInlineContent(t.name,string(t.button.title))
                append("\u00A0")
            }
            append(string(c.action(t).title))
            apps[i]?.let {
                append("\u00A0")
                appendInlineContent(t.app,it.name)
            }
        }
        if(used.isEmpty()) append(onOff(false))
    }
    val inline = used.flatMapIndexed { i,t -> listOf(
        t.name to inline { Icon(painterResource(t.button.icon),it,Modifier.fillMaxSize()) },
        t.app to inline { name -> apps[i]?.let { Image(it.icon,name,Modifier.fillMaxSize()) } },
    ) }.toMap()
    Text(text,maxLines=1,overflow=TextOverflow.Ellipsis,inlineContent=inline)
}
private fun inline(content:@Composable (String)->Unit) = InlineTextContent(Placeholder(18.sp,18.sp,PlaceholderVerticalAlign.TextCenter),content)

// As Android's rows that both open a page and have a switch: a line between the two.
@Composable
private fun Gesture(shapes:ListItemShapes, t:Trigger) {
    val c = context()
    val nav = LocalNav.current
    val title = string(t.button.title)
    val name = stringResource(R.string.pair,string(t.title),title)
    SegmentedListItem({ nav.open(t.page()) },shapes,
        leadingContent={ Box(Modifier.size(40.dp),Alignment.Center) { Icon(painterResource(t.button.icon),null) } },
        supportingContent={ Summary(listOf(t),false) },
        trailingContent={ Row(Modifier.height(32.dp),Arrangement.spacedBy(16.dp),Alignment.CenterVertically) {
            VerticalDivider()
            Switched(c.used(t),Modifier.semantics { contentDescription=name }) { c.prefs.edit().putBoolean(t.on,it).apply() }
        } },
        colors=rowColors()) { Title(title) }
}
