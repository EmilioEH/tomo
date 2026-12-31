package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.groove.PartScore
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.groove.SetPartNotes
import com.emilioeh.tomo.audio.groove.SetPartSound
import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.audio.rmsDb
import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.audio.tape.SetTrack
import com.emilioeh.tomo.audio.tape.SetWholeLevel
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import kotlin.math.abs
import kotlin.math.log10
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Real jams through every preset. Emilio on build 20: "It almost sounds like all the effects are peaking or over signal". A
 * whole jam is far louder on its way into the effects than one loop, so the presets have to be tried with that.
 */
class PresetsInAJamTest {
    private val key = JamKey()
    private val beat = 24_000
    private fun note(at: Double, long: Double, pitch: Int, chord: ChordQuality? = null) = GrooveNote(at, long, place = key.place(pitch), chord = chord)

    /** Two bars, C and Am. */
    private fun notes(kind: GroovePart): List<GrooveNote> = when (kind) {
        GroovePart.DRUMS -> List(16) { GrooveNote(it * .5, .25, drum = DrumVoice.CLOSED_HAT) } + listOf(0.0, 2.0, 4.0, 6.0).map { GrooveNote(it, .25, drum = DrumVoice.KICK) } + listOf(2.0, 6.0).map { GrooveNote(it, .25, drum = DrumVoice.SNARE) }
        GroovePart.BASS -> List(8) { note(it.toDouble(), .8, if (it < 4) 36 else 45) }
        GroovePart.RHYTHM -> listOf(note(0.0, 3.6, 60, ChordQuality.MAJOR), note(4.0, 3.6, 69, ChordQuality.MINOR))
        else -> listOf(note(0.0, 1.5, 72), note(1.5, 1.0, 76), note(3.0, .9, 79), note(4.0, 1.5, 81), note(5.5, 2.0, 76))
    }

    private val four = listOf(GroovePart.DRUMS, GroovePart.BASS, GroovePart.RHYTHM, GroovePart.LEAD).map { it to PartSound.of(it).first() }
    private val eight = four + listOf(GroovePart.SAMPLES to PartSound.of(GroovePart.RHYTHM)[1], GroovePart.SIXTH to PartSound.FM_BASS, GroovePart.SEVENTH to PartSound.WARM_PAD, GroovePart.EIGHTH to PartSound.SUPERSAW)

    /** Loudness and highest peak in dB, once as he hears it and once as it is before the limiter. */
    private fun play(tracks: List<Pair<GroovePart, PartSound>>, volume: Float, ownEffects: Boolean, preset: FxPreset, whole: Float, onEach: Map<FxKnob, Float> = emptyMap()): Pair<Double, Double> {
        val desk = Desk()
        for ((part, sound) in tracks) {
            desk.post(SetPartSound(sound, part), SetPartNotes(part, PartScore.of(sound.part, GroovePattern(2, listOf(GrooveTake(notes(sound.part)))), key)), SetTrack(part.ordinal, volume, false))
            if (ownEffects) for (knob in TRACK_KNOBS) desk.post(SetTrackFx(part.ordinal, knob, .5f))
            for ((knob, value) in onEach) desk.post(SetTrackFx(part.ordinal, knob, value))
            desk.run(beat / 10)
        }
        desk.post(SetWholeLevel(whole))
        preset.knobs.forEach { (knob, value) -> desk.post(SetFx(knob, value)) }
        desk.run(beat)
        val at = desk.frame.toInt() + desk.limiter
        desk.post(SetTapePlaying(true))
        desk.run(beat * 17)
        val turned = 20 * log10(whole * whole / .64)
        return desk.left.rmsDb(at + beat * 8, at + beat * 16) - turned to 20 * log10(desk.left.peak(at + beat * 8, at + beat * 16)) - turned
    }

    private fun check(tracks: List<Pair<GroovePart, PartSound>>, volume: Float, ownEffects: Boolean) {
        val (cleanLoud, _) = play(tracks, volume, ownEffects, FxPreset.CLEAN, .8f)
        val (cleanAverage, cleanPeak) = play(tracks, volume, ownEffects, FxPreset.CLEAN, .08f)
        for (preset in FxPreset.entries - FxPreset.CLEAN) {
            val (loud, _) = play(tracks, volume, ownEffects, preset, .8f)
            assertTrue(abs(loud - cleanLoud) < if (preset.knobs.getValue(FxKnob.DIRT) == 0f) 2.0 else 2.5, "$preset is ${loud - cleanLoud} dB louder than Clean")
            // Before the limiter. Peaks that are flattened are what "peaking" sounds like, and higher ones make the limiter pump.
            val (average, peak) = play(tracks, volume, ownEffects, preset, .08f)
            val flatter = (cleanPeak - cleanAverage) - (peak - average)
            // Distortion is just that, where it is what he picks.
            if (preset.knobs.getValue(FxKnob.DIRT) == 0f) assertTrue(flatter < 5, "$preset flattens the peaks by $flatter dB")
            assertTrue(peak < cleanPeak + 2, "$preset sends the limiter peaks ${peak - cleanPeak} dB higher")
        }
    }

    @Test
    fun a_jam_of_four_tracks_is_as_loud_as_without_and_not_flattened() = check(four, .8f, ownEffects = false)

    /** The same with distortion on every track, as heavy as it gets. */
    @Test
    fun a_jam_full_of_distortion_is_no_louder_and_sends_the_limiter_no_higher_peaks() {
        for ((tracks, volume) in listOf(four to .8f, eight to 1f)) {
            val (loud, _) = play(tracks, volume, ownEffects = false, FxPreset.CLEAN, .8f)
            val (_, peak) = play(tracks, volume, ownEffects = false, FxPreset.CLEAN, .08f)
            for (kind in DirtKind.entries) {
                val dirt = mapOf(FxKnob.DIRT to 1f, FxKnob.DIRT_KIND to kind.knob)
                val (dirty, _) = play(tracks, volume, ownEffects = false, FxPreset.CLEAN, .8f, dirt)
                val (_, higher) = play(tracks, volume, ownEffects = false, FxPreset.CLEAN, .08f, dirt)
                assertTrue(dirty - loud in -2.5..2.5, "$kind on ${tracks.size} tracks: ${dirty - loud} dB")
                assertTrue(higher < peak + 2, "$kind on ${tracks.size} tracks: peaks ${higher - peak} dB higher")
            }
        }
    }

    @Test
    fun eight_tracks_all_the_way_up_with_their_own_effects_neither() = check(eight, 1f, ownEffects = true)
}
