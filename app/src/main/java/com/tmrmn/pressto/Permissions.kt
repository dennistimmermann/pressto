@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.tmrmn.pressto

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// What Accessibility is used for and what Pressto never does with it, shared by its page and onboarding.
private val does = listOf(
    R.drawable.ic_volume_up to R.string.notice,
    R.drawable.ic_touch_app to R.string.act,
    R.drawable.ic_label to R.string.draw,
    R.drawable.ic_grid_view to R.string.front)
private val nevers = listOf(
    R.drawable.ic_visibility_off to R.string.content,
    R.drawable.ic_keyboard to R.string.keys,
    R.drawable.ic_cloud_off to R.string.offline)

// "Turn on": the disclosure first while consent is missing, else straight to Android's settings.
fun turnOn(c:Context, nav:Nav) = if(!Setup.consented(c)) nav.open(Page.Agree) else Setup.open(c)

@Composable
fun Uses() {
    fun rows(list:List<Pair<Int,Int>>) = list.map { (icon,text) -> @Composable { s:ListItemShapes -> Item(s,icon,string(text)) } }.toTypedArray()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section(string(R.string.uses),*rows(does))
        Section(string(R.string.never),*rows(nevers))
    }
}

@Composable
fun PermissionPage() {
    val c = context()
    val nav = LocalNav.current
    val colors = MaterialTheme.colorScheme
    val on = Setup.enabled(c)
    val only = Setup.consentOnly(c)
    val big = Modifier.fillMaxWidth().heightIn(min=56.dp)

    Screen(string(R.string.accessibility)) {
        item {
            if(on) OnNotice(string(R.string.access_on))
            else Notice(onOff(false),string(R.string.access_off),colors.errorContainer,colors.onErrorContainer,string(R.string.turn_on)) { turnOn(c,nav) }
        }
        item { Uses() }
        // The big button stays in both states: "Turn on" repeats the card's action, filled, where people look for it.
        item {
            // Agreeing is all that's left; the page then shows the usual on state.
            if(only) Button({ Setup.consent(c) },big) { Text(string(R.string.agree_continue)) }
            else if(on) FilledTonalButton({ Setup.open(c) },big) { Text(string(R.string.open_accessibility)) }
            else Button({ turnOn(c,nav) },big) { Text(string(R.string.turn_on)) }
        }
        item { Note(string(R.string.access_note)) }
    }
}
