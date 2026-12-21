package com.ferrumindustries.navee.data

import com.ferrumindustries.navee.model.SessionView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SessionStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun store() = SessionStore(File(tmp.root, "sessions"))

    private fun session(startedAt: String, demo: Boolean = false): String {
        val demoFlag = if (demo) "true" else "false"
        return """
            {
              "schema": "ferrum-navee/1",
              "session_id": "id-$startedAt",
              "started_at": "$startedAt",
              "source": "live",
              "app": {"name": "FERRUM NAVEE", "version": "0.1.0-alpha", "os": "android"},
              "device": {}, "scooter": {"pid": "2529", "model_guess": "XT5 Max"},
              "firmware": {}, "params": {}, "battery": {}, "live": {},
              "frames": [], "notes": [], "demo": $demoFlag
            }
        """.trimIndent()
    }

    @Test
    fun savesAndListsNewestFirst() {
        val s = store()
        s.save(session("2026-12-13T21:00:00Z"))
        s.save(session("2026-12-13T22:00:00Z"))
        val list = s.list()
        assertEquals(2, list.size)
        assertEquals("2026-12-13T22:00:00Z", list[0].startedAt)
        assertEquals("id-2026-12-13T22:00:00Z", list[0].sessionId)
        assertEquals("XT5 Max", list[0].model)
        assertEquals("2529", list[0].pid)
        assertFalse(list[0].demo)
    }

    @Test
    fun demoFilesAreMarkedInTheName() {
        val s = store()
        val saved = s.save(session("2026-12-13T22:00:00Z", demo = true))
        assertTrue(saved.file.name.startsWith("DEMO_"))
        assertTrue(saved.demo)
    }

    @Test
    fun loadAndDeleteOneSession() {
        val s = store()
        val text = session("2026-12-13T22:00:00Z")
        val saved = s.save(text)
        assertEquals(text, s.load(saved))
        assertTrue(s.delete(saved))
        assertTrue(s.list().isEmpty())
    }

    @Test
    fun deleteAllRemovesEverySessionFile() {
        val s = store()
        s.save(session("2026-12-13T21:00:00Z"))
        s.save(session("2026-12-13T22:00:00Z"))
        assertEquals(2, s.deleteAll())
        assertTrue(s.list().isEmpty())
    }

    @Test
    fun foreignJsonIsNotListed() {
        val root = File(tmp.root, "sessions")
        root.mkdirs()
        File(root, "foreign.json").writeText("""{"hello":"world"}""")
        val s = SessionStore(root)
        assertTrue(s.list().isEmpty())
    }

    @Test
    fun fixtureParsesIntoAView() {
        val text = checkNotNull(javaClass.getResource("/session_fixture.json")).readText()
        val view = SessionView.parse(text)
        assertNotNull(view)
        requireNotNull(view)
        assertTrue(view.demo)
        assertEquals("XT5 Max", view.model)
        assertEquals("2529", view.pid)
        assertEquals("0013", view.bldc)
        assertEquals(4, view.driveMode70)
        assertEquals(78, view.soc)
        assertEquals("39.00 V", view.packVolts)
        assertEquals("1.20 A", view.currentAmps)
        assertEquals("4.2 s", view.durationText)
        assertEquals(2, view.frames.size)
        assertEquals(1, view.commErrors.size)
        assertTrue(view.notes.first().contains("SIMULIERT"))
        assertTrue(view.frames[1].redacted.not())
    }

    @Test
    fun unknownFieldsStayNull() {
        val text = checkNotNull(javaClass.getResource("/session_fixture.json")).readText()
        val view = checkNotNull(SessionView.parse(text))
        assertEquals(null, view.screen)
        assertEquals(null, view.uwb)
        assertEquals(null, view.faultCode?.takeIf { it != 0 })
    }
}
