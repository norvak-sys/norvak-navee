package com.ferrumindustries.navee.data

import com.ferrumindustries.navee.model.StoredSession
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Sessions live in the app's private storage. No database, no cloud, no
 * backup (the manifest excludes backup). Deleting a session removes the file.
 */
class SessionStore(private val root: File) {

    init {
        if (!root.isDirectory && !root.mkdirs()) {
            throw IOException("Sitzungsordner konnte nicht angelegt werden")
        }
    }

    fun list(): List<StoredSession> {
        val files = root.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return emptyList()
        return files
            .mapNotNull { file -> runCatching { readHeader(file) }.getOrNull() }
            .sortedByDescending { it.startedAt }
    }

    fun newest(): StoredSession? = list().firstOrNull()

    /** Writes one session. The file name is random; the history shows the date. */
    @Throws(IOException::class)
    fun save(json: String): StoredSession {
        val isDemo = runCatching { JSONObject(json).optBoolean("demo", false) }.getOrDefault(false)
        val name = (if (isDemo) "DEMO_" else "") + "session_" + UUID.randomUUID() + ".json"
        val file = File(root, name)
        val tmp = File(root, "$name.tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(file)) {
            tmp.delete()
            throw IOException("Sitzung konnte nicht gespeichert werden")
        }
        return readHeader(file)
    }

    fun load(session: StoredSession): String? =
        runCatching { session.file.readText() }.getOrNull()

    fun delete(session: StoredSession): Boolean = runCatching { session.file.delete() }.getOrDefault(false)

    fun deleteAll(): Int {
        val files = root.listFiles() ?: return 0
        var deleted = 0
        for (file in files) {
            if (file.isFile && runCatching { file.delete() }.getOrDefault(false)) deleted++
        }
        return deleted
    }

    private fun readHeader(file: File): StoredSession {
        val text = file.readText()
        val root = JSONObject(text)
        if (root.optString("schema") != "ferrum-navee/1") {
            throw IOException("not a ferrum-navee session")
        }
        val scooter = root.optJSONObject("scooter") ?: JSONObject()
        return StoredSession(
            file = file,
            sessionId = root.optString("session_id", ""),
            startedAt = root.optString("started_at", ""),
            model = scooter.optString("model_guess").ifEmpty { null },
            pid = scooter.optString("pid").ifEmpty { null },
            demo = root.optBoolean("demo", false),
            sizeBytes = file.length(),
            source = root.optString("source", ""),
        )
    }
}
