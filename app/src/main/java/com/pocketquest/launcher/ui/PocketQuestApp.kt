package com.pocketquest.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketquest.launcher.LauncherViewModel
import com.pocketquest.launcher.model.AppEntry
import com.pocketquest.launcher.model.AppShortcut
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.ui.components.IconLoader
import com.pocketquest.launcher.ui.components.LocalIconLoader
import com.pocketquest.launcher.ui.home.HomeScreen

@Composable
fun PocketQuestApp(vm: LauncherViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val loader = remember(vm) {
        object : IconLoader {
            override suspend fun load(app: AppEntry, pixel: Boolean) = vm.icons.icon(app, pixel)
            override suspend fun loadSkill(skill: AppShortcut, pixel: Boolean) = vm.icons.skillIcon(skill, pixel)
        }
    }
    // A home screen has nowhere to go back to: Back closes windows and otherwise does nothing.
    BackHandler { vm.onEvent(UiEvent.Back) }
    CompositionLocalProvider(LocalIconLoader provides loader) {
        HomeScreen(state, vm::onEvent)
    }
}
