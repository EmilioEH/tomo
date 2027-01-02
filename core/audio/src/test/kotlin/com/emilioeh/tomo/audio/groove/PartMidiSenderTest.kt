package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.EngineSnapshot
import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.audio.tape.LoopSnapshot
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.audio.tape.TRACKS
import com.emilioeh.tomo.audio.tape.TakeTurn
import com.emilioeh.tomo.audio.tape.TapeSnapshot
import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.KeyPlace
import com.emilioeh.tomo.fakes.FakeFm1Link
import com.emilioeh.tomo.fakes.standInProfile
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PartMidiSenderTest {
    private val barOneNanos = 1_000_000_000L
    private val bpm = 120.0
    private val beatNanos = 500_000_000L

    private fun snap(
        playing: Boolean = true,
        running: Boolean = true,
        pulled: Boolean = false,
        loopBars: Int = 1,
        zeroBeat: Double = 0.0,
        volumes: List<Float> = List(TRACKS) { 0.8f },
        muted: List<Boolean> = List(TRACKS) { false },
        recordedBars: List<Int> = List(TRACKS) { 0 },
        only: Int = -1,
        turn: TakeTurn? = null,
        turnIsOn: Boolean = false,
    ): EngineSnapshot = EngineSnapshot(
        clock = BeatClock(running, bpm, barOneNanos),
        metronomeOn = false,
        sound = SoundCharacter.SOFT_PIANO,
        beat = 0,
        levelLeft = 0f,
        levelRight = 0f,
        outputDelayFrames = 0,
        tape = TapeSnapshot(
            playing = playing,
            loopBars = loopBars,
            zeroBeat = zeroBeat,
            pulled = pulled,
            source = RecordSource.FM1_AND_SAMPLER,
            loops = List(TRACKS) { i ->
                LoopSnapshot(
                    state = if ((recordedBars.getOrNull(i) ?: 0) > 0) LoopState.PLAYING else if ((muted.getOrNull(i) == true)) LoopState.MUTED else LoopState.EMPTY,
                    bars = (recordedBars.getOrNull(i) ?: 0),
                    times = 1f,
                    volume = volumes.getOrElse(i) { .8f },
                    muted = (muted.getOrNull(i) == true),
                    overdub = false,
                    canUndo = false,
                    hasPhone = false,
                    hasFm1 = false,
                    peaks = null,
                    fromBeat = 0.0,
                    untilBeat = 0.0,
                )
            },
            changes = 0,
            only = only,
            turn = turn,
            turnIsOn = turnIsOn,
        ),
        beatOn = false,
        soundsPlaying = 0,
        fm1Heard = false,
        outputDelayMs = null,
        fm1DelayMs = null,
    )

    private fun score(part: GroovePart, vararg notes: GrooveNote, bars: Int = 1): PartScore =
        PartScore.of(part, GroovePattern(bars, listOf(GrooveTake(notes.toList()))), JamKey())

    @Test
    fun notes_wait_for_a_phone_that_is_heard_late() {
        val melodee = standInProfile(FirmwareId.MELODEE)
        val link = FakeFm1Link().apply { start(); plugIn(melodee) }
        val sender = PartMidiSender(link).apply {
            setChannels(melodee.partChannels)
            setFm1Part(GroovePart.DRUMS, true)
            setScore(GroovePart.DRUMS, score(GroovePart.DRUMS, GrooveNote(1.0, .25, 110, drum = DrumVoice.KICK)))
        }
        for (ms in 0L..600L step 10) sender.advance(barOneNanos + ms * 1_000_000, snap(), lateNanos = 22_000_000)
        assertEquals(listOf(barOneNanos + beatNanos + 22_000_000), link.partNotes.filter { it.velocity > 0 }.map { it.atNanos })
    }

    @Test
    fun schedules_all_four_parts_with_lookahead_note_offs_and_chords() {
        val link = FakeFm1Link().apply { start(); plugIn(standInProfile(FirmwareId.MELODEE)) }
        val melodee = standInProfile(FirmwareId.MELODEE)
        val sender = PartMidiSender(link).apply {
            setChannels(melodee.partChannels)
            for (p in GroovePart.entries) setFm1Part(p, true)
            setScore(GroovePart.DRUMS, score(GroovePart.DRUMS, GrooveNote(0.0, 0.25, 110, drum = DrumVoice.KICK)))
            setScore(GroovePart.BASS, score(GroovePart.BASS, GrooveNote(0.0, 0.5, 100, place = KeyPlace(0, -2))))
            setScore(GroovePart.LEAD, score(GroovePart.LEAD, GrooveNote(0.0, 0.5, 95, place = KeyPlace(4, 0))))
            setScore(GroovePart.RHYTHM, score(GroovePart.RHYTHM, GrooveNote(0.0, 0.5, 90, place = KeyPlace(0, 0), chord = ChordQuality.MAJOR)))
        }

        // At barOne - 30 ms, Beat 0 is inside the 50 ms look-ahead.
        sender.advance(barOneNanos - 30_000_000L, snap())
        assertEquals(4, link.partVolumes.size, "CC 7 sent once per active FM-1 part")
        assertTrue(link.partNotes.any { it.part == GroovePart.DRUMS && it.note == DrumVoice.KICK.note && it.velocity == 110 && it.atNanos == barOneNanos })
        assertTrue(link.partNotes.any { it.part == GroovePart.BASS && it.note == 36 && it.velocity == 100 && it.atNanos == barOneNanos })
        assertTrue(link.partNotes.any { it.part == GroovePart.LEAD && it.note == 67 && it.velocity == 95 && it.atNanos == barOneNanos })
        val rhythmNotes = link.partNotes.filter { it.part == GroovePart.RHYTHM && it.velocity > 0 }.map { it.note }.sorted()
        assertEquals(listOf(60, 64, 67), rhythmNotes)

        // Advance into the 40 ms drum gate window, then into the 0.5-beat (250 ms) Bass/Lead/Rhythm note-off window.
        sender.advance(barOneNanos + 10_000_000L, snap())
        sender.advance(barOneNanos + 220_000_000L, snap())
        assertTrue(link.partNotes.any { it.part == GroovePart.DRUMS && it.note == DrumVoice.KICK.note && it.velocity == 0 && it.atNanos == barOneNanos + 40_000_000L })
        assertTrue(link.partNotes.any { it.part == GroovePart.BASS && it.note == 36 && it.velocity == 0 && it.atNanos == barOneNanos + 250_000_000L })
        assertEquals(listOf(60, 64, 67), link.partNotes.filter { it.part == GroovePart.RHYTHM && it.velocity == 0 }.map { it.note }.sorted())

        // Unchanged volume does not emit duplicate CC 7.
        assertEquals(4, link.partVolumes.size)
        sender.advance(barOneNanos + 260_000_000L, snap(volumes = listOf(0.8f, 0.5f, 0.8f, 0.8f)))
        assertEquals(5, link.partVolumes.size)
        assertEquals(GroovePart.BASS to 0.5f, link.partVolumes.last())
    }

    @Test
    fun a_track_that_is_an_octave_up_is_so_on_the_fm1() {
        val link = FakeFm1Link().apply { start(); plugIn(standInProfile(FirmwareId.MELODEE)) }
        fun up(part: GroovePart, note: GrooveNote) = PartScore.of(part, GroovePattern(1, listOf(GrooveTake(listOf(note)))), JamKey(), octaves = 1)
        val sender = PartMidiSender(link).apply {
            setChannels(standInProfile(FirmwareId.MELODEE).partChannels)
            for (p in listOf(GroovePart.BASS, GroovePart.RHYTHM)) setFm1Part(p, true)
            setScore(GroovePart.BASS, up(GroovePart.BASS, GrooveNote(0.0, 0.5, 100, place = KeyPlace(0, -2))))
            setScore(GroovePart.RHYTHM, up(GroovePart.RHYTHM, GrooveNote(0.0, 0.5, 90, place = KeyPlace(0, 0), chord = ChordQuality.MAJOR)))
        }
        for (ms in -30L..600L step 10) sender.advance(barOneNanos + ms * 1_000_000, snap())
        for (loud in listOf(true, false)) {
            fun notes(part: GroovePart) = link.partNotes.filter { it.part == part && (it.velocity > 0) == loud }.map { it.note }.toSet()
            assertEquals(setOf(48), notes(GroovePart.BASS))
            assertEquals(setOf(72, 76, 79), notes(GroovePart.RHYTHM), "what begins also ends")
        }
    }

    @Test
    fun monophonic_overlap_releases_previous_note_and_silence_handles_pause_and_a_finger_on_the_tape() {
        val link = FakeFm1Link().apply { start(); plugIn(standInProfile(FirmwareId.MELODEE)) }
        val sender = PartMidiSender(link).apply {
            setChannels(standInProfile(FirmwareId.MELODEE).partChannels)
            setFm1Part(GroovePart.BASS, true)
            setScore(
                GroovePart.BASS,
                score(
                    GroovePart.BASS,
                    GrooveNote(0.0, 2.0, 100, place = KeyPlace(0, -2)),
                    GrooveNote(0.5, 1.0, 100, place = KeyPlace(2, -2)),
                ),
            )
        }
        sender.advance(barOneNanos, snap())
        sender.advance(barOneNanos + 220_000_000L, snap())
        val bassEvents = link.partNotes.filter { it.part == GroovePart.BASS }
        val secondOnIndex = bassEvents.indexOfFirst { it.note == 40 && it.velocity > 0 }
        val firstOffIndex = bassEvents.indexOfFirst { it.note == 36 && it.velocity == 0 }
        assertTrue(firstOffIndex in 0 until secondOnIndex, "previous bass note released before overlapping note: $bassEvents")

        val silencesBefore = link.partSilences
        sender.advance(barOneNanos + 260_000_000L, snap(pulled = true))
        assertEquals(silencesBefore + 1, link.partSilences)
        sender.advance(barOneNanos + 300_000_000L, snap(playing = true))
        sender.advance(barOneNanos + 320_000_000L, snap(playing = false))
        assertEquals(silencesBefore + 2, link.partSilences)
    }

    @Test
    fun during_tomos_turn_the_fm1_plays_only_what_it_keeps_and_all_of_the_next_bar() {
        val melodee = standInProfile(FirmwareId.MELODEE)
        val link = FakeFm1Link().apply { start(); plugIn(melodee) }
        val sender = PartMidiSender(link).apply {
            setChannels(melodee.partChannels)
            for (p in listOf(GroovePart.DRUMS, GroovePart.BASS)) setFm1Part(p, true)
            setScore(GroovePart.DRUMS, score(GroovePart.DRUMS, *(0..3).map { GrooveNote(it.toDouble(), .25, 110, drum = DrumVoice.KICK) }.toTypedArray()))
            setScore(GroovePart.BASS, score(GroovePart.BASS, GrooveNote(0.0, 4.0, 100, place = KeyPlace(0, -2))))
        }
        val turn = TakeTurn(1 shl GroovePart.DRUMS.ordinal, 4.0, 8.0)
        for (ms in 0L..5_000L step 10) (ms / 500.0).let { beat -> sender.advance(barOneNanos + ms * 1_000_000, snap(turn = turn.takeIf { !it.isOver(beat, bpm) }, turnIsOn = turn.isOn(beat, bpm))) }
        fun beats(part: GroovePart) = link.partNotes.filter { it.part == part && it.velocity > 0 }.map { ((it.atNanos - barOneNanos).toDouble() / beatNanos).roundToInt() }
        assertEquals((0..10).toList(), beats(GroovePart.DRUMS))
        assertEquals(listOf(0, 8), beats(GroovePart.BASS), "and the first beat with everyone is there")
        val on = link.partNotes.filter { it.part == GroovePart.BASS }
        assertEquals(listOf(true, false, true), on.map { it.velocity > 0 }.take(3), "nothing goes on ringing: $on")
    }

    @Test
    fun muted_recorded_over_and_fomni_parts_emit_no_notes() {
        val link = FakeFm1Link().apply { start(); plugIn(standInProfile(FirmwareId.MELODEE)) }
        val sender = PartMidiSender(link).apply {
            setChannels(standInProfile(FirmwareId.MELODEE).partChannels)
            setFm1Part(GroovePart.BASS, true)
            setFm1Part(GroovePart.DRUMS, true)
            setScore(GroovePart.BASS, score(GroovePart.BASS, GrooveNote(0.0, 0.5, 100, place = KeyPlace(0, -2))))
            setScore(GroovePart.DRUMS, score(GroovePart.DRUMS, GrooveNote(0.0, 0.25, 100, drum = DrumVoice.KICK)))
        }
        sender.advance(barOneNanos, snap(muted = listOf(true, false, false, false), recordedBars = listOf(0, 1, 0, 0)))
        assertTrue(link.partNotes.isEmpty())

        // FoMni-1 has empty partChannels, so nothing is sent.
        sender.setChannels(standInProfile(FirmwareId.FOMNI).partChannels)
        sender.advance(barOneNanos + 100_000_000L, snap())
        assertTrue(link.partNotes.isEmpty())
    }

    @Test
    fun queued_swap_switches_from_a_to_b_at_exact_bar_one() {
        val link = FakeFm1Link().apply { start(); plugIn(standInProfile(FirmwareId.MELODEE)) }
        val scoreA = score(GroovePart.BASS, GrooveNote(0.0, 1.0, 100, place = KeyPlace(0, -2))) // C2 = 36
        val scoreB = score(GroovePart.BASS, GrooveNote(0.0, 1.0, 100, place = KeyPlace(4, -2))) // G2 = 43
        val sender = PartMidiSender(link).apply {
            setChannels(standInProfile(FirmwareId.MELODEE).partChannels)
            setFm1Part(GroovePart.BASS, true)
            setScore(GroovePart.BASS, scoreA)
        }
        sender.advance(barOneNanos, snap())
        assertTrue(link.partNotes.any { it.note == 36 && it.velocity > 0 && it.atNanos == barOneNanos })
        sender.queueSwap(4.0, listOf(null, scoreB, null, null))
        val barTwoNanos = barOneNanos + 4 * beatNanos
        sender.advance(barTwoNanos - 30_000_000L, snap())
        assertTrue(link.partNotes.any { it.note == 43 && it.velocity > 0 && it.atNanos == barTwoNanos })
    }

    @Test
    fun his_own_sounds_and_what_only_one_part_leaves_out_stay_off_the_fm1() {
        val melodee = standInProfile(FirmwareId.MELODEE)
        fun sent(only: Int): List<Int> {
            val link = FakeFm1Link().apply { start(); plugIn(melodee) }
            val sender = PartMidiSender(link).apply {
                setChannels(melodee.partChannels)
                setFm1Part(GroovePart.DRUMS, true)
                setScore(GroovePart.DRUMS, score(GroovePart.DRUMS, GrooveNote(1.0, .25, 110, drum = DrumVoice.KICK), GrooveNote(1.5, .25, 110, place = soundPlace(1))))
            }
            val now = snap(only = only)
            for (ms in 0L..1_000L step 10) sender.advance(barOneNanos + ms * 1_000_000, now)
            return link.partNotes.filter { it.velocity > 0 }.map { it.note }
        }
        assertEquals(1, sent(-1).size, "the kick, and not his sound")
        assertEquals(1, sent(GroovePart.DRUMS.ordinal).size)
        assertEquals(emptyList(), sent(GroovePart.BASS.ordinal))
    }
}
