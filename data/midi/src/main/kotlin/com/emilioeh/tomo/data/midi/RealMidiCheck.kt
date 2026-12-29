package com.emilioeh.tomo.data.midi

import com.emilioeh.tomo.contracts.MidiCheck
import com.emilioeh.tomo.contracts.MidiCheckReport
import com.emilioeh.tomo.midi.IdentityAnswer
import com.emilioeh.tomo.midi.IdentityProtocol
import com.emilioeh.tomo.midi.MidiSink
import com.emilioeh.tomo.midi.MidiTransport
import com.emilioeh.tomo.midi.OutboundGate
import com.emilioeh.tomo.midi.parseIdentityReply
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Stage 1 hardware probe implementing [MidiCheck] over a [MidiTransport] with every outbound
 * byte sequence passing through [OutboundGate].
 *
 * Only one side at a time can hold the FM-1's input port, so call [close] after a check. Until then the real link
 * cannot connect. Another [run] opens the port again.
 */
class RealMidiCheck internal constructor(
    private val transport: MidiTransport,
    private val ensureStarted: () -> Unit = {},
    private val ensureStartedAsync: suspend () -> Unit = { ensureStarted() },
    private val stopTransport: () -> Unit = {},
    private val portOpenMsProvider: () -> Long? = { null },
    private val gate: OutboundGate = OutboundGate(),
    private val clock: () -> Long = System::nanoTime,
    private val delayMs: suspend (Long) -> Unit = { delay(it) },
    private val shortTimeoutMs: Long = 1000L,
    private val fullTimeoutMs: Long = 500L,
    private val jitterSampleCount: Int = 24,
    private val jitterSpacingMs: Long = 20L,
    private val testNoteDurationMs: Long = 100L,
    private val scheduleNoteOff: ((Long, () -> Unit) -> Unit)? = null,
) : MidiCheck, AutoCloseable {

    /** True while a test note sounds whose note-off is still to be sent. */
    private val ringing = AtomicBoolean(false)

    private val defaultScheduler by lazy {
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "TomoMidiCheckNoteOff").apply { isDaemon = true }
        }
    }

    override suspend fun run(): MidiCheckReport {
        ensureStartedAsync()
        val device = transport.connected.value
            ?: return MidiCheckReport(
                usbName = null,
                shortIdentity = null,
                fullIdentity = null,
                portOpenMs = null,
                clockSendJitterMsP95 = null,
                notes = listOf("No FM-1 USB MIDI device connected."),
            )

        val notes = CopyOnWriteArrayList<String>()
        val previousSink = transport.sink
        val shortDeferred = CompletableDeferred<IdentityAnswer.Name>()
        val fullDeferred = AtomicReference<CompletableDeferred<IdentityAnswer.Name>?>(null)

        val probeSink = object : MidiSink {
            override fun onShort(status: Int, data1: Int, data2: Int, nanos: Long) = Unit

            override fun onSysEx(bytes: ByteArray, nanos: Long) {
                val answer = parseIdentityReply(bytes) as? IdentityAnswer.Name ?: return
                val waitingFull = fullDeferred.get()
                if (waitingFull != null && !waitingFull.isCompleted) {
                    waitingFull.complete(answer)
                } else if (!shortDeferred.isCompleted) {
                    shortDeferred.complete(answer)
                }
            }

            override fun onLost(nanos: Long) {
                notes += "MIDI stream discontinuity reported during check."
            }
        }

        transport.sink = probeSink
        try {
            val shortQuery = checkNotNull(gate.admit(IdentityProtocol.shortQuery()))
            if (!transport.send(shortQuery)) {
                notes += "Could not send the short identity query."
                return MidiCheckReport(device.productName, null, null, portOpenMsProvider(), null, notes.toList())
            }

            val shortAnswer = withTimeoutOrNull(shortTimeoutMs) { shortDeferred.await() }
            if (shortAnswer == null) {
                notes += "No identity reply received within ${shortTimeoutMs} ms."
                val jitter = measureClockSendJitterMsP95(notes)
                return MidiCheckReport(device.productName, null, null, portOpenMsProvider(), jitter, notes.toList())
            }

            var reportedChip = shortAnswer.chip
            var fullText: String? = null

            if (IdentityProtocol.shouldQueryFull(shortAnswer.text)) {
                val waitingFull = CompletableDeferred<IdentityAnswer.Name>()
                fullDeferred.set(waitingFull)
                val fullQuery = checkNotNull(gate.admit(IdentityProtocol.fullQuery()))
                if (transport.send(fullQuery)) {
                    val fullAnswer = withTimeoutOrNull(fullTimeoutMs) { waitingFull.await() }
                    if (fullAnswer != null) {
                        fullText = fullAnswer.text
                        if (fullAnswer.chip != null) reportedChip = fullAnswer.chip
                    } else {
                        notes += "No full identity reply after ${fullTimeoutMs} ms; kept short identity."
                    }
                } else {
                    notes += "Could not send the full identity query."
                }
            }

            when (reportedChip) {
                IdentityProtocol.CHIP_UC25HQ80 -> notes += "Flash chip reported: UC25HQ80 (0xB36014)."
                IdentityProtocol.CHIP_P25Q80 -> notes += "Flash chip reported: P25Q80 (0x856014)."
                else -> notes += "Flash chip not reported in identity reply."
            }

            val jitter = measureClockSendJitterMsP95(notes)
            return MidiCheckReport(
                usbName = device.productName,
                shortIdentity = shortAnswer.text,
                fullIdentity = fullText,
                portOpenMs = portOpenMsProvider(),
                clockSendJitterMsP95 = jitter,
                notes = notes.toList(),
            )
        } finally {
            transport.sink = previousSink
        }
    }

    override fun playTestNote(atNanos: Long): Boolean {
        ensureStarted()
        if (transport.connected.value == null) return false

        val noteOn = checkNotNull(gate.admit(byteArrayOf(0x90.toByte(), 60, 100)))
        val noteOff = checkNotNull(gate.admit(byteArrayOf(0x80.toByte(), 60, 0)))

        return if (atNanos > 0L) {
            val onOk = transport.send(noteOn, atNanos)
            val offOk = transport.send(noteOff, atNanos + testNoteDurationMs * 1_000_000L)
            onOk && offOk
        } else {
            if (!transport.send(noteOn, 0L)) return false
            ringing.set(true)
            val release = { endTestNote() }
            val custom = scheduleNoteOff
            if (custom != null) {
                custom(testNoteDurationMs, release)
            } else {
                defaultScheduler.schedule(release, testNoteDurationMs, TimeUnit.MILLISECONDS)
            }
            true
        }
    }

    private fun endTestNote() {
        if (ringing.getAndSet(false)) transport.send(checkNotNull(gate.admit(byteArrayOf(0x80.toByte(), 60, 0))), 0L)
    }

    /** Lets go of the FM-1. Blocks for up to half a second, so that test notes on their way still end. */
    override fun close() {
        endTestNote()
        stopTransport()
    }

    private suspend fun measureClockSendJitterMsP95(notes: MutableList<String>): Double? {
        if (jitterSampleCount <= 0) return null
        val tick = checkNotNull(gate.admit(byteArrayOf(0xF8.toByte())))
        val spacingNanos = jitterSpacingMs * 1_000_000L
        val start = clock()
        val errorsMs = ArrayList<Double>(jitterSampleCount)

        for (idx in 0 until jitterSampleCount) {
            val target = start + idx * spacingNanos
            if (!transport.send(tick, target)) {
                notes += "Clock tick send failed while measuring timing jitter."
                return null
            }
            val actual = clock()
            errorsMs.add(abs(actual - target) / 1_000_000.0)
            if (idx < jitterSampleCount - 1 && jitterSpacingMs > 0L) {
                delayMs(jitterSpacingMs)
            }
        }

        val sorted = errorsMs.sorted()
        val p95Index = (ceil(sorted.size * 0.95).toInt() - 1).coerceIn(0, sorted.lastIndex)
        return sorted[p95Index]
    }
}
