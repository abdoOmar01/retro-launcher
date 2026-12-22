package com.pocketquest.launcher.ui.portal

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.model.UiState
import com.pocketquest.launcher.model.WidgetChoice
import com.pocketquest.launcher.ui.components.blockTouches

/** Every widget on offer, grouped by app. Tapping an app shows its widgets; tapping one adds it. */
@Composable
fun WidgetPicker(state: UiState, onEvent: (UiEvent) -> Unit) {
    val colors = modernColors()
    val choices = state.widgetChoices
    val apps = remember(choices) { choices.orEmpty().groupBy { it.appLabel }.toList() }
    var open by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().blockTouches().background(colors.surface).statusBarsPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ModernText("Add widget", colors.text, Modifier.weight(1f).semantics { heading() }, size = 24.sp, weight = FontWeight.Medium)
            ModernButton("Cancel", colors) { onEvent(UiEvent.Back) }
        }
        if (apps.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                ModernText(if (choices == null) "Looking for widgets…" else "None of your apps offer widgets.", colors.quiet)
            }
            return@Column
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            apps.forEach { (app, widgets) ->
                item(key = "app:$app") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.card)
                            .clickable(role = Role.Button) { open = if (open == app) null else app }
                            .semantics { stateDescription = if (open == app) "Open" else "Closed" }
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ModernText(app, colors.text, Modifier.weight(1f), weight = FontWeight.Medium, maxLines = 1)
                        ModernText(if (widgets.size == 1) "1 widget" else "${widgets.size} widgets", colors.quiet, size = 14.sp)
                    }
                }
                if (open == app) items(widgets, key = { it.key }) { ChoiceCard(it, colors, onEvent) }
            }
            item { Box(Modifier.navigationBarsPadding()) }
        }
    }
}

@Composable
private fun ChoiceCard(choice: WidgetChoice, colors: ModernColors, onEvent: (UiEvent) -> Unit) {
    val views = LocalWidgetViews.current
    val preview by produceState<ImageBitmap?>(null, choice.key, views) { value = views.preview(choice) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClickLabel = "Add ${choice.label}") { onEvent(UiEvent.AddWidget(choice)) }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        preview?.let { Image(it, contentDescription = null, Modifier.fillMaxWidth().heightIn(max = 180.dp), contentScale = ContentScale.Inside) }
        ModernText(choice.label, colors.text, size = 15.sp, weight = FontWeight.Medium, maxLines = 2)
        ModernText("${choice.spanX} × ${choice.spanY}", colors.quiet, size = 13.sp)
    }
}
