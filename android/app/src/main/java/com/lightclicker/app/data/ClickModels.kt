package com.lightclicker.app.data

import java.util.UUID

enum class StopMode {
    INFINITE,
    MAX_CYCLES,
    DURATION_SECONDS;

    companion object {
        fun fromName(value: String?): StopMode {
            return entries.firstOrNull { it.name == value } ?: INFINITE
        }
    }
}

data class ClickPoint(
    val id: String = UUID.randomUUID().toString(),
    val order: Int,
    /** Normalized X in [0f, 1f] of screen width for cross-orientation resilience. */
    val normX: Float,
    /** Normalized Y in [0f, 1f] of screen height for cross-orientation resilience. */
    val normY: Float,
    /** Wait time AFTER this point is clicked before moving to the next point (ms). */
    val intervalMs: Long = DEFAULT_INTERVAL_MS,
    /** Touch hold duration (ms). */
    val pressDurationMs: Long = DEFAULT_PRESS_DURATION_MS,
    val enabled: Boolean = true
) {
    fun sanitized(newOrder: Int = order): ClickPoint = copy(
        order = newOrder,
        normX = normX.coerceIn(0.03f, 0.97f),
        normY = normY.coerceIn(0.05f, 0.95f),
        intervalMs = intervalMs.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS),
        pressDurationMs = pressDurationMs.coerceIn(MIN_PRESS_DURATION_MS, MAX_PRESS_DURATION_MS)
    )

    companion object {
        const val MIN_INTERVAL_MS = 30L
        const val MAX_INTERVAL_MS = 3_600_000L
        const val DEFAULT_INTERVAL_MS = 500L

        const val MIN_PRESS_DURATION_MS = 10L
        const val MAX_PRESS_DURATION_MS = 5_000L
        const val DEFAULT_PRESS_DURATION_MS = 50L
    }
}

data class JitterConfig(
    val enabled: Boolean = false,
    /** Random delay range [-timeJitterMs, +timeJitterMs]. */
    val timeJitterMs: Long = 35L,
    /** Random coordinate offset range [-positionJitterPx, +positionJitterPx]. */
    val positionJitterPx: Int = 8
) {
    fun sanitized(): JitterConfig = copy(
        timeJitterMs = timeJitterMs.coerceIn(0L, 5_000L),
        positionJitterPx = positionJitterPx.coerceIn(0, 60)
    )
}

data class ClickPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val points: List<ClickPoint>,
    val stopMode: StopMode = StopMode.INFINITE,
    /** Total cycles (loops through all enabled points) when stopMode == MAX_CYCLES. */
    val maxCycles: Int = 100,
    /** Total run time in seconds when stopMode == DURATION_SECONDS. */
    val durationSeconds: Int = 60,
    val jitter: JitterConfig = JitterConfig(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun sanitized(): ClickPreset {
        val cleanName = name.trim().ifEmpty { "未命名方案" }.take(24)
        val cleanPoints = points
            .mapIndexed { idx, point -> point.sanitized(idx + 1) }
        return copy(
            name = cleanName,
            points = cleanPoints,
            maxCycles = maxCycles.coerceIn(1, 999_999),
            durationSeconds = durationSeconds.coerceIn(1, 86_400),
            jitter = jitter.sanitized()
        )
    }
}

enum class RunState {
    IDLE,
    RUNNING,
    PAUSED
}
