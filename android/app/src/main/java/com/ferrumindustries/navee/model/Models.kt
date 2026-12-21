package com.ferrumindustries.navee.model

import com.ferrumindustries.navee.core.Engine
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** One frame as logged during a diagnosis. */
data class FrameLog(
    val tMs: Long,
    val dir: String,
    val hex: String,
    val cmd: Int,
    val err: Int = 0,
)

data class RawFrame(val cmd: Int, val err: Int, val hex: String)

data class DiscoveredDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val isNavee: Boolean,
    /** Synthetic device for the offline demo. Never connected. */
    val isDemo: Boolean = false,
)

data class DevicePayload(
    val name: String?,
    val addressHash: String?,
    val rssi: Int?,
)

data class EngineInfo(
    val appVersion: String,
    val engineVersion: String,
    val schema: String,
    val allowlist: List<Int>,
)

data class DiffRow(val field: String, val a: String, val b: String)

data class StoredSession(
    val file: File,
    val sessionId: String,
    val startedAt: String,
    val model: String?,
    val pid: String?,
    val demo: Boolean,
    val sizeBytes: Long,
    val source: String,
)

/** A parsed, read-only view of a session file. All display values stay optional. */
data class SessionView(
    val rawJson: String,
    val sessionId: String,
    val startedAt: String,
    val source: String,
    val demo: Boolean,
    val appVersion: String,
    val engineVersion: String,
    val durationMs: Long?,
    val deviceName: String?,
    val addressHash: String?,
    val rssi: Int?,
    val pid: String?,
    val model: String?,
    val region: String?,
    val serialMasked: String?,
    val meter: String?,
    val bldc: String?,
    val bms: String?,
    val screen: String?,
    val uwb: String?,
    val driveMode70: Int?,
    val driveMode90: Int?,
    val faultCode: Int?,
    val lock: Int?,
    val maxSpeedParam: Int?,
    val customLimit: Int?,
    val customLimitOn: Boolean?,
    val startSpeed: Int?,
    val soc: Int?,
    val packMv: Long?,
    val currentMa: Long?,
    val soh: Int?,
    val tempC: Int?,
    val cycles: Int?,
    val speedKmh: Double?,
    val rangeKm: Int?,
    val frames: List<FrameRecordView>,
    val commErrors: List<String>,
    val timeline: List<String>,
    val notes: List<String>,
) {
    val packVolts: String?
        get() = packMv?.let { "%.2f V".format(Locale.US, it / 1000.0) }

    val currentAmps: String?
        get() = currentMa?.let { "%.2f A".format(Locale.US, it / 1000.0) }

    val durationText: String?
        get() = durationMs?.let { "%.1f s".format(Locale.US, it / 1000.0) }

    val fileName: String
        get() = if (demo) "DEMO_${Engine.exportFileName(startedAt)}" else Engine.exportFileName(startedAt)

    companion object {
        fun parse(json: String): SessionView? = runCatching {
            val root = JSONObject(json)
            if (root.optString("schema") != Engine.SCHEMA) return null
            val app = root.optJSONObject("app") ?: JSONObject()
            val device = root.optJSONObject("device") ?: JSONObject()
            val scooter = root.optJSONObject("scooter") ?: JSONObject()
            val firmware = root.optJSONObject("firmware") ?: JSONObject()
            val params = root.optJSONObject("params") ?: JSONObject()
            val battery = root.optJSONObject("battery") ?: JSONObject()
            val live = root.optJSONObject("live") ?: JSONObject()

            val frames = mutableListOf<FrameRecordView>()
            val arr = root.optJSONArray("frames") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val f = arr.optJSONObject(i) ?: continue
                frames += FrameRecordView(
                    tMs = f.optLong("t_ms", 0),
                    dir = f.optString("dir", "?"),
                    cmd = f.intOrNull("cmd"),
                    hex = f.optString("hex", ""),
                    redacted = f.optBoolean("redacted", false),
                )
            }

            SessionView(
                rawJson = json,
                sessionId = root.optString("session_id", ""),
                startedAt = root.optString("started_at", ""),
                source = root.optString("source", ""),
                demo = root.optBoolean("demo", false),
                appVersion = app.optString("version", "Unbekannt"),
                engineVersion = app.optString("engine_version", "Unbekannt"),
                durationMs = root.longOrNull("duration_ms"),
                deviceName = device.stringOrNull("name"),
                addressHash = device.stringOrNull("address_hash"),
                rssi = device.intOrNull("rssi"),
                pid = scooter.stringOrNull("pid"),
                model = scooter.stringOrNull("model_guess"),
                region = scooter.stringOrNull("region"),
                serialMasked = scooter.stringOrNull("serial_masked"),
                meter = firmware.stringOrNull("meter"),
                bldc = firmware.stringOrNull("bldc"),
                bms = firmware.stringOrNull("bms"),
                screen = firmware.stringOrNull("screen"),
                uwb = firmware.stringOrNull("uwb"),
                driveMode70 = params.intOrNull("drive_mode"),
                driveMode90 = live.intOrNull("drive_mode"),
                faultCode = live.intOrNull("fault_code"),
                lock = live.intOrNull("lock"),
                maxSpeedParam = params.intOrNull("max_speed_param"),
                customLimit = params.intOrNull("custom_limit"),
                customLimitOn = params.booleanOrNull("custom_limit_on"),
                startSpeed = params.intOrNull("start_speed"),
                soc = battery.intOrNull("soc") ?: live.intOrNull("soc"),
                packMv = battery.longOrNull("pack_mv") ?: live.longOrNull("pack_mv"),
                currentMa = battery.longOrNull("current_ma") ?: live.longOrNull("current_ma"),
                soh = battery.intOrNull("soh"),
                tempC = battery.intOrNull("temp_c"),
                cycles = battery.intOrNull("cycles"),
                speedKmh = live.doubleOrNull("speed_kmh"),
                rangeKm = live.intOrNull("range_km"),
                frames = frames,
                commErrors = root.stringList("comm_errors"),
                timeline = root.stringList("timeline"),
                notes = root.stringList("notes"),
            )
        }.getOrNull()
    }
}

data class FrameRecordView(
    val tMs: Long,
    val dir: String,
    val cmd: Int?,
    val hex: String,
    val redacted: Boolean,
)

private fun JSONObject.stringOrNull(key: String): String? =
    if (has(key) && !isNull(key)) optString(key).ifEmpty { null } else null

private fun JSONObject.intOrNull(key: String): Int? =
    if (has(key) && !isNull(key)) optInt(key) else null

private fun JSONObject.longOrNull(key: String): Long? =
    if (has(key) && !isNull(key)) optLong(key) else null

private fun JSONObject.doubleOrNull(key: String): Double? =
    if (has(key) && !isNull(key)) optDouble(key) else null

private fun JSONObject.booleanOrNull(key: String): Boolean? =
    if (has(key) && !isNull(key)) optBoolean(key) else null

private fun JSONObject.stringList(key: String): List<String> {
    val arr = optJSONArray(key) ?: return emptyList()
    return (0 until arr.length()).mapNotNull { arr.optString(it).ifEmpty { null } }
}
