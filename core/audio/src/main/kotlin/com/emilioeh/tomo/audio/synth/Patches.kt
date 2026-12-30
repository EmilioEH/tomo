package com.emilioeh.tomo.audio.synth

import com.emilioeh.tomo.audio.synth.Wave.PULSE
import com.emilioeh.tomo.audio.synth.Wave.SAW
import com.emilioeh.tomo.audio.synth.Wave.SINE
import com.emilioeh.tomo.audio.synth.Wave.TRIANGLE

/** The synthesizer sounds, by the part they are for. */
internal object Patches {
    // Bass

    /** The long, booming kick of a drum machine, played as a bass. Pushed hard, so that a phone has something to play. */
    val EIGHT_O_EIGHT = Patch(
        oscillators = listOf(Oscillator(SINE, 1.0)),
        loudness = Shape(0.001, 2.6, 0.0, 0.12), level = 0.483,
        drop = 22.0, dropTime = 0.014, glide = 0.07, drive = 4.6,
    )

    /** Nearly nothing but the lowest tone, for headphones and big speakers. */
    val DEEP_SUB = Patch(
        oscillators = listOf(Oscillator(SINE, 1.0), Oscillator(TRIANGLE, 0.35, semitones = 12.0)),
        loudness = Shape(0.006, 0.4, 0.85, 0.10), level = 0.296, glide = 0.05, drive = 0.7,
    )

    /** Two fat waves and one an octave down, closing like a mouth. */
    val FAT_ANALOG = Patch(
        oscillators = listOf(Oscillator(SAW, 0.75, copies = 2, detune = 9.0), Oscillator(PULSE, 0.35, pulse = 0.42), Oscillator(PULSE, 0.45, semitones = -12.0)),
        brightness = Brightness(210.0, opens = 3.0, shape = Shape(0.002, 0.38, 0.12, 0.12), peak = 0.38, follows = 0.35, hardness = 1.6),
        loudness = Shape(0.002, 0.7, 0.7, 0.09), level = 0.563, drive = 0.5,
    )

    /** Saws that rub against each other: the growl of drum and bass. */
    val REESE = Patch(
        oscillators = listOf(Oscillator(SAW, 1.0, copies = 3, detune = 46.0, wide = 0.35), Oscillator(SINE, 0.6)),
        brightness = Brightness(620.0, opens = 0.6, shape = Shape(0.01, 0.8, 0.5, 0.2), peak = 0.22, follows = 0.3, hardness = 1.0, sways = 0.7, swayRate = 0.45),
        loudness = Shape(0.008, 0.5, 0.9, 0.12), level = 0.359, glide = 0.06, drive = 0.8,
    )

    /** The squelch: one saw through a filter that sings at its edge. */
    val ACID = Patch(
        oscillators = listOf(Oscillator(SAW, 1.0)),
        brightness = Brightness(260.0, opens = 3.1, shape = Shape(0.002, 0.24, 0.0, 0.1), peak = 0.86, follows = 0.25, hardness = 3.2),
        loudness = Shape(0.002, 1.2, 0.35, 0.03), level = 0.543, glide = 0.06, drive = 1.0,
    )

    /** Hard and round like a plucked metal string, from the 1980s. */
    val FM_BASS = Patch(
        shaken = listOf(
            Shaken(1.0, 1.0, 4.0, byRatio = 1.0, depth = 3.2, depthRing = 0.45, depthStays = 0.5, hardness = 0.8),
            Shaken(1.0, 0.4, 1.6, byRatio = 3.0, depth = 2.2, depthRing = 0.18, hardness = 1.0),
        ),
        loudness = Shape(0.001, 3.0, 0.3, 0.07), level = 0.328, drive = 0.3,
    )

    // Rhythm

    /** Slow and soft, for under everything. */
    val WARM_PAD = Patch(
        oscillators = listOf(
            Oscillator(SAW, 0.8, copies = 3, detune = 18.0, wide = 0.8),
            Oscillator(PULSE, 0.4, copies = 2, detune = 10.0, wide = 0.5, pulse = 0.4, sway = 0.15),
            Oscillator(TRIANGLE, 0.4, semitones = -12.0),
        ),
        brightness = Brightness(640.0, opens = 1.3, shape = Shape(0.7, 2.5, 0.6, 1.0), peak = 0.12, follows = 0.45, hardness = 0.8, sways = 0.25, swayRate = 0.18),
        loudness = Shape(0.22, 1.5, 0.85, 1.1), level = 0.176, chorus = 0.7,
    )

    /** The string machine of the 1970s, bright and shimmering. */
    val SYNTH_STRINGS = Patch(
        oscillators = listOf(
            Oscillator(SAW, 0.8, copies = 3, detune = 22.0, wide = 0.9),
            Oscillator(SAW, 0.5, semitones = 12.0, copies = 2, detune = 14.0, wide = 0.9),
        ),
        brightness = Brightness(2_600.0, opens = 0.8, shape = Shape(0.25, 1.5, 0.7, 0.6), peak = 0.05, follows = 0.4, hardness = 0.7),
        loudness = Shape(0.09, 1.0, 0.9, 0.55), level = 0.134, vibrato = 5.0, vibratoRate = 5.4, chorus = 0.9,
    )

    /** Horns that swell open a moment after they start. */
    val SYNTH_BRASS = Patch(
        oscillators = listOf(Oscillator(SAW, 1.0, copies = 3, detune = 13.0, wide = 0.6)),
        brightness = Brightness(480.0, opens = 2.7, shape = Shape(0.055, 0.45, 0.55, 0.22), peak = 0.14, follows = 0.45, hardness = 1.6),
        loudness = Shape(0.018, 0.6, 0.85, 0.22), level = 0.162, drop = -0.35, dropTime = 0.04, vibrato = 4.0, vibratoAfter = 0.5, chorus = 0.35,
    )

    /** The glassy electric piano of every 1980s ballad. */
    val FM_PIANO = Patch(
        shaken = listOf(
            Shaken(1.0, 0.62, 5.0, byRatio = 1.0, depth = 0.95, depthRing = 2.2, depthStays = 0.10, hardness = 0.7, detune = 3.0),
            Shaken(1.0, 0.45, 4.0, byRatio = 14.0, depth = 0.42, depthRing = 0.35, hardness = 1.0, detune = -2.0),
            Shaken(2.0, 0.10, 1.8, byRatio = 1.0, depth = 0.6, depthRing = 0.8, hardness = 0.8),
        ),
        loudness = Shape(0.001, 6.0, 0.0, 0.35), level = 0.227, chorus = 0.55,
    )

    // Lead

    /** One voice that slides from note to note. */
    val GLIDING_LEAD = Patch(
        oscillators = listOf(Oscillator(SAW, 0.8, copies = 2, detune = 9.0, wide = 0.2), Oscillator(PULSE, 0.45, pulse = 0.36, sway = 0.08), Oscillator(PULSE, 0.22, semitones = -12.0)),
        brightness = Brightness(1_250.0, opens = 1.7, shape = Shape(0.004, 0.5, 0.45, 0.15), peak = 0.32, follows = 0.5, hardness = 1.3),
        loudness = Shape(0.004, 0.6, 0.85, 0.14), level = 0.240, vibrato = 14.0, vibratoRate = 5.5, vibratoAfter = 0.3, glide = 0.11, drive = 0.3,
    )

    /** Seven saws across the whole width: the big one from dance music. */
    val SUPERSAW = Patch(
        oscillators = listOf(Oscillator(SAW, 1.0, copies = 7, detune = 44.0, wide = 0.9), Oscillator(SAW, 0.28, semitones = 12.0, copies = 3, detune = 24.0, wide = 0.9)),
        brightness = Brightness(4_200.0, opens = 1.0, shape = Shape(0.002, 0.5, 0.5, 0.25), peak = 0.06, follows = 0.4, hardness = 1.2),
        loudness = Shape(0.004, 0.6, 0.8, 0.26), level = 0.208, chorus = 0.2,
    )

    /** Short and round, for quick patterns. */
    val PLUCK = Patch(
        oscillators = listOf(Oscillator(SAW, 0.8, copies = 2, detune = 12.0, wide = 0.7), Oscillator(PULSE, 0.4, pulse = 0.5)),
        brightness = Brightness(420.0, opens = 3.9, shape = Shape(0.001, 0.20, 0.0, 0.2), peak = 0.24, follows = 0.6, hardness = 1.4),
        loudness = Shape(0.001, 0.55, 0.0, 0.3), level = 0.606, chorus = 0.3,
    )

    /** Glass and metal, with a long tail. */
    val BELL = Patch(
        shaken = listOf(
            Shaken(1.0, 0.7, 3.4, byRatio = 3.5, depth = 1.15, depthRing = 1.4, hardness = 0.6, detune = 2.0),
            Shaken(2.0, 0.28, 2.0, byRatio = 2.8, depth = 0.8, depthRing = 0.7, hardness = 0.8, detune = -3.0),
            Shaken(5.4, 0.07, 0.35, byRatio = 1.4, depth = 0.6, depthRing = 0.2, hardness = 1.0),
        ),
        loudness = Shape(0.001, 7.0, 0.0, 1.4), level = 0.319, chorus = 0.25,
    )

    /** One thin pulse with loudness in steps, like the lead of an old console game. */
    val EIGHT_BIT = Patch(
        oscillators = listOf(Oscillator(PULSE, 1.0, pulse = 0.25)),
        brightness = Brightness(5_200.0, opens = 0.0, shape = Shape(0.001, 0.1, 1.0, 0.1), peak = 0.0, follows = 0.2, hardness = 0.5),
        loudness = Shape(0.001, 0.45, 0.55, 0.06), level = 0.214, vibrato = 22.0, vibratoRate = 6.0, vibratoAfter = 0.18, steps = true,
    )
}
