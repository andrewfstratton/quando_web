package dev.quando.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.quando.client.QuandoBackground
import dev.quando.client.model.Button
import dev.quando.client.model.Config
import dev.quando.client.model.resolveLayout

/**
 * Parses hex color strings (e.g., "#3498db" or "#f00") into Compose [Color].
 * Falls back to [defaultColor] if parsing fails.
 */
fun parseColor(colorStr: String, defaultColor: Color): Color {
    if (colorStr.startsWith("#") && (colorStr.length == 7 || colorStr.length == 4)) {
        return try {
            val hex = colorStr.removePrefix("#")
            val fullHex = if (hex.length == 3) {
                "${hex[0]}${hex[0]}${hex[1]}${hex[1]}${hex[2]}${hex[2]}"
            } else {
                hex
            }
            val colorLong = fullHex.toLong(16) or 0xFF000000L
            Color(colorLong)
        } catch (_: Exception) {
            defaultColor
        }
    }
    return defaultColor
}

/**
 * Renders control mode layout with weighted rows, labels, and buttons matching the legacy web client.
 */
@Composable
fun ControlModeView(
    config: Config,
    detectedOrientation: String = "landscape",
    forceGamepad: Boolean = false,
    onButtonClick: (Button) -> Unit = {}
) {
    val (_, layout) = resolveLayout(config, detectedOrientation, forceGamepad)
    val rows = layout.rows

    Column(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (rows.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No controls configured")
            }
        } else {
            val totalRowWeight = rows.sumOf { if (it.weight > 0) it.weight else 100.0 }.toFloat()
            for (row in rows) {
                val rowWeight = (if (row.weight > 0) row.weight else 100.0).toFloat()
                val rowModifier = Modifier
                    .fillMaxWidth()
                    .weight(rowWeight / totalRowWeight)

                Row(
                    modifier = rowModifier,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val buttons = row.buttons
                    if (buttons.isNotEmpty()) {
                        val totalButtonWeight = buttons.sumOf { if (it.weight > 0) it.weight else 100.0 }.toFloat()
                        for (button in buttons) {
                            val buttonWeight = (if (button.weight > 0) button.weight else 100.0).toFloat()
                            val buttonModifier = Modifier
                                .fillMaxHeight()
                                .weight(buttonWeight / totalButtonWeight)

                            ControlComponent(
                                button = button,
                                modifier = buttonModifier,
                                onClick = { onButtonClick(button) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlComponent(
    button: Button,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val isLabel = button.kind == "label"
    val bgColor = parseColor(button.color, if (isLabel) Color.Transparent else MaterialTheme.colorScheme.primary)
    // Legacy composites the item's background through its ancestors before
    // checking contrast; the only transparent case is an unset label color,
    // which shows the dark page background behind it.
    val effectiveBackground = if (bgColor.alpha == 0f) QuandoBackground else bgColor
    val textColor = if (needsDarkText(effectiveBackground)) Color.Black else Color.White

    val displayText = if (button.kind == "game_button") {
        button.gamepadInput?.ifEmpty { button.label } ?: button.label
    } else {
        button.label
    }

    if (isLabel) {
        Box(
            modifier = modifier
                .background(bgColor)
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = displayText,
                color = textColor,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    } else {
        Button(
            onClick = onClick,
            modifier = modifier,
            // Legacy `.btn` corner radius (`web/style.css`); Material's
            // default pill shape is too round for the control grid.
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = bgColor, contentColor = textColor)
        ) {
            Text(
                text = displayText,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
