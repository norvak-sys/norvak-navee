package com.ferrumindustries.navee.ble

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.os.SystemClock
import com.ferrumindustries.navee.core.Engine
import com.ferrumindustries.navee.core.Hex
import com.ferrumindustries.navee.core.NativeEngine
import com.ferrumindustries.navee.model.FrameLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class DiagnosisProgress(val stage: String, val done: Int, val total: Int)

/**
 * The engine talks to a transport, not to Android. Tests use a fake transport
 * to check timeouts, foreign commands, errors and cancellation.
 */
interface DiagnosisTransport {
    suspend fun open(onFrame: (FrameLog) -> Unit)
    suspend fun send(frame: ByteArray): Boolean
    suspend fun awaitFrame(cmd: Int, timeoutMs: Long): FrameLog?
    suspend fun listen(ms: Long)
    suspend fun close()
}

class DiagnosisEngine(
    private val transport: DiagnosisTransport,
    private val buildSession: (frames: List<FrameLog>, commErrors: List<String>, durationMs: Long) -> String,
    private val frameFor: (Int) -> ByteArray?,
    private val listenMs: Long = 5_000L,
    private val replyTimeoutMs: Long = 3_000L,
    private val now: () -> Long = { SystemClock.elapsedRealtime() },
) {
    companion object {
        const val TOTAL_STEPS = 6
    }

    suspend fun run(onProgress: (DiagnosisProgress) -> Unit): String {
        val start = now()
        val frames = mutableListOf<FrameLog>()
        val commErrors = mutableListOf<String>()
        var done = 0

        onProgress(DiagnosisProgress("Verbinden", done, TOTAL_STEPS))
        try {
            transport.open { frames += it }
            done = 1
            for (cmd in Engine.READ_COMMANDS) {
                onProgress(DiagnosisProgress("Anfrage 0x%02x".format(cmd), done, TOTAL_STEPS))
                val frame = frameFor(cmd)
                if (frame == null) {
                    commErrors += "0x%02x: Anfrage von der Engine abgelehnt".format(cmd)
                    done++
                    continue
                }
                if (!transport.send(frame)) {
                    commErrors += "0x%02x: Senden fehlgeschlagen".format(cmd)
                    done++
                    continue
                }
                frames += FrameLog(now() - start, "tx", Hex.encode(frame), cmd)
                val reply = transport.awaitFrame(cmd, replyTimeoutMs)
                if (reply == null) {
                    commErrors += "0x%02x: keine Antwort innerhalb %d ms".format(cmd, replyTimeoutMs)
                }
                done++
            }
            onProgress(DiagnosisProgress("Live-Daten", done, TOTAL_STEPS))
            transport.listen(listenMs)
            done++
            onProgress(DiagnosisProgress("Sitzung bauen", done, TOTAL_STEPS))
            return buildSession(frames.toList(), commErrors.toList(), now() - start)
        } finally {
            // Close even when the user cancels or a callback fails.
            withContext(NonCancellable) { transport.close() }
        }
    }
}

/**
 * Real transport: GATT link plus the Rust frame assembler.
 */
class GattDiagnosisTransport(
    private val context: Context,
    private val device: BluetoothDevice,
    private val scope: CoroutineScope,
) : DiagnosisTransport {

    private var link: GattLink? = null
    private var collector: Job? = null
    private var assembler = 0L
    private val frameChannel = Channel<FrameLog>(Channel.UNLIMITED)
    private val started = SystemClock.elapsedRealtime()

    override suspend fun open(onFrame: (FrameLog) -> Unit) {
        val newLink = GattLink(context, device)
        link = newLink
        try {
            newLink.connect()
            newLink.requestMtu()
            newLink.discover()
            newLink.enableNotifications()
        } catch (e: Exception) {
            newLink.close()
            throw e
        }
        assembler = NativeEngine.assemblerNew()
        if (assembler == 0L) {
            newLink.close()
            throw BleFailure("Rahmen-Assembler konnte nicht erstellt werden.")
        }
        collector = scope.launch {
            for (chunk in newLink.notifications) {
                val parsed = runCatching {
                    Engine.parseFrames(NativeEngine.assemblerPush(assembler, chunk))
                }.getOrDefault(emptyList())
                for (frame in parsed) {
                    val log = FrameLog(
                        tMs = SystemClock.elapsedRealtime() - started,
                        dir = "rx",
                        hex = frame.hex,
                        cmd = frame.cmd,
                        err = frame.err,
                    )
                    frameChannel.trySend(log)
                    onFrame(log)
                }
            }
        }
    }

    override suspend fun send(frame: ByteArray): Boolean {
        val current = link ?: throw BleFailure("Keine Verbindung.")
        if (!current.isConnected()) throw BleFailure("Verbindung getrennt.")
        return current.write(frame)
    }

    override suspend fun awaitFrame(cmd: Int, timeoutMs: Long): FrameLog? =
        withTimeoutOrNull(timeoutMs) {
            while (true) {
                val current = link
                if (current == null || !current.isConnected()) {
                    throw BleFailure("Verbindung waehrend der Diagnose getrennt.")
                }
                val frame = try {
                    frameChannel.receive()
                } catch (_: ClosedReceiveChannelException) {
                    throw BleFailure("Verbindung waehrend der Diagnose getrennt.")
                }
                if (frame.cmd == cmd) return@withTimeoutOrNull frame
            }
            @Suppress("UNREACHABLE_CODE")
            null
        }

    override suspend fun listen(ms: Long) {
        val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) {
            if (link?.isConnected() == false) {
                throw BleFailure("Verbindung waehrend der Diagnose getrennt.")
            }
            delay(minOf(200L, end - SystemClock.elapsedRealtime()).coerceAtLeast(1L))
        }
    }

    override suspend fun close() {
        // Wait for the collector before the assembler handle is freed.
        collector?.cancelAndJoin()
        collector = null
        link?.close()
        link = null
        if (assembler != 0L) {
            NativeEngine.assemblerFree(assembler)
            assembler = 0L
        }
        frameChannel.close()
    }
}
