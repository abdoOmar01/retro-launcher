package com.pocketquest.launcher.ui.menus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketquest.launcher.model.Letter
import com.pocketquest.launcher.model.Reply
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.model.UiState
import com.pocketquest.launcher.model.letterAge
import com.pocketquest.launcher.pixel.Sprites
import com.pocketquest.launcher.ui.components.AppIcon
import com.pocketquest.launcher.ui.components.BardRow
import com.pocketquest.launcher.ui.components.PixelBar
import com.pocketquest.launcher.ui.components.RetroButton
import com.pocketquest.launcher.ui.components.ScrollArrows
import com.pocketquest.launcher.ui.components.SpriteImage
import com.pocketquest.launcher.ui.components.Txt
import com.pocketquest.launcher.ui.components.inset
import com.pocketquest.launcher.ui.components.retroClick
import com.pocketquest.launcher.ui.theme.Arabic
import com.pocketquest.launcher.ui.theme.Retro
import kotlin.math.abs
import kotlin.math.roundToInt

/** A letter dragged this far across its own width is dismissed. */
private const val DISMISS_AT = 0.35f

/** The notifications, in place of Android's shade. [buttons] is off when they sit beside the title. */
@Composable
internal fun ColumnScope.LettersMenu(state: UiState, onEvent: (UiEvent) -> Unit, buttons: Boolean) {
    val letters = state.shownLetters
    val reply = state.reply
    val answering = reply?.let { r -> letters?.firstOrNull { it.key == r.key } }
    if (reply != null && answering != null) {
        ReplyEditor(reply, answering, state, onEvent)
        return
    }
    if (buttons) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { LetterButtons(state, onEvent, Modifier.weight(1f)) }
    }
    state.hud.bard?.let { BardRow(it, onEvent, Modifier.inset().padding(8.dp)) }
    if (letters.isNullOrEmpty()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Txt(if (letters == null) "Fetching the mail..." else "The mailbox is empty.", Retro.body(22.sp, Retro.Mist), align = TextAlign.Center)
        }
        return
    }
    val now = System.currentTimeMillis()
    val (ongoing, unread) = letters.partition { it.ongoing }
    val list = rememberLazyListState()
    Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(Modifier.fillMaxSize(), list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(unread, key = { it.key }) { LetterRow(it, state, now, onEvent) }
            if (ongoing.isNotEmpty()) {
                item(key = "ongoing") { Txt("ONGOING", Retro.label(9.sp, Retro.Mist), Modifier.padding(top = 4.dp).semantics { heading() }) }
                items(ongoing, key = { it.key }) { LetterRow(it, state, now, onEvent) }
            }
        }
        ScrollArrows(list)
    }
}

/** DISMISS ALL, and the way to Android's own shade with its Wi-Fi and Bluetooth switches. */
@Composable
internal fun LetterButtons(state: UiState, onEvent: (UiEvent) -> Unit, modifier: Modifier = Modifier) {
    if (state.reply != null) return
    RetroButton("DISMISS ALL", modifier, enabled = state.shownLetters.orEmpty().any { !it.ongoing }, size = 8.sp) { onEvent(UiEvent.DismissAllLetters) }
    RetroButton("ANDROID", modifier, size = 8.sp, description = "Open Android's notification shade") { onEvent(UiEvent.OpenShade) }
}

@Composable
private fun LetterRow(letter: Letter, state: UiState, now: Long, onEvent: (UiEvent) -> Unit) {
    val unfolded = state.letterCursor == letter.key
    var dragged by remember { mutableFloatStateOf(0f) }
    val dismiss by rememberUpdatedState { onEvent(UiEvent.DismissLetter(letter.key)) }
    Column(
        Modifier
            .fillMaxWidth()
            .offset { IntOffset(dragged.roundToInt(), 0) }
            .then(
                if (letter.ongoing) Modifier else Modifier.pointerInput(letter.key) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val far = abs(dragged) > size.width * DISMISS_AT
                            dragged = 0f
                            if (far) dismiss()
                        },
                        onDragCancel = { dragged = 0f },
                    ) { change, dx ->
                        change.consume()
                        dragged += dx
                    }
                },
            )
            .inset()
            .border(2.dp, if (unfolded) Retro.Gold else Retro.Slate, RoundedCornerShape(4.dp))
            .padding(2.dp),
    ) {
        val opens = letter.canOpen && (unfolded || state.settings.singleTapLaunch)
        Column(
            Modifier
                .fillMaxWidth()
                .retroClick(
                    if (opens) "Open" else if (unfolded) "Fold" else "Unfold",
                    onLongClick = { onEvent(UiEvent.HoldLetter(letter.key)) },
                ) { onEvent(UiEvent.TapLetter(letter.key)) }
                .padding(8.dp),
        ) { LetterText(letter, state, now, unfolded) }
        if (unfolded) LetterActions(letter, onEvent)
    }
}

@Composable
private fun LetterText(letter: Letter, state: UiState, now: Long, unfolded: Boolean) {
    val app = state.appOf(letter)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (app != null) AppIcon(app, state.settings.pixelIcons, 32.dp) else SpriteImage(Sprites.letter, Modifier.size(32.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt((app?.label ?: letter.appName).uppercase(), Retro.label(8.sp, Retro.Gold), Modifier.weight(1f), maxLines = 1)
                Txt(letterAge(letter.postedMillis, now), Retro.label(8.sp, Retro.Mist), maxLines = 1)
            }
            Txt(letter.heading, Retro.body(21.sp), maxLines = if (unfolded) Int.MAX_VALUE else 1)
            val text = if (unfolded) letter.text else letter.preview
            if (text.isNotEmpty()) Txt(text, Retro.body(19.sp, Retro.Mist), maxLines = if (unfolded) Int.MAX_VALUE else 2)
            letter.progress?.let { PixelBar(it, Retro.Green, Modifier.fillMaxWidth().padding(top = 2.dp), height = 9.dp) }
        }
    }
}

/** OPEN, REPLY, the notification's own buttons and DISMISS, on as many lines as they need. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LetterActions(letter: Letter, onEvent: (UiEvent) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (letter.canOpen) RetroButton("OPEN", size = 8.sp) { onEvent(UiEvent.OpenLetter(letter.key)) }
        if (letter.canReply) RetroButton("REPLY", size = 8.sp) { onEvent(UiEvent.StartReply(letter.key)) }
        letter.actions.forEach { action ->
            RetroButton(action.title.uppercase(), size = 8.sp, description = action.title) { onEvent(UiEvent.PressLetterAction(letter.key, action)) }
        }
        if (!letter.ongoing) RetroButton("DISMISS", size = 8.sp) { onEvent(UiEvent.DismissLetter(letter.key)) }
    }
}

/** The answer on top, where the keyboard can't cover it, and the letter it answers below. */
@Composable
private fun ColumnScope.ReplyEditor(reply: Reply, letter: Letter, state: UiState, onEvent: (UiEvent) -> Unit) {
    val field = remember { FocusRequester() }
    LaunchedEffect(reply.key) { field.requestFocus() }
    // Kept here as well: a keyboard that corrects words needs each change back at once.
    var draft by remember(reply.key) { mutableStateOf(reply.draft) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .background(Retro.Ink, RoundedCornerShape(4.dp))
                .border(2.dp, Retro.Gold, RoundedCornerShape(4.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (draft.isEmpty()) Txt("write a reply", Retro.body(22.sp, Retro.Slate))
            BasicTextField(
                value = draft,
                onValueChange = {
                    draft = it
                    onEvent(UiEvent.EditReply(it))
                },
                maxLines = 3,
                textStyle = Retro.body(22.sp),
                visualTransformation = Arabic.whileTyping,
                cursorBrush = SolidColor(Retro.Gold),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onEvent(UiEvent.SendReply) }),
                modifier = Modifier.fillMaxWidth().focusRequester(field).semantics { contentDescription = "Reply" },
            )
        }
        RetroButton("SEND", filled = true, enabled = draft.isNotBlank(), size = 9.sp) { onEvent(UiEvent.SendReply) }
    }
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).inset().padding(10.dp)) {
        LetterText(letter, state, System.currentTimeMillis(), unfolded = true)
    }
}
