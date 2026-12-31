package com.emilioeh.tomo.groove

import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.KeyPlace
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Scale

/** Fixed starter patterns for "Try an idea", for a song without a progression: they only know its key. With one, see [chordIdeas]. No AI and no randomness. */
fun ideasFor(kind: GroovePart, key: Key, sounds: List<Int> = emptyList()): List<GroovePattern> = when (kind) {
    GroovePart.DRUMS -> DRUM_IDEAS
    GroovePart.BASS -> BASS_IDEAS
    GroovePart.RHYTHM -> rhythmIdeas(key.scale == Scale.MINOR)
    GroovePart.LEAD -> LEAD_IDEAS
    else -> if (sounds.isEmpty()) emptyList() else SAMPLE_IDEAS.map { tappedPattern(1, it.map { (beat, which) -> GrooveNote(beat, .25, sound = sounds[which % sounds.size]) }) }
}

/** When something sounds, and the how manieth of his sounds it is. */
private val SAMPLE_IDEAS = listOf(
    listOf(0.0 to 0, 1.5 to 1, 2.0 to 0, 3.0 to 1),
    listOf(.5 to 0, 1.5 to 1, 2.5 to 2, 3.5 to 3),
    listOf(0.0 to 0, .75 to 1, 1.5 to 2, 2.25 to 1, 3.0 to 3),
)

private fun tappedPattern(bars: Int, notes: List<GrooveNote>) =
    GroovePattern(bars = bars, takes = listOf(GrooveTake(notes = notes, tapped = true)))

private fun drum(beat: Double, voice: DrumVoice, velocity: Int = 100) =
    GrooveNote(beat = beat, beats = 0.25, velocity = velocity, drum = voice)

private fun scaleNote(beat: Double, beats: Double, step: Int, octave: Int, velocity: Int = 100) =
    GrooveNote(beat = beat, beats = beats, velocity = velocity, place = KeyPlace(step, octave))

private fun ownChord(step: Int, minor: Boolean): ChordQuality =
    if (minor) {
        if (step in listOf(2, 5, 6)) ChordQuality.MAJOR else ChordQuality.MINOR
    } else {
        if (step in listOf(0, 3, 4)) ChordQuality.MAJOR else ChordQuality.MINOR
    }

private fun chord(beat: Double, beats: Double, step: Int, minor: Boolean, velocity: Int = 92) =
    GrooveNote(beat = beat, beats = beats, velocity = velocity, place = KeyPlace(step, octave = 0), chord = ownChord(step, minor))

private val DRUM_IDEAS = listOf(
    // Four-on-the-floor pop groove
    tappedPattern(
        bars = 1,
        notes = listOf(
            drum(0.0, DrumVoice.KICK, 110), drum(1.0, DrumVoice.KICK, 108), drum(2.0, DrumVoice.KICK, 110), drum(3.0, DrumVoice.KICK, 108),
            drum(1.0, DrumVoice.SNARE, 98), drum(3.0, DrumVoice.SNARE, 100),
            drum(0.0, DrumVoice.CLOSED_HAT, 82), drum(0.5, DrumVoice.CLOSED_HAT, 68),
            drum(1.0, DrumVoice.CLOSED_HAT, 82), drum(1.5, DrumVoice.CLOSED_HAT, 68),
            drum(2.0, DrumVoice.CLOSED_HAT, 82), drum(2.5, DrumVoice.CLOSED_HAT, 68),
            drum(3.0, DrumVoice.CLOSED_HAT, 82), drum(3.5, DrumVoice.CLOSED_HAT, 68),
        ),
    ),
    // Boom-bap bounce
    tappedPattern(
        bars = 1,
        notes = listOf(
            drum(0.0, DrumVoice.KICK, 112), drum(1.5, DrumVoice.KICK, 90), drum(2.5, DrumVoice.KICK, 104),
            drum(1.0, DrumVoice.SNARE, 108), drum(3.0, DrumVoice.SNARE, 108),
            drum(0.0, DrumVoice.CLOSED_HAT, 80), drum(0.5, DrumVoice.CLOSED_HAT, 70),
            drum(1.0, DrumVoice.CLOSED_HAT, 80), drum(1.5, DrumVoice.CLOSED_HAT, 70),
            drum(2.0, DrumVoice.CLOSED_HAT, 80), drum(2.5, DrumVoice.CLOSED_HAT, 70),
            drum(3.0, DrumVoice.CLOSED_HAT, 80), drum(3.5, DrumVoice.CLOSED_HAT, 76),
        ),
    ),
    // Dance beat with clap
    tappedPattern(
        bars = 1,
        notes = listOf(
            drum(0.0, DrumVoice.KICK, 114), drum(1.0, DrumVoice.KICK, 112), drum(2.0, DrumVoice.KICK, 114), drum(3.0, DrumVoice.KICK, 112),
            drum(1.0, DrumVoice.CLAP, 102), drum(3.0, DrumVoice.CLAP, 104),
            drum(0.5, DrumVoice.CLOSED_HAT, 92), drum(1.5, DrumVoice.CLOSED_HAT, 92),
            drum(2.5, DrumVoice.CLOSED_HAT, 92), drum(3.5, DrumVoice.CLOSED_HAT, 92),
        ),
    ),
    // Syncopated groove
    tappedPattern(
        bars = 1,
        notes = listOf(
            drum(0.0, DrumVoice.KICK, 110), drum(0.75, DrumVoice.KICK, 92), drum(2.0, DrumVoice.KICK, 106), drum(3.25, DrumVoice.KICK, 88),
            drum(1.0, DrumVoice.SNARE, 100), drum(2.75, DrumVoice.SNARE, 84), drum(3.0, DrumVoice.CLAP, 96),
            drum(0.0, DrumVoice.CLOSED_HAT, 80), drum(1.0, DrumVoice.CLOSED_HAT, 74),
            drum(1.5, DrumVoice.CLOSED_HAT, 84), drum(2.0, DrumVoice.CLOSED_HAT, 80),
            drum(3.0, DrumVoice.CLOSED_HAT, 76), drum(3.5, DrumVoice.CLOSED_HAT, 86),
        ),
    ),
)

private val BASS_IDEAS = listOf(
    // Root and fifth pop bounce
    tappedPattern(
        bars = 2,
        notes = listOf(
            scaleNote(0.0, 0.75, 0, -2, 106), scaleNote(1.5, 0.5, 4, -2, 92), scaleNote(2.0, 0.75, 0, -2, 102), scaleNote(3.5, 0.5, 4, -2, 90),
            scaleNote(4.0, 0.75, 3, -2, 106), scaleNote(5.5, 0.5, 0, -2, 92), scaleNote(6.0, 0.75, 4, -2, 104), scaleNote(7.0, 0.75, 4, -2, 94),
        ),
    ),
    // Steady eighth pulse
    tappedPattern(
        bars = 2,
        notes = listOf(
            scaleNote(0.0, 0.4, 0, -2, 102), scaleNote(0.5, 0.4, 0, -2, 82), scaleNote(1.0, 0.4, 0, -2, 96), scaleNote(1.5, 0.4, 0, -2, 80),
            scaleNote(2.0, 0.4, 5, -2, 102), scaleNote(2.5, 0.4, 5, -2, 82), scaleNote(3.0, 0.4, 5, -2, 96), scaleNote(3.5, 0.4, 5, -2, 80),
            scaleNote(4.0, 0.4, 3, -2, 102), scaleNote(4.5, 0.4, 3, -2, 82), scaleNote(5.0, 0.4, 3, -2, 96), scaleNote(5.5, 0.4, 3, -2, 80),
            scaleNote(6.0, 0.4, 4, -2, 102), scaleNote(6.5, 0.4, 4, -2, 82), scaleNote(7.0, 0.4, 4, -2, 96), scaleNote(7.5, 0.4, 4, -2, 84),
        ),
    ),
    // Walking bass
    tappedPattern(
        bars = 2,
        notes = listOf(
            scaleNote(0.0, 0.85, 0, -2, 104), scaleNote(1.0, 0.85, 2, -2, 94), scaleNote(2.0, 0.85, 3, -2, 100), scaleNote(3.0, 0.85, 4, -2, 96),
            scaleNote(4.0, 0.85, 5, -2, 104), scaleNote(5.0, 0.85, 4, -2, 94), scaleNote(6.0, 0.85, 3, -2, 100), scaleNote(7.0, 0.85, 2, -2, 92),
        ),
    ),
    // Syncopated groove
    tappedPattern(
        bars = 2,
        notes = listOf(
            scaleNote(0.0, 0.75, 0, -2, 110), scaleNote(0.75, 0.5, 0, -2, 86), scaleNote(2.5, 0.5, 2, -2, 98), scaleNote(3.0, 0.75, 4, -2, 102),
            scaleNote(4.0, 0.75, 3, -2, 108), scaleNote(4.75, 0.5, 3, -2, 86), scaleNote(6.0, 0.5, 4, -2, 100), scaleNote(7.5, 0.45, 5, -2, 92),
        ),
    ),
)

private fun rhythmIdeas(minor: Boolean): List<GroovePattern> = listOf(
    // Classic 4-chord progression (I-vi-IV-V / i-VI-iv-v)
    tappedPattern(
        bars = 2,
        notes = listOf(
            chord(0.0, 2.0, 0, minor),
            chord(2.0, 2.0, 5, minor),
            chord(4.0, 2.0, 3, minor),
            chord(6.0, 2.0, 4, minor),
        ),
    ),
    // Chill two-chord groove (I-IV)
    tappedPattern(
        bars = 2,
        notes = listOf(
            chord(0.0, 4.0, 0, minor),
            chord(4.0, 4.0, 3, minor),
        ),
    ),
    // Syncopated stabs
    tappedPattern(
        bars = 2,
        notes = listOf(
            chord(0.0, 0.75, 0, minor, 96), chord(1.5, 0.5, 0, minor, 84), chord(2.5, 1.0, 5, minor, 94),
            chord(4.0, 0.75, 3, minor, 96), chord(5.5, 0.5, 3, minor, 84), chord(6.5, 1.0, 4, minor, 94),
        ),
    ),
    // Turnaround (I-V-vi-IV / i-VII-VI-iv)
    tappedPattern(
        bars = 2,
        notes = listOf(
            chord(0.0, 2.0, 0, minor),
            chord(2.0, 2.0, if (minor) 6 else 4, minor),
            chord(4.0, 2.0, 5, minor),
            chord(6.0, 2.0, 3, minor),
        ),
    ),
)

private val LEAD_IDEAS = listOf(
    // Pentatonic hook
    tappedPattern(
        bars = 2,
        notes = listOf(
            scaleNote(0.0, 0.5, 0, 0, 102), scaleNote(0.5, 0.5, 2, 0, 96), scaleNote(1.0, 1.0, 4, 0, 106),
            scaleNote(2.5, 0.5, 2, 0, 94), scaleNote(3.0, 0.75, 1, 0, 98),
            scaleNote(4.0, 0.5, 4, 0, 104), scaleNote(4.5, 0.5, 5, 0, 98), scaleNote(5.0, 1.0, 4, 0, 106),
            scaleNote(6.5, 0.5, 2, 0, 92), scaleNote(7.0, 0.9, 0, 0, 100),
        ),
    ),
    // Call and answer
    tappedPattern(
        bars = 2,
        notes = listOf(
            scaleNote(0.0, 0.5, 4, 0, 104), scaleNote(0.5, 0.5, 5, 0, 96), scaleNote(1.0, 1.25, 0, 1, 108),
            scaleNote(4.0, 0.5, 5, 0, 100), scaleNote(4.5, 0.5, 4, 0, 96), scaleNote(5.0, 0.5, 2, 0, 94), scaleNote(5.5, 1.5, 0, 0, 104),
        ),
    ),
    // Sparkling arpeggio
    tappedPattern(
        bars = 2,
        notes = listOf(
            scaleNote(0.0, 0.45, 0, 0, 96), scaleNote(0.5, 0.45, 2, 0, 92), scaleNote(1.0, 0.45, 4, 0, 98), scaleNote(1.5, 0.45, 0, 1, 104),
            scaleNote(2.0, 0.45, 4, 0, 94), scaleNote(2.5, 0.45, 2, 0, 90), scaleNote(3.0, 0.9, 0, 0, 98),
            scaleNote(4.0, 0.45, 3, 0, 98), scaleNote(4.5, 0.45, 5, 0, 94), scaleNote(5.0, 0.45, 0, 1, 102), scaleNote(5.5, 0.45, 5, 0, 94),
            scaleNote(6.0, 0.45, 4, 0, 98), scaleNote(6.5, 0.45, 2, 0, 92), scaleNote(7.0, 0.9, 4, 0, 100),
        ),
    ),
    // Singing melody
    tappedPattern(
        bars = 2,
        notes = listOf(
            scaleNote(0.0, 1.5, 2, 0, 102), scaleNote(1.5, 0.5, 4, 0, 96), scaleNote(2.0, 1.5, 5, 0, 106), scaleNote(3.5, 0.5, 4, 0, 92),
            scaleNote(4.0, 1.25, 3, 0, 100), scaleNote(5.5, 0.5, 2, 0, 94), scaleNote(6.0, 1.75, 0, 0, 104),
        ),
    ),
)
