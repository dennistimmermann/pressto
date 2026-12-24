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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max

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
// it on or off; folded, the button lists those that are on. The cards sit closer than sections do, as a pair.
@Composable
private fun Gestures() = Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
    val c = context()
    // The icon, title and arrow share a line of their own height, so they stay put while the list of gestures, right under the title, folds away.
    val text = with(LocalDensity.current) { MaterialTheme.typography.titleMedium.lineHeight.toDp() }
    val height = max(40.dp,text)
    val line = Modifier.height(height)
    Heading(string(R.string.gestures))
    Button.entries.forEach { b -> Column {
        val triggers = Trigger.entries.filter { it.button==b }
        var open by rememberSaveable { mutableStateOf(false) }
        val turn by animateFloatAsState(if(open) 180f else 0f)
        val used = triggers.filter { c.used(it) }.map { stringResource(R.string.pair,string(it.title),string(c.action(it).title)) }
        SegmentedListItem({ open=!open },segment(0,if(open) triggers.size+1 else 1),
            Modifier.semantics { if(open) collapse { open=false; true } else expand { open=true; true } },
            leadingContent={ Box(line,Alignment.Center) { Glyph(b.icon) } },
            trailingContent={ Box(line,Alignment.Center) { Icon(painterResource(R.drawable.ic_expand),null,Modifier.rotate(turn)) } },
            verticalAlignment=Alignment.Top,colors=rowColors()) {
            Column {
                Box(line,Alignment.CenterStart) { Title(string(b.title)) }
                AnimatedVisibility(!open,Modifier.offset(y=(text-height)/2)) {
                    Text(used.joinToString("\n").ifEmpty { onOff(false) },color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium)
                }
            }
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top=ListItemDefaults.SegmentedGap),Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                triggers.forEachIndexed { i,t -> Gesture(segment(i+1,triggers.size+1),t) }
            }
        }
    } }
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
