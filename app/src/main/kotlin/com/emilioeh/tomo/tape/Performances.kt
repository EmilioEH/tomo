package com.emilioeh.tomo.tape

import com.emilioeh.tomo.PhoneSound
import com.emilioeh.tomo.audio.PlaySound
import com.emilioeh.tomo.audio.SoundRing
import com.emilioeh.tomo.audio.StartPerformance
import com.emilioeh.tomo.audio.StopPerformance
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.WavExporter
import java.io.IOException
import java.nio.ShortBuffer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PerformancesUi(
    /** The newest first. */
    val kept: List<Performance> = emptyList(),
    /** How many seconds are kept so far, while he performs. */
    val running: Int? = null,
    /** The one he has just made. */
    val fresh: String? = null,
    /** The one he listens to. */
    val playing: String? = null,
    val sending: String? = null,
    val message: String? = null,
) {
    val on: Boolean get() = running != null
}

/**
 * What he does while the jam plays, as finished sound: mutes, Tape Stop, sliders and what he plays by hand. A performance stands for
 * itself, so changing the jam never changes it. Main thread only.
 */
class Performances(
    private val phone: PhoneSound,
    private val files: PerformanceFiles?,
    private val exporter: WavExporter?,
    private val scope: CoroutineScope,
    /** Silence, so that he hears only the performance. */
    private val hush: () -> Unit,
    /** It ended, and he should see it. */
    private val onKept: () -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _state = MutableStateFlow(PerformancesUi())
    val state: StateFlow<PerformancesUi> = _state

    val possible: Boolean get() = files != null

    @Volatile private var stopAsked = false
    private var writing: Job? = null
    private var hearing: Job? = null
    private val sent = HashMap<String, ExportedWav>()

    /** What an earlier start left unfinished. Until that is put right, a new one waits with its file: its sound is in the ring. */
    private val repaired: Job? = files?.let {
        scope.launch {
            val kept = withContext(io) { files.repair(); files.all() }
            _state.update { it.copy(kept = kept) }
        }
    }

    fun nameOf(performance: Performance): String = "Performance from " + DAY.withZone(zone).format(Instant.ofEpochMilli(performance.beganAtEpochMs))

    /** From now on everything is kept, beginning with the first sound. */
    fun start() {
        val files = files ?: return
        if (writing?.isActive == true) return
        stopHearing()
        if (files.space() < NEEDS_BYTES) return say("Your phone is almost full. A performance needs 300 MB of free space.")
        val ring = SoundRing(RING_SECONDS)
        if (!phone.post(StartPerformance(ring))) return say("That didn't start. Try again.")
        stopAsked = false
        _state.update { it.copy(running = 0, fresh = null, message = null) }
        writing = scope.launch {
            var why: String? = null
            var made: Performance? = null
            val whole = coroutineContext.job
            // Whatever ends this, what he played gets a proper end.
            withContext(NonCancellable + io) {
                try {
                    val beganAt = now()
                    repaired?.join()
                    val file = files.begin(beganAt)
                    try {
                        why = write(ring, file, files) { whole.isActive }
                    } catch (_: IOException) {
                        why = FULL
                    }
                    made = file.finish()
                } catch (_: IOException) {
                    why = "Your phone could not write this performance."
                }
            }
            phone.post(StopPerformance)
            val kept = withContext(NonCancellable + io) { files.all() }
            val words = when {
                made != null -> why
                why != null -> why
                else -> "There was nothing to hear, so nothing is kept."
            }
            _state.update { it.copy(running = null, kept = kept, fresh = made?.id, message = words) }
            onKept()
        }
    }

    /** Goes on until it is over, and says why when it was not him. */
    private suspend fun write(ring: SoundRing, file: PerformanceFiles.Writing, files: PerformanceFiles, goesOn: () -> Boolean): String? {
        val sound = ShortArray(BLOCK * 2)
        var waited = 0L
        var checked = 0L
        while (true) {
            val got = ring.take(sound)
            if (got == 0) {
                if (ring.done) return if (stopAsked) null else "Your phone was too busy to go on, so it ended here."
                if (!goesOn()) return null
                // Without sound, like after a call, nobody ends the ring.
                if (stopAsked && waited >= WAITS_MS) return null
                if (stopAsked) waited += LOOKS_MS
                delay(LOOKS_MS)
                continue
            }
            file.write(sound, got)
            val seconds = (file.frames / RATE).toInt()
            if (seconds != _state.value.running) _state.update { it.copy(running = seconds) }
            if (file.frames >= LONGEST_SECONDS * RATE) return "That's 10 minutes, the longest a performance can be."
            if (file.frames - checked >= RATE) {
                checked = file.frames
                if (files.space() < STOPS_BYTES) return FULL
            }
        }
    }

    /** What is on its way comes in still. */
    fun stop() {
        if (writing?.isActive != true || stopAsked) return
        stopAsked = true
        phone.post(StopPerformance)
    }

    // ---- afterwards

    /** Hears one, or stops it. */
    fun hear(id: String) {
        val files = files ?: return
        if (_state.value.playing == id) return stopHearing()
        stopHearing()
        hush()
        _state.update { it.copy(playing = id, message = null) }
        hearing = scope.launch {
            val ring = SoundRing(1)
            try {
                withContext(io) {
                    files.open(id).use { from ->
                        val sound = ShortArray(BLOCK * 2)
                        var at = 0
                        var posted = false
                        while (at < from.frames) {
                            while (ring.free < BLOCK) {
                                if (!posted) { phone.post(PlaySound(ring)); posted = true }
                                delay(LOOKS_MS)
                            }
                            val got = from.read(at, ShortBuffer.wrap(sound), BLOCK)
                            ring.put(sound, got)
                            at += got
                        }
                        ring.end()
                        if (!posted) phone.post(PlaySound(ring))
                    }
                }
                while (!ring.done) delay(LOOKS_MS)
            } catch (_: IOException) {
                say("That performance didn't open.")
            }
            _state.update { if (it.playing == id) it.copy(playing = null) else it }
        }
    }

    fun stopHearing() {
        if (_state.value.playing == null) return
        hearing?.cancel()
        phone.post(PlaySound(null))
        _state.update { it.copy(playing = null) }
    }

    /** Puts a copy into the phone's music, where other apps can have it. */
    fun send(performance: Performance, onReady: (ExportedWav) -> Unit) {
        val files = files ?: return
        val exporter = exporter ?: return
        if (_state.value.sending != null) return
        sent[performance.id]?.let { return onReady(it) }
        _state.update { it.copy(sending = performance.id, message = null) }
        scope.launch {
            val result = try {
                withContext(io) { files.open(performance.id) }.use { exporter.export(nameOf(performance), it) }
            } catch (e: IOException) {
                Result.failure(e)
            } finally {
                _state.update { it.copy(sending = null) }
            }
            result.fold({ sent[performance.id] = it; onReady(it) }, { say(it.message ?: "Tomo could not send it.") })
        }
    }

    fun delete(id: String) {
        val files = files ?: return
        if (_state.value.playing == id) stopHearing()
        scope.launch {
            val kept = withContext(io) { files.delete(id); files.all() }
            _state.update { it.copy(kept = kept, fresh = it.fresh.takeIf { fresh -> fresh != id }) }
        }
    }

    /** He has seen it. */
    fun settle() = _state.update { if (it.on) it else it.copy(fresh = null, message = null) }

    private fun say(words: String) = _state.update { it.copy(message = words) }

    companion object {
        const val LONGEST_SECONDS = 600L
        private const val RATE = 48_000L
        private const val BLOCK = 4_096
        private const val RING_SECONDS = 8
        private const val LOOKS_MS = 40L
        private const val WAITS_MS = 600L
        private const val NEEDS_BYTES = 300_000_000L
        private const val STOPS_BYTES = 50_000_000L
        private const val FULL = "Your phone is full, so it ended here. What you played is kept."
        private val DAY = DateTimeFormatter.ofPattern("MMM d, h.mm a", Locale.US)
    }
}
