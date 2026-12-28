package dev.quando.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.quando.client.editor.EditorInsertTarget
import dev.quando.client.editor.EditorSelection
import dev.quando.client.model.Row as ConfigRow

@Composable
internal fun InsertionFabMenu(
    rows: List<ConfigRow>,
    activeSelection: EditorSelection?,
    layoutName: String,
    onInsert: (EditorInsertTarget) -> Unit,
) {
    var fabExpanded by remember { mutableStateOf(false) }

    // Click-away backdrop overlay when expanded to cancel/collapse
    if (fabExpanded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    indication = null,
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                ) {
                    fabExpanded = false
                }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 36.dp, end = 24.dp), // Room below for bottom button
        contentAlignment = Alignment.BottomEnd
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (fabExpanded) {
                val sel = activeSelection as? EditorSelection.ButtonSelection ?: EditorSelection.ButtonSelection(layoutName, 0, 0)

                // Above (Up arrow - Row above)
                Box(modifier = Modifier.padding(bottom = 120.dp)) {
                    SmallIconButton(text = "↑") {
                        fabExpanded = false
                        val target = if (rows.isEmpty()) EditorInsertTarget.Row(layoutName, 0, "before") else EditorInsertTarget.Row(layoutName, sel.row, "before")
                        onInsert(target)
                    }
                }

                // Below (Down arrow - Row below)
                Box(modifier = Modifier.padding(top = 120.dp)) {
                    SmallIconButton(text = "↓") {
                        fabExpanded = false
                        val target = if (rows.isEmpty()) EditorInsertTarget.Row(layoutName, 0, "before") else EditorInsertTarget.Row(layoutName, sel.row, "after")
                        onInsert(target)
                    }
                }

                // Left (Left arrow - Button left)
                Box(modifier = Modifier.padding(end = 120.dp)) {
                    SmallIconButton(text = "←") {
                        fabExpanded = false
                        val target = if (rows.isEmpty()) EditorInsertTarget.Row(layoutName, 0, "before") else EditorInsertTarget.Button(layoutName, sel.row, sel.button, "before")
                        onInsert(target)
                    }
                }
            }

            // Main FAB (shows '+' when collapsed, '→' when expanded to add to right)
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(50))
                    .background(SegmentActiveColor)
                    .clickable {
                        if (!fabExpanded) {
                            fabExpanded = true
                        } else {
                            fabExpanded = false
                            val sel = activeSelection as? EditorSelection.ButtonSelection ?: EditorSelection.ButtonSelection(layoutName, 0, 0)
                            val target = if (rows.isEmpty()) EditorInsertTarget.Row(layoutName, 0, "before") else EditorInsertTarget.Button(layoutName, sel.row, sel.button, "after")
                            onInsert(target)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (fabExpanded) "→" else "+",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SmallIconButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(50))
            .background(SegmentActiveColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
