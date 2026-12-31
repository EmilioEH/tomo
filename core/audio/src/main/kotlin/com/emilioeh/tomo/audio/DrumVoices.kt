package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.groove.HisKit
import com.emilioeh.tomo.audio.recorded.Pack
import com.emilioeh.tomo.audio.recorded.Strip
import com.emilioeh.tomo.audio.recorded.Strips
import com.emilioeh.tomo.audio.sampler.HitSource
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.contracts.DrumVoice
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/** A drum kit from recordings, and how loud it is played. */
internal class Kit(val pack: Pack, val level: Double)

/**
 * Kick, snare, hat and clap, or whatever a [Kit] has in their places. Tomo's own are made once at the start, a few
 * versions of each, so a hit costs next to nothing. They also play while a kit is not in memory.
 */
internal class DrumVoices {
    private var kit: Kit? = null
    private var his: HisKit? = null
    private var touches: Array<DrumTouch?>? = null
    private val sounds = SOUNDS
    private val nextVersion = IntArray(sounds.size)
    private val hits = Array(16) { Hit() }

    fun hit(voice: DrumVoice, velocity: Int) {
        val drum = voice.ordinal
        val his = his
        val pad = his?.pads?.get(drum)
        val kit = if (pad != null) pad.kit.kit else kit
        val strips = kit?.pack?.strips
        val from = pad?.from?.ordinal ?: drum
        val closes = his?.closes(drum) ?: (drum == CLOSED && strips?.chokes == true)
        var free: Hit? = null
        for (hit in hits) {
            if (hit.drum == drum) hit.stop(QUICK)
            // Closing a hi-hat ends the open one.
            if (hit.isOpenHat && closes) hit.stop(CHOKE)
            if (hit.drum < 0) free = hit
        }
        free?.isOpenHat = pad?.isOpenHat ?: (drum == OPEN && strips?.chokes == true)
        val turn = nextVersion[drum]
        nextVersion[drum] = (turn + 1) % MOST_TURNS
        val gain = (velocity.coerceIn(1, 127) / 100.0).pow(1.5) * (pad?.level ?: 1f)
        if (pad?.sample != null) {
            free?.start(drum, pad.sample, gain.toFloat(), touches?.get(drum))
            return
        }
        val layers = strips?.pads?.getOrNull(from)
        if (layers == null || layers.isEmpty()) {
            free?.start(drum, sounds[from][turn % VERSIONS], gain.toFloat(), touches?.get(drum))
            return
        }
        var layer = 0
        while (layer < layers.size - 1 && layers[layer][0].hardest < velocity) layer++
        free?.start(drum, strips, layers[layer][turn % layers[layer].size], (gain * kit.level).toFloat(), touches?.get(drum))
    }

    /** What the next hits sound like. Null is Tomo's own. [touches] is how he shaped each drum, and [his] has all drums of his own kit, in place of those of [kit]. */
    fun use(kit: Kit?, touches: Array<DrumTouch?>? = null, his: HisKit? = null) {
        this.kit = kit
        this.touches = touches
        this.his = his
    }

    fun stop(frames: Int) {
        for (hit in hits) hit.stop(frames)
    }

    fun render(left: FloatArray, right: FloatArray, frames: Int) {
        for (hit in hits) if (hit.drum >= 0) hit.render(left, right, frames)
    }

    private class Hit {
        var drum = -1
            private set
        var isOpenHat = false
        private var sound = NOTHING
        private var strips: Strips? = null
        private var strip: Strip? = null
        private val his = HitSource()
        private var isHis = false
        private var gain = 0f
        private var at = 0
        private var stopFrames = 0 // 0 while nobody stopped it
        private var stopAt = 0

        private var touch: DrumTouch? = null
        private var place = 0.0
        private var shaped = 1f
        private val low = FloatArray(4)
        private val high = FloatArray(2)

        fun start(drum: Int, sound: FloatArray, gain: Float, touch: DrumTouch?) {
            this.touch = touch
            place = 0.0
            shaped = touch?.gain ?: 1f
            low.fill(0f)
            high.fill(0f)
            this.drum = drum
            this.sound = sound
            this.gain = gain
            isHis = false
            at = 0
            stopFrames = 0
            stopAt = 0
        }

        fun start(drum: Int, strips: Strips, strip: Strip, gain: Float, touch: DrumTouch?) {
            start(drum, NOTHING, gain, touch)
            this.strips = strips
            this.strip = strip
        }

        /** A sound of his, from start to end, however it is played on its own pad. */
        fun start(drum: Int, sample: SampleEdits, gain: Float, touch: DrumTouch?) {
            start(drum, NOTHING, gain, touch)
            his.use(sample)
            isHis = true
        }

        fun stop(frames: Int) {
            if (stopFrames == 0) stopFrames = frames
        }

        fun render(left: FloatArray, right: FloatArray, frames: Int) {
            val strips = strips
            val strip = strip
            val size = if (isHis) his.frames else strip?.frames ?: sound.size
            val touch = touch
            if (touch != null) return render(touch, size, left, right, frames)
            for (i in 0 until frames) {
                if (at >= size || stopFrames > 0 && stopAt >= stopFrames) {
                    drum = -1
                    this.strips = null
                    this.strip = null
                    his.forget()
                    return
                }
                val loud = gain * if (stopFrames == 0) 1f else softEnd(stopAt++.toFloat() / stopFrames)
                if (isHis) {
                    left[i] += his.at(at, 0) * loud
                    right[i] += his.at(at, 1) * loud
                } else if (strips != null && strip != null) {
                    left[i] += strips.at(strip, at, 0) * loud
                    right[i] += strips.at(strip, at, 1) * loud
                } else {
                    val sample = sound[at] * loud
                    left[i] += sample
                    right[i] += sample
                }
                at++
            }
        }

        /** The same for a drum that he shaped: faster or slower, darker or brighter, shorter or longer. */
        private fun render(touch: DrumTouch, size: Int, left: FloatArray, right: FloatArray, frames: Int) {
            val stereo = isHis || (strips?.channels ?: 1) > 1
            for (i in 0 until frames) {
                val at = place.toInt()
                if (at >= size || stopFrames > 0 && stopAt >= stopFrames || shaped < 1e-4f) {
                    drum = -1
                    strips = null
                    strip = null
                    his.forget()
                    return
                }
                val grown = if (shaped < MOST_GROWN) touch.growKeeps else 1f
                // It ends where the recording does, so what is held up goes away softly there.
                val loud = gain * shaped * minOf(1f, (size - at) / 960f) * if (stopFrames == 0) 1f else softEnd(stopAt++.toFloat() / stopFrames)
                val part = (place - at).toFloat()
                val l = tone(touch, 0, between(at, part, 0)) * loud
                left[i] += l
                right[i] += if (stereo) tone(touch, 1, between(at, part, 1)) * loud else l
                shaped *= touch.fadeKeeps * grown
                place += touch.pace
            }
        }

        private fun between(at: Int, part: Float, side: Int): Float =
            if (part == 0f) read(at, side) else curve(read(at - 1, side), read(at, side), read(at + 1, side), read(at + 2, side), part)

        private fun read(at: Int, side: Int): Float {
            val strips = strips
            val strip = strip
            return if (isHis) his.at(at, side) else if (strips != null && strip != null) strips.at(strip, at, side) else if (at in sound.indices) sound[at] else 0f
        }

        private fun tone(touch: DrumTouch, side: Int, x: Float): Float {
            var y = x
            if (touch.dark < 1f) {
                low[side] += (x - low[side]) * touch.dark
                low[side + 2] += (low[side] - low[side + 2]) * touch.dark
                y = low[side + 2]
            }
            if (touch.bright > 0f) {
                high[side] += (x - high[side]) * SPARKLE
                y += (x - high[side]) * touch.bright
            }
            return y
        }
    }

    private companion object {
        /** 10 dB, for what he makes longer. */
        const val MOST_GROWN = 3.2f
        val SPARKLE = (1 - exp(-2 * PI * 1_800 / SAMPLE_RATE)).toFloat()
        const val VERSIONS = 4
        const val QUICK = 288
        const val CHOKE = 1_440 // 30 ms
        const val MOST_TURNS = 24 // so that 2, 3 and 4 versions all come round evenly
        val CLOSED = DrumVoice.CLOSED_HAT.ordinal
        val OPEN = DrumVoice.CLAP.ordinal
        val NOTHING = FloatArray(0)

        /** The same ones for everybody. */
        val SOUNDS by lazy { Array(DrumVoice.entries.size) { voice -> Array(VERSIONS) { make(DrumVoice.entries[voice], Random(voice * 100 + it)) } } }
        val METAL = doubleArrayOf(1_047.0, 1_481.0, 2_207.0, 2_713.0, 3_329.0, 4_211.0)

        fun make(voice: DrumVoice, random: Random): FloatArray = when (voice) {
            DrumVoice.KICK -> kick()
            DrumVoice.SNARE -> snare(random)
            DrumVoice.CLOSED_HAT -> hat(random)
            DrumVoice.CLAP -> clap(random)
        }

        /** A falling tone with a soft knock on top. A phone cannot make 50 Hz, so the way down is what it plays. */
        fun kick(): FloatArray {
            var turns = 0.0
            return drum(0.40) { t ->
                turns += (52 + 150 * exp(-t / 0.030) + 700 * exp(-t / 0.005)) / SAMPLE_RATE
                0.50 * tanh(2.4 * sin(2 * PI * turns) * exp(-t / 0.115))
            }
        }

        /** A small wooden drum with loose wires under it. */
        fun snare(random: Random): FloatArray {
            val low = Filter.keepLow(5_200.0)
            val high = Filter.keepHigh(1_100.0)
            return drum(0.30) { t ->
                val wires = high.next(low.next(random.nextDouble(-1.0, 1.0)))
                val skin = sin(2 * PI * (205 * t + 1.1 * (1 - exp(-t / 0.012)))) * exp(-t / 0.060) + 0.45 * sin(2 * PI * 342 * t) * exp(-t / 0.040)
                0.36 * skin + 0.56 * wires * (0.35 * exp(-t / 0.018) + 0.65 * exp(-t / 0.075))
            }
        }

        /** Six odd tones and some hiss, which is what makes metal sound like metal. */
        fun hat(random: Random): FloatArray {
            val low = Filter.keepLow(10_500.0)
            val high = Filter.keepHigh(6_200.0)
            val again = Filter.keepHigh(5_200.0)
            val phases = DoubleArray(METAL.size) { random.nextDouble() }
            return drum(0.16) { t ->
                var metal = 0.0
                for (k in METAL.indices) metal += if ((phases[k] + METAL[k] * t) % 1.0 < 0.5) 1.0 else -1.0
                0.62 * again.next(high.next(low.next(0.22 * metal + 0.55 * random.nextDouble(-1.0, 1.0)))) * exp(-t / 0.030)
            }
        }

        /** Three hands a moment apart, then the room. */
        fun clap(random: Random): FloatArray {
            val low = Filter.keepLow(2_400.0)
            val high = Filter.keepHigh(950.0)
            return drum(0.32) { t ->
                val hiss = high.next(low.next(random.nextDouble(-1.0, 1.0)))
                val hands = when {
                    t < 0.011 -> exp(-t / 0.0045)
                    t < 0.023 -> exp(-(t - 0.011) / 0.0045)
                    else -> 0.8 * exp(-(t - 0.023) / 0.012) + 0.3 * exp(-(t - 0.023) / 0.060)
                }
                1.25 * hiss * hands
            }
        }

        inline fun drum(seconds: Double, wave: (Double) -> Double): FloatArray {
            val frames = (seconds * SAMPLE_RATE).toInt()
            val fadeOut = SAMPLE_RATE / 100
            return FloatArray(frames) { i -> (wave(i.toDouble() / SAMPLE_RATE) * minOf(1.0, (frames - i).toDouble() / fadeOut)).toFloat() }
        }
    }

    /** Two poles, no resonance. */
    private class Filter(hz: Double, private val high: Boolean) {
        private val w = 2 * PI * hz / SAMPLE_RATE
        private val alpha = sin(w) / sqrt(2.0)
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun next(x: Double): Double {
            val edge = if (high) 1 + cos(w) else 1 - cos(w)
            val y = (edge / 2 * (x + x2) + (if (high) -edge else edge) * x1 + 2 * cos(w) * y1 - (1 - alpha) * y2) / (1 + alpha)
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }

        companion object {
            fun keepLow(hz: Double) = Filter(hz, high = false)
            fun keepHigh(hz: Double) = Filter(hz, high = true)
        }
    }
}
