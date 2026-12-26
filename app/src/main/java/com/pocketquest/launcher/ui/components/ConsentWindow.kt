package com.pocketquest.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketquest.launcher.model.Consent
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.model.WindowPalette
import com.pocketquest.launcher.ui.theme.Retro

/**
 * Asks for the player's yes over everything else, before Android's own prompt or settings page.
 * Only AGREE is a yes: touches beside the window do nothing.
 */
@Composable
fun ConsentWindow(consent: Consent, palette: WindowPalette, onEvent: (UiEvent) -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Retro.Ink.copy(alpha = 0.7f))
            .blockTouches()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 520.dp)
                .semantics { paneTitle = consent.title }
                .retroWindow(palette)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Txt(consent.title, Retro.label(12.sp, Retro.Gold), Modifier.semantics { heading() })
            // On small screens the text scrolls; the buttons are always in view.
            ScrollPane(Modifier.weight(1f, fill = false), spacing = 10.dp) {
                Txt(consent.intro, Retro.body(20.sp))
                consent.uses.forEach { use ->
                    Row(Modifier.fillMaxWidth().inset().padding(horizontal = 10.dp, vertical = 8.dp)) { Txt(use, Retro.body(20.sp)) }
                }
                Txt(consent.outro, Retro.body(20.sp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RetroButton("NOT NOW", Modifier.weight(1f).height(48.dp), size = 10.sp) { onEvent(UiEvent.Decline) }
                RetroButton("AGREE", Modifier.weight(1f).height(48.dp), size = 10.sp, filled = true) { onEvent(UiEvent.Agree) }
            }
        }
    }
}
