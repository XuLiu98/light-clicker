package com.lightclicker.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import com.lightclicker.app.data.ClickPoint
import com.lightclicker.app.data.ClickPreset
import com.lightclicker.app.data.PresetRepository
import com.lightclicker.app.data.RunState
import com.lightclicker.app.engine.ClickController
import com.lightclicker.app.engine.ClickScheduler
import com.lightclicker.app.overlay.FloatingOverlayManager

class ClickAccessibilityService : AccessibilityService(), FloatingOverlayManager.Callbacks {

    private lateinit var repository: PresetRepository
    private lateinit var overlayManager: FloatingOverlayManager
    private val scheduler = ClickScheduler()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var activePreset: ClickPreset = PresetRepository.defaultPresets().first()
    private var runState: RunState = RunState.IDLE
    private var runGeneration: Int = 0
    private var pausedElapsedMs: Long = 0L
    private var consecutiveDispatchFailures: Int = 0

    override fun onServiceConnected() {
        super.onServiceConnected()
        repository = PresetRepository(applicationContext)
        activePreset = repository.getActivePreset()
        overlayManager = FloatingOverlayManager(this, this)
        overlayManager.setOpacityPercent(repository.getOverlayOpacityPercent())
        instance = this
        publishStatus()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Strictly no-op: we do not inspect or read any screen content.
    }

    override fun onInterrupt() {
        stopClicking()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    private fun teardown() {
        stopClicking()
        if (::overlayManager.isInitialized) {
            overlayManager.hide()
        }
        if (instance === this) {
            instance = null
        }
        ClickController.update {
            it.copy(
                serviceConnected = false,
                overlayVisible = false,
                runState = RunState.IDLE
            )
        }
    }

    fun showOverlay() {
        if (!::overlayManager.isInitialized) return
        activePreset = repository.getActivePreset()
        val opacity = repository.getOverlayOpacityPercent()
        overlayManager.show(activePreset, opacity)
        overlayManager.updateControlBarState(runState, scheduler.currentClicks())
        publishStatus()
    }

    fun applyOpacityFromUi(percent: Int) {
        val saved = repository.setOverlayOpacityPercent(percent)
        if (::overlayManager.isInitialized) {
            overlayManager.setOpacityPercent(saved)
        }
        publishStatus()
    }

    fun hideOverlay() {
        stopClicking()
        if (::overlayManager.isInitialized) {
            overlayManager.hide()
        }
        publishStatus()
    }

    fun applyPresetFromUi(preset: ClickPreset) {
        activePreset = repository.upsertPreset(preset)
        if (::overlayManager.isInitialized && overlayManager.isOverlayVisible()) {
            overlayManager.renderPoints(activePreset)
        }
        publishStatus()
    }

    override fun getActivePreset(): ClickPreset = activePreset

    override fun onPresetUpdated(preset: ClickPreset) {
        activePreset = repository.upsertPreset(preset)
        if (::overlayManager.isInitialized && overlayManager.isOverlayVisible()) {
            overlayManager.renderPoints(activePreset)
        }
        publishStatus()
    }

    override fun onOpacityChanged(percent: Int) {
        repository.setOverlayOpacityPercent(percent)
        publishStatus()
    }

    override fun onExpandedChanged(expanded: Boolean) {
        publishStatus()
    }

    override fun onPlayPauseRequested() {
        when (runState) {
            RunState.IDLE -> startClicking()
            RunState.PAUSED -> resumeClicking()
            RunState.RUNNING -> pauseClicking()
        }
    }

    override fun onStopRequested() {
        stopClicking()
    }

    override fun onAddPointRequested() {
        if (runState == RunState.RUNNING) return
        if (activePreset.points.size >= MAX_POINTS) {
            Toast.makeText(applicationContext, "最多支持 $MAX_POINTS 个触发按钮", Toast.LENGTH_SHORT).show()
            return
        }
        val ref = activePreset.points.lastOrNull()
        val offset = activePreset.points.size * 0.04f
        val newPoint = ClickPoint(
            order = activePreset.points.size + 1,
            normX = (0.35f + (offset % 0.4f)).coerceIn(0.15f, 0.85f),
            normY = (0.38f + (offset % 0.35f)).coerceIn(0.18f, 0.82f),
            intervalMs = ref?.intervalMs ?: ClickPoint.DEFAULT_INTERVAL_MS,
            pressDurationMs = ref?.pressDurationMs ?: ClickPoint.DEFAULT_PRESS_DURATION_MS
        )
        val updated = activePreset.copy(points = activePreset.points + newPoint).sanitized()
        onPresetUpdated(updated)
    }

    override fun onRemoveLastPointRequested() {
        if (runState == RunState.RUNNING) return
        if (activePreset.points.size <= 1) {
            Toast.makeText(applicationContext, "至少保留 1 个触发按钮", Toast.LENGTH_SHORT).show()
            return
        }
        val updated = activePreset.copy(points = activePreset.points.dropLast(1)).sanitized()
        onPresetUpdated(updated)
    }

    override fun onCloseRequested() {
        hideOverlay()
    }

    private fun startClicking() {
        val enabledPoints = activePreset.points.filter { it.enabled }
        if (enabledPoints.isEmpty()) {
            Toast.makeText(applicationContext, "请至少启用 1 个触发按钮", Toast.LENGTH_SHORT).show()
            return
        }
        mainHandler.removeCallbacksAndMessages(null)
        runGeneration += 1
        val gen = runGeneration
        pausedElapsedMs = 0L
        consecutiveDispatchFailures = 0
        scheduler.reset(SystemClock.elapsedRealtime())
        runState = RunState.RUNNING
        overlayManager.collapseToBall()
        overlayManager.setClickingMode(true)
        overlayManager.updateControlBarState(runState, 0)
        publishStatus()

        // Allow WindowManager to commit FLAG_NOT_TOUCHABLE before firing the first gesture.
        mainHandler.postDelayed({ dispatchNextTap(gen) }, INITIAL_PASS_THROUGH_DELAY_MS)
    }

    private fun resumeClicking() {
        mainHandler.removeCallbacksAndMessages(null)
        runGeneration += 1
        val gen = runGeneration
        consecutiveDispatchFailures = 0
        scheduler.restoreElapsed(pausedElapsedMs, SystemClock.elapsedRealtime())
        runState = RunState.RUNNING
        overlayManager.collapseToBall()
        overlayManager.setClickingMode(true)
        overlayManager.updateControlBarState(runState, scheduler.currentClicks())
        publishStatus()
        mainHandler.postDelayed({ dispatchNextTap(gen) }, INITIAL_PASS_THROUGH_DELAY_MS)
    }

    private fun pauseClicking() {
        if (runState != RunState.RUNNING) return
        pausedElapsedMs = scheduler.elapsedMs(SystemClock.elapsedRealtime())
        runGeneration += 1
        mainHandler.removeCallbacksAndMessages(null)
        runState = RunState.PAUSED
        if (::overlayManager.isInitialized) {
            overlayManager.setClickingMode(false)
            overlayManager.updateControlBarState(runState, scheduler.currentClicks())
        }
        publishStatus()
    }

    private fun stopClicking() {
        runGeneration += 1
        pausedElapsedMs = 0L
        consecutiveDispatchFailures = 0
        mainHandler.removeCallbacksAndMessages(null)
        runState = RunState.IDLE
        if (::overlayManager.isInitialized) {
            overlayManager.setClickingMode(false)
            overlayManager.updateControlBarState(runState, scheduler.currentClicks())
        }
        publishStatus()
    }

    private fun dispatchNextTap(generation: Int) {
        if (generation != runGeneration || runState != RunState.RUNNING) return
        val (screenW, screenH) = overlayManager.screenSizePx()
        val nowMs = SystemClock.elapsedRealtime()
        val tap = scheduler.nextTap(
            preset = activePreset,
            pointCenterPx = { pt -> overlayManager.pointCenterOnScreen(pt) },
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            nowMs = nowMs
        )
        if (tap == null) {
            stopClicking()
            return
        }

        overlayManager.highlightPoint(tap.point.id)

        val path = Path().apply {
            moveTo(tap.xPx, tap.yPx)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, tap.pressDurationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (generation != runGeneration || runState != RunState.RUNNING) return
                    consecutiveDispatchFailures = 0
                    overlayManager.updateControlBarState(runState, tap.totalClicksAfterTap)
                    publishStatus()
                    if (tap.shouldStopAfterTap) {
                        stopClicking()
                    } else {
                        mainHandler.postDelayed({ dispatchNextTap(generation) }, tap.delayAfterMs)
                    }
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (generation != runGeneration || runState != RunState.RUNNING) return
                    overlayManager.updateControlBarState(runState, tap.totalClicksAfterTap)
                    publishStatus()
                    if (tap.shouldStopAfterTap) {
                        stopClicking()
                    } else {
                        mainHandler.postDelayed(
                            { dispatchNextTap(generation) },
                            tap.delayAfterMs.coerceAtLeast(CANCEL_RETRY_DELAY_MS)
                        )
                    }
                }
            },
            mainHandler
        )

        if (!dispatched) {
            consecutiveDispatchFailures += 1
            if (consecutiveDispatchFailures >= MAX_CONSECUTIVE_FAILURES) {
                Toast.makeText(applicationContext, "系统手势暂时不可用，已自动暂停", Toast.LENGTH_SHORT).show()
                pauseClicking()
            } else {
                mainHandler.postDelayed({ dispatchNextTap(generation) }, CANCEL_RETRY_DELAY_MS)
            }
        }
    }

    private fun publishStatus() {
        val overlayVisible = ::overlayManager.isInitialized && overlayManager.isOverlayVisible()
        val overlayExpanded = ::overlayManager.isInitialized && overlayManager.isPanelExpanded()
        val opacityPercent = if (::repository.isInitialized) repository.getOverlayOpacityPercent() else 30
        ClickController.update {
            it.copy(
                serviceConnected = true,
                overlayVisible = overlayVisible,
                overlayExpanded = overlayExpanded,
                overlayOpacityPercent = opacityPercent,
                runState = runState,
                clickCount = scheduler.currentClicks(),
                cycleCount = scheduler.currentCycles(),
                activePresetName = activePreset.name,
                activePointCount = activePreset.points.size,
                activePresetId = activePreset.id,
                activePreset = activePreset
            )
        }
    }

    companion object {
        private const val MAX_POINTS = 20
        private const val INITIAL_PASS_THROUGH_DELAY_MS = 80L
        private const val CANCEL_RETRY_DELAY_MS = 120L
        private const val MAX_CONSECUTIVE_FAILURES = 5

        @Volatile
        var instance: ClickAccessibilityService? = null
            private set
    }
}
