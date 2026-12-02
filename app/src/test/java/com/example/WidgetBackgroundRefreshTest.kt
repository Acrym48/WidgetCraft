package com.example

import com.example.model.WidgetGestureType
import com.example.model.WidgetRefreshInterval
import com.example.model.WidgetSizePreset
import com.example.model.WidgetTemplates
import com.example.widget.AdaptiveGridProfile
import com.example.widget.HeadlessWidgetRuntimePool
import com.example.widget.WidgetBackgroundUpdateScheduler
import com.example.widget.WidgetBindingStore
import com.example.widget.WidgetCraftAppWidgetProvider
import com.example.widget.WidgetTouchLayoutPlanner
import com.example.widget.WidgetTouchTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetBackgroundRefreshTest {

    @Test
    fun `fromMinutes and fromSeconds map second and minute presets cleanly`() {
        assertEquals(WidgetRefreshInterval.OFF, WidgetRefreshInterval.fromMinutes(0))
        assertEquals(WidgetRefreshInterval.OFF, WidgetRefreshInterval.fromMinutes(null))
        assertEquals(WidgetRefreshInterval.OFF, WidgetRefreshInterval.fromMinutes(99))
        assertEquals(WidgetRefreshInterval.EVERY_MINUTE, WidgetRefreshInterval.fromMinutes(1))
        assertEquals(WidgetRefreshInterval.EVERY_15_MINUTES, WidgetRefreshInterval.fromMinutes(15))
        assertEquals(WidgetRefreshInterval.EVERY_30_MINUTES, WidgetRefreshInterval.fromMinutes(30))
        assertEquals(WidgetRefreshInterval.EVERY_HOUR, WidgetRefreshInterval.fromMinutes(60))

        assertEquals(WidgetRefreshInterval.EVERY_HALF_SECOND, WidgetRefreshInterval.fromMillis(500L))
        assertEquals(WidgetRefreshInterval.EVERY_1_SECOND, WidgetRefreshInterval.fromSeconds(1))
        assertEquals(WidgetRefreshInterval.EVERY_5_SECONDS, WidgetRefreshInterval.fromSeconds(5))
        assertEquals(WidgetRefreshInterval.EVERY_10_SECONDS, WidgetRefreshInterval.fromSeconds(10))
        assertEquals(WidgetRefreshInterval.EVERY_30_SECONDS, WidgetRefreshInterval.fromSeconds(30))
        assertEquals(12, WidgetRefreshInterval.resolveSeconds(12, 0))
        assertEquals(900, WidgetRefreshInterval.resolveSeconds(0, 15))
        assertEquals(500L, WidgetRefreshInterval.parseSecondsInputToMillis("0.5"))
        assertEquals(500L, WidgetRefreshInterval.parseSecondsInputToMillis("0,5"))
        assertEquals(1500L, WidgetRefreshInterval.parseSecondsInputToMillis("1.5"))
        assertNull(WidgetRefreshInterval.parseSecondsInputToMillis("0.4"))
        assertEquals("0.5 сек", WidgetRefreshInterval.formatLabel(500L))
        assertEquals("1.5 с", WidgetRefreshInterval.formatShortLabel(1500L))
        assertEquals("12 сек", WidgetRefreshInterval.formatLabel(12))
        assertEquals("12 с", WidgetRefreshInterval.formatShortLabel(12))
    }

    @Test
    fun `material clock template defaults to 1 minute refresh and exposes onWidgetUpdate hook`() {
        val clock = WidgetTemplates.all.firstOrNull { it.id == "tpl_material_clock" }
        assertNotNull(clock)
        assertEquals(WidgetRefreshInterval.EVERY_MINUTE, clock!!.refreshInterval)
        assertTrue(clock.jsCode.contains("window.onWidgetUpdate"))
    }

    @Test
    fun `isWidgetDueForRefresh handles 1s boundary and sub-minute second intervals`() {
        val secStart = 1_700_000_040_000L // divisible by 1000
        assertFalse(
            WidgetBackgroundUpdateScheduler.isWidgetDueForRefresh(
                intervalSeconds = 1,
                lastRenderedAtMillis = secStart + 100L,
                nowMillis = secStart + 500L
            )
        )
        assertTrue(
            WidgetBackgroundUpdateScheduler.isWidgetDueForRefresh(
                intervalSeconds = 1,
                lastRenderedAtMillis = secStart + 800L,
                nowMillis = secStart + 1_050L
            )
        )

        assertFalse(
            WidgetBackgroundUpdateScheduler.isWidgetDueForRefresh(
                intervalMillis = 500L,
                lastRenderedAtMillis = secStart,
                nowMillis = secStart + 250L
            )
        )
        assertTrue(
            WidgetBackgroundUpdateScheduler.isWidgetDueForRefresh(
                intervalMillis = 500L,
                lastRenderedAtMillis = secStart,
                nowMillis = secStart + 500L
            )
        )

        assertFalse(
            WidgetBackgroundUpdateScheduler.isWidgetDueForRefresh(
                intervalSeconds = 5,
                lastRenderedAtMillis = secStart,
                nowMillis = secStart + 3_000L
            )
        )
        assertTrue(
            WidgetBackgroundUpdateScheduler.isWidgetDueForRefresh(
                intervalSeconds = 5,
                lastRenderedAtMillis = secStart,
                nowMillis = secStart + 5_000L
            )
        )
    }

    @Test
    fun `isWidgetDueForRefresh deduplicates same wall-clock minute and triggers on boundary`() {
        val minuteStart = 1_700_000_040_000L // divisible by 60_000
        assertFalse(
            WidgetBackgroundUpdateScheduler.isWidgetDueForRefresh(
                interval = WidgetRefreshInterval.OFF,
                lastRenderedAtMillis = 0L,
                nowMillis = minuteStart
            )
        )

        assertFalse(
            WidgetBackgroundUpdateScheduler.isWidgetDueForRefresh(
                interval = WidgetRefreshInterval.EVERY_MINUTE,
                lastRenderedAtMillis = minuteStart + 5_000L,
                nowMillis = minuteStart + 25_000L
            )
        )

        assertTrue(
            WidgetBackgroundUpdateScheduler.isWidgetDueForRefresh(
                interval = WidgetRefreshInterval.EVERY_MINUTE,
                lastRenderedAtMillis = minuteStart + 50_000L,
                nowMillis = minuteStart + 60_100L
            )
        )

        assertTrue(
            WidgetBackgroundUpdateScheduler.isWidgetDueForRefresh(
                interval = WidgetRefreshInterval.EVERY_MINUTE,
                lastRenderedAtMillis = 0L,
                nowMillis = minuteStart
            )
        )
    }

    @Test
    fun `isWidgetDueForRefresh enforces 15m and 60m intervals`() {
        val t0 = 1_700_000_000_000L
        assertFalse(
            WidgetBackgroundUpdateScheduler.isWidgetDueForRefresh(
                interval = WidgetRefreshInterval.EVERY_15_MINUTES,
                lastRenderedAtMillis = t0,
                nowMillis = t0 + 10 * 60_000L
            )
        )
        assertTrue(
            WidgetBackgroundUpdateScheduler.isWidgetDueForRefresh(
                interval = WidgetRefreshInterval.EVERY_15_MINUTES,
                lastRenderedAtMillis = t0,
                nowMillis = t0 + 15 * 60_000L
            )
        )
        assertFalse(
            WidgetBackgroundUpdateScheduler.isWidgetDueForRefresh(
                interval = WidgetRefreshInterval.EVERY_HOUR,
                lastRenderedAtMillis = t0,
                nowMillis = t0 + 45 * 60_000L
            )
        )
        assertTrue(
            WidgetBackgroundUpdateScheduler.isWidgetDueForRefresh(
                interval = WidgetRefreshInterval.EVERY_HOUR,
                lastRenderedAtMillis = t0,
                nowMillis = t0 + 60 * 60_000L
            )
        )
    }

    @Test
    fun `computeNextTriggerMillis and computeNextSubMinuteDelayMillis calculate accurate delays`() {
        val now = 1_700_000_040_000L // minute & second boundary
        assertNull(
            WidgetBackgroundUpdateScheduler.computeNextTriggerMillis(
                activeSchedules = listOf(WidgetRefreshInterval.OFF to 0L),
                nowMillis = now
            )
        )

        val next = WidgetBackgroundUpdateScheduler.computeNextTriggerMillis(
            activeSchedules = listOf(
                WidgetRefreshInterval.EVERY_HOUR to now,
                WidgetRefreshInterval.EVERY_MINUTE to now
            ),
            nowMillis = now + 12_000L
        )
        assertNotNull(next)
        assertEquals(now + 60_150L, next!!)

        assertNull(
            WidgetBackgroundUpdateScheduler.computeNextSubMinuteDelayMillis(
                subMinuteSchedules = listOf(60 to now, 0 to 0L),
                nowMillis = now
            )
        )
        val subDelay = WidgetBackgroundUpdateScheduler.computeNextSubMinuteDelayMillis(
            subMinuteSchedules = listOf(10 to now, 1 to now),
            nowMillis = now + 400L
        )
        assertNotNull(subDelay)
        assertEquals(620L, subDelay!!)

        val halfSecondDelay = WidgetBackgroundUpdateScheduler.computeNextSubMinuteDelayMillisForMillis(
            subMinuteSchedules = listOf(500L to now, 1_000L to now),
            nowMillis = now + 200L
        )
        assertNotNull(halfSecondDelay)
        assertEquals(300L, halfSecondDelay!!)
    }

    @Test
    fun `computeNormalizedTapFromGridCell compensates for AppWidgetOptions letterboxing`() {
        // Host is wider (400x100, ratio 4.0) than square rendered bitmap (ratio 1.0)
        // Left/right pillarbox means x in host space maps closer to center [0.375..0.625] -> normalized [0..1]
        val (centerX, centerY) = WidgetCraftAppWidgetProvider.computeNormalizedTapFromGridCell(
            col = 1,
            row = 2,
            hostWidthDp = 400,
            hostHeightDp = 100,
            renderedAspectRatio = 1.0f
        )
        // col 1 center in 4 cols is 0.375, which sits at the left edge of a centered 0.25-wide square
        assertTrue(centerX <= 0.1f)
        assertTrue(centerY in 0.35f..0.48f)

        val (midX, _) = WidgetCraftAppWidgetProvider.computeNormalizedTapFromGridCell(
            col = 0,
            row = 0,
            hostWidthDp = 180,
            hostHeightDp = 180,
            renderedAspectRatio = 1.0f
        )
        assertEquals(0.125f, midX, 0.01f)
    }

    @Test
    fun `classifyTapGesture detects double_tap within time and spatial threshold`() {
        val g1 = WidgetBindingStore.classifyTapGesture(
            lastTapMs = 1_000L,
            lastX = 0.5f,
            lastY = 0.5f,
            nowMs = 1_250L,
            x = 0.54f,
            y = 0.52f
        )
        assertEquals(WidgetGestureType.DOUBLE_TAP, g1)

        val slowSecondTap = WidgetBindingStore.classifyTapGesture(
            lastTapMs = 1_000L,
            lastX = 0.5f,
            lastY = 0.5f,
            nowMs = 1_900L,
            x = 0.5f,
            y = 0.5f
        )
        assertEquals(WidgetGestureType.TAP, slowSecondTap)

        val farSecondTap = WidgetBindingStore.classifyTapGesture(
            lastTapMs = 1_000L,
            lastX = 0.1f,
            lastY = 0.1f,
            nowMs = 1_200L,
            x = 0.85f,
            y = 0.85f
        )
        assertEquals(WidgetGestureType.TAP, farSecondTap)
    }

    @Test
    fun `4x2 widget snapshot size scales above 480px while staying within safe Binder byte budget`() {
        val (w, h) = HeadlessWidgetRuntimePool.resolvePixelSize(
            sizePreset = WidgetSizePreset.FOUR_BY_TWO,
            cellWidthDp = 330,
            cellHeightDp = 170,
            density = 3.0f
        )
        assertTrue("Expected crisp 4x2 width >= 640px, got $w", w >= 640)
        assertTrue("Expected crisp 4x2 height >= 320px, got $h", h >= 320)
        assertTrue("Expected safe Binder budget <= 905_000 bytes, got ${w * h * 4}", w * h * 4L <= 905_000L)
    }

    @Test
    fun `computeNextSubMinuteDelayMillisForMillis advances cleanly when near 1s boundary`() {
        val base = 1_700_000_040_000L
        val delayNearBoundary = WidgetBackgroundUpdateScheduler.computeNextSubMinuteDelayMillisForMillis(
            subMinuteSchedules = listOf(1_000L to base),
            nowMillis = base + 960L // only 60ms before base+1020
        )
        assertNotNull(delayNearBoundary)
        assertTrue("Expected delay >= 200ms to avoid skipped frame, got $delayNearBoundary", delayNearBoundary!! >= 200L)
    }

    @Test
    fun `selectAdaptiveGridProfile picks aspect-aware fallback grid for 1x1 4x2 4x4 and tall widgets`() {
        assertEquals(
            AdaptiveGridProfile.COMPACT_3X3,
            WidgetTouchLayoutPlanner.selectAdaptiveGridProfile(110, 110, 1.0f)
        )
        assertEquals(
            AdaptiveGridProfile.WIDE_8X4,
            WidgetTouchLayoutPlanner.selectAdaptiveGridProfile(336, 172, 1.95f)
        )
        assertEquals(
            AdaptiveGridProfile.SQUARE_5X5,
            WidgetTouchLayoutPlanner.selectAdaptiveGridProfile(336, 336, 1.0f)
        )
        assertEquals(
            AdaptiveGridProfile.TALL_4X6,
            WidgetTouchLayoutPlanner.selectAdaptiveGridProfile(180, 320, 0.56f)
        )
    }

    @Test
    fun `planHotspotBoxes aligns DOM buttons to fitCenter bounds and prevents tiny siblings from overlapping`() {
        val targets = listOf(
            WidgetTouchTarget(0.70f, 0.10f, 0.76f, 0.22f, 0.73f, 0.16f, "Тон 1"),
            WidgetTouchTarget(0.79f, 0.10f, 0.85f, 0.22f, 0.82f, 0.16f, "Тон 2"),
            WidgetTouchTarget(0.88f, 0.10f, 0.94f, 0.22f, 0.91f, 0.16f, "Тон 3")
        )
        val boxes = WidgetTouchLayoutPlanner.planHotspotBoxes(
            targets = targets,
            hostWidthPx = 900,
            hostHeightPx = 450,
            density = 3.0f,
            renderedAspectRatio = 2.0f
        )
        assertEquals(3, boxes.size)
        val sortedByLeft = boxes.sortedBy { it.padLeft }
        for (i in 0 until sortedByLeft.size - 1) {
            val curRightEdge = 900 - sortedByLeft[i].padRight
            val nextLeftEdge = sortedByLeft[i + 1].padLeft
            assertTrue(
                "Adjacent dot hotspots should not cross each other: $curRightEdge <= $nextLeftEdge",
                curRightEdge <= nextLeftEdge + 1
            )
        }
    }

    @Test
    fun `parseTouchTargetsJson and serializeTouchTargetsJson round-trip cleanly`() {
        val input = listOf(
            WidgetTouchTarget(0.1f, 0.2f, 0.4f, 0.5f, 0.25f, 0.35f, "+250 мл"),
            WidgetTouchTarget(0.6f, 0.2f, 0.9f, 0.5f, 0.75f, 0.35f, "Сброс")
        )
        val json = WidgetTouchLayoutPlanner.serializeTouchTargetsJson(input)
        val parsed = WidgetTouchLayoutPlanner.parseTouchTargetsJson(json)
        assertEquals(2, parsed.size)
        assertEquals("+250 мл", parsed[0].label)
        assertEquals(0.25f, parsed[0].centerNormX, 0.001f)
        assertEquals("Сброс", parsed[1].label)
    }
}
