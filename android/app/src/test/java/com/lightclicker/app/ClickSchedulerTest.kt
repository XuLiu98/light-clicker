package com.lightclicker.app.engine

import com.lightclicker.app.data.ClickPoint
import com.lightclicker.app.data.ClickPreset
import com.lightclicker.app.data.JitterConfig
import com.lightclicker.app.data.OverlayOpacity
import com.lightclicker.app.data.StopMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ClickSchedulerTest {

    @Test
    fun cyclesThroughMultiplePointsAndStopsAtMaxCycles() {
        val scheduler = ClickScheduler(Random(42))
        val preset = ClickPreset(
            id = "t1",
            name = "Multi",
            points = listOf(
                ClickPoint(id = "p1", order = 1, normX = 0.2f, normY = 0.3f, intervalMs = 200L, pressDurationMs = 40L),
                ClickPoint(id = "p2", order = 2, normX = 0.8f, normY = 0.7f, intervalMs = 300L, pressDurationMs = 50L)
            ),
            stopMode = StopMode.MAX_CYCLES,
            maxCycles = 2,
            jitter = JitterConfig(enabled = false)
        )
        scheduler.reset(nowMs = 1000L)

        val tap1 = scheduler.nextTap(preset, { pt -> pt.normX * 1000f to pt.normY * 2000f }, 1000, 2000, 1000L)
        assertNotNull(tap1)
        assertEquals("p1", tap1!!.point.id)
        assertEquals(0, tap1.completedCyclesAfterTap)
        assertFalse(tap1.shouldStopAfterTap)

        val tap2 = scheduler.nextTap(preset, { pt -> pt.normX * 1000f to pt.normY * 2000f }, 1000, 2000, 1240L)
        assertNotNull(tap2)
        assertEquals("p2", tap2!!.point.id)
        assertEquals(1, tap2.completedCyclesAfterTap)
        assertFalse(tap2.shouldStopAfterTap)

        val tap3 = scheduler.nextTap(preset, { pt -> pt.normX * 1000f to pt.normY * 2000f }, 1000, 2000, 1590L)
        assertNotNull(tap3)
        assertEquals("p1", tap3!!.point.id)
        assertEquals(1, tap3.completedCyclesAfterTap)
        assertFalse(tap3.shouldStopAfterTap)

        val tap4 = scheduler.nextTap(preset, { pt -> pt.normX * 1000f to pt.normY * 2000f }, 1000, 2000, 1830L)
        assertNotNull(tap4)
        assertEquals("p2", tap4!!.point.id)
        assertEquals(2, tap4.completedCyclesAfterTap)
        assertTrue(tap4.shouldStopAfterTap)

        val tap5 = scheduler.nextTap(preset, { pt -> pt.normX * 1000f to pt.normY * 2000f }, 1000, 2000, 2200L)
        assertNull(tap5)
    }

    @Test
    fun jitterStaysWithinBoundsAndClampsToScreen() {
        val scheduler = ClickScheduler(Random(7))
        val jitter = JitterConfig(enabled = true, timeJitterMs = 50L, positionJitterPx = 15)

        repeat(200) {
            val t = scheduler.applyTimeJitter(40L, jitter)
            assertTrue("Expected delay >= 30ms, got $t", t >= ClickPoint.MIN_INTERVAL_MS)
            assertTrue("Expected delay <= 90ms, got $t", t <= 90L)

            val (x, y) = scheduler.applyPositionJitter(3f, 1995f, jitter, 1080, 2000)
            assertTrue(x in 1f..1078f)
            assertTrue(y in 1f..1998f)
        }
    }

    @Test
    fun durationModeStopsOnceElapsedReachesTarget() {
        val scheduler = ClickScheduler(Random(1))
        val preset = ClickPreset(
            id = "d1",
            name = "Timed",
            points = listOf(ClickPoint(id = "p1", order = 1, normX = 0.5f, normY = 0.5f)),
            stopMode = StopMode.DURATION_SECONDS,
            durationSeconds = 5
        )
        scheduler.reset(nowMs = 10_000L)
        assertFalse(scheduler.shouldStopBeforeTap(preset, 14_999L))
        assertTrue(scheduler.shouldStopBeforeTap(preset, 15_000L))
    }

    @Test
    fun presetSanitizerClampsInvalidInputs() {
        val dirty = ClickPreset(
            name = "   ",
            points = listOf(
                ClickPoint(order = 99, normX = -1f, normY = 5f, intervalMs = 1L, pressDurationMs = 99_999L)
            ),
            maxCycles = 0,
            durationSeconds = -10,
            jitter = JitterConfig(enabled = true, timeJitterMs = 99_999L, positionJitterPx = 500)
        ).sanitized()

        assertEquals("未命名方案", dirty.name)
        assertEquals(1, dirty.points.first().order)
        assertEquals(0.03f, dirty.points.first().normX, 0.001f)
        assertEquals(0.95f, dirty.points.first().normY, 0.001f)
        assertEquals(ClickPoint.MIN_INTERVAL_MS, dirty.points.first().intervalMs)
        assertEquals(ClickPoint.MAX_PRESS_DURATION_MS, dirty.points.first().pressDurationMs)
        assertEquals(1, dirty.maxCycles)
        assertEquals(1, dirty.durationSeconds)
        assertEquals(5_000L, dirty.jitter.timeJitterMs)
        assertEquals(60, dirty.jitter.positionJitterPx)
    }

    @Test
    fun overlayOpacityDefaultsAndCapsProperly() {
        assertEquals(30, OverlayOpacity.DEFAULT_PERCENT)
        assertEquals(10, OverlayOpacity.clampPercent(0))
        assertEquals(10, OverlayOpacity.clampPercent(-25))
        assertEquals(100, OverlayOpacity.clampPercent(150))
        assertEquals(0.30f, OverlayOpacity.ballOrBadgeIdleAlpha(30), 0.001f)
        assertEquals(0.30f, OverlayOpacity.badgeRunningAlpha(30), 0.001f)
        assertEquals(0.55f, OverlayOpacity.badgeRunningAlpha(95), 0.001f)
        assertEquals(0.85f, OverlayOpacity.expandedPanelAlpha(10), 0.001f)
        assertEquals(0.95f, OverlayOpacity.expandedPanelAlpha(95), 0.001f)
    }
}
