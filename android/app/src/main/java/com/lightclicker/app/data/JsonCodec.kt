package com.lightclicker.app.data

import org.json.JSONArray
import org.json.JSONObject

object JsonCodec {

    fun encodePresets(presets: List<ClickPreset>): String {
        val array = JSONArray()
        presets.forEach { preset ->
            array.put(encodePreset(preset))
        }
        return array.toString()
    }

    fun decodePresets(raw: String?): List<ClickPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            val result = ArrayList<ClickPreset>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                result.add(decodePreset(obj))
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodePreset(preset: ClickPreset): JSONObject {
        val safe = preset.sanitized()
        val pointsArr = JSONArray()
        safe.points.forEach { pt ->
            pointsArr.put(
                JSONObject()
                    .put("id", pt.id)
                    .put("order", pt.order)
                    .put("normX", pt.normX.toDouble())
                    .put("normY", pt.normY.toDouble())
                    .put("intervalMs", pt.intervalMs)
                    .put("pressDurationMs", pt.pressDurationMs)
                    .put("enabled", pt.enabled)
            )
        }
        val jitterObj = JSONObject()
            .put("enabled", safe.jitter.enabled)
            .put("timeJitterMs", safe.jitter.timeJitterMs)
            .put("positionJitterPx", safe.jitter.positionJitterPx)

        return JSONObject()
            .put("id", safe.id)
            .put("name", safe.name)
            .put("points", pointsArr)
            .put("stopMode", safe.stopMode.name)
            .put("maxCycles", safe.maxCycles)
            .put("durationSeconds", safe.durationSeconds)
            .put("jitter", jitterObj)
            .put("updatedAtMs", safe.updatedAtMs)
    }

    fun decodePreset(obj: JSONObject): ClickPreset {
        val pointsArr = obj.optJSONArray("points") ?: JSONArray()
        val points = ArrayList<ClickPoint>(pointsArr.length())
        for (i in 0 until pointsArr.length()) {
            val ptObj = pointsArr.optJSONObject(i) ?: continue
            points.add(
                ClickPoint(
                    id = ptObj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                    order = ptObj.optInt("order", i + 1),
                    normX = ptObj.optDouble("normX", 0.5).toFloat(),
                    normY = ptObj.optDouble("normY", 0.5).toFloat(),
                    intervalMs = ptObj.optLong("intervalMs", ClickPoint.DEFAULT_INTERVAL_MS),
                    pressDurationMs = ptObj.optLong("pressDurationMs", ClickPoint.DEFAULT_PRESS_DURATION_MS),
                    enabled = ptObj.optBoolean("enabled", true)
                )
            )
        }
        val jitterObj = obj.optJSONObject("jitter")
        val jitter = JitterConfig(
            enabled = jitterObj?.optBoolean("enabled", false) ?: false,
            timeJitterMs = jitterObj?.optLong("timeJitterMs", 35L) ?: 35L,
            positionJitterPx = jitterObj?.optInt("positionJitterPx", 8) ?: 8
        )
        return ClickPreset(
            id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
            name = obj.optString("name", "未命名方案"),
            points = points,
            stopMode = StopMode.fromName(obj.optString("stopMode")),
            maxCycles = obj.optInt("maxCycles", 100),
            durationSeconds = obj.optInt("durationSeconds", 60),
            jitter = jitter,
            updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
        ).sanitized()
    }
}
