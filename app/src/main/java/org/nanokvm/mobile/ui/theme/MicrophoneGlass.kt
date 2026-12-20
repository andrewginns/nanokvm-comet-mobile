package org.nanokvm.mobile.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// A dark backing keeps the fine trace readable even over a white desktop. No video blur pass.
private val glass = Brush.verticalGradient(
    0f to Color(0xF01A2731),
    0.42f to Color(0xF0091017),
    1f to Color(0xEF10131E),
)
private val rim = Brush.verticalGradient(
    0f to Color(0xBFBCDEFF),
    0.4f to Color(0x475C829A),
    1f to Color(0x877790AD),
)

internal fun Modifier.microphoneGlass(): Modifier =
    background(glass, CircleShape).border(0.75.dp, rim, CircleShape)
