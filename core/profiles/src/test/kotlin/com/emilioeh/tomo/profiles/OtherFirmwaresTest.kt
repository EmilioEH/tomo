package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.PlayGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OtherFirmwaresTest {
    /** Everything one gesture sends at once, as hex. Null when the firmware cannot do it. */
    private fun sent(id: FirmwareId, gesture: PlayGesture): String? {
        val sent = mutableListOf<Byte>()
        val writes = object : MidiWrites {
            override fun now(bytes: ByteArray) {
                sent += bytes.toList()
            }
            override fun after(ms: Long, bytes: ByteArray) = Unit
        }
        val done = gestureMidiFor(id).write(gesture, writes)
        assertEquals(done, sent.isNotEmpty())
        return if (done) sent.joinToString(" ") { "%02X".format(it) } else null
    }

    @Test
    fun loom_throws_and_scenes() {
        val loom = FirmwareId.LOOM8
        assertEquals("9A 48 64", sent(loom, PlayGesture.Throw(72, true)))
        assertEquals("8A 48 00", sent(loom, PlayGesture.Throw(72, false)))
        assertEquals("9A 5F 64", sent(loom, PlayGesture.Throw(95, true)))
        assertNull(sent(loom, PlayGesture.Throw(71, true)))
        assertNull(sent(loom, PlayGesture.Throw(96, true)))
        assertEquals("CA 07", sent(loom, PlayGesture.Scene(7)))
        assertNull(sent(loom, PlayGesture.Scene(-1)))
        assertNull(sent(loom, PlayGesture.Scene(32)))
        assertEquals(
            listOf("B0 71 7F", "B0 72 7F", "B0 73 7F", "B0 74 7F"), // 113 to 116
            Profiles.of(loom).knobs.map { sent(loom, PlayGesture.Knob(it.id, 1f)) },
        )
        assertNull(sent(loom, PlayGesture.Drum(DrumVoice.KICK)))
        assertEquals("90 3C 64", sent(loom, PlayGesture.Pad(60, 100)))
    }

    @Test
    fun v16_key_lights() {
        val v16 = FirmwareId.STOCK_V16
        assertEquals("90 1A 64", sent(v16, PlayGesture.KeyLight(26, true)))
        assertEquals("90 1A 00", sent(v16, PlayGesture.KeyLight(26, false)))
        assertNull(sent(v16, PlayGesture.KeyLight(27, true)))
        assertNull(sent(v16, PlayGesture.KeyLight(-1, true)))
        assertNull(sent(v16, PlayGesture.Pad(26, 100)))
        assertEquals("90 1B 64", sent(v16, PlayGesture.Pad(27, 100)))
    }

    @Test
    fun only_the_right_firmware_does_the_special_gestures() {
        for (id in FirmwareId.entries) {
            val profile = Profiles.of(id)
            assertEquals(id == FirmwareId.LOOM8, sent(id, PlayGesture.Throw(72, true)) != null, "$id throw")
            assertEquals(id == FirmwareId.LOOM8, sent(id, PlayGesture.Scene(0)) != null, "$id scene")
            assertEquals(profile.hasKeyLights, sent(id, PlayGesture.KeyLight(0, true)) != null, "$id light")
        }
    }

    @Test
    fun loom_audio_tip() = assertTrue("Stereo" in Profiles.of(FirmwareId.LOOM8).tips.getValue("USB AUDIO"))

    @Test
    fun sloop_old_version_note() {
        // SLOOP gives no version, so the note is always right to show.
        val found = findFirmware("Felucca", "FM-1_900", null, remembered = FirmwareId.SLOOP)
        assertEquals(FirmwareId.SLOOP, assertIs<Match.Found>(found).id)
        assertNull(found.version)
        assertTrue("2.8.5" in Profiles.of(FirmwareId.SLOOP).tips.getValue("Version"))
    }

    @Test
    fun printed_names_are_real_and_jobs_are_short() {
        val printed = setOf(
            "FX", "SEL", "ENV", "LFO", "EDIT", "GLO", "HOME", "SAVE", "ARP", "SEQ", "PLAY", "REC", "OCT-", "OCT+",
            "MASTER", "SELECT", "PRESETS", "ALGORITHM",
        )
        for (id in FirmwareId.entries) {
            val buttons = Profiles.of(id).buttons
            assertEquals(buttons.map { it.printed }.distinct(), buttons.map { it.printed }, "$id")
            for (button in buttons) {
                assertTrue(button.printed in printed, "$id ${button.printed}")
                assertTrue(button.role.length <= 14, "$id ${button.role}")
            }
        }
    }
}
