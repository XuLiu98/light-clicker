package com.lightclicker.app.data

/**
 * Pure Kotlin helper for overlay opacity bounds and Android 12+ touch pass-through caps.
 */
object OverlayOpacity {
    const val MIN_PERCENT = 10
    const val MAX_PERCENT = 100
    const val DEFAULT_PERCENT = 30
    const val MAX_RUNNING_BADGE_ALPHA = 0.55f
    const val MIN_EXPANDED_PANEL_ALPHA = 0.85f

    fun clampPercent(percent: Int): Int =
        percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    fun ballOrBadgeIdleAlpha(percent: Int): Float =
        clampPercent(percent) / 100f

    /** Android 12+ requires overlay window alpha <= 0.8 for touch pass-through. */
    fun badgeRunningAlpha(percent: Int): Float =
        ballOrBadgeIdleAlpha(percent).coerceAtMost(MAX_RUNNING_BADGE_ALPHA)

    /** Keep expanded menu controls readable even when ball/badges are set very translucent. */
    fun expandedPanelAlpha(percent: Int): Float =
        ballOrBadgeIdleAlpha(percent).coerceAtLeast(MIN_EXPANDED_PANEL_ALPHA)
}
