package com.emilioeh.tomo.audio.sampler

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.SAMPLE_RATE
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SampleMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.math.pow

/** Notes in saved jams name a sound by its number, so more of them only ever come at the end. */
const val SLOTS = 16

/** One more for a piece he only wants to hear. It is never saved and no pad has it. */
const val TRY_SLOT = SLOTS
const val LONGEST_SOUND_SECONDS = 30

/** The key in the middle. Without tuning, a sound plays there as it was recorded. */
const val HOME_NOTE = 60

/** Not a key but a sound's own pad: it plays as it was recorded, whatever its tuning. */
const val ITS_PAD = -1

/** Recorded sound at 48 kHz, off the Java heap. Nothing ever changes it, so edits are only about how it is played. */
class Sound internal constructor(internal val pcm: ShortBuffer, override val channels: Int, override val frames: Int) : PcmSource {
    /** The loudest sample, 0 to 1. */
    val peak: Float by lazy { (0 until frames * channels).maxOfOrNull { abs(pcm.get(it).toInt()) }?.div(32_768f) ?: 0f }

    override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
        val count = minOf(frameCount, frames - startFrame, dest.remaining() / channels)
        if (startFrame < 0 || count <= 0) return 0
        val from = pcm.duplicate()
        from.position(startFrame * channels).limit((startFrame + count) * channels)
        dest.put(from)
        return count
    }

    /** The same recording, though it may lie in another place in memory. */
    fun isLike(other: Sound): Boolean = this === other || frames == other.frames && channels == other.channels && pcm.duplicate().rewind() == other.pcm.duplicate().rewind()

    /** [parts] values from 0 to 1, for a picture of it. */
    fun wave(parts: Int, first: Int = 0, end: Int = frames): FloatArray = FloatArray(parts) { part ->
        var most = 0
        val from = first + (part.toLong() * (end - first) / parts).toInt()
        val until = first + ((part + 1L) * (end - first) / parts).toInt()
        for (i in from * channels until until * channels) most = maxOf(most, abs(pcm.get(i).toInt()))
        most / 32_768f
    }

    companion object {
        /** Copies what [source] has, at most 30 seconds. Null when there is no memory for it. */
        fun of(source: PcmSource): Sound? {
            if (source is Sound) return source
            val frames = source.frames.coerceIn(0, LONGEST_SOUND_SECONDS * SAMPLE_RATE)
            val pcm = blank(frames * source.channels) ?: return null
            var at = 0
            while (at < frames) {
                val part = pcm.duplicate()
                part.position(at * source.channels)
                val got = source.read(at, part, frames - at)
                if (got <= 0) break
                at += got
            }
            return Sound(pcm, source.channels, frames)
        }

        internal fun blank(samples: Int): ShortBuffer? = try {
            ByteBuffer.allocateDirect(samples * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        } catch (_: OutOfMemoryError) {
            null
        }
    }
}

/** A sound and how to play it. [end] is the first frame that is left out. */
data class SampleEdits(
    val sound: Sound,
    val start: Int = 0,
    val end: Int = sound.frames,
    val mode: SampleMode = SampleMode.ONE_SHOT,
    val reversed: Boolean = false,
    val normalized: Boolean = false,
    /** Moves every key by this many cents more than [pitchCents], so that the C key really plays a C. Its pad does not have it. */
    val tuneCents: Int = 0,
    /** How much higher it is than it was recorded, on its pad and on the keys. Like a tape, higher is also shorter. */
    val pitchCents: Int = 0,
    /** Only higher or lower, and as long as before. That needs [inLength]; until it is there, it is like a tape. */
    val keepsLength: Boolean = false,
    val inLength: InLength? = null,
) {
    init {
        require(start in 0..<end && end <= sound.frames) { "it has to start before it ends" }
    }

    val seconds: Float get() = (end - start) / SAMPLE_RATE.toFloat()

    /** How fast its pad goes through the recording: 2 is an octave higher and half as long. */
    val pace: Double get() = if (keepsLength) 1.0 else 2.0.pow(pitchCents / 1_200.0)

    /** How long he hears it. */
    val heardSeconds: Float get() = (seconds / pace).toFloat()

    /** What to play instead of the recording, when it fits these edits. */
    internal val ready: Sound? = inLength?.takeIf { keepsLength && it.of === sound && it.start == start && it.end == end && it.pitchCents == pitchCents }?.sound

    /** It should keep its length, and what that takes is not made yet. */
    val waitsForLength: Boolean get() = keepsLength && pitchCents != 0 && ready == null

    /** The same piece of the same recording, played the same way, but for how high it is. */
    internal fun isAs(other: SampleEdits) = sound === other.sound && start == other.start && end == other.end && mode == other.mode && reversed == other.reversed && normalized == other.normalized

    /** Both from 0 to 1. Keeps at least a tenth of a second, or all of a shorter sound. */
    fun trimmed(from: Float, to: Float): SampleEdits {
        val least = minOf(SAMPLE_RATE / 10, sound.frames)
        val a = (from.coerceIn(0f, 1f) * sound.frames).toInt().coerceAtMost(sound.frames - least)
        val b = (to.coerceIn(0f, 1f) * sound.frames).toInt().coerceIn(a + least, sound.frames)
        return copy(start = a, end = b)
    }

    internal val gain: Float = if (normalized && sound.peak > 0) minOf(LOUD / sound.peak, 30f) else 1f

    private companion object {
        const val LOUD = .8f
    }
}

data class SampleOn(val slot: Int, val note: Int = ITS_PAD, val velocity: Int = 100) : EngineCommand
data class SampleOff(val slot: Int, val note: Int = ITS_PAD) : EngineCommand

/** Null empties the slot. What still sounds of the old one fades out. */
data class SetSample(val slot: Int, val sample: SampleEdits?) : EngineCommand
data object SilenceSamples : EngineCommand

/** Up to six of his sounds at once, each at its own pitch. Audio thread only. */
internal class SamplePlayer {
    private val slots = arrayOfNulls<SampleEdits>(SLOTS + 1)
    private val voices = Array(VOICES + 6) { Voice() }
    private var starts = 0L

    /** One bit for each slot that is sounding. */
    val sounding: Int
        get() {
            var bits = 0
            for (voice in voices) if (voice.sample != null && !voice.ending) bits = bits or (1 shl voice.slot)
            return bits
        }

    fun set(slot: Int, sample: SampleEdits?) {
        if (slot !in slots.indices) return
        slots[slot] = sample
        // Only higher or lower: he hears that in what sounds already.
        for (voice in voices) {
            val old = voice.sample
            if (old == null || voice.slot != slot || voice.ending) continue
            if (sample == null || !sample.isAs(old)) voice.end()
            else if (sample.ready === old.ready) voice.follow(sample)
            else {
                val free = freeVoice()
                if (free != null && free !== voice) free.takeOver(voice, sample)
                voice.end()
            }
        }
    }

    /** What is in the slots now. Any thread. */
    fun sounds(): List<SampleEdits?> = slots.asList().subList(0, SLOTS).toList()

    /** [once] plays it from start to end whatever its own way is, for a note in a pattern that nobody lets go of. */
    fun on(slot: Int, note: Int, velocity: Int, once: Boolean = false) {
        val sample = slots.getOrNull(slot) ?: return
        if (velocity <= 0) return off(slot, note)
        var same: Voice? = null
        var count = 0
        var oldest: Voice? = null
        for (voice in voices) {
            if (voice.sample == null || voice.ending) continue
            count++
            if (voice.slot == slot && voice.note == note) same = voice
            if (oldest == null || voice.order < oldest.order) oldest = voice
        }
        if (same != null) {
            same.end()
            if (!once && sample.mode == SampleMode.LOOP && isPad(note)) return // the second tap stops it
        } else if (count >= VOICES) {
            oldest?.end()
        }
        freeVoice()?.start(sample, slot, note, velocity.coerceIn(1, 127), starts++, once)
    }

    private fun freeVoice(): Voice? {
        for (voice in voices) if (voice.sample == null) return voice
        for (voice in voices) if (voice.ending) return voice
        return null
    }

    /** How his sound in [slot] is played. */
    fun modeOf(slot: Int): SampleMode? = slots.getOrNull(slot)?.mode

    fun off(slot: Int, note: Int) {
        for (voice in voices) {
            val sample = voice.sample ?: continue
            if (voice.slot != slot || voice.note != note) continue
            // Played as a tune, a repeating sound ends with its key; on its pad it goes on.
            if (sample.mode == SampleMode.GATE || (sample.mode == SampleMode.LOOP && !isPad(note))) voice.end()
        }
    }

    // Pads used to send the middle key.
    private fun isPad(note: Int) = note == ITS_PAD || note == HOME_NOTE

    fun silence() {
        for (voice in voices) if (voice.sample != null) voice.end()
    }

    /** Adds what sounds to both. */
    fun render(left: FloatArray, right: FloatArray, frames: Int) {
        for (voice in voices) if (voice.sample != null) voice.render(left, right, frames)
    }

    private class Voice {
        var sample: SampleEdits? = null
        var slot = 0
        var note = 0
        var order = 0L
        var ending = false
            private set
        private var position = 0.0
        private var step = 1.0
        private var loud = 0f
        private var leaving = 1f
        private var arriving = 1f
        private var once = false

        // What it reads: the recording, or that in its length.
        private var from: Sound? = null
        private var first = 0

        fun start(sample: SampleEdits, slot: Int, note: Int, velocity: Int, order: Long, once: Boolean) {
            this.once = once
            this.sample = sample
            this.slot = slot
            this.note = note
            this.order = order
            ending = false
            leaving = 1f
            arriving = 1f
            position = 0.0
            follow(sample)
            val v = velocity / 100f
            loud = sample.gain * v * LEVEL
        }

        /** The same sound at another height, from where it is. */
        fun follow(sample: SampleEdits) {
            this.sample = sample
            val ready = sample.ready
            from = ready ?: sample.sound
            first = if (ready != null) 0 else sample.start
            val cents = (if (ready != null) 0 else sample.pitchCents) + if (note == ITS_PAD) 0 else (note - HOME_NOTE) * 100 + sample.tuneCents
            step = if (cents == 0) 1.0 else 2.0.pow(cents / 1_200.0)
        }

        /** Goes on where [other] is, which ends, but reads something else. */
        fun takeOver(other: Voice, sample: SampleEdits) {
            once = other.once
            slot = other.slot
            note = other.note
            order = other.order
            ending = false
            leaving = 1f
            arriving = 0f
            position = other.position
            loud = other.loud
            follow(sample)
        }

        fun end() {
            ending = true
        }

        fun render(left: FloatArray, right: FloatArray, frames: Int) {
            val sample = sample ?: return
            val length = sample.end - sample.start
            val source = from ?: return
            val pcm = source.pcm
            val wide = source.channels
            val edge = minOf(EDGE, length / 2)
            for (i in 0 until frames) {
                if (position >= length) {
                    if (sample.mode == SampleMode.LOOP && !once) position -= length else return stop()
                }
                if (ending) {
                    leaving -= 1f / LEAVE
                    if (leaving <= 0) return stop()
                }
                if (arriving < 1) arriving = minOf(1f, arriving + 1f / LEAVE)
                val whole = position.toInt()
                val t = (position - whole).toFloat()
                // Both ends are softened a little, so a cut in the middle of a sound does not click.
                val near = minOf(position + 1, length - position)
                val now = loud * leaving * arriving * if (near < edge) (near / edge).toFloat() else 1f
                left[i] += now * at(pcm, wide, sample.reversed, length, whole, t, 0)
                right[i] += now * at(pcm, wide, sample.reversed, length, whole, t, wide - 1)
                position += step
            }
        }

        private fun stop() {
            sample = null
            from = null
        }

        private fun at(pcm: ShortBuffer, wide: Int, reversed: Boolean, length: Int, frame: Int, t: Float, side: Int): Float {
            fun one(f: Int): Float {
                val inside = f.coerceIn(0, length - 1)
                return pcm.get((first + if (reversed) length - 1 - inside else inside) * wide + side) / 32_768f
            }
            return if (t == 0f) one(frame) else com.emilioeh.tomo.audio.curve(one(frame - 1), one(frame), one(frame + 1), one(frame + 2), t)
        }
    }

    private companion object {
        const val VOICES = 6
        const val EDGE = 144 // 3 ms
        const val LEAVE = 480
        const val LEVEL = .8f
    }
}

/** One of his sounds, to be read frame by frame as it is heard: its piece, its height, its direction. Audio thread, and no memory taken. */
internal class HitSource {
    private var sound: Sound? = null
    private var first = 0
    private var length = 0
    private var reversed = false
    private var gain = 1f
    private var step = 1.0
    private var edge = 1

    /** How long it is heard. */
    var frames = 0
        private set

    fun use(edits: SampleEdits) {
        val ready = edits.ready
        sound = ready ?: edits.sound
        first = if (ready != null) 0 else edits.start
        length = edits.end - edits.start
        reversed = edits.reversed
        gain = edits.gain * LEVEL
        step = if (ready != null || edits.pitchCents == 0) 1.0 else 2.0.pow(edits.pitchCents / 1_200.0)
        frames = (length / step).toInt()
        edge = minOf(EDGE, frames / 2).coerceAtLeast(1)
    }

    fun forget() {
        sound = null
    }

    fun at(frame: Int, side: Int): Float {
        val sound = sound ?: return 0f
        if (frame < 0 || frame >= frames) return 0f
        val position = frame * step
        val whole = position.toInt()
        val t = (position - whole).toFloat()
        val value = if (t == 0f) one(sound, whole, side) else com.emilioeh.tomo.audio.curve(one(sound, whole - 1, side), one(sound, whole, side), one(sound, whole + 1, side), one(sound, whole + 2, side), t)
        // A cut in the middle of a sound does not click. Its start is only softened by a hair, because it is a drum.
        return value * gain * minOf(1f, (frame + 1f) / QUICK_EDGE, (frames - frame).toFloat() / edge)
    }

    private fun one(sound: Sound, frame: Int, side: Int): Float {
        val inside = frame.coerceIn(0, length - 1)
        return sound.pcm.get((first + if (reversed) length - 1 - inside else inside) * sound.channels + if (sound.channels == 1) 0 else side) / 32_768f
    }

    private companion object {
        const val EDGE = 144
        const val QUICK_EDGE = 24
        const val LEVEL = .8f
    }
}
