package com.emilioeh.tomo.midi

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What `announce.c` sends for SAY. */
internal fun say(text: String, flags: Int): ByteArray =
    byteArrayOf(0xF0.toByte(), 0x7D, 0x53, 0x52, 16, flags.toByte()) + text.encodeToByteArray() + 0xF7.toByte()

class ScreenReaderTest {
    private val reader = ScreenReader()

    @Test
    fun now_flag_replaces_text() {
        reader.hear(say("Reverb 40", 1), 0)
        reader.hear(say("Reverb 41", 1), 1)
        assertEquals("Reverb 41", reader.textAt(2))
    }

    @Test
    fun keep_flag_stays_until_the_next_keep_or_5_seconds() {
        reader.hear(say("Reverb 40", 1), 0)
        reader.hear(say("Card missing", 2), 0)
        reader.hear(say("Reverb 41", 1), SECOND)
        assertEquals("Card missing", reader.textAt(4 * SECOND))
        reader.hear(say("Not saved", 3), 4 * SECOND)
        assertEquals("Not saved", reader.textAt(8 * SECOND))
        assertEquals("Reverb 41", reader.textAt(9 * SECOND))
    }

    @Test
    fun long_and_broken_text_is_safe() {
        assertTrue(reader.hear(say("x".repeat(240), 1), 0))
        assertEquals(240, reader.textAt(0).length)
        assertTrue(reader.hear(say("y".repeat(3_000), 1), 0))
        assertEquals("y".repeat(240), reader.textAt(0))

        assertFalse(reader.hear(say("", 1), 0))
        assertFalse(reader.hear(say("no end", 1).dropLast(1).toByteArray(), 0))
        assertFalse(reader.hear(ByteArray(0), 0))
        assertEquals("y".repeat(240), reader.textAt(0))

        assertTrue(reader.hear(say("Dub\tEcho\u0001", 1), 0))
        assertEquals("Dub Echo", reader.textAt(0))

        val random = Random(11)
        repeat(100_000) {
            val bytes = random.nextBytes(random.nextInt(12))
            if (random.nextBoolean() && bytes.size > 5) say("", 0).copyInto(bytes, 0, 0, 5)
            reader.hear(bytes, 0)
            assertTrue(reader.textAt(0).all { it in ' '..'~' })
        }
        // Its own HELLO answer is no screen text.
        assertFalse(reader.hear(byteArrayOf(0xF0.toByte(), 0x7D, 0x53, 0x52, 1, 1, 70, 0, 71, 0xF7.toByte()), 0))
    }

    @Test
    fun chord_names_from_held_notes() {
        assertEquals("C", ChordNamer.name(listOf(60, 64, 67)))
        assertEquals("C", ChordNamer.name(listOf(52, 60, 67, 72))) // spread out, E lowest
        assertEquals("Am7", ChordNamer.name(listOf(57, 60, 64, 67)))
        assertEquals("Am7", ChordNamer.name(listOf(60, 64, 67, 69)))
        assertEquals("Bb", ChordNamer.name(listOf(58, 62, 65)))
        assertEquals("G7", ChordNamer.name(listOf(55, 59, 62, 65)))
        assertEquals("Csus2", ChordNamer.name(listOf(60, 62, 67)))
        assertEquals("Gsus4", ChordNamer.name(listOf(55, 60, 62)))
        assertEquals("Ebaug", ChordNamer.name(listOf(63, 67, 71)))
        assertNull(ChordNamer.name(listOf(60, 64)))
        assertNull(ChordNamer.name(listOf(60, 72, 84)))
        assertNull(ChordNamer.name(listOf(60, 61, 62)))
        assertNull(ChordNamer.name(emptyList()))
        // Every chord the Play page has, from every root.
        for (root in 0..11) {
            val names = listOf(listOf(0, 4, 7), listOf(0, 3, 7), listOf(0, 4, 7, 10), listOf(0, 3, 7, 10))
                .map { chord -> ChordNamer.name(chord.map { 48 + root + it })!! }
            assertEquals(listOf("", "m", "7", "m7").map { names[0] + it }, names)
        }
    }

    private companion object {
        const val SECOND = 1_000_000_000L
    }
}
