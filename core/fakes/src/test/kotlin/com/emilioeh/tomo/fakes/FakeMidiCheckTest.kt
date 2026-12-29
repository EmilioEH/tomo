package com.emilioeh.tomo.fakes

import com.emilioeh.tomo.contracts.MidiCheckReport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class FakeMidiCheckTest {
    private val answer = MidiCheckReport("FoMni FM-1", "FM-1_800", "FM-1_8000501", 40, 0.6, emptyList())

    @Test
    fun unplugged_reports_nothing_and_plays_nothing() = runTest {
        val check = FakeMidiCheck()

        assertNull(check.run().usbName)
        assertFalse(check.playTestNote(100))
        assertEquals(emptyList(), check.testNotes)
    }

    @Test
    fun plugged_in_reports_and_remembers_test_notes() = runTest {
        val heard = mutableListOf<Long>()
        val check = FakeMidiCheck(answer).apply { onTestNote = { heard += it } }

        assertEquals(answer, check.run())
        assertTrue(check.playTestNote(100))
        assertTrue(check.playTestNote(200))
        assertEquals(listOf(100L, 200L), check.testNotes)
        assertEquals(check.testNotes, heard)
    }
}
