package com.markflow.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object MarkFlowIcons {

    private fun icon(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()

    private val InkFill = SolidColor(Color.White)

    val BrandMark: ImageVector by lazy {
        icon("BrandMark") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 16.5f)
                lineTo(8.5f, 7.5f)
                lineTo(12f, 13f)
                lineTo(16f, 6.5f)
                lineTo(19.5f, 11f)
            }
            path(fill = InkFill, pathFillType = PathFillType.NonZero) {
                moveTo(19.5f, 9.6f)
                arcTo(1.4f, 1.4f, 0f, true, false, 19.5f, 12.4f)
                arcTo(1.4f, 1.4f, 0f, true, false, 19.5f, 9.6f)
            }
        }
    }

    val Pen: ImageVector by lazy {
        icon("Pen") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(16.2f, 4.8f)
                lineTo(19.2f, 7.8f)
                lineTo(8.8f, 18.2f)
                lineTo(4.8f, 19.2f)
                lineTo(5.8f, 15.2f)
                close()
                moveTo(13.8f, 7.2f)
                lineTo(16.8f, 10.2f)
            }
        }
    }

    val Highlighter: ImageVector by lazy {
        icon("Highlighter") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14.8f, 4.5f)
                lineTo(19.5f, 9.2f)
                lineTo(11.5f, 17.2f)
                lineTo(6.8f, 12.5f)
                close()
                moveTo(6.8f, 12.5f)
                lineTo(4.5f, 17.5f)
                lineTo(8.8f, 18.5f)
                lineTo(11.5f, 17.2f)
                moveTo(4.5f, 20f)
                lineTo(19.5f, 20f)
            }
        }
    }

    val LaserTrail: ImageVector by lazy {
        icon("LaserTrail") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 17.5f)
                curveTo(8.5f, 17f, 10.5f, 11f, 16.5f, 8.5f)
            }
            path(fill = InkFill, pathFillType = PathFillType.NonZero) {
                moveTo(18f, 5.5f)
                arcTo(2.1f, 2.1f, 0f, true, false, 18f, 9.7f)
                arcTo(2.1f, 2.1f, 0f, true, false, 18f, 5.5f)
            }
        }
    }

    val Shapes: ImageVector by lazy {
        icon("Shapes") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 9f)
                lineTo(13.5f, 9f)
                lineTo(13.5f, 17.5f)
                lineTo(5f, 17.5f)
                close()
                moveTo(14.5f, 5.5f)
                arcTo(4.2f, 4.2f, 0f, true, false, 14.5f, 13.9f)
                arcTo(4.2f, 4.2f, 0f, true, false, 14.5f, 5.5f)
            }
        }
    }

    val Eraser: ImageVector by lazy {
        icon("Eraser") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14f, 5f)
                lineTo(19.5f, 10.5f)
                lineTo(11f, 19f)
                lineTo(6.2f, 19f)
                lineTo(4.2f, 17f)
                close()
                moveTo(9.5f, 9.5f)
                lineTo(15f, 15f)
                moveTo(11f, 19f)
                lineTo(19.5f, 19f)
            }
        }
    }

    val Spotlight: ImageVector by lazy {
        icon("Spotlight") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(12f, 5f)
                arcTo(7f, 7f, 0f, true, false, 12f, 19f)
                arcTo(7f, 7f, 0f, true, false, 12f, 5f)
            }
            path(fill = InkFill, pathFillType = PathFillType.NonZero) {
                moveTo(12f, 10f)
                arcTo(2f, 2f, 0f, true, false, 12f, 14f)
                arcTo(2f, 2f, 0f, true, false, 12f, 10f)
            }
        }
    }

    val Tune: ImageVector by lazy {
        icon("Tune") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4.5f, 7.5f)
                lineTo(13.5f, 7.5f)
                moveTo(17.5f, 7.5f)
                lineTo(19.5f, 7.5f)
                moveTo(15.5f, 5.2f)
                lineTo(15.5f, 9.8f)
                moveTo(4.5f, 12f)
                lineTo(7.5f, 12f)
                moveTo(11.5f, 12f)
                lineTo(19.5f, 12f)
                moveTo(9.5f, 9.7f)
                lineTo(9.5f, 14.3f)
                moveTo(4.5f, 16.5f)
                lineTo(12.5f, 16.5f)
                moveTo(16.5f, 16.5f)
                lineTo(19.5f, 16.5f)
                moveTo(14.5f, 14.2f)
                lineTo(14.5f, 18.8f)
            }
        }
    }

    val Undo: ImageVector by lazy {
        icon("Undo") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8.5f, 13.5f)
                lineTo(4.5f, 9.5f)
                lineTo(8.5f, 5.5f)
                moveTo(4.5f, 9.5f)
                lineTo(14.5f, 9.5f)
                curveTo(17.5f, 9.5f, 19.5f, 11.4f, 19.5f, 14f)
                curveTo(19.5f, 16.6f, 17.5f, 18.5f, 14.5f, 18.5f)
                lineTo(11.5f, 18.5f)
            }
        }
    }

    val Redo: ImageVector by lazy {
        icon("Redo") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15.5f, 13.5f)
                lineTo(19.5f, 9.5f)
                lineTo(15.5f, 5.5f)
                moveTo(19.5f, 9.5f)
                lineTo(9.5f, 9.5f)
                curveTo(6.5f, 9.5f, 4.5f, 11.4f, 4.5f, 14f)
                curveTo(4.5f, 16.6f, 6.5f, 18.5f, 9.5f, 18.5f)
                lineTo(12.5f, 18.5f)
            }
        }
    }

    val ClearSweep: ImageVector by lazy {
        icon("ClearSweep") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 7f)
                lineTo(19f, 7f)
                moveTo(9.5f, 4.5f)
                lineTo(14.5f, 4.5f)
                moveTo(6.8f, 7f)
                lineTo(8f, 19f)
                lineTo(16f, 19f)
                lineTo(17.2f, 7f)
                moveTo(10.3f, 11f)
                lineTo(10.3f, 15f)
                moveTo(13.7f, 11f)
                lineTo(13.7f, 15f)
            }
        }
    }

    val ShapeLine: ImageVector by lazy {
        icon("ShapeLine") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(5.5f, 18.5f)
                lineTo(18.5f, 5.5f)
            }
        }
    }

    val ShapeArrow: ImageVector by lazy {
        icon("ShapeArrow") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5.5f, 18.5f)
                lineTo(18.5f, 5.5f)
                moveTo(11.5f, 5.5f)
                lineTo(18.5f, 5.5f)
                lineTo(18.5f, 12.5f)
            }
        }
    }

    val ShapeRect: ImageVector by lazy {
        icon("ShapeRect") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5.5f, 6.5f)
                lineTo(18.5f, 6.5f)
                lineTo(18.5f, 17.5f)
                lineTo(5.5f, 17.5f)
                close()
            }
        }
    }

    val ShapeOval: ImageVector by lazy {
        icon("ShapeOval") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f
            ) {
                moveTo(12f, 5.5f)
                arcTo(6.5f, 6.5f, 0f, true, false, 12f, 18.5f)
                arcTo(6.5f, 6.5f, 0f, true, false, 12f, 5.5f)
            }
        }
    }

    val Layers: ImageVector by lazy {
        icon("Layers") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4.5f)
                lineTo(19.5f, 8.8f)
                lineTo(12f, 13f)
                lineTo(4.5f, 8.8f)
                close()
                moveTo(4.5f, 12.8f)
                lineTo(12f, 17f)
                lineTo(19.5f, 12.8f)
                moveTo(4.5f, 16.5f)
                lineTo(12f, 20.5f)
                lineTo(19.5f, 16.5f)
            }
        }
    }

    val Download: ImageVector by lazy {
        icon("Download") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4.5f)
                lineTo(12f, 15f)
                moveTo(8f, 11f)
                lineTo(12f, 15f)
                lineTo(16f, 11f)
                moveTo(5.5f, 19f)
                lineTo(18.5f, 19f)
            }
        }
    }

    val OverlayPip: ImageVector by lazy {
        icon("OverlayPip") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 6f)
                lineTo(19.5f, 6f)
                lineTo(19.5f, 18f)
                lineTo(4.5f, 18f)
                close()
                moveTo(12f, 11f)
                lineTo(17f, 11f)
                lineTo(17f, 15.5f)
                lineTo(12f, 15.5f)
                close()
            }
        }
    }

    val Visibility: ImageVector by lazy {
        icon("Visibility") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 12f)
                curveTo(5.5f, 8f, 8.8f, 6.5f, 12f, 6.5f)
                curveTo(15.2f, 6.5f, 18.5f, 8f, 21f, 12f)
                curveTo(18.5f, 16f, 15.2f, 17.5f, 12f, 17.5f)
                curveTo(8.8f, 17.5f, 5.5f, 16f, 3f, 12f)
                close()
                moveTo(12f, 9.8f)
                arcTo(2.2f, 2.2f, 0f, true, false, 12f, 14.2f)
                arcTo(2.2f, 2.2f, 0f, true, false, 12f, 9.8f)
            }
        }
    }

    val VisibilityOff: ImageVector by lazy {
        icon("VisibilityOff") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 4f)
                lineTo(20f, 20f)
                moveTo(10.5f, 6.6f)
                curveTo(11f, 6.5f, 11.5f, 6.5f, 12f, 6.5f)
                curveTo(15.2f, 6.5f, 18.5f, 8f, 21f, 12f)
                curveTo(20.1f, 13.5f, 19f, 14.8f, 17.8f, 15.7f)
                moveTo(14.5f, 17.2f)
                curveTo(13.7f, 17.4f, 12.8f, 17.5f, 12f, 17.5f)
                curveTo(8.8f, 17.5f, 5.5f, 16f, 3f, 12f)
                curveTo(4f, 10.3f, 5.2f, 8.9f, 6.7f, 7.9f)
            }
        }
    }

    val ImageBackdrop: ImageVector by lazy {
        icon("ImageBackdrop") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 5.5f)
                lineTo(19.5f, 5.5f)
                lineTo(19.5f, 18.5f)
                lineTo(4.5f, 18.5f)
                close()
                moveTo(4.5f, 15.5f)
                lineTo(9.5f, 10.8f)
                lineTo(14f, 15f)
                lineTo(16.5f, 12.6f)
                lineTo(19.5f, 15.5f)
                moveTo(15f, 8.8f)
                arcTo(1.1f, 1.1f, 0f, true, false, 15f, 11f)
                arcTo(1.1f, 1.1f, 0f, true, false, 15f, 8.8f)
            }
        }
    }

    val TouchApp: ImageVector by lazy {
        icon("TouchApp") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9.5f, 11.5f)
                lineTo(9.5f, 6f)
                arcTo(1.5f, 1.5f, 0f, false, true, 12.5f, 6f)
                lineTo(12.5f, 11.2f)
                lineTo(16f, 11.8f)
                arcTo(1.8f, 1.8f, 0f, false, true, 17.8f, 13.6f)
                lineTo(17.2f, 18.8f)
                lineTo(8.8f, 18.8f)
                lineTo(6.5f, 14f)
                lineTo(9.5f, 13f)
                close()
            }
        }
    }

    val Pin: ImageVector by lazy {
        icon("Pin") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 4.5f)
                lineTo(15f, 4.5f)
                lineTo(14f, 10f)
                lineTo(17f, 13f)
                lineTo(7f, 13f)
                lineTo(10f, 10f)
                close()
                moveTo(12f, 13f)
                lineTo(12f, 19.5f)
            }
        }
    }

    val Home: ImageVector by lazy {
        icon("Home") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 11f)
                lineTo(12f, 4.8f)
                lineTo(19.5f, 11f)
                moveTo(6.5f, 9.8f)
                lineTo(6.5f, 19f)
                lineTo(17.5f, 19f)
                lineTo(17.5f, 9.8f)
            }
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(6f, 6f)
                lineTo(18f, 18f)
                moveTo(18f, 6f)
                lineTo(6f, 18f)
            }
        }
    }

    val ArrowBack: ImageVector by lazy {
        icon("ArrowBack") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(18.5f, 12f)
                lineTo(5.5f, 12f)
                moveTo(11f, 6.5f)
                lineTo(5.5f, 12f)
                lineTo(11f, 17.5f)
            }
        }
    }

    val Palette: ImageVector by lazy {
        icon("Palette") {
            path(
                fill = null,
                stroke = InkFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4f)
                curveTo(7.4f, 4f, 4f, 7.3f, 4f, 11.8f)
                curveTo(4f, 16.2f, 7.3f, 20f, 11.5f, 20f)
                curveTo(12.9f, 20f, 13.7f, 19.1f, 13.7f, 18f)
                curveTo(13.7f, 17.1f, 13.2f, 16.5f, 13.2f, 15.8f)
                curveTo(13.2f, 14.9f, 13.9f, 14.2f, 15f, 14.2f)
                lineTo(17.2f, 14.2f)
                curveTo(19f, 14.2f, 20f, 13f, 20f, 11.1f)
                curveTo(20f, 7.1f, 16.5f, 4f, 12f, 4f)
                close()
            }
        }
    }

    val MoreHoriz: ImageVector by lazy {
        icon("MoreHoriz") {
            path(fill = InkFill, pathFillType = PathFillType.NonZero) {
                moveTo(6.5f, 10.6f)
                arcTo(1.4f, 1.4f, 0f, true, false, 6.5f, 13.4f)
                arcTo(1.4f, 1.4f, 0f, true, false, 6.5f, 10.6f)
                moveTo(12f, 10.6f)
                arcTo(1.4f, 1.4f, 0f, true, false, 12f, 13.4f)
                arcTo(1.4f, 1.4f, 0f, true, false, 12f, 10.6f)
                moveTo(17.5f, 10.6f)
                arcTo(1.4f, 1.4f, 0f, true, false, 17.5f, 13.4f)
                arcTo(1.4f, 1.4f, 0f, true, false, 17.5f, 10.6f)
            }
        }
    }
}
