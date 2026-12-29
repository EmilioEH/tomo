package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.audio.check.ClickTrain
import com.emilioeh.tomo.audio.check.DriftMeter
import com.emilioeh.tomo.audio.check.DropoutMeter
import com.emilioeh.tomo.audio.check.GapMeter
import com.emilioeh.tomo.audio.check.GapResult
import com.emilioeh.tomo.audio.check.findOnsets
import com.emilioeh.tomo.audio.check.measureDelay
import com.emilioeh.tomo.audio.check.renderTone
import com.emilioeh.tomo.contracts.MidiCheck
import com.emilioeh.tomo.contracts.OutputRoute
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** [measuredMs] is null when there is nothing to trust; then [problem] says what to do. */
data class DelayCheck(
    val measuredMs: Double? = null,
    val spreadMs: Double? = null,
    /** The same delay by Android's own guess, or the part of it that Android knows. */
    val androidSaysMs: Double? = null,
    val heard: Int = 0,
    val sent: Int = 0,
    /** Which ones did not come back, counted from 1. */
    val missed: List<Int> = emptyList(),
    val problem: String? = null,
)

data class LongRunCheck(
    val seconds: Int,
    val wantedSeconds: Int,
    val outputDropouts: Int = 0,
    val outputDriftPpm: Double? = null,
    /** Where the tone really came out, and why Tomo kept it silent if it did. */
    val route: OutputRoute? = null,
    val mutedReason: String? = null,
    /** Null when nothing could be recorded; the tone still played. */
    val listenedTo: CaptureOwner? = null,
    val inputDropouts: Int? = null,
    val inputDriftPpm: Double? = null,
    /** What the two numbers above rest on. */
    val inputDetail: GapResult? = null,
    /** The first way of counting, which Android's lumps can fool. */
    val inputLateJumps: Int? = null,
    val problem: String? = null,
)

data class PhoneCheckReport(
    val speakerToMic: DelayCheck? = null,
    val noteToFm1Sound: DelayCheck? = null,
    val longRun: LongRunCheck? = null,
)

/**
 * Measures what no page can tell us: how late, how steady and how whole the sound is on this phone.
 * Run one check at a time. [report] fills up as they go, so a check that is cancelled leaves what it has.
 */
interface SoundCheck {
    val report: StateFlow<PhoneCheckReport>

    /** Plays 20 clicks and listens for them with the phone's own mic. Takes about 12 seconds. */
    suspend fun speakerToMic()

    /** Sends 20 test notes and finds them in the FM-1's own sound. Takes about 12 seconds. */
    suspend fun notesToFm1(midi: MidiCheck)

    /** Plays a quiet tone and, where it may, listens to [listenTo] at the same time. */
    suspend fun longRun(listenTo: CaptureOwner, seconds: Int = 600)

    /** Empties [report] before a fresh start. */
    fun forget()
}

class PhoneCheck(
    private val host: AudioHost,
    private val thinking: CoroutineDispatcher = Dispatchers.Default,
    private val now: () -> Long = System::nanoTime,
) : SoundCheck {
    private val _report = MutableStateFlow(PhoneCheckReport())
    override val report: StateFlow<PhoneCheckReport> = _report

    override fun forget() {
        _report.value = PhoneCheckReport()
    }

    override suspend fun speakerToMic() {
        _report.update { it.copy(speakerToMic = null) }
        val result = quietAfterwards {
            val clicks = ClickTrain()
            val recording = Recording(seconds = 15)
            listen(CaptureOwner.FOLD_MIC, recording)?.let { return@quietAfterwards DelayCheck(problem = it) }

            val player = ClickPlayer(clicks)
            host.start(player)
            waitFor(seconds = 20) { player.framesMade >= clicks.totalFrames || host.status.value.stoppedReason != null }
            host.status.value.stoppedReason?.let { return@quietAfterwards DelayCheck(problem = it) }
            val status = host.status.value
            val android = status.outputDelayMs?.let { out -> status.capture.delayMs?.let { out + it } }

            delayFrom(recording, player.heardAt.toList(), possibleMs = -200..400, highPassHz = 1_000.0, alreadyCounted = android ?: 0.0)
                ?.copy(androidSaysMs = android)
                ?: DelayCheck(
                    androidSaysMs = android,
                    sent = clicks.starts.size,
                    problem = "Tomo could not hear its own clicks. Turn up the phone's volume, keep the room quiet and try again.",
                )
        }
        _report.update { it.copy(speakerToMic = result) }
    }

    override suspend fun notesToFm1(midi: MidiCheck) {
        _report.update { it.copy(noteToFm1Sound = null) }
        val result = quietAfterwards {
            val recording = Recording(seconds = 15)
            listen(CaptureOwner.USB_FM1, recording)?.let { return@quietAfterwards DelayCheck(problem = it) }
            delay(1_000) // some background to compare with

            val first = now() + NOTE_AHEAD_NANOS
            val notes = List(NOTES) { first + it * NOTE_GAP_NANOS }
            var taken = 0
            for (at in notes) {
                delay((at - NOTE_AHEAD_NANOS - now()) / 1_000_000)
                if (midi.playTestNote(at)) taken++
            }
            delay(1_000)
            val android = host.status.value.capture.delayMs
            when {
                taken < NOTES -> DelayCheck(sent = taken, problem = "The FM-1 did not take the test notes. Plug it in again and try once more.")
                else -> delayFrom(recording, notes, possibleMs = 0..400, highPassHz = 100.0, alreadyCounted = android ?: 0.0)
                    ?.copy(androidSaysMs = android)
                    ?: DelayCheck(
                        androidSaysMs = android,
                        sent = NOTES,
                        problem = "The notes went out, but Tomo could not hear them in the FM-1's sound. Turn up MASTER on the FM-1, stop its rhythm and try again.",
                    )
            }
        }
        _report.update { it.copy(noteToFm1Sound = result) }
    }

    override suspend fun longRun(listenTo: CaptureOwner, seconds: Int) {
        _report.update { it.copy(longRun = LongRunCheck(0, seconds)) }
        quietAfterwards {
            val steady = SteadyListener(seconds, now)
            val listening = listen(listenTo, steady) == null
            val tone = TonePlayer()
            host.start(tone)
            val started = now()
            for (second in 1..seconds) {
                delay(started / 1_000_000 + second * 1_000L - now() / 1_000_000)
                val status = host.status.value
                val steadiness = steady.result()
                _report.update {
                    it.copy(
                        longRun = LongRunCheck(
                            seconds = second,
                            wantedSeconds = seconds,
                            outputDropouts = status.outputDropouts,
                            outputDriftPpm = tone.driftPpm,
                            route = status.route,
                            mutedReason = status.mutedReason,
                            listenedTo = listenTo.takeIf { listening },
                            inputDropouts = (steadiness?.gaps ?: 0).takeIf { listening },
                            inputDriftPpm = steadiness?.ppm,
                            inputDetail = steadiness,
                            inputLateJumps = steady.lateJumps.takeIf { listening },
                            problem = status.stoppedReason,
                        ),
                    )
                }
                if (status.stoppedReason != null) break
            }
        }
    }

    /** Null when Tomo is listening, or else what is in the way. */
    private suspend fun listen(owner: CaptureOwner, sink: CaptureSink): String? {
        host.setCapture(owner, sink)
        // The first moments can still show the owner before this one, or a device that is only just waking up.
        val status = withTimeoutOrNull(3_000) { host.status.first { it.capture.owner == owner && it.capture.listening } } ?: host.status.value
        return if (status.capture.listening) null else status.capture.missing ?: "Android did not start listening. Try again."
    }

    private suspend fun waitFor(seconds: Int, done: () -> Boolean) {
        withTimeoutOrNull(seconds * 1_000L) { while (!done()) delay(50) }
        delay(500) // the last sound is still on its way
    }

    /** Leaves the phone silent, also when he stops halfway. */
    private suspend fun <T> quietAfterwards(block: suspend () -> T): T = try {
        block()
    } finally {
        host.stop()
    }

    /**
     * Both ends of [sent] and the recording are moments worked out from Android's guesses. What is left between them
     * is what the guesses missed, so the whole delay is [alreadyCounted] plus that.
     */
    private suspend fun delayFrom(
        recording: Recording,
        sent: List<Long>,
        possibleMs: IntRange,
        highPassHz: Double,
        alreadyCounted: Double,
    ): DelayCheck? = withContext(thinking) {
        val onsets = findOnsets(recording.sound(), recording.sampleRate, highPassHz, minGapMs = 300)
        measureDelay(sent, onsets.map(recording::nanosOf), possibleMs)?.let {
            DelayCheck(measuredMs = it.medianMs + alreadyCounted, spreadMs = it.spreadMs, heard = it.heard, sent = it.sent, missed = it.missed)
        }
    }

    private companion object {
        const val NOTES = 20
        const val NOTE_GAP_NANOS = 500_000_000L
        const val NOTE_AHEAD_NANOS = 100_000_000L
    }
}

private class ClickPlayer(private val clicks: ClickTrain) : RenderCall {
    val heardAt = LongArray(clicks.starts.size)
    private val starts = clicks.starts.toIntArray()
    private var next = 0

    @Volatile
    var framesMade = 0L
        private set

    override fun render(output: FloatArray, frames: Int, heardAtNanos: Long) {
        val from = framesMade
        clicks.render(output, frames, from)
        while (next < starts.size && starts[next] < from + frames) {
            heardAt[next] = heardAtNanos + (starts[next] - from) * 1_000_000_000L / 48_000
            next++
        }
        framesMade = from + frames
    }
}

private class TonePlayer : RenderCall {
    private val drift = DriftMeter(48_000)
    private var made = 0L

    @Volatile
    private var latestPpm = Double.NaN
    val driftPpm get() = latestPpm.takeIf { !it.isNaN() }

    override fun render(output: FloatArray, frames: Int, heardAtNanos: Long) {
        renderTone(output, frames, made)
        drift.add(made, heardAtNanos)
        made += frames
        latestPpm = drift.ppmOrNaN
    }
}

/** Keeps no sound, only how steadily it comes in. */
private class SteadyListener(private val seconds: Int, private val now: () -> Long) : CaptureSink {
    @Volatile
    private var gaps: GapMeter? = null
    private var arrivals: DropoutMeter? = null

    @Volatile
    var lateJumps = 0
        private set

    /** Null until it has heard enough. */
    fun result(): GapResult? = gaps?.result()

    override fun onAudio(samples: ShortArray, frames: Int, channels: Int, sampleRate: Int, soundedAtNanos: Long) {
        val gaps = gaps ?: GapMeter(sampleRate, seconds + 5).also { gaps = it }
        val arrivals = arrivals ?: DropoutMeter(sampleRate).also { arrivals = it }
        val arrived = now()
        gaps.add(frames, soundedAtNanos, arrived)
        arrivals.onBlock(frames, arrived)
        lateJumps = arrivals.dropouts
    }
}

/** Keeps the first channel of up to [seconds] of sound, and when each block of it sounded. */
private class Recording(private val seconds: Int) : CaptureSink {
    private var kept = ShortArray(0)
    private val blockStart = IntArray(seconds * 1_000)
    private val blockNanos = LongArray(seconds * 1_000)
    private var blocks = 0

    @Volatile
    var sampleRate = 0
        private set

    /** Written last, so whoever reads it first sees everything before it. */
    @Volatile
    private var got = 0

    override fun onAudio(samples: ShortArray, frames: Int, channels: Int, sampleRate: Int, soundedAtNanos: Long) {
        if (kept.isEmpty()) {
            kept = ShortArray(seconds * sampleRate)
            this.sampleRate = sampleRate
        }
        val start = got
        if (blocks == blockStart.size || start + frames > kept.size) return
        for (i in 0 until frames) kept[start + i] = samples[i * channels]
        blockStart[blocks] = start
        blockNanos[blocks] = soundedAtNanos
        blocks++
        got = start + frames
    }

    fun sound(): FloatArray = FloatArray(got) { kept[it] / 32_768f }

    fun nanosOf(frame: Int): Long {
        val found = blockStart.binarySearch(frame, 0, blocks)
        val block = if (found >= 0) found else -found - 2
        return blockNanos[block] + (frame - blockStart[block]) * 1_000_000_000L / sampleRate
    }
}
