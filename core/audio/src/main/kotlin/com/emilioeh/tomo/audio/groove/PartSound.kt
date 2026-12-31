package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.Kit
import com.emilioeh.tomo.audio.NoteSource
import com.emilioeh.tomo.audio.Partial
import com.emilioeh.tomo.audio.ShapedSound
import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.audio.Timbre
import com.emilioeh.tomo.audio.modeled.Models
import com.emilioeh.tomo.audio.recorded.Pack
import com.emilioeh.tomo.audio.recorded.Recorded
import com.emilioeh.tomo.audio.synth.Patch
import com.emilioeh.tomo.audio.synth.Patches
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.pow

/** What the next notes of [part] have. A track he added becomes what the sound is for. Notes that are sounding keep theirs, so it is safe while playing. */
data class SetPartSound(
    val sound: PartSound,
    val part: GroovePart = sound.part,
    /** How he shaped it. */
    val shaped: ShapedSound? = null,
    /** His own drums, in place of those of [sound]. Until the recordings of a pad are in memory, Tomo's own drum plays there. */
    val kit: HisKit? = null,
) : EngineCommand

/** Where a sound comes from, so that a long list can be told apart. */
enum class SoundFamily(val title: String) { TOMO("Tomo's own"), RECORDED("Recorded"), SYNTH("Synths"), MODELED("Modeled") }

/**
 * The sounds a part can have. The first one of each part is what it starts with. To remember his pick, save [name].
 * One with a [pack] needs its recordings in memory first, see [Pack].
 */
enum class PartSound(
    val part: GroovePart,
    val title: String,
    internal val keys: NoteSource?,
    val family: SoundFamily = SoundFamily.TOMO,
    /** What the strings sound like, where that is something else. */
    internal val strings: NoteSource? = keys,
    internal val kit: Kit? = null,
    /** What lies on the four drum pads. */
    val pads: List<String> = listOf("Kick", "Snare", "Hat", "Clap"),
) {
    DRUM_KIT(GroovePart.DRUMS, "Drum kit", null),
    ACOUSTIC_KIT("Acoustic", "acoustic-kit", 1.238, "Kick", "Snare", "Hat", "Open hat"),
    JAZZ_KIT("Jazz", "jazz-kit", 1.072, "Kick", "Snare", "Ride", "Side stick"),
    PERCUSSION("Percussion", "percussion", 1.396, "Low conga", "High conga", "Shaker", "Cowbell"),
    HIP_HOP_KIT("Hip hop", "hip-hop-kit", 0.769, "Kick", "Snare", "Hat", "Clap"),
    LO_FI_KIT("Lo-fi", "lo-fi-kit", 1.190, "Kick", "Snare", "Hat", "Rim"),
    DRUM_AND_BASS_KIT("Drum and bass", "drum-and-bass-kit", 0.758, "Kick", "Snare", "Hat", "Soft snare"),
    TRAP_KIT("Trap", "trap-kit", 0.394, "808 kick", "Snare", "Hat", "Open hat", family = SoundFamily.SYNTH),
    HOUSE_KIT("House", "house-kit", 0.414, "Kick", "Clap", "Hat", "Open hat", family = SoundFamily.SYNTH),

    DEEP_KIT("Deep analog", Kit(Pack("deep-kit") { Models.DEEP_KIT }, 0.646), "Kick", "Snare", "Hat", "Open hat"),
    HARD_KIT("Hard analog", Kit(Pack("hard-kit") { Models.HARD_KIT }, 0.849), "Kick", "Snare", "Hat", "Open hat"),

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

    /** A Fender Jazz Bass, played with the fingers. A hard touch brings the pick. */
    JAZZ_BASS(GroovePart.BASS, "Jazz bass", Recorded(Pack("jazz-bass"), level = 0.844, releaseFrames = 4_800, spare = ROUND_BASS.timbre)),

    /** Plucked, from 1958. */
    DOUBLE_BASS(GroovePart.BASS, "Double bass", Recorded(Pack("double-bass"), level = 1.138, releaseFrames = 6_720, spare = ROUND_BASS.timbre)),
    EIGHT_O_EIGHT(GroovePart.BASS, "808", Patches.EIGHT_O_EIGHT),
    DEEP_SUB(GroovePart.BASS, "Deep sub", Patches.DEEP_SUB),
    FAT_ANALOG(GroovePart.BASS, "Fat analog", Patches.FAT_ANALOG),
    REESE(GroovePart.BASS, "Reese", Patches.REESE),
    ACID(GroovePart.BASS, "Acid", Patches.ACID),
    FM_BASS(GroovePart.BASS, "FM bass", Patches.FM_BASS),

    /** One thick string and a thumb. */
    RUBBER_BASS(GroovePart.BASS, "Rubber bass", Recorded(Pack("rubber-bass") { Models.RUBBER_BASS }, level = 0.660, releaseFrames = 5_760, spare = ROUND_BASS.timbre)),

    SOFT_PIANO(GroovePart.RHYTHM, SoundCharacter.SOFT_PIANO.title, SoundCharacter.SOFT_PIANO.keys, strings = SoundCharacter.SOFT_PIANO.strings),
    MUSIC_BOX(GroovePart.RHYTHM, SoundCharacter.MUSIC_BOX.title, SoundCharacter.MUSIC_BOX.keys, strings = SoundCharacter.MUSIC_BOX.strings),
    SOFT_ORGAN(GroovePart.RHYTHM, SoundCharacter.SOFT_ORGAN.title, SoundCharacter.SOFT_ORGAN.keys, strings = SoundCharacter.SOFT_ORGAN.strings),
    UPRIGHT_PIANO(GroovePart.RHYTHM, "Upright piano", Recorded(Pack("upright-piano"), level = 0.427, releaseFrames = 12_000, spare = SOFT_PIANO.timbre)),

    /** The electric piano with the reedy bark. */
    WURLITZER(GroovePart.RHYTHM, "Wurlitzer", Recorded(Pack("wurlitzer"), level = 0.342, releaseFrames = 9_600, spare = SOFT_PIANO.timbre, chorus = 0.12)),
    NYLON_GUITAR(GroovePart.RHYTHM, "Nylon guitar", Recorded(Pack("nylon-guitar"), level = 0.830, releaseFrames = 12_000, spare = SOFT_PIANO.timbre)),
    FM_PIANO(GroovePart.RHYTHM, "FM piano", Patches.FM_PIANO),
    WARM_PAD(GroovePart.RHYTHM, "Warm pad", Patches.WARM_PAD),
    SYNTH_STRINGS(GroovePart.RHYTHM, "Synth strings", Patches.SYNTH_STRINGS),
    SYNTH_BRASS(GroovePart.RHYTHM, "Synth brass", Patches.SYNTH_BRASS),
    ZITHER(GroovePart.RHYTHM, "Zither", Recorded(Pack("zither") { Models.ZITHER }, level = 0.437, releaseFrames = 24_000, spare = SOFT_PIANO.timbre)),
    GLASS(GroovePart.RHYTHM, "Glass", Recorded(Pack("glass") { Models.GLASS }, level = 0.250, releaseFrames = 33_600, spare = MUSIC_BOX.timbre)),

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
    VIBRAPHONE(GroovePart.LEAD, "Vibraphone", Recorded(Pack("vibraphone"), level = 0.342, releaseFrames = 36_000, spare = THUMB_PIANO.timbre)),
    HARP(GroovePart.LEAD, "Harp", Recorded(Pack("harp"), level = 0.986, releaseFrames = 38_400, spare = THUMB_PIANO.timbre)),
    STEEL_GUITAR(GroovePart.LEAD, "Steel guitar", Recorded(Pack("steel-guitar"), level = 0.824, releaseFrames = 12_000, spare = THUMB_PIANO.timbre)),
    GLIDING_LEAD(GroovePart.LEAD, "Gliding lead", Patches.GLIDING_LEAD),
    SUPERSAW(GroovePart.LEAD, "Supersaw", Patches.SUPERSAW),
    PLUCK(GroovePart.LEAD, "Pluck", Patches.PLUCK),
    BELL(GroovePart.LEAD, "Bell", Patches.BELL),
    EIGHT_BIT(GroovePart.LEAD, "8-bit", Patches.EIGHT_BIT),
    SITAR(GroovePart.LEAD, "Sitar", Recorded(Pack("sitar") { Models.SITAR }, level = 0.652, releaseFrames = 24_000, spare = THUMB_PIANO.timbre)),
    MARIMBA(GroovePart.LEAD, "Marimba", Recorded(Pack("marimba") { Models.MARIMBA }, level = 0.572, releaseFrames = 24_000, spare = THUMB_PIANO.timbre)),
    STEEL_BARS(GroovePart.LEAD, "Steel bars", Recorded(Pack("steel-bars") { Models.STEEL_BARS }, level = 0.308, releaseFrames = 38_400, spare = THUMB_PIANO.timbre)),

    /** What he recorded himself. Which one is up to each note. */
    HIS_OWN(GroovePart.SAMPLES, "Your sounds", null),
    ;

    constructor(part: GroovePart, title: String, keys: Recorded) : this(part, title, keys, if (keys.pack.made) SoundFamily.MODELED else SoundFamily.RECORDED)
    constructor(part: GroovePart, title: String, keys: Patch) : this(part, title, keys, SoundFamily.SYNTH)
    constructor(title: String, file: String, level: Double, vararg pads: String, family: SoundFamily = SoundFamily.RECORDED) :
        this(GroovePart.DRUMS, title, null, family, null, Kit(Pack(file), level), pads.toList())

    constructor(title: String, kit: Kit, vararg pads: String) : this(GroovePart.DRUMS, title, null, SoundFamily.MODELED, null, kit, pads.toList())

    /** The recordings behind it, if it has any. */
    val pack: Pack? get() = kit?.pack ?: (keys as? Recorded)?.pack

    /** Only for one that is calculated. */
    private val timbre get() = keys as Timbre

    companion object {
        fun of(part: GroovePart): List<PartSound> = entries.filter { it.part == part }
        /** One he added has the sound of what it is like from the start, so this one never plays. */
        fun first(part: GroovePart): PartSound = entries.firstOrNull { it.part == part } ?: DRUM_KIT

        /** The sound saved as [name], or the part's first one if there is none by that name. */
        fun named(part: GroovePart, name: String?): PartSound = entries.firstOrNull { it.part == part && it.name == name } ?: first(part)
    }
}
