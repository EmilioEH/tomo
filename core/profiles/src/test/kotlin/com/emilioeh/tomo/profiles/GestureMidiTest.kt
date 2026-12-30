package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.PlayGesture
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GestureMidiTest {
    private class RecordingWrites : MidiWrites {
        val nowWrites = mutableListOf<ByteArray>()
        val laterWrites = mutableListOf<Pair<Long, ByteArray>>()

        override fun now(bytes: ByteArray) {
            nowWrites += bytes.copyOf()
        }

        override fun after(ms: Long, bytes: ByteArray) {
            laterWrites += ms to bytes.copyOf()
        }
    }

    @Test
    fun fomni_chord_is_one_write() {
        val mapper = gestureMidiFor(FirmwareId.FOMNI)
        val out = RecordingWrites()

        assertTrue(mapper.write(PlayGesture.PlayChord(Chord(0, ChordQuality.MAJOR), 100), out))
        out.nowWrites.clear()

        assertTrue(mapper.write(PlayGesture.PlayChord(Chord(9, ChordQuality.MINOR), 100), out))
        assertEquals(1, out.nowWrites.size)
        assertContentEquals(hex("81 30 00 81 34 00 81 37 00 91 39 64 91 3C 64 91 40 64"), out.nowWrites.single())
    }

    @Test
    fun fomni_strum_uses_exact_strings() {
        val mapper = gestureMidiFor(FirmwareId.FOMNI)
        val out = RecordingWrites()

        for (zone in listOf(0, 5, 15)) {
            assertTrue(mapper.write(PlayGesture.Strum(zone, 100), out))
        }

        assertEquals(3, out.nowWrites.size)
        assertContentEquals(hex("92 35 64"), out.nowWrites[0]) // note 53
        assertContentEquals(hex("92 3E 64"), out.nowWrites[1]) // note 62
        assertContentEquals(hex("92 4F 64"), out.nowWrites[2]) // note 79

        assertEquals(3, out.laterWrites.size)
        assertEquals(30L, out.laterWrites[0].first)
        assertContentEquals(hex("82 35 00"), out.laterWrites[0].second)
        assertEquals(30L, out.laterWrites[1].first)
        assertContentEquals(hex("82 3E 00"), out.laterWrites[1].second)
        assertEquals(30L, out.laterWrites[2].first)
        assertContentEquals(hex("82 4F 00"), out.laterWrites[2].second)
    }

    @Test
    fun fomni_has_no_knob_control() {
        val profile = Profiles.of(FirmwareId.FOMNI)
        assertTrue(profile.knobs.all { !it.live })

        val mapper = gestureMidiFor(FirmwareId.FOMNI)
        val out = RecordingWrites()
        assertFalse(mapper.write(PlayGesture.Knob("voice_1", 0.5f), out))
        assertTrue(out.nowWrites.isEmpty())
        assertTrue(out.laterWrites.isEmpty())
    }

    @Test
    fun fomni_rhythm() {
        val mapper = gestureMidiFor(FirmwareId.FOMNI)
        val out = RecordingWrites()

        assertTrue(mapper.write(PlayGesture.Rhythm(true), out))
        assertTrue(mapper.write(PlayGesture.Rhythm(false), out))
        assertEquals(2, out.nowWrites.size)
        assertContentEquals(hex("FA"), out.nowWrites[0])
        assertContentEquals(hex("FC"), out.nowWrites[1])
    }

    @Test
    fun melodee_pads_and_drums() {
        val mapper = gestureMidiFor(FirmwareId.MELODEE)
        val out = RecordingWrites()

        assertTrue(mapper.write(PlayGesture.Pad(60, 100), out))
        assertContentEquals(hex("90 3C 64"), out.nowWrites.last())

        assertTrue(mapper.write(PlayGesture.Drum(DrumVoice.SNARE, 100), out))
        assertContentEquals(hex("93 26 64"), out.nowWrites.last(), "track 4: Channel 10 never gets past ROUT")
        assertEquals(1, out.laterWrites.size)
        assertEquals(30L, out.laterWrites[0].first)
        assertContentEquals(hex("83 26 00"), out.laterWrites[0].second)
    }

    @Test
    fun other_firmwares_drum_on_channel_10() {
        val out = RecordingWrites()
        for (id in listOf(FirmwareId.SLOOP, FirmwareId.ORBIT, FirmwareId.STOCK_V16)) {
            assertTrue(gestureMidiFor(id).write(PlayGesture.Drum(DrumVoice.KICK, 100), out))
            assertContentEquals(hex("99 24 64"), out.nowWrites.last())
        }
    }

    private fun hex(text: String): ByteArray =
        text.trim().split(Regex("\\s+")).map { it.toInt(16).toByte() }.toByteArray()
}
