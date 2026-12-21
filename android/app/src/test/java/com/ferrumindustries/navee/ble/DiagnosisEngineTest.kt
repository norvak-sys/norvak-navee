package com.ferrumindustries.navee.ble

import com.ferrumindustries.navee.model.FrameLog
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DiagnosisEngineTest {

    private class FakeTransport : DiagnosisTransport {
        var opened = false
        var closed = false
        var sent = 0
        var sendOk = true
        var failOpen: Exception? = null
        var reply: (Int) -> FrameLog? = { cmd -> FrameLog(1, "rx", "00", cmd) }
        var blockListen = false
        var failListen: Exception? = null

        override suspend fun open(onFrame: (FrameLog) -> Unit) {
            failOpen?.let { throw it }
            opened = true
        }

        override suspend fun send(frame: ByteArray): Boolean {
            sent++
            return sendOk
        }

        override suspend fun awaitFrame(cmd: Int, timeoutMs: Long): FrameLog? = reply(cmd)

        override suspend fun listen(ms: Long) {
            failListen?.let { throw it }
            if (blockListen) awaitCancellation()
        }

        override suspend fun close() {
            closed = true
        }
    }

    private fun frameFor(cmd: Int): ByteArray =
        byteArrayOf(0x55, 0xAA.toByte(), 0x00, cmd.toByte(), 0x00, 0xFE.toByte(), 0xFD.toByte())

    private fun engine(
        transport: DiagnosisTransport,
        frame: (Int) -> ByteArray? = { frameFor(it) },
        build: (List<FrameLog>, List<String>, Long) -> String = { frames, errors, _ ->
            "SESSION:${frames.size}:${errors.size}"
        },
    ) = DiagnosisEngine(
        transport = transport,
        buildSession = build,
        frameFor = frame,
        listenMs = 0,
        replyTimeoutMs = 10,
        now = { 0 },
    )

    @Test
    fun happyPathSendsOnlyTheFourReadsAndCloses() = runTest {
        val transport = FakeTransport()
        val progress = mutableListOf<DiagnosisProgress>()
        val result = engine(transport).run { progress += it }
        assertEquals("SESSION:4:0", result)
        assertEquals(4, transport.sent)
        assertEquals(6, progress.last().done)
        assertEquals(6, progress.last().total)
        assertTrue(transport.closed)
    }

    @Test
    fun aMissingReplyBecomesACommunicationError() = runTest {
        val transport = FakeTransport()
        transport.reply = { null }
        val result = engine(transport).run { }
        assertEquals("SESSION:4:4", result)
    }

    @Test
    fun aRefusedFrameIsReportedAndTheSessionContinues() = runTest {
        val transport = FakeTransport()
        val result = engine(transport, frame = { cmd ->
            if (cmd == 0x70) null else frameFor(cmd)
        }).run { }
        assertEquals("SESSION:3:1", result)
    }

    @Test
    fun aFailedWriteBecomesACommunicationError() = runTest {
        val transport = FakeTransport()
        transport.sendOk = false
        val result = engine(transport).run { }
        assertEquals("SESSION:0:4", result)
    }

    @Test
    fun connectFailureClosesTheTransport() = runTest {
        val transport = FakeTransport()
        transport.failOpen = BleFailure("keine Verbindung")
        try {
            engine(transport).run { }
            fail("expected a failure")
        } catch (e: BleFailure) {
            assertEquals("keine Verbindung", e.message)
        }
        assertTrue(transport.closed)
    }

    @Test
    fun aDropDuringListenAbortsTheSession() = runTest {
        val transport = FakeTransport()
        transport.failListen = BleFailure("Verbindung waehrend der Diagnose getrennt.")
        try {
            engine(transport).run { }
            fail("expected a failure")
        } catch (e: BleFailure) {
            assertTrue(e.message!!.contains("getrennt"))
        }
        assertTrue(transport.closed)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun cancellationStillClosesTheLink() = runTest {
        val transport = FakeTransport()
        transport.blockListen = true
        val job = launch { engine(transport).run { } }
        advanceUntilIdle()
        job.cancelAndJoin()
        assertTrue(transport.closed)
    }
}
