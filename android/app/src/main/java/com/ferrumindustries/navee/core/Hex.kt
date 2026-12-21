package com.ferrumindustries.navee.core

object Hex {
    fun decode(text: String): ByteArray? {
        val clean = StringBuilder(text.length)
        for (c in text) {
            if (c.isDigit() || c in 'a'..'f' || c in 'A'..'F') clean.append(c)
        }
        if (clean.length == 0 || clean.length % 2 != 0) return null
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun encode(bytes: ByteArray): String {
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            out.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
        }
        return out.toString()
    }

    private val HEX = "0123456789abcdef".toCharArray()
}
