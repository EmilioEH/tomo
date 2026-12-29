package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.PlayGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KnobControlsTest {
    /** What one knob move sends, as numbers. Empty when the firmware refuses. */
    private fun turn(id: FirmwareId, knob: String, position: Float): List<Int> {
        val sent = mutableListOf<Int>()
        val writes = object : MidiWrites {
            override fun now(bytes: ByteArray) {
                bytes.forEach { sent += it.toInt() and 0xFF }
            }
            override fun after(ms: Long, bytes: ByteArray) = error("a knob needs nothing later")
        }
        val done = gestureMidiFor(id).write(PlayGesture.Knob(knob, position), writes)
        assertEquals(done, sent.isNotEmpty())
        return sent
    }

    private fun ccs(id: FirmwareId) = Profiles.of(id).knobs.filter { it.live }.map { turn(id, it.id, 0f)[1] }

    @Test
    fun v16_filter_cutoff() {
        assertEquals(listOf(0xB0, 0x48, 0x6B), turn(FirmwareId.STOCK_V16, "filter_cutoff", 1f))
        assertEquals(listOf(0xB0, 72, 54), turn(FirmwareId.STOCK_V16, "filter_cutoff", 64 / 127f))
    }

    @Test
    fun v15_uses_cc_0_to_23() = assertEquals((0..23).toList(), ccs(FirmwareId.STOCK_V15))

    @Test
    fun v16_uses_70_to_93() = assertEquals((70..93).toList(), ccs(FirmwareId.STOCK_V16))

    @Test
    fun on_off_flips_between_position_63_and_64() {
        for (id in listOf(FirmwareId.STOCK_V15, FirmwareId.STOCK_V16)) {
            for (effect in listOf("filter", "reverb", "delay", "distortion", "chorus", "phaser")) {
                assertEquals(0, turn(id, "${effect}_on", 63 / 127f)[2])
                assertEquals(1, turn(id, "${effect}_on", 64 / 127f)[2])
            }
        }
        assertEquals(0, turn(FirmwareId.SLOOP, "pedal", 63 / 127f)[2])
        assertEquals(127, turn(FirmwareId.SLOOP, "pedal", 64 / 127f)[2])
    }

    @Test
    fun every_cc_stays_under_its_limit() {
        // Brief, Section 4.5: on/off, then the three knobs of filter, reverb, delay, distortion, chorus, phaser.
        val stockLimits = listOf(1, 2, 107, 10, 1, 2, 100, 100) + List(4) { listOf(1, 100, 100, 100) }.flatten()
        for (id in FirmwareId.entries) {
            for (knob in Profiles.of(id).knobs.filter { it.live }) {
                val values = (0..127).map { place ->
                    val (status, cc, value) = turn(id, knob.id, place / 127f)
                    assertEquals(0xB0, status)
                    val limit = when (id) {
                        FirmwareId.STOCK_V15 -> stockLimits[cc]
                        FirmwareId.STOCK_V16 -> stockLimits[cc - 70]
                        else -> 127
                    }
                    assertTrue(value <= limit, "$id ${knob.id} at $place sends $value, over $limit")
                    if (place == 127) assertEquals(limit, value, "$id ${knob.id} never reaches its end")
                    value
                }
                assertEquals(values.sorted(), values, "$id ${knob.id} goes backwards")
                assertEquals(0, values.first())
            }
            assertEquals(ccs(id).distinct(), ccs(id), "$id has two knobs on one number")
        }
        for (odd in listOf(-3f, 7f, Float.NaN)) assertTrue(turn(FirmwareId.STOCK_V16, "filter_q", odd)[2] in 0..10)
    }

    @Test
    fun v16_volume_is_not_offered() = assertFalse(7 in ccs(FirmwareId.STOCK_V16))

    @Test
    fun the_four_felucca_relatives_share_one_map() {
        val expected = setOf(5, 7, 10, 64, 71, 72, 73, 74, 75, 91, 93, 94)
        for (id in listOf(FirmwareId.SLOOP, FirmwareId.ORBIT, FirmwareId.JAN3000, FirmwareId.FELUCCA)) {
            assertEquals(expected, ccs(id).toSet())
        }
        // Melodee came from the same family but took its effects sends out.
        assertEquals(setOf(1, 7, 10, 71, 72, 73, 74, 75), ccs(FirmwareId.MELODEE).toSet())
        assertEquals(setOf(7, 10, 11, 71, 72, 74, 75, 91), ccs(FirmwareId.FM1_OPEN).toSet())
    }

    @Test
    fun a_knob_the_firmware_does_not_have_is_refused() {
        assertEquals(emptyList(), turn(FirmwareId.MELODEE, "reverb", 0.5f))
        assertEquals(emptyList(), turn(FirmwareId.UNKNOWN, "cutoff", 0.5f))
        for (id in FirmwareId.entries) {
            for (knob in Profiles.of(id).knobs) assertEquals(knob.live, turn(id, knob.id, 0.5f).isNotEmpty())
        }
    }
}
