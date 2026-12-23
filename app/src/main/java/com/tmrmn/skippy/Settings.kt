@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.tmrmn.skippy

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.dp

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
        item { Press(null,Modifier.fillMaxWidth().wrapContentWidth().size(220.dp)) }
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

private val Trigger.title get() = when(taps) { 2 -> R.string.double_tap; 3 -> R.string.triple_tap; else -> R.string.long_press }
private val Trigger.icon get() = when(taps) { 2 -> R.drawable.ic_double; 3 -> R.drawable.ic_triple; else -> R.drawable.ic_long }

// "Gestures": one group with a row per button that unfolds, each on its own, to its three gestures. A gesture opens its page,
// its switch turns it on or off; folded, the button lists those that are on.
@Composable
private fun Gestures() = Column(verticalArrangement=Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
    val c = context()
    Heading(string(R.string.gestures))
    Button.entries.forEach { b ->
        val triggers = Trigger.entries.filter { it.button==b }
        val last = b==Button.entries.last()
        var open by rememberSaveable { mutableStateOf(b==Button.Up) }
        val turn by animateFloatAsState(if(open) 180f else 0f)
        val used = triggers.filter { c.used(it) }.map { stringResource(R.string.gesture_summary,string(it.title),string(c.action(it).title)) }
        // Only the ends of the group are round: 0 of 3 is its first row, 2 its last.
        SegmentedListItem({ open=!open },segment(if(b==Button.entries.first()) 0 else if(last && !open) 2 else 1,3),
            Modifier.semantics { if(open) collapse { open=false; true } else expand { open=true; true } },
            leadingContent={ Glyph(b.icon) },
            supportingContent=if(open) null else { { Text(used.joinToString("\n").ifEmpty { onOff(false) }) } },
            trailingContent={ Icon(painterResource(R.drawable.ic_expand),null,Modifier.rotate(turn)) },
            colors=rowColors()) { Title(string(b.title)) }
        AnimatedVisibility(open) {
            Column(verticalArrangement=Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                triggers.forEachIndexed { i,t -> Gesture(segment(if(last && i==triggers.lastIndex) 2 else 1,3),t) }
            }
        }
    }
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
