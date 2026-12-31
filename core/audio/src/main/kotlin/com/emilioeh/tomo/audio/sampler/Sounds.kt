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
    /** Moves every key by this many cents, so that the C key really plays a C. Its pad stays as it was. */
    val tuneCents: Int = 0,
) {
    init {
        require(start in 0..<end && end <= sound.frames) { "it has to start before it ends" }
    }

    val seconds: Float get() = (end - start) / SAMPLE_RATE.toFloat()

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
        for (voice in voices) if (voice.sample != null && voice.slot == slot) voice.end()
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
        var free: Voice? = null
        for (voice in voices) if (voice.sample == null) free = voice
        if (free == null) for (voice in voices) if (voice.ending) free = voice
        free?.start(sample, slot, note, velocity.coerceIn(1, 127), starts++, once)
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
        private var once = false

        fun start(sample: SampleEdits, slot: Int, note: Int, velocity: Int, order: Long, once: Boolean) {
            this.once = once
            this.sample = sample
            this.slot = slot
            this.note = note
            this.order = order
            ending = false
            leaving = 1f
            position = 0.0
            step = if (note == ITS_PAD) 1.0 else 2.0.pow((note - HOME_NOTE) / 12.0 + sample.tuneCents / 1_200.0)
            val v = velocity / 100f
            loud = sample.gain * v * LEVEL
        }

        fun end() {
            ending = true
        }

        fun render(left: FloatArray, right: FloatArray, frames: Int) {
            val sample = sample ?: return
            val length = sample.end - sample.start
            val pcm = sample.sound.pcm
            val wide = sample.sound.channels
            val edge = minOf(EDGE, length / 2)
            for (i in 0 until frames) {
                if (position >= length) {
                    if (sample.mode == SampleMode.LOOP && !once) position -= length else return stop()
                }
                if (ending) {
                    leaving -= 1f / LEAVE
                    if (leaving <= 0) return stop()
                }
                val whole = position.toInt()
                val t = (position - whole).toFloat()
                // Both ends are softened a little, so a cut in the middle of a sound does not click.
                val near = minOf(position + 1, length - position)
                val now = loud * leaving * if (near < edge) (near / edge).toFloat() else 1f
                left[i] += now * at(pcm, wide, sample, length, whole, t, 0)
                right[i] += now * at(pcm, wide, sample, length, whole, t, wide - 1)
                position += step
            }
        }

        private fun stop() {
            sample = null
        }

        private fun at(pcm: ShortBuffer, wide: Int, sample: SampleEdits, length: Int, frame: Int, t: Float, side: Int): Float {
            fun one(f: Int): Float {
                val inside = f.coerceIn(0, length - 1)
                return pcm.get((if (sample.reversed) sample.end - 1 - inside else sample.start + inside) * wide + side) / 32_768f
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
