package com.emilioeh.tomo.midi

import com.emilioeh.tomo.contracts.BeatClock
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * Pure-Kotlin MIDI Clock master scheduler (A7).
 *
 * Emits `0xFA` (Start), `0xF8` (Clock, 24 PPQN), and `0xFC` (Stop) strictly through
 * [OutboundGate] up to [LOOKAHEAD_NANOS] ahead with explicit `atNanos` timestamps.
 *
 * Callers must serialize access (for example under `Fm1LinkCore`'s state lock).
 */
class ClockSender(
    private val gate: OutboundGate,
    private val send: (message: GatedMessage, atNanos: Long) -> Boolean,
) {
    private var desiredClock: BeatClock? = null
    private var connected: Boolean = false
    private var hasSchedule: Boolean = false
    private var startedOnDevice: Boolean = false

    private var anchorBarOneNanos: Long = 0L
    private var anchorBpm: Double = 120.0
    private var nextTickIndex: Long = 0L
    private var lastSentTickNanos: Long = Long.MIN_VALUE

    private var slideOffsetNanos: Double = 0.0
    private var slideTicksRemaining: Int = 0

    val isLeading: Boolean
        get() = desiredClock != null

    val isRunning: Boolean
        get() = desiredClock?.let { it.running && isValidBpm(it.bpm) } == true

    fun setClock(clock: BeatClock?, nowNanos: Long) {
        if (clock == desiredClock) {
            advance(nowNanos)
            return
        }
        desiredClock = clock

        if (clock == null || !clock.running || !isValidBpm(clock.bpm)) {
            if (connected && startedOnDevice) {
                sendRealtime(STATUS_STOP, atNanos = 0L)
            }
            resetSchedule()
            return
        }

        if (!connected) return

        if (!hasSchedule || !startedOnDevice) {
            anchorBarOneNanos = clock.barOneNanos
            anchorBpm = clock.bpm
            nextTickIndex = firstBarTickAtOrAfter(clock.barOneNanos, clock.bpm, nowNanos)
            slideOffsetNanos = 0.0
            slideTicksRemaining = 0
            lastSentTickNanos = Long.MIN_VALUE
            hasSchedule = true
            advance(nowNanos)
            return
        }

        val currentExpectedNext = previewNextEmitTimeNanos()
        val barPhase = ((nextTickIndex % TICKS_PER_BAR) + TICKS_PER_BAR) % TICKS_PER_BAR
        val newTickPeriod = NANOS_PER_TICK_AT_1_BPM / clock.bpm
        val newBarNanos = TICKS_PER_BAR.toDouble() * newTickPeriod
        val approxBars = ((currentExpectedNext - clock.barOneNanos) - barPhase * newTickPeriod) / newBarNanos
        var kNew = approxBars.roundToLong() * TICKS_PER_BAR + barPhase
        var targetNext = tickTimeNanos(clock.barOneNanos, kNew, clock.bpm)

        if (lastSentTickNanos != Long.MIN_VALUE && targetNext <= lastSentTickNanos) {
            val minNext = lastSentTickNanos + (newTickPeriod * 0.5).roundToLong().coerceAtLeast(1L)
            kNew = ceil((minNext - clock.barOneNanos).toDouble() / newTickPeriod).toLong()
            while (tickTimeNanos(clock.barOneNanos, kNew, clock.bpm) < minNext) kNew++
            targetNext = tickTimeNanos(clock.barOneNanos, kNew, clock.bpm)
        }

        val delta = targetNext - currentExpectedNext
        anchorBarOneNanos = clock.barOneNanos
        anchorBpm = clock.bpm
        nextTickIndex = kNew
        if (delta != 0L && abs(delta) < SLIDE_THRESHOLD_NANOS) {
            slideOffsetNanos = -delta.toDouble()
            slideTicksRemaining = TICKS_PER_BEAT
        } else {
            slideOffsetNanos = 0.0
            slideTicksRemaining = 0
        }
        advance(nowNanos)
    }

    fun onConnected(nowNanos: Long) {
        connected = true
        resetSchedule()
        val current = desiredClock ?: return
        if (!current.running || !isValidBpm(current.bpm)) return
        anchorBarOneNanos = current.barOneNanos
        anchorBpm = current.bpm
        nextTickIndex = firstBarTickAtOrAfter(current.barOneNanos, current.bpm, nowNanos)
        hasSchedule = true
        advance(nowNanos)
    }

    /** Cable lost: keep [desiredClock] so plugging back in joins on the next bar line. */
    fun onDisconnected() {
        connected = false
        resetSchedule()
    }

    /** Explicit `Fm1Link.stop()` while cable is still attached: send Stop (`0xFC`) if running. */
    fun stopOnDevice() {
        if (connected && startedOnDevice) {
            sendRealtime(STATUS_STOP, atNanos = 0L)
        }
        connected = false
        resetSchedule()
    }

    fun advance(nowNanos: Long) {
        if (!connected || !hasSchedule || !isRunning) return
        while (true) {
            if (!startedOnDevice) {
                val startTime = tickTimeNanos(anchorBarOneNanos, nextTickIndex, anchorBpm)
                if (startTime > nowNanos + LOOKAHEAD_NANOS) break
                if (!sendRealtime(STATUS_START, startTime)) break
                startedOnDevice = true
                if (!sendRealtime(STATUS_CLOCK, startTime)) break
                lastSentTickNanos = startTime
                nextTickIndex++
            } else {
                val nextSlide = nextSlideOffset()
                val emitTime = tickTimeNanos(anchorBarOneNanos, nextTickIndex, anchorBpm) + nextSlide.roundToLong()
                if (emitTime > nowNanos + LOOKAHEAD_NANOS) break
                if (!sendRealtime(STATUS_CLOCK, emitTime)) break
                if (slideTicksRemaining > 0) {
                    slideOffsetNanos = nextSlide
                    slideTicksRemaining--
                }
                lastSentTickNanos = emitTime
                nextTickIndex++
            }
        }
    }

    private fun previewNextEmitTimeNanos(): Long =
        tickTimeNanos(anchorBarOneNanos, nextTickIndex, anchorBpm) + nextSlideOffset().roundToLong()

    private fun nextSlideOffset(): Double =
        if (slideTicksRemaining > 0) {
            slideOffsetNanos * (slideTicksRemaining - 1).toDouble() / slideTicksRemaining.toDouble()
        } else {
            0.0
        }

    private fun resetSchedule() {
        startedOnDevice = false
        hasSchedule = false
        slideOffsetNanos = 0.0
        slideTicksRemaining = 0
        lastSentTickNanos = Long.MIN_VALUE
    }

    private fun sendRealtime(status: Int, atNanos: Long): Boolean {
        val gated = gate.admit(byteArrayOf(status.toByte())) ?: return false
        return send(gated, atNanos)
    }

    private fun isValidBpm(bpm: Double): Boolean = bpm.isFinite() && bpm > 0.0

    private fun tickTimeNanos(barOneNanos: Long, tickIndex: Long, bpm: Double): Long =
        barOneNanos + ((tickIndex.toDouble() * NANOS_PER_TICK_AT_1_BPM) / bpm).roundToLong()

    private fun firstBarTickAtOrAfter(barOneNanos: Long, bpm: Double, nowNanos: Long): Long {
        if (barOneNanos >= nowNanos) return 0L
        val barNanos = (TICKS_PER_BAR.toDouble() * NANOS_PER_TICK_AT_1_BPM) / bpm
        var bar = ceil((nowNanos - barOneNanos).toDouble() / barNanos).toLong().coerceAtLeast(1L)
        while (tickTimeNanos(barOneNanos, bar * TICKS_PER_BAR, bpm) < nowNanos) bar++
        while (bar > 0L && tickTimeNanos(barOneNanos, (bar - 1L) * TICKS_PER_BAR, bpm) >= nowNanos) bar--
        return bar * TICKS_PER_BAR
    }

    companion object {
        const val TICKS_PER_BEAT: Int = 24
        const val TICKS_PER_BAR: Int = 96
        const val LOOKAHEAD_NANOS: Long = 50_000_000L
        const val SLIDE_THRESHOLD_NANOS: Long = 5_000_000L
        const val NANOS_PER_TICK_AT_1_BPM: Double = 2_500_000_000.0

        private const val STATUS_CLOCK: Int = 0xF8
        private const val STATUS_START: Int = 0xFA
        private const val STATUS_STOP: Int = 0xFC
    }
}
