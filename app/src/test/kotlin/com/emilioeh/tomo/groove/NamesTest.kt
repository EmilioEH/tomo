package com.emilioeh.tomo.groove

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NamesTest {
    @Test
    fun what_he_types_is_one_short_line() {
        assertEquals("Big bass", "  Big \n bass ".asName())
        assertEquals("", " \t ".asName())
        val long = "The very long name of a sound".asName()
        assertEquals("The very long name", long)
        assertTrue(long.length <= LONGEST_NAME)
        assertEquals("12345678901234567", "12345678901234567\uD83C\uDFB9".asName(), "an emoji that does not fit is left out whole")
    }

    @Test
    fun a_copy_says_what_it_is_a_copy_of() {
        assertEquals("Kick 2", nameOfCopy("Kick", listOf("Kick")))
        assertEquals("Kick 3", nameOfCopy("Kick 2", listOf("Kick", "Kick 2", null)))
        assertEquals("Mic 1b", nameOfCopy("Mic 1", listOf("Mic 1", "Mic 2")))
        assertEquals("Mic 1c", nameOfCopy("Mic 1b", listOf("Mic 1", "Mic 1b")))
        val taken = mutableListOf<String?>("The very long name")
        repeat(20) { taken += nameOfCopy(taken.last()!!, taken).also { name -> assertTrue(name !in taken && name.length <= LONGEST_NAME, name) } }
        assertEquals(" 2", nameOfCopy("", listOf("")))
    }
}
