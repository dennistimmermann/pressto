@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.tmrmn.skippy

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

// The main screen: sections Double tap, Triple tap, Behaviour, Extras, Permissions and About, under a notice while Skippy's service is off.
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
        if(service) item { MainSwitch(string(R.string.use),c.on()) { c.prefs.edit().putBoolean("on",it).apply() } }
        item {
            Section(string(R.string.double_tap),*doubles.map { t -> @Composable { s:ListItemShapes -> Link(s,t.button.icon,string(t.button.title),string(c.action(t).title),t.page()) } }.toTypedArray())
        }
        item {
            Section(string(R.string.triple_tap),*triples.map { t -> @Composable { s:ListItemShapes ->
                Link(s,t.button.icon,string(t.button.title),if(c.used(t)) string(c.action(t).title) else onOff(false),t.page())
            } }.toTypedArray())
        }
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
