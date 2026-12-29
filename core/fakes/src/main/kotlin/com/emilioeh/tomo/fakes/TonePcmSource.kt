package com.emilioeh.tomo.fakes

import com.emilioeh.tomo.contracts.PcmSource
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** A steady tone at half of full scale, the same in every channel. Worked out as it is read, so any length is cheap. */
class TonePcmSource(private val hz: Double, override val channels: Int, override val frames: Int) : PcmSource {
    override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
        val count = framesToGive(startFrame, dest, frameCount)
        for (frame in startFrame until startFrame + count) {
            val sample = (sin(2 * PI * hz * frame / SAMPLE_RATE) * HALF_SCALE).roundToInt().toShort()
            repeat(channels) { dest.put(sample) }
        }
        return count
    }

    private companion object {
        const val SAMPLE_RATE = 48_000
        const val HALF_SCALE = 16_384
    }
}

/** How many whole frames a read may give: no further than the end, and no more than fit. */
internal fun PcmSource.framesToGive(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
    require(startFrame >= 0) { "startFrame is $startFrame" }
    return minOf(frameCount, frames - startFrame, dest.remaining() / channels).coerceAtLeast(0)
}
