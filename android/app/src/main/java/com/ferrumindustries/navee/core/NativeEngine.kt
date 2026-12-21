package com.ferrumindustries.navee.core

/**
 * The only door to the Rust engine.
 *
 * Every method returns JSON. The protocol rules (allowlist, framing, checksum,
 * privacy masking) live in Rust. Kotlin must not build frames itself.
 */
object NativeEngine {
    init {
        System.loadLibrary("ferrum_navee")
    }

    external fun version(): String

    external fun readFrame(cmd: Int): String

    external fun decodeFrame(hex: String): String

    external fun session(
        framesJson: String,
        deviceJson: String,
        source: String,
        durationMs: Long,
        commErrorsJson: String,
        demo: Boolean,
    ): String

    external fun demoSession(): String

    external fun importJson(text: String): String

    external fun compare(a: String, b: String): String

    external fun summary(sessionJson: String): String

    external fun exportFileName(startedAt: String): String

    external fun maskName(name: String): String

    external fun hashAddress(address: String): String

    external fun assemblerNew(): Long

    external fun assemblerPush(handle: Long, chunk: ByteArray): String

    external fun assemblerFree(handle: Long): Boolean
}
