@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.tmrmn.skippy

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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

// The main screen: sections Gestures, Behaviour, Extras, Permissions and About, under a notice while Skippy's service is off.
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
        // The switch only means something while Skippy can run; the notice above says how to fix that first.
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

// "Gestures": a card per button that unfolds, each on its own, to its three gestures. A gesture opens its page, its switch turns
// it on or off; the button lists those that are on. The cards are joined as a section's rows, and part while one is unfolded.
@Composable
private fun Gestures() = Column {
    val c = context()
    val open = Button.entries.map { rememberSaveable { mutableStateOf(false) } }
    val joined = open.none { it.value }
    val gap by animateDpAsState(if(joined) ListItemDefaults.SegmentedGap else 8.dp)
    Heading(string(R.string.gestures))
    Spacer(Modifier.height(ListItemDefaults.SegmentedGap))
    Button.entries.forEachIndexed { i,b ->
        val triggers = Trigger.entries.filter { it.button==b }
        var open by open[i]
        val turn by animateFloatAsState(if(open) 180f else 0f)
        if(i>0) Spacer(Modifier.height(gap))
        SegmentedListItem({ open=!open },rounded(!joined || i==0,!open && (!joined || i==Button.entries.lastIndex)),
            Modifier.semantics { if(open) collapse { open=false; true } else expand { open=true; true } },
            leadingContent={ Glyph(b.icon) },
            // It stays while unfolded, so nothing in this row moves.
            supportingContent={ Summary(triggers.filter { c.used(it) }) },
            trailingContent={ Icon(painterResource(R.drawable.ic_expand),null,Modifier.rotate(turn)) },
            colors=rowColors()) { Title(string(b.title)) }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top=ListItemDefaults.SegmentedGap),Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                triggers.forEachIndexed { i,t -> Gesture(segment(i+1,triggers.size+1),t) }
            }
        }
    }
}

// The gestures' symbols, each with its action, in one line.
@Composable
private fun Summary(used:List<Trigger>) {
    val c = context()
    val text = buildAnnotatedString {
        used.forEachIndexed { i,t ->
            if(i>0) append("\u2003")
            appendInlineContent(t.name,string(t.title))
            append("\u00A0"+string(c.action(t).title))
        }
        if(used.isEmpty()) append(onOff(false))
    }
    Text(text,maxLines=1,overflow=TextOverflow.Ellipsis,inlineContent=used.associate { t ->
        t.name to InlineTextContent(Placeholder(18.sp,18.sp,PlaceholderVerticalAlign.TextCenter)) { Icon(painterResource(t.icon),it,Modifier.fillMaxSize()) }
    })
}

// As Android's rows that both open a page and have a switch: a line between the two.
@Composable
private fun Gesture(shapes:ListItemShapes, t:Trigger) {
    val c = context()
    val nav = LocalNav.current
    val title = string(t.title)
    SegmentedListItem({ nav.open(t.page()) },shapes,
        leadingContent={ Box(Modifier.size(40.dp),Alignment.Center) { Icon(painterResource(t.icon),null) } },
        supportingContent={ Text(string(c.action(t).title)) },
        trailingContent={ Row(Modifier.height(32.dp),Arrangement.spacedBy(16.dp),Alignment.CenterVertically) {
            VerticalDivider()
            Switched(c.used(t),Modifier.semantics { contentDescription=title }) { c.prefs.edit().putBoolean(t.on,it).apply() }
        } },
        colors=rowColors()) { Title(title) }
}
