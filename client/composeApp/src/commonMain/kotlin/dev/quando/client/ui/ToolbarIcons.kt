package dev.quando.client.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun createIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector {
    return ImageVector.Builder(
        name = name,
        defaultWidth = 18.dp,
        defaultHeight = 18.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()
}

val UndoVectorIcon: ImageVector by lazy {
    createIcon("Undo") {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(8f, 7f)
            lineTo(3f, 12f)
            lineTo(8f, 17f)
            moveTo(3f, 12f)
            curveTo(9f, 12f, 16f, 13f, 19f, 19f)
            curveTo(19f, 14f, 15f, 7f, 8f, 7f)
        }
    }
}

val RedoVectorIcon: ImageVector by lazy {
    createIcon("Redo") {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(16f, 7f)
            lineTo(21f, 12f)
            lineTo(16f, 17f)
            moveTo(21f, 12f)
            curveTo(15f, 12f, 8f, 13f, 5f, 19f)
            curveTo(5f, 14f, 9f, 7f, 16f, 7f)
        }
    }
}

val CopyVectorIcon: ImageVector by lazy {
    createIcon("Copy") {
        // Back square
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(9f, 5f)
            lineTo(15f, 5f)
            curveTo(16.1f, 5f, 17f, 5.9f, 17f, 7f)
            lineTo(17f, 13f)
        }
        // Front square
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(6f, 9f)
            lineTo(15f, 9f)
            curveTo(16.1f, 9f, 17f, 9.9f, 17f, 11f)
            lineTo(17f, 18f)
            curveTo(17f, 19.1f, 16.1f, 20f, 15f, 20f)
            lineTo(6f, 20f)
            curveTo(4.9f, 20f, 4f, 19.1f, 4f, 18f)
            lineTo(4f, 11f)
            curveTo(4f, 9.9f, 4.9f, 9f, 6f, 9f)
            close()
        }
    }
}

val CutVectorIcon: ImageVector by lazy {
    createIcon("Cut") {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            // Crossing blades
            moveTo(6f, 6f)
            lineTo(18f, 18f)
            moveTo(18f, 6f)
            lineTo(11f, 13f)
            moveTo(6f, 18f)
            lineTo(9f, 15f)
            // Left top loop
            moveTo(6f, 4f)
            curveTo(4.9f, 4f, 4f, 4.9f, 4f, 6f)
            curveTo(4f, 7.1f, 4.9f, 8f, 6f, 8f)
            curveTo(7.1f, 8f, 8f, 7.1f, 8f, 6f)
            curveTo(8f, 4.9f, 7.1f, 4f, 6f, 4f)
            // Left bottom loop
            moveTo(6f, 16f)
            curveTo(4.9f, 16f, 4f, 16.9f, 4f, 18f)
            curveTo(4f, 19.1f, 4.9f, 20f, 6f, 20f)
            curveTo(7.1f, 20f, 8f, 19.1f, 8f, 18f)
            curveTo(8f, 16.9f, 7.1f, 16f, 6f, 16f)
        }
    }
}

val PasteVectorIcon: ImageVector by lazy {
    createIcon("Paste") {
        // Board
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(6f, 7f)
            lineTo(18f, 7f)
            lineTo(18f, 20f)
            curveTo(18f, 20.55f, 17.55f, 21f, 17f, 21f)
            lineTo(7f, 21f)
            curveTo(6.45f, 21f, 6f, 20.55f, 6f, 20f)
            close()
        }
        // Clip
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(9f, 4f)
            curveTo(9f, 3.45f, 9.45f, 3f, 10f, 3f)
            lineTo(14f, 3f)
            curveTo(14.55f, 3f, 15f, 3.45f, 15f, 4f)
            lineTo(15f, 7f)
            lineTo(9f, 7f)
            close()
        }
    }
}

val TrashVectorIcon: ImageVector by lazy {
    createIcon("Trash") {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            // Lid line
            moveTo(4f, 6f)
            lineTo(20f, 6f)
            // Handle
            moveTo(9f, 6f)
            lineTo(9f, 4f)
            curveTo(9f, 3.45f, 9.45f, 3f, 10f, 3f)
            lineTo(14f, 3f)
            curveTo(14.55f, 3f, 15f, 3.45f, 15f, 4f)
            lineTo(15f, 6f)
            // Can body
            moveTo(6f, 6f)
            lineTo(7f, 19f)
            curveTo(7f, 20.1f, 7.9f, 21f, 9f, 21f)
            lineTo(15f, 21f)
            curveTo(16.1f, 21f, 17f, 20.1f, 17f, 19f)
            lineTo(18f, 6f)
            // Vertical stripes
            moveTo(10f, 10f)
            lineTo(10f, 17f)
            moveTo(14f, 10f)
            lineTo(14f, 17f)
        }
    }
}
