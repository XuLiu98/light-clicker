package com.lightclicker.app.engine

import com.lightclicker.app.data.ClickPoint
import com.lightclicker.app.data.ClickPreset
import com.lightclicker.app.data.JitterConfig
import com.lightclicker.app.data.StopMode
import kotlin.random.Random

data class ScheduledTap(
    val point: ClickPoint,
    val xPx: Float,
    val yPx: Float,
    val pressDurationMs: Long,
    val delayAfterMs: Long,
    val completedCyclesAfterTap: Int,
    val totalClicksAfterTap: Int,
    val shouldStopAfterTap: Boolean
)

/**
 * Pure Kotlin scheduling calculator for multi-point sequential clicking,
 * stop conditions, and optional time/coordinate jitter.
 * Kept free of Android framework classes so it is cleanly unit-testable.
 */
class ClickScheduler(
    private val random: Random = Random.Default
) {
    private var cursorIndex: Int = 0
    private var completedCycles: Int = 0
    private var totalClicks: Int = 0
    private var startTimeMs: Long = 0L

    fun reset(nowMs: Long) {
        cursorIndex = 0
        completedCycles = 0
        totalClicks = 0
        startTimeMs = nowMs
    }

    fun restoreElapsed(elapsedMs: Long, nowMs: Long) {
        startTimeMs = nowMs - elapsedMs.coerceAtLeast(0L)
    }

    fun elapsedMs(nowMs: Long): Long = (nowMs - startTimeMs).coerceAtLeast(0L)

    fun currentCycles(): Int = completedCycles

    fun currentClicks(): Int = totalClicks

    fun shouldStopBeforeTap(preset: ClickPreset, nowMs: Long): Boolean {
        val activePoints = preset.points.filter { it.enabled }
        if (activePoints.isEmpty()) return true
        return when (preset.stopMode) {
            StopMode.INFINITE -> false
            StopMode.MAX_CYCLES -> completedCycles >= preset.maxCycles.coerceAtLeast(1)
            StopMode.DURATION_SECONDS -> elapsedMs(nowMs) >= preset.durationSeconds.coerceAtLeast(1) * 1000L
        }
    }

    fun nextTap(
        preset: ClickPreset,
        pointCenterPx: (ClickPoint) -> Pair<Float, Float>,
        screenWidthPx: Int,
        screenHeightPx: Int,
        nowMs: Long
    ): ScheduledTap? {
        val activePoints = preset.points.filter { it.enabled }
        if (activePoints.isEmpty() || shouldStopBeforeTap(preset, nowMs)) {
            return null
        }

        if (cursorIndex >= activePoints.size) {
            cursorIndex = 0
        }
        val point = activePoints[cursorIndex]
        val (baseX, baseY) = pointCenterPx(point)

        val (xPx, yPx) = applyPositionJitter(
            baseX = baseX,
            baseY = baseY,
            jitter = preset.jitter,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx
        )

        val delayAfterMs = applyTimeJitter(
            baseIntervalMs = point.intervalMs,
            jitter = preset.jitter
        )
        val pressDurationMs = point.pressDurationMs.coerceIn(
            ClickPoint.MIN_PRESS_DURATION_MS,
            ClickPoint.MAX_PRESS_DURATION_MS
        )

        totalClicks += 1
        cursorIndex += 1
        if (cursorIndex >= activePoints.size) {
            cursorIndex = 0
            completedCycles += 1
        }

        val reachedMaxCycles = preset.stopMode == StopMode.MAX_CYCLES &&
            completedCycles >= preset.maxCycles.coerceAtLeast(1)
        val reachedDuration = preset.stopMode == StopMode.DURATION_SECONDS &&
            elapsedMs(nowMs + pressDurationMs) >= preset.durationSeconds.coerceAtLeast(1) * 1000L

        return ScheduledTap(
            point = point,
            xPx = xPx,
            yPx = yPx,
            pressDurationMs = pressDurationMs,
            delayAfterMs = delayAfterMs,
            completedCyclesAfterTap = completedCycles,
            totalClicksAfterTap = totalClicks,
            shouldStopAfterTap = reachedMaxCycles || reachedDuration
        )
    }

    fun applyTimeJitter(baseIntervalMs: Long, jitter: JitterConfig): Long {
        val safeBase = baseIntervalMs.coerceIn(ClickPoint.MIN_INTERVAL_MS, ClickPoint.MAX_INTERVAL_MS)
        if (!jitter.enabled || jitter.timeJitterMs <= 0L) return safeBase
        val range = jitter.timeJitterMs.coerceAtMost(5_000L)
        val delta = random.nextLong(-range, range + 1L)
        return (safeBase + delta).coerceIn(ClickPoint.MIN_INTERVAL_MS, ClickPoint.MAX_INTERVAL_MS)
    }

    fun applyPositionJitter(
        baseX: Float,
        baseY: Float,
        jitter: JitterConfig,
        screenWidthPx: Int,
        screenHeightPx: Int
    ): Pair<Float, Float> {
        val maxW = (screenWidthPx - 2).coerceAtLeast(1).toFloat()
        val maxH = (screenHeightPx - 2).coerceAtLeast(1).toFloat()
        if (!jitter.enabled || jitter.positionJitterPx <= 0) {
            return Pair(baseX.coerceIn(1f, maxW), baseY.coerceIn(1f, maxH))
        }
        val r = jitter.positionJitterPx.coerceAtMost(60)
        val dx = random.nextInt(-r, r + 1).toFloat()
        val dy = random.nextInt(-r, r + 1).toFloat()
        return Pair(
            (baseX + dx).coerceIn(1f, maxW),
            (baseY + dy).coerceIn(1f, maxH)
        )
    }
}
