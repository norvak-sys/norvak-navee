package com.ferrumindustries.navee.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

/**
 * Export and share. The app never sends a file by itself: every transfer is
 * an explicit user action through the system document picker or share sheet.
 */
object ExportManager {

    fun write(context: Context, uri: Uri, json: String) {
        val out = context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Zieldatei konnte nicht geoeffnet werden")
        out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
    }

    /**
     * Copies the current session into the cache. Older exports are removed
     * first, so a shared file does not stay around.
     */
    fun share(context: Context, json: String, fileName: String) {
        val dir = File(context.cacheDir, "exports")
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Exportordner fehlt")
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, fileName)
        file.writeText(json)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "FERRUM NAVEE Diagnose")
            clipData = ClipData.newRawUri("session", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Diagnose teilen"))
    }

    fun clearCache(context: Context) {
        File(context.cacheDir, "exports").listFiles()?.forEach { it.delete() }
    }
}
