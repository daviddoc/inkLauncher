package com.github.gezimos.inkos.ui.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.github.gezimos.inkos.data.WidgetIndicatorPosition

/**
 * Ultra-subtle gray hairline indicator overlaid on the edge of the home widget container.
 * Uses [BoxScope.matchParentSize] so it never alters the widget's measured width/height,
 * consumes zero layout space, and does not intercept pointer events.
 */
@Composable
internal fun BoxScope.HomeWidgetEdgeIndicator(
    widgetCount: Int,
    activeIndex: Int,
    position: WidgetIndicatorPosition,
    baseColor: Color,
    visible: Boolean
) {
    if (!visible || widgetCount <= 1 || position == WidgetIndicatorPosition.NONE) return

    val clampedActive = activeIndex.coerceIn(0, widgetCount - 1)
    val inactiveColor = baseColor.copy(alpha = 0.22f)
    val activeColor = baseColor.copy(alpha = 0.56f)

    Canvas(
        modifier = Modifier
            .matchParentSize()
            .clearAndSetSemantics {}
            .testTag("home_widget_edge_indicator_${position.value}")
    ) {
        val isHorizontal = position == WidgetIndicatorPosition.BOTTOM
        val edgeInset = 2.5.dp.toPx()
        val endMargin = 8.dp.toPx()
        val availableAxis = ((if (isHorizontal) size.width else size.height) - endMargin * 2f)
        if (availableAxis <= 4f) return@Canvas

        val desiredInactiveLen = 14.dp.toPx()
        val desiredActiveLen = 22.dp.toPx()
        val desiredGap = 5.dp.toPx()

        val rawTotal = desiredActiveLen + (widgetCount - 1) * desiredInactiveLen + (widgetCount - 1) * desiredGap
        val scale = if (rawTotal > availableAxis && rawTotal > 0f) {
            (availableAxis / rawTotal).coerceAtLeast(0.2f)
        } else {
            1f
        }

        val inactiveLen = desiredInactiveLen * scale
        val activeLen = desiredActiveLen * scale
        val gap = desiredGap * scale
        val totalSpan = activeLen + (widgetCount - 1) * inactiveLen + (widgetCount - 1) * gap

        val activeStroke = 2.dp.toPx()
        val inactiveStroke = 1.5.dp.toPx()
        val axisSize = if (isHorizontal) size.width else size.height
        var cursor = ((axisSize - totalSpan) / 2f).coerceAtLeast(endMargin)

        for (i in 0 until widgetCount) {
            val isCurrent = i == clampedActive
            val segLen = if (isCurrent) activeLen else inactiveLen
            val stroke = if (isCurrent) activeStroke else inactiveStroke
            val color = if (isCurrent) activeColor else inactiveColor

            when (position) {
                WidgetIndicatorPosition.BOTTOM -> {
                    val y = (size.height - edgeInset).coerceAtLeast(stroke / 2f)
                    drawLine(
                        color = color,
                        start = Offset(cursor, y),
                        end = Offset(cursor + segLen, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
                WidgetIndicatorPosition.LEFT -> {
                    val x = edgeInset.coerceAtMost((size.width - stroke / 2f).coerceAtLeast(0f))
                    drawLine(
                        color = color,
                        start = Offset(x, cursor),
                        end = Offset(x, cursor + segLen),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
                WidgetIndicatorPosition.RIGHT -> {
                    val x = (size.width - edgeInset).coerceAtLeast(stroke / 2f)
                    drawLine(
                        color = color,
                        start = Offset(x, cursor),
                        end = Offset(x, cursor + segLen),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
                WidgetIndicatorPosition.NONE -> Unit
            }
            cursor += segLen + gap
        }
    }
}
