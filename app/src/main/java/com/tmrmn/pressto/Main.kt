package com.tmrmn.pressto

import android.content.SharedPreferences
import android.os.Bundle
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay

class Main:ComponentActivity() {
    // A field, because SharedPreferences holds its listeners weakly.
    private val changed = SharedPreferences.OnSharedPreferenceChangeListener { _,_ -> tick.intValue++ }
    // Accessibility turned on or off while this activity shows.
    private val services = AccessibilityManager.AccessibilityServicesStateChangeListener { tick.intValue++ }

    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        prefs.registerOnSharedPreferenceChangeListener(changed)
        local.registerOnSharedPreferenceChangeListener(changed)
        getSystemService(AccessibilityManager::class.java).addAccessibilityServicesStateChangeListener(mainExecutor,services)
        val onboarded = Setup.onboarded(this)
        if(onboarded) Setup.finish(this)
        val start = if(!onboarded) listOf(Page.Welcome) else listOfNotNull(Page.Settings,Page.Agree.takeIf { Setup.consentOnly(this) })
        // An update with a new disclosure starts over, so reopening Pressto from Recents asks for consent too.
        setContent { PresstoTheme { key(Setup.disclosure) { App(start) } } }
    }

    override fun onDestroy() {
        prefs.unregisterOnSharedPreferenceChangeListener(changed)
        local.unregisterOnSharedPreferenceChangeListener(changed)
        getSystemService(AccessibilityManager::class.java).removeAccessibilityServicesStateChangeListener(services)
        super.onDestroy()
    }

    // Accessibility may have changed in Android's Settings.
    override fun onResume() {
        super.onResume()
        tick.intValue++
    }
}

@Composable
private fun App(start:List<Page>) {
    val stack = rememberSaveable { mutableStateOf(start) }
    val nav = remember { Nav(stack) }
    // Keeps each page's scroll position while it is covered by another page.
    val saved = rememberSaveableStateHolder()
    BackHandler(nav.canBack) { nav.back() }
    // After Skip, or once Accessibility is turned on later.
    val c = context()
    if(nav.page!=Page.Welcome && Arrival.due(c)) LaunchedEffect(Unit) {
        delay(Arrival.settle)
        Arrival.play(c)
    }
    if(nav.page in listOf(Page.Note,Page.Style,Page.Place,Page.Corners,Page.Colours,Page.Timeout)) LifecycleResumeEffect(Unit) {
        staged=true
        onPauseOrDispose { staged=false }
    }

    CompositionLocalProvider(LocalNav provides nav) {
        // Pixel Settings' slide: a deeper page comes in from the right, going back brings the previous one from the left.
        AnimatedContent(nav.page to nav.depth,Modifier.background(MaterialTheme.colorScheme.surfaceContainer).graphicsLayer { with(Arrival) { makeRoom() } },transitionSpec={
            val dir = if(targetState.second>=initialState.second) 1 else -1
            slideInHorizontally { it*dir } togetherWith slideOutHorizontally { -it*dir }
        },contentKey={ it.first }) { (page,depth) -> CompositionLocalProvider(LocalDeep provides (depth>1)) { saved.SaveableStateProvider(page) {
            when(page) {
                Page.Welcome -> Onboarding()
                Page.Settings -> Settings()
                Page.Timing -> TimingPage()
                Page.Note -> NotePage()
                Page.Style -> StylePage()
                Page.Place -> PlacePage()
                Page.Corners -> CornersPage()
                Page.Colours -> ColoursPage()
                Page.Timeout -> TimeoutPage()
                Page.Apps -> AppsPage()
                Page.Access -> PermissionPage()
                Page.About -> AboutPage()
                Page.Agree -> StepPage()
                else -> page.trigger!!.let { when(page.part!!) {
                    Part.All -> TriggerPage(it)
                    Part.Action -> ActionPage(it)
                    Part.Vibration -> VibrationPage(it)
                    Part.App -> PlayerPage(it)
                } }
            }
        } } }
        Confetti()
    }
}
