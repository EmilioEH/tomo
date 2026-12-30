package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

internal const val STRINGS = 16

/**
 * Tomo's own chords, pads and strings, for when no FM-1 is there. Audio thread only.
 *
 * Keys (chords and pads) share 16 voices, and a seventeenth takes over the oldest. The 16 strings have a voice each,
 * as on a real harp, so a slide never cuts a chord. The spare voices are for sounds on their way out.
 */
internal class PreviewSynth(private var keys: Timbre, private var plucked: Timbre) {
    constructor(sound: SoundCharacter) : this(sound.keys, sound.strings)

    private val voices = Array(MOST_KEYS + STRINGS + 16) { Voice() }
    private var strings = Chord(0, ChordQuality.MAJOR)
    private var starts = 0L

    /** What the next notes sound like. */
    fun use(keys: Timbre, plucked: Timbre) {
        this.keys = keys
        this.plucked = plucked
    }

    /** Lets go of the last chord and plays the next. Null only lets go, and the strings stay where they are. */
    fun chord(chord: Chord?, velocity: Int, audible: Boolean) {
        for (voice in voices) if (voice.kind == CHORD) if (chord == null) voice.letGo() else voice.letGo(CHANGE)
        if (chord == null) return
        strings = chord
        // What is left ringing has to fit the new chord.
        for (voice in voices) if (voice.kind == STRING && !chord.has(voice.note)) voice.letGo(DAMP)
        if (!audible) return
        val root = chord.root.mod(12)
        start(CHORD, lowNote(root), lowNote(root), velocity * 2 / 3, keys, wait = 0)
        // The notes above it are the ones nearest to the middle, so hands and ears never have to jump.
        var wait = ROLL
        for (note in CHORD_LOW until CHORD_LOW + 12) if (chord.has(note)) {
            start(CHORD, note, note, velocity, keys, wait)
            wait += ROLL
        }
    }

    fun pluck(zone: Int, velocity: Int) {
        val steps = strings.quality.steps
        val note = lowNote(strings.root.mod(12)) + 12 * (zone / steps.size) + steps[zone % steps.size]
        for (voice in voices) if (voice.kind == STRING && voice.key == zone) voice.letGo(QUICK)
        start(STRING, zone, note, velocity, plucked, wait = 0)
    }

    fun press(note: Int, velocity: Int) {
        for (voice in voices) if (voice.kind == PAD && voice.key == note) voice.letGo(QUICK)
        start(PAD, note, note, velocity, keys, wait = 0)
    }

    fun letGo(note: Int) {
        for (voice in voices) if (voice.kind == PAD && voice.key == note) voice.letGo()
    }

    fun letGoOfEverything(frames: Int = CHANGE) {
        for (voice in voices) voice.letGo(frames)
    }

    fun render(left: FloatArray, right: FloatArray, frames: Int) {
        for (voice in voices) if (voice.kind != FREE) voice.render(left, right, frames)
    }

    private fun start(kind: Int, key: Int, note: Int, velocity: Int, timbre: Timbre, wait: Int) {
        if (kind != STRING) makeRoom()
        var free: Voice? = null
        for (voice in voices) {
            if (voice.kind == FREE) {
                free = voice
                break
            }
            // More than 16 thrown out within 6 ms: take the one that is nearly gone.
            if (voice.leaving && (free == null || voice.leftToGo < free.leftToGo)) free = voice
        }
        free?.start(kind, key, note, velocity, timbre, wait, pan = if (kind == STRING) (key - 7.5) / 7.5 * STRING_SPREAD else 0.0, order = starts++)
    }

    private fun makeRoom() {
        var count = 0
        var oldest: Voice? = null
        for (voice in voices) {
            if (voice.kind != CHORD && voice.kind != PAD || voice.leaving) continue
            count++
            // One that is fading anyway goes first.
            if (oldest == null || voice.released && !oldest.released || voice.released == oldest.released && voice.order < oldest.order) oldest = voice
        }
        if (count >= MOST_KEYS) oldest?.letGo(QUICK)
    }

    private fun lowNote(root: Int) = LOWEST + (root - LOWEST).mod(12)

    private fun Chord.has(note: Int): Boolean {
        val above = (note - root).mod(12)
        for (step in quality.steps) if (step == above) return true
        return false
    }

    private val ChordQuality.steps: IntArray
        get() = when (this) {
            ChordQuality.MAJOR -> MAJOR
            ChordQuality.MINOR -> MINOR
            ChordQuality.SEVENTH -> SEVENTH
            ChordQuality.MINOR_SEVENTH -> MINOR_SEVENTH
        }

    companion object {
        const val FREE = 0
        const val CHORD = 1
        const val PAD = 2
        const val STRING = 3

        private const val MOST_KEYS = 16
        private const val LOWEST = 40 // E2. The lowest string and the foot of a chord are from here to D#3
        private const val CHORD_LOW = 57 // A3
        private const val STRING_SPREAD = 0.35

        /** Frames between the notes of a chord, like fingers landing one after the other. */
        private const val ROLL = 432

        // How long letting go takes, in frames.
        const val QUICK = 288 // 6 ms
        private const val CHANGE = 5_760
        private const val DAMP = 9_600

        private val MAJOR = intArrayOf(0, 4, 7)
        private val MINOR = intArrayOf(0, 3, 7)
        private val SEVENTH = intArrayOf(0, 4, 7, 10)
        private val MINOR_SEVENTH = intArrayOf(0, 3, 7, 10)
    }
}

/** One sounding note. */
private class Voice {
    var kind = PreviewSynth.FREE
        private set
    var key = 0
        private set
    var note = 0
        private set
    var order = 0L
        private set
    var released = false
        private set

    /** Already making way for another note. */
    val leaving get() = released && letGoFrames <= PreviewSynth.QUICK
    val leftToGo get() = letGoFrames - letGoAt

    private val turn = DoubleArray(MOST_TONES)
    private val fade = DoubleArray(MOST_TONES)
    private val last = DoubleArray(MOST_TONES)
    private val before = DoubleArray(MOST_TONES)
    private var tones = 0
    private var centre = 0
    private var wait = 0
    private var age = 0
    private var life = 0
    private var attack = 1
    private var release = 1
    private var gainLeft = 0f
    private var gainRight = 0f

    private var letGoFrames = 0
    private var letGoAt = 0
    private var letGoFrom = 1f

    private val middle = FloatArray(PIECE)
    private val side = FloatArray(PIECE)

    fun start(kind: Int, key: Int, note: Int, velocity: Int, timbre: Timbre, wait: Int, pan: Double, order: Long) {
        this.kind = kind
        this.key = key
        this.note = note
        this.order = order
        this.wait = wait
        val from = timbre.keys[note]
        val force = velocity.coerceIn(1, 127) / 100.0
        val loud = force.pow(1.4)
        tones = from.turn.size
        centre = from.centre
        for (k in 0 until tones) {
            turn[k] = from.turn[k]
            fade[k] = from.fade[k]
            last[k] = 0.0
            before[k] = from.start[k] * loud * force.pow(from.hardness[k])
        }
        age = 0
        life = from.lifeFrames
        attack = timbre.attackFrames
        release = timbre.releaseFrames
        val angle = (pan + 1) * PI / 4
        gainLeft = (cos(angle) * SQRT_2).toFloat()
        gainRight = (sin(angle) * SQRT_2).toFloat()
        released = false
        letGoFrom = 1f
        letGoAt = 0
        letGoFrames = 0
    }

    /** As a hand would, which takes as long as the sound wants. */
    fun letGo() = letGo(release)

    /** Fades out over [frames]. Being let go again only matters if that is sooner. */
    fun letGo(frames: Int) {
        if (kind == PreviewSynth.FREE || released && leftToGo <= frames) return
        letGoFrom = loudness()
        letGoFrames = frames
        letGoAt = 0
        released = true
    }

    private fun loudness(): Float {
        if (!released) return 1f
        val gone = letGoAt.toFloat() / letGoFrames
        return letGoFrom * if (leaving) softEnd(gone) else (1 - gone) * (1 - gone)
    }

    fun render(left: FloatArray, right: FloatArray, frames: Int) {
        val skip = minOf(wait, frames)
        wait -= skip
        var count = minOf(frames - skip, life - age)
        if (released) count = minOf(count, leftToGo)
        middle.fill(0f, 0, count)
        side.fill(0f, 0, count)
        for (k in 0 until tones) ring(k, if (k < centre) middle else side, count)
        for (i in 0 until count) {
            val gain = loudness() * if (age < attack) age.toFloat() / attack else 1f
            val m = middle[i] * gain
            val s = side[i] * gain
            left[skip + i] += (m + s) * gainLeft
            right[skip + i] += (m - s) * gainRight
            age++
            if (released) letGoAt++
        }
        if (age >= life || released && letGoAt >= letGoFrames) kind = PreviewSynth.FREE
    }

    /** A fading sine wave from two multiplications a frame. */
    private fun ring(k: Int, into: FloatArray, count: Int) {
        val turn = turn[k]
        val fade = fade[k]
        var last = last[k]
        var before = before[k]
        for (i in 0 until count) {
            into[i] += last.toFloat()
            val next = turn * last + fade * before
            before = last
            last = next
        }
        this.last[k] = last
        this.before[k] = before
    }

    private companion object {
        const val MOST_TONES = 16
        const val SQRT_2 = 1.4142135623730951
    }
}

/** From 1 at the start to 0 at the end, without a corner at either, so that even 6 ms makes no click. */
internal fun softEnd(gone: Float): Float = 1 - gone * gone * (3 - 2 * gone)
