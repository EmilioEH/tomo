package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.EngineSnapshot
import com.emilioeh.tomo.audio.tape.TRACKS
import com.emilioeh.tomo.audio.tape.TapeSnapshot
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.Fm1Link
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * Pure-Kotlin 50 ms look-ahead scheduler that sends Groove parts assigned to the FM-1
 * over [Fm1Link.playPartNote], keeps track volume in sync with CC 7 ([Fm1Link.setPartVolume]),
 * and guarantees every Note-On gets a matching Note-Off or [Fm1Link.silenceParts].
 *
 * Call from one thread (main thread in the app, test thread in unit tests).
 */
class PartMidiSender(private val link: Fm1Link) {
    private val scores = arrayOfNulls<PartScore>(PART_COUNT)
    private val onFm1 = BooleanArray(PART_COUNT)
    private val fromBeat = DoubleArray(PART_COUNT)
    private val sentVolume = FloatArray(PART_COUNT) { -1f }
    private val pendingOffs = ArrayList<PendingOff>()

    private var activeChannels: Map<GroovePart, Int> = emptyMap()
    /** Everything together, 1 leaves it as it is. The FM-1 can only be turned down with it. */
    var whole = 1f

    /** A recorded move of a part's loudness, from 0 to 1, or null. */
    var moved: (track: Int) -> Float? = { null }

    private var queuedBeat: Double = Double.POSITIVE_INFINITY
    private var queuedScores: List<PartScore?>? = null
    private var wasPlaying = false
    private var lastNowBeat = 0.0

    val hasActiveFm1Parts: Boolean
        get() {
            for (part in GroovePart.entries) {
                if (onFm1[part.ordinal] && part in activeChannels && scores[part.ordinal] != null) return true
            }
            return false
        }

    fun setChannels(channels: Map<GroovePart, Int>) {
        if (channels == activeChannels) return
        val hadAny = activeChannels.isNotEmpty()
        activeChannels = channels
        sentVolume.fill(-1f)
        if (channels.isEmpty() && (hadAny || pendingOffs.isNotEmpty())) {
            silence()
        } else {
            val removed = pendingOffs.filter { it.part !in channels }
            for (off in removed) {
                link.playPartNote(off.part, off.note, 0, 0L)
            }
            pendingOffs.removeAll(removed)
        }
    }

    fun setScore(part: GroovePart, score: PartScore?) {
        val i = part.ordinal
        if (scores[i] !== score) {
            scores[i] = score
            if (score == null) releasePart(part)
        }
    }

    fun setFm1Part(part: GroovePart, enabled: Boolean) {
        val i = part.ordinal
        if (onFm1[i] == enabled) return
        onFm1[i] = enabled
        if (!enabled) {
            releasePart(part)
            sentVolume[i] = -1f
        }
    }

    fun queueSwap(atBeat: Double, nextScores: List<PartScore?>) {
        queuedBeat = atBeat
        queuedScores = nextScores
    }

    fun cancelSwap() {
        queuedScores = null
        queuedBeat = Double.POSITIVE_INFINITY
    }

    fun resetSession() {
        sentVolume.fill(-1f)
        cancelSwap()
        if (pendingOffs.isNotEmpty() || wasPlaying) {
            pendingOffs.clear()
            wasPlaying = false
            link.silenceParts()
        }
    }

    /** Tomo's turn whose start was seen to already. */
    private var endedFor = Double.NaN

    fun silence() {
        pendingOffs.clear()
        wasPlaying = false
        link.silenceParts()
    }

    fun releasePart(part: GroovePart) {
        var i = pendingOffs.lastIndex
        while (i >= 0) {
            val off = pendingOffs[i]
            if (off.part == part) {
                link.playPartNote(part, off.note, 0, 0L)
                pendingOffs.removeAt(i)
            }
            i--
        }
    }

    /**
     * Plans everything until a moment from now. [lateNanos] is how much later than Android says he hears the phone. The
     * FM-1's notes wait as long, or they would come before the phone's drums.
     */
    fun advance(nowNanos: Long, snapshot: EngineSnapshot, lateNanos: Long = 0) {
        val tape = snapshot.tape
        val clock = snapshot.clock
        if (!tape.playing || !clock.running || tape.pulled || activeChannels.isEmpty() || !clock.bpm.isFinite() || clock.bpm <= 0.0) {
            if (wasPlaying || pendingOffs.isNotEmpty()) silence()
            return
        }

        val barOne = clock.barOneNanos + lateNanos
        fun beatAt(nanos: Long): Double = (nanos - barOne) * clock.bpm / 60e9
        fun nanosAt(beat: Double): Long = barOne + (beat * 60e9 / clock.bpm).roundToLong()

        val nowBeat = beatAt(nowNanos)
        val horizonBeat = beatAt(nowNanos + LOOKAHEAD_NANOS)
        val zero = tape.zeroBeat
        val jamBeats = tape.loopBars * 4.0

        val jumped = wasPlaying && (nowBeat < lastNowBeat - 0.5 || nowBeat > lastNowBeat + 4.0)
        if (!wasPlaying || jumped) {
            if (jumped && pendingOffs.isNotEmpty()) silence()
            val start = if (nowBeat <= zero + 0.25) zero else nowBeat
            for (i in 0 until PART_COUNT) fromBeat[i] = maxOf(start, zero)
            wasPlaying = true
        }
        lastNowBeat = nowBeat

        // Sync CC 7 volume for active FM-1 parts before scheduling notes.
        for (part in GroovePart.entries) {
            val i = part.ordinal
            if (!onFm1[i] || part !in activeChannels) continue
            val vol = ((moved(i) ?: tape.loops[i].volume) * whole).coerceIn(0f, 1f)
            if (sentVolume[i] < 0f || abs(vol - sentVolume[i]) >= VOLUME_STEP) {
                if (link.setPartVolume(part, vol)) sentVolume[i] = vol
            }
        }

        // Mute or recorded-over parts go quiet immediately.
        for (part in GroovePart.entries) {
            val i = part.ordinal
            val loop = tape.loops[i]
            if (tape.isOut(i) && loop.waiting?.muted != false || loop.bars > 0 || !onFm1[i] || part !in activeChannels) {
                if (pendingOffs.any { it.part == part }) releasePart(part)
            }
        }
        // When Tomo's turn begins, what still rings ends once. What is planned from then on knows about it, see [scheduleWindow].
        val turn = tape.turn
        if (turn != null && tape.turnIsOn && turn.from != endedFor) {
            endedFor = turn.from
            for (part in GroovePart.entries) if (!turn.keeps(part.ordinal) && pendingOffs.any { it.part == part }) releasePart(part)
        }

        if (queuedScores != null && horizonBeat >= queuedBeat) {
            val swapBeat = queuedBeat
            val next = queuedScores!!
            scheduleWindow(nowNanos, clock.bpm, zero, jamBeats, swapBeat, exclusiveEnd = true, tape, ::nanosAt)
            flushOffsUpTo(swapBeat, nowNanos, ::nanosAt)
            val swapNanos = nanosAt(swapBeat).coerceAtLeast(nowNanos)
            for (part in GroovePart.entries) {
                val i = part.ordinal
                val incoming = next.getOrNull(i)
                if (scores[i] !== incoming) {
                    releasePartAt(part, swapNanos)
                    scores[i] = incoming
                }
                // Sent again after it was due, it goes on from what was planned already.
                fromBeat[i] = maxOf(fromBeat[i], swapBeat, zero)
            }
            queuedScores = null
            queuedBeat = Double.POSITIVE_INFINITY
            scheduleWindow(nowNanos, clock.bpm, zero, jamBeats, horizonBeat, exclusiveEnd = false, tape, ::nanosAt)
        } else {
            scheduleWindow(nowNanos, clock.bpm, zero, jamBeats, horizonBeat, exclusiveEnd = false, tape, ::nanosAt)
        }

        flushOffsUpTo(horizonBeat, nowNanos, ::nanosAt)
    }

    private fun scheduleWindow(
        nowNanos: Long,
        bpm: Double,
        zero: Double,
        jamBeats: Double,
        windowEnd: Double,
        exclusiveEnd: Boolean,
        tape: TapeSnapshot,
        nanosAt: (Double) -> Long,
    ) {
        if (windowEnd < zero) return
        val drumGateBeats = (DRUM_GATE_NANOS / 1e9) * (bpm / 60.0)
        for (part in GroovePart.entries) {
            val i = part.ordinal
            val loop = tape.loops[i]
            val start = maxOf(fromBeat[i], zero)
            val comesIn = loop.waiting?.muted == false && !tape.isOutAt(i, Double.MAX_VALUE, bpm)
            if (!onFm1[i] || part !in activeChannels || tape.isOut(i) && !comesIn || loop.bars > 0) {
                fromBeat[i] = if (exclusiveEnd) windowEnd else Math.nextUp(windowEnd)
                continue
            }
            val score = scores[i]
            if (score == null || score.size == 0) {
                fromBeat[i] = if (exclusiveEnd) windowEnd else Math.nextUp(windowEnd)
                continue
            }
            val beats = minOf(score.beats, jamBeats)
            val count = score.before(beats)
            if (count == 0 || start > windowEnd || (exclusiveEnd && start >= windowEnd)) {
                fromBeat[i] = if (exclusiveEnd) maxOf(fromBeat[i], windowEnd) else maxOf(fromBeat[i], Math.nextUp(windowEnd))
                continue
            }

            var round = floor((start - zero) / beats)
            var next = score.before(start - zero - round * beats)
            while (next > 0 && zero + round * beats + score.at[next - 1] >= start) next--

            while (true) {
                if (next >= count) {
                    next = 0
                    round++
                }
                val eventBeat = zero + round * beats + score.at[next]
                if (exclusiveEnd && eventBeat >= windowEnd) break
                if (!exclusiveEnd && eventBeat > windowEnd) break
                if (eventBeat >= start) {
                    val eventNanos = nanosAt(eventBeat).coerceAtLeast(nowNanos)
                    flushOffsUpTo(eventBeat, nowNanos, nanosAt)
                    val groupBeat = score.at[next]
                    if (tape.turn?.leavesOut(i, eventBeat, bpm) == true || tape.isOutAt(i, eventBeat, bpm)) {
                        while (next < count && score.at[next] == groupBeat) next++
                        continue
                    }
                    if (part == GroovePart.BASS || score.chord[next] != null) releasePartAt(part, eventNanos)
                    while (next < count && score.at[next] == groupBeat) {
                        emitNote(part, score, next, eventBeat, eventNanos, drumGateBeats)
                        next++
                    }
                    continue
                }
                next++
            }
            fromBeat[i] = if (exclusiveEnd) windowEnd else Math.nextUp(windowEnd)
        }
    }

    private fun emitNote(part: GroovePart, score: PartScore, index: Int, eventBeat: Double, eventNanos: Long, drumGateBeats: Double) {
        val vel = score.velocity[index]
        val offBeat = if (part == GroovePart.DRUMS) {
            eventBeat + minOf(score.long[index], drumGateBeats)
        } else {
            eventBeat + score.long[index]
        }
        val chord = score.chord[index]
        val notes = when {
            part == GroovePart.DRUMS -> intArrayOf((DRUMS.getOrNull(score.pitch[index]) ?: return).note) // his own sounds are the phone's
            chord != null -> chord.midiNotes(score.octaves)
            else -> intArrayOf(score.pitch[index])
        }
        for (note in notes) {
            if (part != GroovePart.BASS) releaseSingleAt(part, note, eventNanos)
            link.playPartNote(part, note, vel, eventNanos)
            pendingOffs += PendingOff(part, note, offBeat)
        }
    }

    private fun flushOffsUpTo(upToBeat: Double, nowNanos: Long, nanosAt: (Double) -> Long) {
        pendingOffs.sortBy { it.offBeat }
        var i = 0
        while (i < pendingOffs.size) {
            val off = pendingOffs[i]
            if (off.offBeat <= upToBeat) {
                link.playPartNote(off.part, off.note, 0, nanosAt(off.offBeat).coerceAtLeast(nowNanos))
                pendingOffs.removeAt(i)
            } else {
                i++
            }
        }
    }

    private fun releasePartAt(part: GroovePart, atNanos: Long) {
        var i = pendingOffs.lastIndex
        while (i >= 0) {
            val off = pendingOffs[i]
            if (off.part == part) {
                link.playPartNote(part, off.note, 0, atNanos)
                pendingOffs.removeAt(i)
            }
            i--
        }
    }

    private fun releaseSingleAt(part: GroovePart, note: Int, atNanos: Long) {
        var i = pendingOffs.lastIndex
        while (i >= 0) {
            val off = pendingOffs[i]
            if (off.part == part && off.note == note) {
                link.playPartNote(part, off.note, 0, atNanos)
                pendingOffs.removeAt(i)
            }
            i--
        }
    }

    private class PendingOff(val part: GroovePart, val note: Int, val offBeat: Double)

    companion object {
        const val LOOKAHEAD_NANOS: Long = 50_000_000L
        const val DRUM_GATE_NANOS: Long = 40_000_000L
        private const val PART_COUNT = TRACKS
        private const val VOLUME_STEP = 0.005f
        private val DRUMS = DrumVoice.entries.toTypedArray()
    }
}
