package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.audio.groove.LOWEST_ROOT
import com.emilioeh.tomo.audio.groove.hand
import com.emilioeh.tomo.audio.recorded.Recorded
import com.emilioeh.tomo.audio.recorded.Strip
import com.emilioeh.tomo.audio.recorded.Strips
import com.emilioeh.tomo.audio.synth.Chorus
import com.emilioeh.tomo.audio.synth.Patch
import com.emilioeh.tomo.audio.synth.SynthNote
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal const val STRINGS = 16

/**
 * Tomo's own chords, pads and strings, whatever makes their sound. Audio thread only.
 *
 * Keys (chords and pads) share 16 voices, and a seventeenth takes over the oldest. The 16 strings have a voice each,
 * as on a real harp, so a slide never cuts a chord. The spare voices are for sounds on their way out.
 */
internal class PreviewSynth(private var keys: NoteSource, private var plucked: NoteSource) {
    constructor(sound: SoundCharacter) : this(sound.keys, sound.strings)

    private val voices = Array(MOST_KEYS + STRINGS + 16) { Voice() }
    private var strings = Chord(0, ChordQuality.MAJOR)
    private var starts = 0L
    private var lastHz = 0.0
    private val chorus = Chorus()
    private val after = Afterwards()

    /** For how many frames no tone has sounded. */
    private var idle = 0

    init { strings.hand } // works all hands out now, and not on the audio thread
    private val left = FloatArray(PIECE)
    private val right = FloatArray(PIECE)

    /** What the next notes sound like. Those that sound go along when it is the same sound, only shaped in another way. */
    fun use(keys: NoteSource, plucked: NoteSource) {
        if (keys === this.keys && plucked === this.plucked) return
        val same = keys.plain === this.keys.plain
        if (!same) lastHz = 0.0
        after.set(keys.after, now = !same && silent)
        for (voice in voices) if (voice.kind != FREE) voice.go(if (voice.kind == STRING) plucked else keys)
        this.keys = keys
        this.plucked = plucked
        idle = 0
    }

    /** Lets go of the last chord and plays the next, some [octaves] from where it lies best. Null only lets go, and the strings stay where they are. */
    fun chord(chord: Chord?, velocity: Int, audible: Boolean, octaves: Int = 0) {
        for (voice in voices) if (voice.kind == CHORD) if (chord == null) voice.letGo() else voice.letGo(maxOf(CHANGE, minOf(voice.releaseFrames, LONGEST_CHANGE)))
        if (chord == null) return
        strings = chord
        // What is left ringing has to fit the new chord.
        for (voice in voices) if (voice.kind == STRING && !chord.has(voice.note)) voice.letGo(DAMP)
        if (!audible) return
        val root = chord.root.mod(12)
        val up = 12 * octaves
        val hand = chord.hand
        if (hand != null) {
            for (i in hand.indices) start(CHORD, hand[i] + up, hand[i] + up, if (i == 0) velocity * 2 / 3 else velocity, keys, wait = i * ROLL)
            return
        }
        start(CHORD, lowNote(root) + up, lowNote(root) + up, velocity * 2 / 3, keys, wait = 0)
        // The notes above it are the ones nearest to the middle, so hands and ears never have to jump.
        var wait = ROLL
        for (note in CHORD_LOW until CHORD_LOW + 12) if (chord.has(note)) {
            start(CHORD, note + up, note + up, velocity, keys, wait)
            wait += ROLL
        }
    }

    private val silent: Boolean get() {
        for (voice in voices) if (voice.kind != FREE) return false
        return true
    }

    fun pluck(zone: Int, velocity: Int) {
        val steps = strings.quality.steps
        val note = lowNote(strings.root.mod(12)) + 12 * (zone / steps.size) + steps[zone % steps.size]
        for (voice in voices) if (voice.kind == STRING && voice.key == zone) voice.letGo(QUICK)
        start(STRING, zone, note, velocity, plucked, wait = 0)
    }

    fun press(note: Int, velocity: Int) {
        val glides = keys.glide > 0
        for (voice in voices) if (voice.kind == PAD && (voice.key == note || glides)) voice.letGo(QUICK)
        val hz = hzOf(note)
        start(PAD, note, note, velocity, keys, wait = 0, from = if (glides && lastHz > 0) lastHz else hz)
        lastHz = hz
    }

    fun letGo(note: Int) {
        for (voice in voices) if (voice.kind == PAD && voice.key == note) voice.letGo()
    }

    fun letGoOfEverything(frames: Int = CHANGE) {
        lastHz = 0.0
        for (voice in voices) voice.letGo(frames)
    }

    fun render(toLeft: FloatArray, toRight: FloatArray, frames: Int) {
        // Each track has one of these for his hand and one for its notes, and most of them have nothing to do.
        idle = if (silent) minOf(idle + frames, ASLEEP) else 0
        if (idle == ASLEEP) return
        val much = keys.chorus
        if (much == 0.0 && chorus.still && after.resting) {
            for (voice in voices) if (voice.kind != FREE) voice.render(toLeft, toRight, frames)
            return
        }
        left.fill(0f, 0, frames)
        right.fill(0f, 0, frames)
        for (voice in voices) if (voice.kind != FREE) voice.render(left, right, frames)
        if (much != 0.0 || !chorus.still) chorus.process(left, right, frames, much)
        if (!after.resting) after.process(left, right, frames)
        for (i in 0 until frames) {
            toLeft[i] += left[i]
            toRight[i] += right[i]
        }
    }

    private fun start(kind: Int, key: Int, note: Int, velocity: Int, source: NoteSource, wait: Int, from: Double = hzOf(note)) {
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
        free?.start(kind, key, note, velocity, source, wait, from, pan = if (kind == STRING) (key - 7.5) / 7.5 * STRING_SPREAD else 0.0, order = starts++)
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

    companion object {
        const val FREE = 0
        const val CHORD = 1
        const val PAD = 2
        const val STRING = 3

        /** After half a second without a tone nothing is left of the last one, and what glides has arrived. */
        private const val ASLEEP = SAMPLE_RATE / 2
        private const val MOST_KEYS = 16
        private const val LOWEST = LOWEST_ROOT // E2. The lowest string and the foot of a chord are from here to D#3
        private const val CHORD_LOW = 57 // A3
        private const val STRING_SPREAD = 0.35

        /** Frames between the notes of a chord, like fingers landing one after the other. */
        private const val ROLL = 432

        // How long letting go takes, in frames.
        const val QUICK = 288 // 6 ms
        private const val CHANGE = 5_760
        private const val DAMP = 9_600

        /** Soft sounds take longer to make way for the next chord. */
        private const val LONGEST_CHANGE = 16_800
    }
}

internal fun hzOf(note: Int) = 440 * 2.0.pow((note - 69) / 12.0)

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
    private val turns = DoubleArray(MOST_TONES) // where a tone is on its way to, while it slides
    private val still = DoubleArray(MOST_TONES) // how much louder a tone still has to become after he shaped it, as a logarithm
    private var changes = false
    private var tones = 0
    private var centre = 0
    private var wait = 0
    private var age = 0
    private var life = 0
    private var attack = 1
    private var gainLeft = 0f
    private var gainRight = 0f

    private var letGoFrames = 0
    private var letGoAt = 0
    private var letGoFrom = 1f

    /** How long a hand takes to let go of it. */
    var releaseFrames = 1
        private set

    private val synth = SynthNote()
    private var playsPatch = false

    private var strips: Strips? = null
    private var strip: Strip? = null
    private var place = 0.0
    private var pace = 1.0
    private var level = 0f

    private val middle = FloatArray(PIECE)
    private val side = FloatArray(PIECE)

    private var source: NoteSource? = null
    private var touch: Touch? = null
    private var accent = 0f
    private var fading = 1f
    private var growing = 1f

    /** How far it is from its pitch while it slides there, as a factor. */
    private var off = 1.0
    private var slides = 1.0

    /** He shapes the sound of a note that sounds already. */
    fun go(on: NoteSource) {
        val source = source ?: return
        if (on === source || on.plain !== source.plain) return
        when (on) {
            is Patch -> synth.go(on)
            is Timbre -> if (strip == null) retune(source as? Timbre ?: return, on)
            is Recorded -> if (strip == null) retune((source as? Recorded)?.spare ?: return, on.spare)
        }
        if (touch != null) touch = on.touch ?: touch
        this.source = on
    }

    /** The same tones, some stronger and some weaker. */
    private fun retune(from: Timbre, to: Timbre) {
        val old = from.keys[note]
        val new = to.keys[note]
        if (old.start.size != new.start.size || tones != new.start.size || off != 1.0) return
        for (k in 0 until tones) {
            if (old.start[k] == 0.0 || new.start[k] == 0.0) continue
            still[k] += ln(abs(new.start[k] / old.start[k]))
            changes = true
        }
    }

    fun start(kind: Int, key: Int, note: Int, velocity: Int, source: NoteSource, wait: Int, from: Double, pan: Double, order: Long) {
        this.kind = kind
        this.key = key
        this.note = note
        this.order = order
        this.wait = wait
        tones = 0
        playsPatch = false
        strips = null
        strip = null
        age = 0
        attack = 1
        life = Int.MAX_VALUE
        releaseFrames = source.releaseFrames
        this.source = source
        touch = source.touch
        accent = touch?.accent?.toFloat() ?: 0f
        fading = 1f
        growing = 1f
        // A synthesizer slides by itself.
        off = if (source.glide > 0 && source !is Patch) from / hzOf(note) else 1.0
        slides = if (off == 1.0) 1.0 else exp(-SLIDE_STEP / (source.glide / 3 * SAMPLE_RATE))
        when (source) {
            is Timbre -> start(source, velocity)
            is Patch -> {
                playsPatch = true
                synth.start(source, note, hzOf(note), from, velocity)
            }
            is Recorded -> {
                val there = source.pack.strips
                val found = there?.find(note, velocity.coerceIn(1, 127))
                if (found == null) start(source.spare, velocity) else {
                    strips = there
                    strip = found
                    place = 0.0
                    pace = 2.0.pow((note - found.root) / 12)
                    level = (source.level * (velocity.coerceIn(1, 127) / 100.0).pow(1.4)).toFloat()
                    life = (found.frames / pace).toInt()
                }
            }
        }
        val angle = (pan + 1) * PI / 4
        gainLeft = (cos(angle) * SQRT_2).toFloat()
        gainRight = (sin(angle) * SQRT_2).toFloat()
        released = false
        letGoFrom = 1f
        letGoAt = 0
        letGoFrames = 0
    }

    private fun start(timbre: Timbre, velocity: Int) {
        val from = timbre.keys[note]
        val force = velocity.coerceIn(1, 127) / 100.0
        val loud = force.pow(1.4)
        tones = from.turn.size
        centre = from.centre
        for (k in 0 until tones) {
            turn[k] = from.turn[k]
            fade[k] = from.fade[k]
            turns[k] = from.turns[k]
            still[k] = 0.0
            last[k] = 0.0
            before[k] = from.start[k] * loud * force.pow(from.hardness[k])
        }
        changes = false
        if (off != 1.0) slideTones(1.0, off)
        life = from.lifeFrames
        attack = timbre.attackFrames
    }

    /** As a hand would, which takes as long as the sound wants. */
    fun letGo() {
        letGo(releaseFrames)
        if (playsPatch) synth.letGo()
    }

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
        // A synthesizer sound lets go in its own way, unless it has to hurry.
        if (playsPatch && letGoFrames == releaseFrames && !leaving) return letGoFrom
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
        // A synthesizer and a recording have a left and a right, the calculated tones a middle and a side.
        val sides = playsPatch || strip != null
        if (playsPatch) synth.render(middle, side, count) else if (strip != null) playStrip(count)
        if (tones > 0) {
            var done = 0
            while (off != 1.0 && done < count) {
                val some = minOf(SLIDE_STEP, count - done)
                for (k in 0 until tones) ring(k, if (k < centre) middle else side, done, done + some)
                done += some
                slideTones(off, slideOn())
            }
            if (done < count) for (k in 0 until tones) ring(k, if (k < centre) middle else side, done, count)
            if (changes) changes = changed()
        }
        val touch = touch
        for (i in 0 until count) {
            var gain = loudness() * if (age < attack) age.toFloat() / attack else 1f
            if (touch != null) gain *= touched(touch)
            val m = middle[i] * gain
            val s = side[i] * gain
            left[skip + i] += (if (sides) m else m + s) * gainLeft
            right[skip + i] += (if (sides) s else m - s) * gainRight
            age++
            if (released) letGoAt++
        }
        if (age >= life || released && letGoAt >= letGoFrames || playsPatch && !synth.on || fading < 1e-4f) free()
    }

    /** One frame of how he shaped its start and its end. */
    private fun touched(touch: Touch): Float {
        var gain = fading * growing * (1 + accent)
        if (age < touch.attack) gain *= 1 - softEnd(age.toFloat() / touch.attack)
        accent *= touch.accentKeeps
        // It is there first, and then it goes.
        if (age >= touch.attack && age >= attack) fading *= touch.fadeKeeps
        if (growing < MOST_GROWN) growing *= touch.growKeeps
        return gain
    }

    private fun slideOn(): Double {
        off = off.pow(slides)
        if (abs(off - 1) < 1e-4) off = 1.0
        return off
    }

    /** From one pitch to the next with no jump: each tone stays where it is in its turn. */
    private fun slideTones(from: Double, to: Double) {
        for (k in 0 until tones) {
            val keeps = sqrt(-fade[k])
            // What would be too high stays where it can still be played.
            val was = minOf(turns[k] * from, 3.0)
            val will = minOf(turns[k] * to, 3.0)
            val sine = last[k]
            val cosine = (sine * cos(was) - before[k] * keeps) / sin(was)
            turn[k] = 2 * keeps * cos(will)
            before[k] = (sine * cos(will) - cosine * sin(will)) / keeps
        }
    }

    private fun free() {
        kind = PreviewSynth.FREE
        strips = null
        strip = null
        source = null
        touch = null
    }

    /** Reads the recording faster or slower, with a curve through four samples in place of steps. */
    private fun playStrip(count: Int) {
        val strips = strips ?: return
        val strip = strip ?: return
        var now = pace * off
        for (i in 0 until count) {
            if (off != 1.0 && i % SLIDE_STEP == 0) now = pace * slideOn()
            val at = place.toInt()
            val part = (place - at).toFloat()
            middle[i] = curve(strips.at(strip, at - 1, 0), strips.at(strip, at, 0), strips.at(strip, at + 1, 0), strips.at(strip, at + 2, 0), part) * level
            side[i] = if (strips.channels == 1) middle[i]
            else curve(strips.at(strip, at - 1, 1), strips.at(strip, at, 1), strips.at(strip, at + 1, 1), strips.at(strip, at + 2, 1), part) * level
            place += now
        }
    }

    private fun curve(a: Float, b: Float, c: Float, d: Float, x: Float): Float {
        val slope = (c - a) / 2
        val v = b - c
        val w = slope + v
        val bend = w + v + (d - b) / 2
        return ((bend * x - w - bend) * x + slope) * x + b
    }

    /** A fading sine wave from two multiplications a frame. One that he shapes gets louder or softer a little with each frame. */
    private fun ring(k: Int, into: FloatArray, from: Int, to: Int) {
        val more = if (changes && still[k] != 0.0) exp(still[k] / CHANGE) else 1.0
        val turn = turn[k] * more
        val fade = fade[k] * more * more
        var last = last[k]
        var before = before[k] / more
        for (i in from until to) {
            into[i] += last.toFloat()
            val next = turn * last + fade * before
            before = last
            last = next
        }
        this.last[k] = last
        this.before[k] = before * more
        if (more != 1.0) still[k] -= still[k] / CHANGE * (to - from)
    }

    /** False once all tones are as loud as they should be. */
    private fun changed(): Boolean {
        var on = false
        for (k in 0 until tones) if (abs(still[k]) < 1e-5) still[k] = 0.0 else on = true
        return on
    }

    private companion object {
        const val MOST_TONES = 24
        const val SLIDE_STEP = 32
        const val CHANGE = 960.0

        /** 12 dB. */
        const val MOST_GROWN = 4f
        const val SQRT_2 = 1.4142135623730951
    }
}

/** From 1 at the start to 0 at the end, without a corner at either, so that even 6 ms makes no click. */
internal fun softEnd(gone: Float): Float = 1 - gone * gone * (3 - 2 * gone)
