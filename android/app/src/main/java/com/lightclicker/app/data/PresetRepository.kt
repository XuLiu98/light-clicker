package com.lightclicker.app.data

import android.content.Context
import android.content.SharedPreferences

class PresetRepository(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadPresets(): List<ClickPreset> {
        val raw = prefs.getString(KEY_PRESETS, null)
        val decoded = JsonCodec.decodePresets(raw)
        if (decoded.isNotEmpty()) return decoded
        val defaults = defaultPresets()
        savePresets(defaults)
        return defaults
    }

    fun savePresets(presets: List<ClickPreset>) {
        val sanitized = presets.map { it.sanitized() }
        prefs.edit().putString(KEY_PRESETS, JsonCodec.encodePresets(sanitized)).apply()
    }

    fun getActivePresetId(): String? = prefs.getString(KEY_ACTIVE_PRESET_ID, null)

    fun setActivePresetId(id: String) {
        prefs.edit().putString(KEY_ACTIVE_PRESET_ID, id).apply()
    }

    fun getActivePreset(): ClickPreset {
        val all = loadPresets()
        val activeId = getActivePresetId()
        return all.firstOrNull { it.id == activeId } ?: all.first().also {
            setActivePresetId(it.id)
        }
    }

    fun upsertPreset(preset: ClickPreset): ClickPreset {
        val clean = preset.copy(updatedAtMs = System.currentTimeMillis()).sanitized()
        val list = loadPresets().toMutableList()
        val index = list.indexOfFirst { it.id == clean.id }
        if (index >= 0) {
            list[index] = clean
        } else {
            list.add(0, clean)
        }
        savePresets(list)
        setActivePresetId(clean.id)
        return clean
    }

    fun deletePreset(id: String): List<ClickPreset> {
        val remaining = loadPresets().filterNot { it.id == id }
        val next = remaining.ifEmpty { defaultPresets() }
        savePresets(next)
        if (getActivePresetId() == id) {
            setActivePresetId(next.first().id)
        }
        return next
    }

    fun isHideGuideConfirmed(): Boolean = prefs.getBoolean(KEY_RESTRICTED_GUIDE_DISMISSED, false)

    fun setHideGuideConfirmed(value: Boolean) {
        prefs.edit().putBoolean(KEY_RESTRICTED_GUIDE_DISMISSED, value).apply()
    }

    fun getOverlayOpacityPercent(): Int {
        val raw = prefs.getInt(KEY_OVERLAY_OPACITY_PERCENT, OverlayOpacity.DEFAULT_PERCENT)
        return OverlayOpacity.clampPercent(raw)
    }

    fun setOverlayOpacityPercent(percent: Int): Int {
        val clamped = OverlayOpacity.clampPercent(percent)
        prefs.edit().putInt(KEY_OVERLAY_OPACITY_PERCENT, clamped).apply()
        return clamped
    }

    companion object {
        private const val PREFS_NAME = "light_clicker_local"
        private const val KEY_PRESETS = "presets_json"
        private const val KEY_ACTIVE_PRESET_ID = "active_preset_id"
        private const val KEY_RESTRICTED_GUIDE_DISMISSED = "restricted_guide_dismissed"
        private const val KEY_OVERLAY_OPACITY_PERCENT = "overlay_opacity_percent"

        fun defaultPresets(): List<ClickPreset> = listOf(
            ClickPreset(
                id = "preset_single_default",
                name = "单点连点 · 通用",
                points = listOf(
                    ClickPoint(
                        id = "pt_single_1",
                        order = 1,
                        normX = 0.50f,
                        normY = 0.55f,
                        intervalMs = 500L,
                        pressDurationMs = 50L
                    )
                ),
                stopMode = StopMode.INFINITE,
                maxCycles = 100,
                durationSeconds = 60,
                jitter = JitterConfig(enabled = false, timeJitterMs = 35L, positionJitterPx = 8)
            ),
            ClickPreset(
                id = "preset_multi_demo",
                name = "双点轮流 · 示例",
                points = listOf(
                    ClickPoint(
                        id = "pt_multi_1",
                        order = 1,
                        normX = 0.35f,
                        normY = 0.50f,
                        intervalMs = 600L,
                        pressDurationMs = 50L
                    ),
                    ClickPoint(
                        id = "pt_multi_2",
                        order = 2,
                        normX = 0.65f,
                        normY = 0.62f,
                        intervalMs = 800L,
                        pressDurationMs = 60L
                    )
                ),
                stopMode = StopMode.MAX_CYCLES,
                maxCycles = 50,
                durationSeconds = 60,
                jitter = JitterConfig(enabled = true, timeJitterMs = 40L, positionJitterPx = 8)
            )
        )
    }
}
