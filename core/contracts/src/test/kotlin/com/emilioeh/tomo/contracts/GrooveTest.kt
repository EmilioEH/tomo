package com.emilioeh.tomo.contracts

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json

class GrooveTest {
    private val keys = (0..11).flatMap { listOf(JamKey(it, minor = false), JamKey(it, minor = true)) }

    @Test
    fun every_note_comes_back_from_its_place_in_every_key() {
        for (key in keys) for (note in 0..127) assertEquals(note, key.note(key.place(note)), "$key $note")
    }

    @Test
    fun a_new_key_moves_notes_along() {
        val inC = JamKey(0)
        val bassLine = listOf(36, 40, 43, 42).map(inC::place) // C E G, and F# between two notes of the key

        assertEquals(listOf(false, false, false, true), bassLine.map { it.halfUp })
        assertEquals(listOf(38, 42, 45, 44), bassLine.map(JamKey(2)::note))
        assertEquals(listOf(36, 39, 43, 42), bassLine.map(JamKey(0, minor = true)::note))
    }

    @Test
    fun no_key_moves_a_note_by_more_than_half_an_octave() {
        val home = JamKey(0).place(60)
        for (key in keys) assertTrue(abs(key.note(home) - 60) <= 6, "$key")
    }

    @Test
    fun a_jam_with_a_groove_round_trips_with_its_exact_timing() {
        val asPlayed = 2.6666666666666665 + 0.0137
        val doc = jam(
            GrooveDoc(
                key = JamKey(9, minor = true),
                letter = 1,
                parts = listOf(
                    PartDoc(GroovePart.DRUMS, patterns = listOf(GroovePattern(takes = listOf(GrooveTake(listOf(GrooveNote(0.0, 0.25, 110, drum = DrumVoice.KICK)), tapped = true)), beatsInThrees = listOf(3)))),
                    PartDoc(GroovePart.BASS, PartPlayer.FM1),
                    PartDoc(GroovePart.RHYTHM, patterns = listOf(GroovePattern(2, listOf(GrooveTake(listOf(GrooveNote(asPlayed, 1.5, place = KeyPlace(3), chord = ChordQuality.SEVENTH)), Feel.SWUNG))))),
                    PartDoc(GroovePart.LEAD, sound = "WARM", patterns = listOf(GroovePattern(), GroovePattern(4, listOf(GrooveTake(listOf(GrooveNote(asPlayed, 0.1, 1, place = KeyPlace(6, 1, halfUp = true)))))))),
                ),
            ),
        )

        val text = Json.encodeToString(SessionDoc.serializer(), doc)

        assertEquals(doc, Json.decodeFromString(SessionDoc.serializer(), text))
    }

    @Test
    fun a_jam_saved_before_groove_still_opens() {
        val old = """{"id":"a","name":"Old","savedAtEpochMs":1,"bpm":90.0,"loopBars":4,"tracks":[],"samples":[],"fx":{}}"""

        assertNull(Json.decodeFromString(SessionDoc.serializer(), old).groove)
    }

    @Test
    fun an_empty_groove_has_all_four_parts() {
        assertEquals(GroovePart.entries, Json.decodeFromString(GrooveDoc.serializer(), "{}").parts.map { it.part })
    }

    @Test
    fun fm1_part_contracts_have_safe_defaults() {
        val profile = FirmwareProfile(
            id = FirmwareId.FOMNI,
            displayName = "FoMni-1",
            keyStyle = KeyStyle.STRUM,
            playSurface = PlaySurface.CHORDS_AND_RIBBON,
            pages = listOf("HOME"),
            knobs = emptyList(),
            buttons = emptyList(),
            whiteKeyLabels = List(16) { "C" },
            blackKeyLabels = List(11) { "C#" },
            hasScreenReader = true,
            canPlayPhoneAudio = false,
            hasKeyLights = false,
            tips = emptyMap(),
        )
        assertTrue(profile.partChannels.isEmpty())

        val bareLink = object : Fm1Link {
            override val state: StateFlow<LinkState> = MutableStateFlow(LinkState.Unplugged)
            override val readout: StateFlow<Fm1Readout> = MutableStateFlow(Fm1Readout())
            override val externalClock: StateFlow<BeatClock?> = MutableStateFlow(null)
            override var keyListener: Fm1KeyListener? = null
            override fun start() = Unit
            override fun stop() = Unit
            override fun chooseFirmware(id: FirmwareId) = Unit
            override fun driveClock(clock: BeatClock?) = Unit
            override fun perform(gesture: PlayGesture): Boolean = false
        }
        assertNull(bareLink.partKeyListener)
        bareLink.partKeyListener = object : Fm1KeyListener {
            override fun onNote(channel: Int, note: Int, velocity: Int, nanos: Long) = Unit
            override fun onReleaseAll() = Unit
        }
        assertNull(bareLink.partKeyListener)
        assertFalse(bareLink.playPartNote(GroovePart.BASS, 36, 100, 0L))
        assertFalse(bareLink.setPartVolume(GroovePart.BASS, 0.8f))
        bareLink.silenceParts()
    }

    private fun jam(groove: GrooveDoc) =
        SessionDoc(id = "a", name = "Groove", savedAtEpochMs = 1, bpm = 100.0, loopBars = 4, tracks = emptyList(), samples = emptyList(), fx = emptyMap(), groove = groove)

    @Test
    fun a_groove_with_four_parts_still_opens_and_added_tracks_say_what_they_are_like() {
        val old = """{"key":{"root":2,"minor":true},"letter":1,"parts":[{"part":"DRUMS","player":"PHONE","sound":"DRUM_KIT","patterns":[{"bars":1,"takes":[{"notes":[{"beat":0.0,"beats":0.25,"velocity":100,"drum":"KICK"}],"tapped":true}]}]},{"part":"BASS"},{"part":"RHYTHM"},{"part":"LEAD"}]}"""
        val opened = Json.decodeFromString(GrooveDoc.serializer(), old)
        assertEquals(GroovePart.entries.take(4), opened.parts.map { it.part })
        assertTrue(opened.parts.all { it.like == null })
        val note = GrooveNote(1.0, .5, place = KeyPlace(2), sound = 9)
        val more = opened.copy(parts = opened.parts + PartDoc(GroovePart.SIXTH, patterns = listOf(GroovePattern(1, listOf(GrooveTake(listOf(note))))), like = GroovePart.SAMPLES))
        assertEquals(more, Json.decodeFromString(GrooveDoc.serializer(), Json.encodeToString(GrooveDoc.serializer(), more)))
    }
}
