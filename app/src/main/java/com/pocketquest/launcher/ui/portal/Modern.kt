package com.pocketquest.launcher.ui.portal

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** PORTAL's look: plain modern Android, in the phone's own colors from Android 12 on. */
class ModernColors(
    val surface: Color,
    val card: Color,
    val text: Color,
    val quiet: Color,
    val accent: Color,
    val onAccent: Color,
)

@Composable
fun modernColors(): ModernColors {
    val dark = isSystemInDarkTheme()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return if (dark) {
            ModernColors(
                surface = colorResource(android.R.color.system_neutral1_900),
                card = colorResource(android.R.color.system_neutral1_800),
                text = colorResource(android.R.color.system_neutral1_50),
                quiet = colorResource(android.R.color.system_neutral2_200),
                accent = colorResource(android.R.color.system_accent1_200),
                onAccent = colorResource(android.R.color.system_accent1_800),
            )
        } else {
            ModernColors(
                surface = colorResource(android.R.color.system_neutral1_50),
                card = colorResource(android.R.color.system_neutral1_100),
                text = colorResource(android.R.color.system_neutral1_900),
                quiet = colorResource(android.R.color.system_neutral2_700),
                accent = colorResource(android.R.color.system_accent1_600),
                onAccent = colorResource(android.R.color.system_accent1_0),
            )
        }
    }
    return if (dark) {
        ModernColors(Color(0xFF1B1B1F), Color(0xFF303034), Color(0xFFF2F0F4), Color(0xFFC6C6D0), Color(0xFFB6C4FF), Color(0xFF1D2D61))
    } else {
        ModernColors(Color(0xFFFBF8FD), Color(0xFFEDEBF1), Color(0xFF1B1B1F), Color(0xFF45464F), Color(0xFF4A5C92), Color.White)
    }
}

/** Text in the phone's own font. */
@Composable
fun ModernText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: TextUnit = 16.sp,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Start,
) = BasicText(
    text,
    modifier,
    TextStyle(color = color, fontSize = size, lineHeight = size * 1.3f, fontWeight = weight, textAlign = align),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)

/** A rounded button; [filled] ones stand out in the accent color. */
@Composable
fun ModernButton(
    text: String,
    colors: ModernColors,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    enabled: Boolean = true,
    description: String = text,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(if (filled) colors.accent else colors.card)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        ModernText(text, if (filled) colors.onAccent else colors.text, size = 15.sp, weight = FontWeight.Medium, maxLines = 1)
    }
}
