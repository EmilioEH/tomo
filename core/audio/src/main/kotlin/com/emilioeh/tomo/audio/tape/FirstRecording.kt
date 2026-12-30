package com.emilioeh.tomo.audio.tape

import com.emilioeh.tomo.audio.SAMPLE_RATE
import com.emilioeh.tomo.audio.groove.TakeLength
import com.emilioeh.tomo.audio.sampler.FirstSound
import kotlin.math.abs
import kotlin.math.round

/**
 * The first loop of an empty jam. It waits for the first sound and stops when he says so, and only then it is known how
 * long a bar is. Audio thread only, except for what is marked.
 */
internal class FirstRecording {
    /** The track it is for, or -1. Any thread. */
    @Volatile var track = -1
        private set

    /** Something began, so it is on tape from there. Any thread. */
    @Volatile var began = false
        private set

    /** He stopped, and its last moments are on their way to tape. Then this is the finished loop. */
    var take: Take? = null
        private set
    val active get() = track >= 0
    val waiting get() = active && take == null
    val seconds: Float get() = if (began) onTape / SAMPLE_RATE.toFloat() else 0f
    val full get() = began && take == null && onTape >= FRAMES - SAMPLE_RATE

    var hasPhone = false
    var hasFm1 = false

    private var reel: Reel? = null
    private val first = FirstSound.played()
    private val length = TakeLength()
    @Volatile private var onTape = 0
    private var timesPlayed = 1

    // The last moment before the first sound goes around in here.
    private val ring = FloatArray((BEFORE + HOP) * 2)
    private var ringAt = 0
    private val before = FloatArray(BEFORE * 2)

    private var hopLoud = 0f
    private var hopFrames = 0
    private val louds = FloatArray(FRAMES / HOP + 1)
    private var hops = 0
    private var usual = 0f
    private var lastStart = 0

    fun arm(track: Int) {
        this.track = track
        began = false
        take = null
        reel = null
        hasPhone = false
        hasFm1 = false
        first.restart()
        length.clear()
        onTape = 0
        ring.fill(0f)
        ringAt = 0
        hopLoud = 0f
        hopFrames = 0
        hops = 0
        usual = 0f
        lastStart = 0
    }

    val needsTape get() = waiting && reel == null
    fun use(reel: Reel) { this.reel = reel }

    /** Forgets it. */
    fun cancel() {
        reel?.users?.decrementAndGet()
        clear()
    }

    /** The finished loop is not wanted any more, so what is still to come is not either. Its tape belongs to the track. */
    fun forget() = clear()

    private fun clear() {
        track = -1
        reel = null
        take = null
        began = false
    }

    /** The next [frames] of what can be recorded, from [at] on. True when a stopped loop is all on tape now. */
    fun put(left: FloatArray, right: FloatArray, at: Int, frames: Int): Boolean {
        val reel = reel ?: return false
        for (i in at until at + frames) if (put(reel, left[i], right[i])) return true
        return false
    }

    private fun put(reel: Reel, left: Float, right: Float): Boolean {
        val take = take
        if (began) {
            if (onTape < (take?.let { it.frames / timesPlayed } ?: FRAMES)) write(reel, onTape++, left, right)
            if (take != null && onTape >= take.frames / timesPlayed) {
                finish(take)
                return true
            }
        } else {
            ring[ringAt * 2] = left
            ring[ringAt * 2 + 1] = right
            ringAt = if (ringAt + 1 == BEFORE + HOP) 0 else ringAt + 1
        }
        hopLoud = maxOf(hopLoud, abs(left), abs(right))
        if (++hopFrames < HOP) return false
        if (began) {
            listen(hopLoud)
        } else if (first.hears(hopLoud)) {
            begin(reel)
            listen(hopLoud)
        }
        hopLoud = 0f
        hopFrames = 0
        return false
    }

    /** It began somewhere in the part that just went by. */
    private fun begin(reel: Reel) {
        for (i in 0 until BEFORE + HOP) {
            val from = (ringAt + i).let { if (it >= BEFORE + HOP) it - BEFORE - HOP else it } * 2
            if (i < BEFORE) {
                before[i * 2] = ring[from]
                before[i * 2 + 1] = ring[from + 1]
            } else {
                write(reel, i - BEFORE, ring[from], ring[from + 1])
            }
        }
        onTape = HOP
        began = true
    }

    /** Where notes begin says how fast he plays. */
    private fun listen(loud: Float) {
        if (hops < louds.size) louds[hops] = loud
        if (hops == 0 || (loud > maxOf(.02f, usual * 1.8f) && hops - lastStart >= CLOSEST)) {
            length.add(hops * HOP / SAMPLE_RATE.toDouble())
            lastStart = hops
        }
        usual += (loud - usual) * if (loud > usual) .3f else .04f
        hops++
    }

    private fun write(reel: Reel, frame: Int, left: Float, right: Float) {
        reel.pcm.put(frame * 2, toTape(left))
        reel.pcm.put(frame * 2 + 1, toTape(right))
    }

    private fun toTape(value: Float) = round(value * ON_TAPE * 32_767f).toInt().coerceIn(-32_768, 32_767).toShort()

    /**
     * He stopped. [under] is how many frames it takes until something he plays gets here, so that much is still to come.
     * Gives how many frames ago the next round began, less than zero when it is still to begin, and [take] is the loop.
     */
    fun stop(under: Int): Int {
        val reel = reel!!
        val played = onTape + under
        length.measure(played / SAMPLE_RATE.toDouble(), again = false, MOST_BARS)
        val framesPerBeat = round(length.secondsPerBeat * SAMPLE_RATE).toInt()
        val loop = Take(reel, framesPerBeat, length.bars)
        timesPlayed = length.timesPlayed
        loop.hasPhone = hasPhone
        loop.hasFm1 = hasFm1
        take = loop
        return played - loop.frames / timesPlayed
    }

    private fun finish(take: Take) {
        val pcm = take.reel.pcm
        val once = take.frames / timesPlayed
        // The end goes over into the moment before the first sound, so the seam does not click.
        for (i in 0 until Take.FADE) {
            val frame = once - Take.FADE + i
            val from = (BEFORE - Take.FADE + i) * 2
            val loud = (i + 1f) / Take.FADE
            for (side in 0..1) {
                val old = pcm.get(frame * 2 + side) / 32_767f / ON_TAPE
                pcm.put(frame * 2 + side, toTape(old * (1 - loud) + before[from + side] * loud))
            }
        }
        for (frame in once until take.frames) for (side in 0..1) pcm.put(frame * 2 + side, pcm.get((frame - once) * 2 + side))
        for (part in 0 until PEAKS) {
            var most = 0f
            val from = (part.toLong() * take.frames / PEAKS).toInt() % once / HOP
            for (hop in from..from + take.frames / PEAKS / HOP) if (hop < minOf(hops, louds.size)) most = maxOf(most, louds[hop])
            take.peaks[part] = most
        }
        take.finished = true
        clear()
    }

    companion object {
        /** Sixteen bars at the slowest tempo. */
        const val FRAMES = MOST_BARS * 4 * SAMPLE_RATE
        private const val BEFORE = Recording.BEFORE
        private const val HOP = 120 // 2.5 ms
        private const val CLOSEST = 24 // two notes are at least 60 ms apart
    }
}
