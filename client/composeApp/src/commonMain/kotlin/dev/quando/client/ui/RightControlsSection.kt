package dev.quando.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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

@Composable
internal fun RightControlsSection(
    isEditMode: Boolean,
    onToggleEditMode: (Boolean) -> Unit,
    onServerStatusClick: (() -> Unit)?,
    onOpenMenu: (() -> Unit)?,
    onOpenConfig: (() -> Unit)?,
    onSaveAs: (() -> Unit)?,
    onCopyLayout: (() -> Unit)?
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, BorderColor, RoundedCornerShape(16.dp))
                .background(Color(0xFF131D33))
                .padding(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SegmentItem(
                label = "Control",
                isActive = !isEditMode,
                onClick = { onToggleEditMode(false) }
            )
            SegmentItem(
                label = "Edit",
                isActive = isEditMode,
                onClick = { onToggleEditMode(true) }
            )
        }

        TopNavHamburgerMenu(
            isEditMode = isEditMode,
            onServerStatusClick = onServerStatusClick,
            onOpenMenu = onOpenMenu,
            onOpenConfig = onOpenConfig,
            onSaveAs = onSaveAs,
            onCopyLayout = onCopyLayout
        )
    }
}

@Composable
private fun TopNavHamburgerMenu(
    isEditMode: Boolean,
    onServerStatusClick: (() -> Unit)?,
    onOpenMenu: (() -> Unit)?,
    onOpenConfig: (() -> Unit)?,
    onSaveAs: (() -> Unit)?,
    onCopyLayout: (() -> Unit)?
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Box {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, BorderColor, RoundedCornerShape(6.dp))
                .background(Color(0xFF131D33))
                .clickable {
                    if (onOpenMenu != null) onOpenMenu() else menuExpanded = !menuExpanded
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "☰",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("Server Address") },
                onClick = {
                    menuExpanded = false
                    (onServerStatusClick ?: onOpenMenu)?.invoke()
                }
            )
            DropdownMenuItem(
                text = { Text("Open Config") },
                enabled = onOpenConfig != null,
                onClick = {
                    menuExpanded = false
                    onOpenConfig?.invoke()
                }
            )
            DropdownMenuItem(
                text = { Text("Save As…") },
                enabled = onSaveAs != null,
                onClick = {
                    menuExpanded = false
                    onSaveAs?.invoke()
                }
            )
            if (isEditMode) {
                DropdownMenuItem(
                    text = { Text("Copy Layout from…") },
                    enabled = onCopyLayout != null,
                    onClick = {
                        menuExpanded = false
                        onCopyLayout?.invoke()
                    }
                )
            }
        }
    }
}

@Composable
private fun SegmentItem(label: String, isActive: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (isActive) SegmentActiveColor else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
        )
    }
}
