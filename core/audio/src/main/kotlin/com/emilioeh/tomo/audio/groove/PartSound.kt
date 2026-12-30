package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.Partial
import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.audio.Timbre
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.pow

/** What the next notes of the sound's part have. Notes that are sounding keep theirs, so it is safe while playing. */
data class SetPartSound(val sound: PartSound) : EngineCommand

/** The sounds a part can have. The first one of each part is what it starts with. To remember his pick, save [name]. */
enum class PartSound(val part: GroovePart, val title: String, internal val keys: Timbre?) {
    DRUM_KIT(GroovePart.DRUMS, "Drum kit", null),

    // A phone's speaker hardly plays the lowest tone of a bass and headphones play all of it, so that one is held back.
    /** A plucked bass guitar with a bit of thumb. */
    ROUND_BASS(
        GroovePart.BASS, "Round bass",
        Timbre(
            listOf(
                Partial(1.0, 0.34, 5.0),
                Partial(2.0, 0.60, 3.6, 0.2),
                Partial(3.0, 0.50, 2.4, 0.4),
                Partial(4.0, 0.34, 1.7, 0.7),
                Partial(5.0, 0.20, 1.2, 0.9),
                Partial(6.0, 0.11, 0.9, 1.1),
                Partial(7.0, 0.04, 0.6, 1.2),
                Partial(11.4, 0.07, 0.06, 1.4),
            ),
            level = 0.129, attackFrames = 96, evenness = 0.4, pitchRing = 0.25, lowRich = 0.4, width = 0.0, releaseFrames = 4_800,
        ),
    ),

    /** An old synthesizer: bright at first, and then it closes. */
    BUZZY_BASS(
        GroovePart.BASS, "Buzzy bass",
        Timbre(
            List(13) { i -> Partial(i + 1.0, if (i == 0) 0.6 else (i + 1.0).pow(-0.85), 4.5 / (1 + 0.75 * i), 0.09 * i) },
            level = 0.140, attackFrames = 72, evenness = 0.4, pitchRing = 0.25, lowRich = 0.15, width = 0.0, releaseFrames = 3_600,
        ),
    ),

    /** Soft at the start, and it stays for as long as the note is long. */
    WARM_BASS(
        GroovePart.BASS, "Warm bass",
        Timbre(
            listOf(
                Partial(1.0, 0.30, 0.0),
                Partial(2.0, 0.42, 0.0),
                Partial(2.004, 0.17, 0.0),
                Partial(3.0, 0.38, 0.0),
                Partial(3.005, 0.15, 0.0),
                Partial(4.0, 0.22, 0.0),
                Partial(5.0, 0.12, 0.0),
                Partial(6.0, 0.05, 0.0),
            ),
            level = 0.1065, attackFrames = 720, evenness = 0.4, lowRich = 0.4, width = 0.0, releaseFrames = 5_760,
        ),
    ),

    SOFT_PIANO(GroovePart.RHYTHM, SoundCharacter.SOFT_PIANO.title, SoundCharacter.SOFT_PIANO.keys),
    MUSIC_BOX(GroovePart.RHYTHM, SoundCharacter.MUSIC_BOX.title, SoundCharacter.MUSIC_BOX.keys),
    SOFT_ORGAN(GroovePart.RHYTHM, SoundCharacter.SOFT_ORGAN.title, SoundCharacter.SOFT_ORGAN.keys),

    /** Somebody whistling, or a small flute. */
    WHISTLE(
        GroovePart.LEAD, "Whistle",
        Timbre(
            listOf(
                Partial(1.0, 1.0, 0.0),
                Partial(1.0024, 0.30, 0.0),
                Partial(2.0, 0.14, 0.0),
                Partial(3.0, 0.07, 0.0),
                Partial(2.01, 0.20, 0.12, 0.8), // the breath at the start
            ),
            level = 0.131, attackFrames = 1_440, evenness = 0.5, lowRich = 0.2, releaseFrames = 7_200,
        ),
    ),

    /** The bright, wide one that sings over everything. */
    BRIGHT_SYNTH(
        GroovePart.LEAD, "Bright synth",
        Timbre(
            List(7) { i -> Partial(i + 1.0, (i + 1.0).pow(-0.95), 0.0) } + List(5) { i -> Partial((i + 1) * 1.0042, 0.7 * (i + 1.0).pow(-0.95), 0.0) },
            level = 0.097, attackFrames = 240, evenness = 0.5, lowRich = 0.1, releaseFrames = 5_760,
        ),
    ),

    /** Plucked metal tongues on a wooden box. */
    THUMB_PIANO(
        GroovePart.LEAD, "Thumb piano",
        Timbre(
            listOf(
                Partial(1.0, 1.0, 2.2),
                Partial(2.0, 0.10, 1.2, 0.4),
                Partial(5.42, 0.26, 0.30, 0.9),
                Partial(6.3, 0.10, 0.14, 1.1),
                Partial(13.1, 0.08, 0.05, 1.4),
            ),
            level = 0.197, attackFrames = 24, evenness = 0.5, lowRich = 0.2, releaseFrames = 9_600,
        ),
    ),
    ;

    companion object {
        fun of(part: GroovePart): List<PartSound> = entries.filter { it.part == part }
        fun first(part: GroovePart): PartSound = entries.first { it.part == part }

        /** The sound saved as [name], or the part's first one if there is none by that name. */
        fun named(part: GroovePart, name: String?): PartSound = entries.firstOrNull { it.part == part && it.name == name } ?: first(part)
    }
}
