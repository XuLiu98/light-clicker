package com.lightclicker.app.engine

import com.lightclicker.app.data.ClickPreset
import com.lightclicker.app.data.RunState
import java.util.concurrent.CopyOnWriteArraySet

data class ClickStatusSnapshot(
    val serviceConnected: Boolean = false,
    val overlayVisible: Boolean = false,
    val overlayExpanded: Boolean = false,
    val overlayOpacityPercent: Int = 30,
    val runState: RunState = RunState.IDLE,
    val clickCount: Int = 0,
    val cycleCount: Int = 0,
    val activePresetName: String = "",
    val activePointCount: Int = 0,
    val activePresetId: String = "",
    val activePreset: ClickPreset? = null
)

/**
 * Lightweight in-process observer bus decoupling MainActivity and ClickAccessibilityService.
 */
object ClickController {

    interface Listener {
        fun onStatusChanged(snapshot: ClickStatusSnapshot)
    }

    private val listeners = CopyOnWriteArraySet<Listener>()

    @Volatile
    var current: ClickStatusSnapshot = ClickStatusSnapshot()
        private set

    fun addListener(listener: Listener) {
        listeners.add(listener)
        listener.onStatusChanged(current)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    fun update(transform: (ClickStatusSnapshot) -> ClickStatusSnapshot) {
        val next = transform(current)
        current = next
        listeners.forEach { it.onStatusChanged(next) }
    }
}
