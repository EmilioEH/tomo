package com.emilioeh.tomo.audio.sampler

import com.emilioeh.tomo.audio.SAMPLE_RATE
import com.emilioeh.tomo.audio.curve
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.math.round

/**
 * Takes sound in for a new pad: from the mic, another app or a file. At most 30 seconds, at 48 kHz.
 * Make it anywhere, then one thread writes. [waiting], [seconds] and [recent] may be read by any other.
 */
class SoundRecorder(
    private val channels: Int,
    private val mostFrames: Int = LONGEST_SOUND_SECONDS * SAMPLE_RATE,
    /** Leaves out everything until something begins. Null takes it all. */
    private val first: FirstSound? = null,
) {
    private val pcm = Sound.blank(mostFrames * channels)

    /** False when the phone has no memory left for it. */
    val hasRoom: Boolean get() = pcm != null

    /** What was kept, with the last moment before something begins. */
    @Volatile private var kept = 0

    /** Nothing has begun yet, so what comes in is not kept. */
    @Volatile var waiting = first != null
        private set
    val frames: Int get() = if (waiting) 0 else kept
    @Volatile private var goNow = false
    private var looked = 0

    /** He does not want to wait, because what he records is very soft. */
    fun startNow() {
        goNow = true
    }

    val full: Boolean get() = frames >= mostFrames
    val seconds: Float get() = frames / SAMPLE_RATE.toFloat()

    /** How long nothing but silence has come in, in seconds. Real rooms are never this silent. */
    @Volatile var silentSeconds = 0f
        private set
    private var silentFrames = 0L
    private val waves = FloatArray(RECENT)
    private var wavePart = -1L

    /** How many frames went by without being kept. */
    private var drawn = 0L

    /** The last seconds as a little picture, oldest first. */
    fun recent(): FloatArray = synchronized(waves) { FloatArray(RECENT) { waves[((wavePart + 1 + it).mod(RECENT.toLong())).toInt()] } }

    private var rate = 0
    private var position = 0.0
    private val last = FloatArray(3 * 2)

    /** [samples] has [frames] frames of [wide] channels each. False once it is full. */
    fun write(samples: ShortArray, frames: Int, wide: Int, sampleRate: Int): Boolean {
        val pcm = pcm ?: return false
        if (rate != sampleRate) {
            rate = sampleRate
            position = 0.0
        }
        var most = 0
        for (i in 0 until frames * wide) most = maxOf(most, abs(samples[i].toInt()))
        silentFrames = if (most <= 1) silentFrames + frames else 0
        silentSeconds = silentFrames / sampleRate.toFloat()

        fun side(frame: Int, side: Int): Float = when {
            channels == 1 && wide > 1 -> (samples[frame * wide].toInt() + samples[frame * wide + 1]) / 2f
            else -> samples[frame * wide + minOf(side, wide - 1)].toFloat()
        }

        var at = kept
        if (sampleRate == SAMPLE_RATE) {
            for (i in 0 until minOf(frames, mostFrames - at)) {
                for (c in 0 until channels) pcm.put(at * channels + c, side(i, c).toInt().toShort())
                at++
            }
        } else {
            // Two frames late, because the curve needs to see ahead.
            val step = sampleRate.toDouble() / SAMPLE_RATE
            fun back(i: Int, c: Int) = if (i < 0) last[(i + 3) * 2 + c] else side(i, c)
            while (position < frames && at < mostFrames) {
                val whole = position.toInt()
                val t = (position - whole).toFloat()
                for (c in 0 until channels) {
                    val y = curve(back(whole - 3, c), back(whole - 2, c), back(whole - 1, c), back(whole, c), t)
                    pcm.put(at * channels + c, round(y).toInt().coerceIn(-32_768, 32_767).toShort())
                }
                at++
                position += step
            }
            position -= frames
            for (i in 0 until 3) for (c in 0 until channels) if (frames >= 3) last[i * 2 + c] = side(frames - 3 + i, c)
        }
        draw(kept, at)
        kept = if (waiting) await(pcm, at) else at
        return kept < mostFrames
    }

    /** Looks at what is new, up to [until]. While nothing begins it keeps only the last moment, so that no attack is cut off. */
    private fun await(pcm: ShortBuffer, until: Int): Int {
        val first = first ?: return until
        var began = goNow
        while (!began && looked + LOOK <= until) {
            var most = 0
            for (i in looked * channels until (looked + LOOK) * channels) most = maxOf(most, abs(pcm.get(i).toInt()))
            began = first.hears(most / 32_768f)
            if (!began) looked += LOOK
        }
        val keep = if (began && goNow) until else maxOf(0, looked - BEFORE)
        if (keep >= BEFORE || began) {
            for (i in 0 until (until - keep) * channels) pcm.put(i, pcm.get(keep * channels + i))
            looked -= keep
            drawn += keep
            waiting = !began
            return until - keep
        }
        return until
    }

    private fun draw(from: Int, until: Int) {
        val pcm = pcm ?: return
        synchronized(waves) {
            for (i in from until until) {
                val part = (drawn + i) / (SAMPLE_RATE / 12L)
                if (part != wavePart) {
                    wavePart = part
                    waves[(part % RECENT).toInt()] = 0f
                }
                val loud = abs(pcm.get(i * channels).toInt()) / 32_768f
                val at = (part % RECENT).toInt()
                if (loud > waves[at]) waves[at] = loud
            }
        }
    }

    /** What came in so far, without the memory it did not need. Null when that was nothing. */
    fun finish(): Sound? {
        val pcm = pcm ?: return null
        val frames = frames
        if (frames == 0) return null
        return Sound.of(Sound(pcm, channels, frames).let { whole -> object : com.emilioeh.tomo.contracts.PcmSource by whole {} })
    }

    companion object {
        const val RECENT = 17

        /** 5 ms. */
        private const val LOOK = SAMPLE_RATE / 200

        /** What is kept from before it began: 40 ms. */
        private const val BEFORE = SAMPLE_RATE / 25
    }
}
