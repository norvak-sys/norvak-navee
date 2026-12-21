package com.ferrumindustries.navee.core

import com.ferrumindustries.navee.model.DevicePayload
import com.ferrumindustries.navee.model.DiffRow
import com.ferrumindustries.navee.model.EngineInfo
import com.ferrumindustries.navee.model.FrameLog
import com.ferrumindustries.navee.model.RawFrame
import org.json.JSONArray
import org.json.JSONObject

class EngineFailure(message: String) : Exception(message)

/**
 * Typed wrapper over [NativeEngine]. No protocol decision is made here.
 */
object Engine {
    const val SCHEMA = "ferrum-navee/1"
    val READ_COMMANDS = listOf(0x74, 0x73, 0x70, 0x72)

    fun info(): EngineInfo {
        val v = JSONObject(NativeEngine.version())
        if (!v.optBoolean("ok", false)) throw EngineFailure(v.optString("error", "Engine nicht verfuegbar"))
        val allow = v.optJSONArray("allowlist") ?: JSONArray()
        return EngineInfo(
            appVersion = v.optString("app_version", "?"),
            engineVersion = v.optString("engine_version", "?"),
            schema = v.optString("schema", "?"),
            allowlist = (0 until allow.length()).map { allow.optInt(it) },
        )
    }

    /** Returns null when the engine refuses the command. */
    fun readFrame(cmd: Int): ByteArray? {
        val v = JSONObject(NativeEngine.readFrame(cmd))
        if (!v.optBoolean("ok", false)) return null
        return Hex.decode(v.optString("hex", ""))
    }

    fun decode(hex: String): JSONObject = JSONObject(NativeEngine.decodeFrame(hex))

    fun parseFrames(json: String): List<RawFrame> {
        val v = JSONObject(json)
        if (!v.optBoolean("ok", false)) return emptyList()
        val arr = v.optJSONArray("frames") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            RawFrame(o.optInt("cmd", -1), o.optInt("err", 0), o.optString("hex", ""))
        }
    }

    fun buildSession(
        frames: List<FrameLog>,
        device: DevicePayload,
        source: String,
        durationMs: Long,
        commErrors: List<String>,
    ): String {
        val framesJson = JSONArray()
        for (f in frames) {
            framesJson.put(
                JSONObject()
                    .put("t_ms", f.tMs)
                    .put("dir", f.dir)
                    .put("hex", f.hex),
            )
        }
        val deviceJson = JSONObject()
        device.name?.let { deviceJson.put("name", it) }
        device.addressHash?.let { deviceJson.put("address_hash", it) }
        device.rssi?.let { deviceJson.put("rssi", it) }
        val commJson = JSONArray(commErrors)
        val text = NativeEngine.session(
            framesJson.toString(),
            deviceJson.toString(),
            source,
            durationMs,
            commJson.toString(),
            source == "demo",
        )
        val obj = JSONObject(text)
        if (obj.has("schema")) return text
        throw EngineFailure(obj.optString("error", "Engine konnte die Sitzung nicht bauen"))
    }

    fun demoSession(): String {
        val text = NativeEngine.demoSession()
        val obj = JSONObject(text)
        if (obj.has("schema")) return text
        throw EngineFailure(obj.optString("error", "Demo konnte nicht gebaut werden"))
    }

    fun compare(a: String, b: String): List<DiffRow> {
        val v = JSONObject(NativeEngine.compare(a, b))
        if (!v.optBoolean("ok", false)) throw EngineFailure(v.optString("error", "Vergleich fehlgeschlagen"))
        val arr = v.optJSONArray("diffs") ?: return emptyList()
        return (0 until arr.length()).map {
            val o = arr.optJSONObject(it) ?: JSONObject()
            DiffRow(o.optString("field"), o.optString("a"), o.optString("b"))
        }
    }

    fun summary(json: String): String {
        val v = JSONObject(NativeEngine.summary(json))
        if (!v.optBoolean("ok", false)) throw EngineFailure(v.optString("error", "Zusammenfassung fehlgeschlagen"))
        return v.optString("summary")
    }

    fun exportFileName(startedAt: String): String = NativeEngine.exportFileName(startedAt)

    fun maskName(name: String): String = NativeEngine.maskName(name)

    fun hashAddress(address: String): String = NativeEngine.hashAddress(address)
}
