package org.nanokvm.mobile.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.nanokvm.mobile.R
import org.nanokvm.mobile.data.DEFAULT_QUICK_ZOOM_PERCENT
import org.nanokvm.mobile.data.MAX_QUICK_ZOOM_PERCENT
import org.nanokvm.mobile.data.MIN_QUICK_ZOOM_PERCENT

@Composable
internal fun PanBarSettings(
    percent: Int,
    onChange: (Int) -> Unit,
    showInstructions: Boolean,
    onShowInstructionsChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selection by remember(percent) { mutableIntStateOf(percent) }
    val title = stringResource(R.string.console_quick_zoom)
    val value = stringResource(R.string.console_quick_zoom_percent, selection)
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.bodyLarge)
            Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            IconButton(
                enabled = selection != DEFAULT_QUICK_ZOOM_PERCENT,
                onClick = {
                    selection = DEFAULT_QUICK_ZOOM_PERCENT
                    onChange(selection)
                },
            ) {
                Icon(
                    Icons.Default.RestartAlt,
                    stringResource(R.string.console_quick_zoom_reset, DEFAULT_QUICK_ZOOM_PERCENT),
                )
            }
        }
        Text(
            stringResource(R.string.console_quick_zoom_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = selection.toFloat(),
            onValueChange = { selection = it.roundToInt() },
            onValueChangeFinished = { if (selection != percent) onChange(selection) },
            valueRange = MIN_QUICK_ZOOM_PERCENT.toFloat()..MAX_QUICK_ZOOM_PERCENT.toFloat(),
            steps = MAX_QUICK_ZOOM_PERCENT - MIN_QUICK_ZOOM_PERCENT - 1,
            colors = SliderDefaults.colors(
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            modifier = Modifier.testTag("quick-zoom-slider").semantics {
                contentDescription = title
                stateDescription = value
            },
        )
        SettingsSwitch(
            title = stringResource(R.string.console_pan_bar_instructions),
            description = stringResource(R.string.console_pan_bar_instructions_description),
            checked = showInstructions,
            onCheckedChange = onShowInstructionsChange,
        )
    }
}
