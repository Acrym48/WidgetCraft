package com.example.widget

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlin.math.abs
import kotlin.math.roundToInt

data class WidgetTouchTarget(
    val leftNorm: Float,
    val topNorm: Float,
    val rightNorm: Float,
    val bottomNorm: Float,
    val centerNormX: Float,
    val centerNormY: Float,
    val label: String = ""
)

data class PlannedHotspotBox(
    val target: WidgetTouchTarget,
    val padLeft: Int,
    val padTop: Int,
    val padRight: Int,
    val padBottom: Int
)

enum class AdaptiveGridProfile(val cols: Int, val rows: Int) {
    COMPACT_3X3(cols = 3, rows = 3),
    SQUARE_5X5(cols = 5, rows = 5),
    WIDE_8X4(cols = 8, rows = 4),
    TALL_4X6(cols = 4, rows = 6)
}

object WidgetTouchLayoutPlanner {

    const val MAX_HOTSPOTS = 32
    private const val MIN_BOX_DIMENSION_PX = 12f

    fun selectAdaptiveGridProfile(
        hostWidthDp: Int,
        hostHeightDp: Int,
        renderedAspectRatio: Float?
    ): AdaptiveGridProfile {
        if (hostWidthDp > 0 && hostHeightDp > 0) {
            if (hostWidthDp <= 150 && hostHeightDp <= 150) {
                return AdaptiveGridProfile.COMPACT_3X3
            }
            val ratio = hostWidthDp.toFloat() / hostHeightDp.toFloat()
            return when {
                ratio >= 1.42f -> AdaptiveGridProfile.WIDE_8X4
                ratio <= 0.78f -> AdaptiveGridProfile.TALL_4X6
                else -> AdaptiveGridProfile.SQUARE_5X5
            }
        }
        val aspect = renderedAspectRatio ?: 1f
        return when {
            aspect >= 1.42f -> AdaptiveGridProfile.WIDE_8X4
            aspect <= 0.78f -> AdaptiveGridProfile.TALL_4X6
            else -> AdaptiveGridProfile.SQUARE_5X5
        }
    }

    fun computeDrawnBitmapRect(
        hostWidthPx: Int,
        hostHeightPx: Int,
        renderedAspectRatio: Float?
    ): FloatArray {
        val safeW = hostWidthPx.coerceAtLeast(1).toFloat()
        val safeH = hostHeightPx.coerceAtLeast(1).toFloat()
        if (renderedAspectRatio == null || renderedAspectRatio <= 0f) {
            return floatArrayOf(0f, 0f, safeW, safeH)
        }
        val hostRatio = safeW / safeH
        return if (hostRatio > renderedAspectRatio) {
            val drawW = (safeH * renderedAspectRatio).coerceIn(1f, safeW)
            val drawLeft = (safeW - drawW) * 0.5f
            floatArrayOf(drawLeft, 0f, drawW, safeH)
        } else if (hostRatio < renderedAspectRatio) {
            val drawH = (safeW / renderedAspectRatio).coerceIn(1f, safeH)
            val drawTop = (safeH - drawH) * 0.5f
            floatArrayOf(0f, drawTop, safeW, drawH)
        } else {
            floatArrayOf(0f, 0f, safeW, safeH)
        }
    }

    fun planHotspotBoxes(
        targets: List<WidgetTouchTarget>,
        hostWidthPx: Int,
        hostHeightPx: Int,
        density: Float,
        renderedAspectRatio: Float?,
        maxHotspots: Int = MAX_HOTSPOTS
    ): List<PlannedHotspotBox> {
        if (targets.isEmpty() || hostWidthPx <= 0 || hostHeightPx <= 0) return emptyList()
        val safeDensity = density.coerceIn(1.0f, 4.5f)
        val minTouchPx = 30f * safeDensity
        val rect = computeDrawnBitmapRect(hostWidthPx, hostHeightPx, renderedAspectRatio)
        val drawLeft = rect[0]
        val drawTop = rect[1]
        val drawWidth = rect[2]
        val drawHeight = rect[3]
        val hostW = hostWidthPx.toFloat()
        val hostH = hostHeightPx.toFloat()

        data class MutableBox(
            val target: WidgetTouchTarget,
            var left: Float,
            var top: Float,
            var right: Float,
            var bottom: Float,
            val rawArea: Float,
            val rawCx: Float,
            val rawCy: Float
        )

        val capped = targets.take(maxHotspots)
        val rawBoxes = capped.map { t ->
            val l = (drawLeft + t.leftNorm.coerceIn(0f, 1f) * drawWidth).coerceIn(0f, hostW)
            val top = (drawTop + t.topNorm.coerceIn(0f, 1f) * drawHeight).coerceIn(0f, hostH)
            val r = (drawLeft + t.rightNorm.coerceIn(0f, 1f) * drawWidth).coerceIn(l, hostW)
            val b = (drawTop + t.bottomNorm.coerceIn(0f, 1f) * drawHeight).coerceIn(top, hostH)
            val w = (r - l).coerceAtLeast(1f)
            val h = (b - top).coerceAtLeast(1f)
            val cx = (l + r) * 0.5f
            val cy = (top + b) * 0.5f
            MutableBox(
                target = t,
                left = l,
                top = top,
                right = r,
                bottom = b,
                rawArea = w * h,
                rawCx = cx,
                rawCy = cy
            )
        }

        // Expand small hitboxes symmetrically toward minTouchPx while respecting sibling midpoints
        for (i in rawBoxes.indices) {
            val cur = rawBoxes[i]
            val curW = cur.right - cur.left
            val curH = cur.bottom - cur.top
            if (curW < minTouchPx) {
                val extra = (minTouchPx - curW) * 0.5f
                var targetLeft = (cur.left - extra).coerceAtLeast(0f)
                var targetRight = (cur.right + extra).coerceAtMost(hostW)
                for (j in rawBoxes.indices) {
                    if (i == j) continue
                    val other = rawBoxes[j]
                    val verticallyAligned = other.bottom > cur.top - minTouchPx * 0.5f &&
                        other.top < cur.bottom + minTouchPx * 0.5f
                    if (!verticallyAligned) continue
                    if (other.rawCx < cur.rawCx) {
                        val mid = (other.rawCx + cur.rawCx) * 0.5f
                        if (targetLeft < mid) targetLeft = mid.coerceAtMost(cur.left)
                    } else if (other.rawCx > cur.rawCx) {
                        val mid = (other.rawCx + cur.rawCx) * 0.5f
                        if (targetRight > mid) targetRight = mid.coerceAtLeast(cur.right)
                    }
                }
                cur.left = targetLeft
                cur.right = targetRight.coerceAtLeast(cur.left + MIN_BOX_DIMENSION_PX)
            }
            if (curH < minTouchPx) {
                val extra = (minTouchPx - curH) * 0.5f
                var targetTop = (cur.top - extra).coerceAtLeast(0f)
                var targetBottom = (cur.bottom + extra).coerceAtMost(hostH)
                for (j in rawBoxes.indices) {
                    if (i == j) continue
                    val other = rawBoxes[j]
                    val horizontallyAligned = other.right > cur.left - minTouchPx * 0.5f &&
                        other.left < cur.right + minTouchPx * 0.5f
                    if (!horizontallyAligned) continue
                    if (other.rawCy < cur.rawCy) {
                        val mid = (other.rawCy + cur.rawCy) * 0.5f
                        if (targetTop < mid) targetTop = mid.coerceAtMost(cur.top)
                    } else if (other.rawCy > cur.rawCy) {
                        val mid = (other.rawCy + cur.rawCy) * 0.5f
                        if (targetBottom > mid) targetBottom = mid.coerceAtLeast(cur.bottom)
                    }
                }
                cur.top = targetTop
                cur.bottom = targetBottom.coerceAtLeast(cur.top + MIN_BOX_DIMENSION_PX)
            }
        }

        // Larger areas first so smaller child/nested targets sit on top in FrameLayout z-order
        val sorted = rawBoxes.sortedByDescending { it.rawArea }
        val minW = MIN_BOX_DIMENSION_PX.roundToInt().coerceAtMost(hostWidthPx)
        val minH = MIN_BOX_DIMENSION_PX.roundToInt().coerceAtMost(hostHeightPx)

        return sorted.map { box ->
            val maxPadL = (hostWidthPx - minW).coerceAtLeast(0)
            val maxPadT = (hostHeightPx - minH).coerceAtLeast(0)
            val padLeft = box.left.roundToInt().coerceIn(0, maxPadL)
            val padTop = box.top.roundToInt().coerceIn(0, maxPadT)
            val padRight = (hostWidthPx - box.right.roundToInt())
                .coerceIn(0, (hostWidthPx - padLeft - minW).coerceAtLeast(0))
            val padBottom = (hostHeightPx - box.bottom.roundToInt())
                .coerceIn(0, (hostHeightPx - padTop - minH).coerceAtLeast(0))
            PlannedHotspotBox(
                target = box.target,
                padLeft = padLeft,
                padTop = padTop,
                padRight = padRight,
                padBottom = padBottom
            )
        }
    }

    private data class WireTouchTarget(
        val l: Float? = null,
        val t: Float? = null,
        val r: Float? = null,
        val b: Float? = null,
        val cx: Float? = null,
        val cy: Float? = null,
        val label: String? = null
    )

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val wireListAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, WireTouchTarget::class.java)
        moshi.adapter<List<WireTouchTarget>>(type)
    }

    private val stringAdapter by lazy {
        moshi.adapter(String::class.java)
    }

    fun parseTouchTargetsJson(rawJson: String?): List<WidgetTouchTarget> {
        if (rawJson.isNullOrBlank()) return emptyList()
        val trimmed = rawJson.trim()
        val unquoted = if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
            runCatching { stringAdapter.fromJson(trimmed) }.getOrNull() ?: trimmed
        } else {
            trimmed
        }
        if (!unquoted.startsWith("[")) return emptyList()
        val parsed = runCatching { wireListAdapter.fromJson(unquoted) }.getOrNull().orEmpty()
        return parsed.take(MAX_HOTSPOTS).mapNotNull { item ->
            val l = item.l ?: return@mapNotNull null
            val t = item.t ?: return@mapNotNull null
            val r = item.r ?: return@mapNotNull null
            val b = item.b ?: return@mapNotNull null
            if (l.isNaN() || t.isNaN() || r.isNaN() || b.isNaN()) return@mapNotNull null
            if (abs(r - l) <= 0.002f || abs(b - t) <= 0.002f) return@mapNotNull null
            val cx = (item.cx ?: ((l + r) * 0.5f)).coerceIn(0.01f, 0.99f)
            val cy = (item.cy ?: ((t + b) * 0.5f)).coerceIn(0.01f, 0.99f)
            WidgetTouchTarget(
                leftNorm = l.coerceIn(0f, 1f),
                topNorm = t.coerceIn(0f, 1f),
                rightNorm = r.coerceIn(0f, 1f),
                bottomNorm = b.coerceIn(0f, 1f),
                centerNormX = cx,
                centerNormY = cy,
                label = item.label.orEmpty().trim().take(64)
            )
        }
    }

    fun serializeTouchTargetsJson(targets: List<WidgetTouchTarget>): String {
        val wire = targets.take(MAX_HOTSPOTS).map { target ->
            WireTouchTarget(
                l = target.leftNorm,
                t = target.topNorm,
                r = target.rightNorm,
                b = target.bottomNorm,
                cx = target.centerNormX,
                cy = target.centerNormY,
                label = target.label.takeIf { it.isNotBlank() }
            )
        }
        return runCatching { wireListAdapter.toJson(wire) }.getOrDefault("[]")
    }
}
