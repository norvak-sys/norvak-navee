package com.ferrumindustries.navee.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosisStateTest {

    @Test
    fun startRunsOnlyOnce() {
        val first = DiagnosisState().start()
        assertTrue(first.running)
        val second = first.start()
        assertEquals(first, second)
    }

    @Test
    fun progressIsClampedToTheTotal() {
        val state = DiagnosisState(total = 6).start().progress("x", 99)
        assertEquals(6, state.done)
        assertEquals(0, state.progress("x", -3).done)
    }

    @Test
    fun failureStopsAndKeepsTheMessage() {
        val state = DiagnosisState().start().fail("Bluetooth aus")
        assertFalse(state.running)
        assertEquals("Bluetooth aus", state.error)
    }

    @Test
    fun cancelIsVisibleAndCompletionClearsTheError() {
        val cancelled = DiagnosisState().start().cancel()
        assertTrue(cancelled.cancelled)
        assertFalse(cancelled.running)
        val completed = cancelled.fail("late").complete()
        assertTrue(completed.completed)
        assertEquals(null, completed.error)
        assertEquals(6, completed.done)
    }
}
