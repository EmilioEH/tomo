package com.emilioeh.tomo.midi

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class HeldNotesTest {
    @Test
    fun releases_held_notes_with_or_without_cc123() {
        val held = HeldNotes()
        held.recordBytes(hex("91 30 64 91 34 64 91 37 64"))
        assertEquals(3, held.count())

        // Release one note, add another on Ch 1.
        held.recordBytes(hex("81 34 00 90 3C 64"))
        assertEquals(3, held.count())

        // Without CC 123 (FoMni-1).
        val fomniRelease = held.releaseAllBytes(includeAllNotesOffCc = false)
        assertContentEquals(hex("80 3C 00 81 30 00 81 37 00"), fomniRelease)
        assertEquals(0, held.count())

        // With CC 123 (Melodee and other CC-capable firmwares).
        held.recordBytes(hex("90 3C 64 99 26 64"))
        val ccRelease = held.releaseAllBytes(includeAllNotesOffCc = true)
        assertContentEquals(hex("80 3C 00 89 26 00 B0 7B 00 B9 7B 00"), ccRelease)
    }
}
