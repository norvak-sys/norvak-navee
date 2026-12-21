package com.ferrumindustries.navee.data

/** Display helpers. Persistent masking happens in the Rust engine. */
object Privacy {

    /** Shows only the last three bytes of a Bluetooth address. */
    fun maskAddress(address: String?): String {
        val parts = address?.split(":")
        return if (parts != null && parts.size == 6) {
            "••:••:••:${parts[3]}:${parts[4]}:${parts[5]}"
        } else {
            "••"
        }
    }

    fun shortHash(hash: String?): String? =
        if (hash != null && hash.length >= 12) hash.take(12) + "…" else hash

    fun formatDate(iso: String?): String {
        if (iso.isNullOrBlank()) return "Unbekannt"
        return runCatching {
            val instant = java.time.Instant.parse(iso)
            val local = instant.atZone(java.time.ZoneId.systemDefault())
            java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").format(local)
        }.getOrDefault(iso)
    }
}
