package com.github.gezimos.inkos.ui.bookmarks

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.gezimos.inkos.data.bookmarks.BookmarkIconSpec
import com.github.gezimos.inkos.data.bookmarks.VectorPrimitive
import java.util.concurrent.ConcurrentHashMap

private object ParsedVectorPathCache {
    private val cache = ConcurrentHashMap<String, Path>()

    fun getOrParse(d: String, evenOdd: Boolean): Path {
        val key = if (evenOdd) "eo:$d" else "nz:$d"
        return cache.getOrPut(key) {
            try {
                PathParser().parsePathString(d).toPath().apply {
                    fillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero
                }
            } catch (_: Exception) {
                Path()
            }
        }
    }
}

@Composable
fun BookmarkIconCanvas(
    spec: BookmarkIconSpec,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    contentDescription: String? = null
) {
    val preparedPaths = remember(spec.id, spec.evenOdd) {
        spec.primitives.mapNotNull { primitive ->
            when (primitive) {
                is VectorPrimitive.PathData -> {
                    primitive to ParsedVectorPathCache.getOrParse(primitive.d, spec.evenOdd)
                }
                is VectorPrimitive.Poly -> {
                    val path = Path().apply {
                        primitive.points.firstOrNull()?.let { (x0, y0) ->
                            moveTo(x0, y0)
                            for (i in 1 until primitive.points.size) {
                                val (x, y) = primitive.points[i]
                                lineTo(x, y)
                            }
                            if (primitive.closed) close()
                        }
                    }
                    primitive to path
                }
                else -> null
            }
        }.toMap()
    }

    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .size(size)
            .then(semanticsModifier)
    ) {
        val viewport = 24f
        val scale = minOf(this.size.width, this.size.height) / viewport
        if (scale <= 0f) return@Canvas
        val dx = (this.size.width - viewport * scale) / 2f
        val dy = (this.size.height - viewport * scale) / 2f

        val strokeStyle = Stroke(
            width = 1.6f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        withTransform({
            translate(left = dx, top = dy)
            scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
        }) {
            for (primitive in spec.primitives) {
                when (primitive) {
                    is VectorPrimitive.PathData -> {
                        val path = preparedPaths[primitive] ?: continue
                        val color = if (primitive.alpha < 1f) {
                            tint.copy(alpha = tint.alpha * primitive.alpha)
                        } else {
                            tint
                        }
                        drawPath(
                            path = path,
                            color = color,
                            style = if (spec.stroked) strokeStyle else Fill
                        )
                    }
                    is VectorPrimitive.Rect -> {
                        drawRoundRect(
                            color = tint,
                            topLeft = Offset(primitive.x, primitive.y),
                            size = Size(primitive.w, primitive.h),
                            cornerRadius = CornerRadius(primitive.rx, primitive.rx),
                            style = if (spec.stroked) strokeStyle else Fill
                        )
                    }
                    is VectorPrimitive.Circle -> {
                        drawCircle(
                            color = tint,
                            radius = primitive.r,
                            center = Offset(primitive.cx, primitive.cy),
                            style = if (spec.stroked) strokeStyle else Fill
                        )
                    }
                    is VectorPrimitive.Ellipse -> {
                        drawOval(
                            color = tint,
                            topLeft = Offset(primitive.cx - primitive.rx, primitive.cy - primitive.ry),
                            size = Size(primitive.rx * 2f, primitive.ry * 2f),
                            style = if (spec.stroked) strokeStyle else Fill
                        )
                    }
                    is VectorPrimitive.Line -> {
                        drawLine(
                            color = tint,
                            start = Offset(primitive.x1, primitive.y1),
                            end = Offset(primitive.x2, primitive.y2),
                            strokeWidth = 1.6f,
                            cap = StrokeCap.Round
                        )
                    }
                    is VectorPrimitive.Poly -> {
                        val path = preparedPaths[primitive] ?: continue
                        drawPath(
                            path = path,
                            color = tint,
                            style = if (spec.stroked) strokeStyle else Fill
                        )
                    }
                }
            }
        }
    }
}
