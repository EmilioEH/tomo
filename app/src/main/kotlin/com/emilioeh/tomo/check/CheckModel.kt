package com.emilioeh.tomo.check

import com.emilioeh.tomo.PlayedSoFar
import com.emilioeh.tomo.contracts.MidiCheck
import com.emilioeh.tomo.contracts.MidiCheckReport
import com.emilioeh.tomo.data.audio.CaptureOwner
import com.emilioeh.tomo.data.audio.PhoneCheckReport
import com.emilioeh.tomo.data.audio.SoundCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class CheckStep { READY, CLICKS, TONE, FINDING_FM1, NOTES, LISTENING_TO_FM1 }

data class WindowSize(val widthDp: Int, val heightDp: Int)

data class PhoneFacts(
    val androidVersion: String,
    val memoryClassMb: Int,
    val largeMemoryClassMb: Int,
    val tomoVersion: String,
)

data class CheckState(
    val facts: PhoneFacts,
    val step: CheckStep = CheckStep.READY,
    val windows: List<WindowSize> = emptyList(),
    val phone: PhoneCheckReport = PhoneCheckReport(),
    val midi: MidiCheckReport? = null,
    val fm1: PhoneCheckReport = PhoneCheckReport(),
    val fm1NotFound: Boolean = false,
    val problem: String? = null,
    /** Counted while he plays, so nobody has to sit through a long test. */
    val played: PlayedSoFar? = null,
) {
    val somethingToShare get() = phone != PhoneCheckReport() || midi != null || (played?.seconds ?: 0) >= 60
}

/** Runs the two checks. It lives as long as the app, so folding the phone does not disturb it. */
class CheckModel(
    private val phoneSide: SoundCheck,
    private val fm1Side: SoundCheck,
    private val midi: MidiCheck,
    private val scope: CoroutineScope,
    facts: PhoneFacts,
    /** True while a check runs, so the sound goes on when Tomo is not on screen. */
    private val keepAwake: (Boolean) -> Unit,
    /** Only one side at a time can talk to the FM-1. Returns when playing can have it back. */
    private val letGoOfFm1: suspend () -> Unit,
) {
    private val _state = MutableStateFlow(CheckState(facts))
    val state: StateFlow<CheckState> = _state
    private var running: Job? = null

    fun checkPhoneSound() = run {
        phoneSide.forget()
        _state.update { it.copy(phone = PhoneCheckReport()) }
        following(phoneSide, { state, report -> state.copy(phone = report) }) {
            step(CheckStep.CLICKS)
            phoneSide.speakerToMic()
            step(CheckStep.TONE)
            phoneSide.longRun(CaptureOwner.FOLD_MIC)
        }
    }

    fun checkFm1() = run {
        try {
            lookAndListen()
        } finally {
            withContext(NonCancellable) { letGoOfFm1() } // also when he stops halfway
        }
    }

    private suspend fun lookAndListen() {
        fm1Side.forget()
        _state.update { it.copy(midi = null, fm1 = PhoneCheckReport(), fm1NotFound = false) }
        step(CheckStep.FINDING_FM1)
        val found = findFm1()
        if (found.usbName == null) {
            _state.update { it.copy(fm1NotFound = true) }
            return
        }
        _state.update { it.copy(midi = found) }
        following(fm1Side, { state, report -> state.copy(fm1 = report) }) {
            step(CheckStep.NOTES)
            fm1Side.notesToFm1(midi)
            step(CheckStep.LISTENING_TO_FM1)
            fm1Side.longRun(CaptureOwner.USB_FM1)
        }
    }

    /** Ends the check that is running. What it found so far stays. */
    fun stop() {
        running?.cancel()
    }

    /** Like [stop], and waits until the check has let go of the sound. */
    suspend fun finish() {
        running?.cancelAndJoin()
    }

    fun windowSeen(widthDp: Int, heightDp: Int) {
        val size = WindowSize(widthDp, heightDp)
        _state.update { if (size in it.windows) it else it.copy(windows = it.windows + size) }
    }

    /** Android can take a few seconds to hand over what was just plugged in, so one look is not enough. */
    private suspend fun findFm1(): MidiCheckReport {
        var found = midi.run()
        repeat(LOOKS) {
            if (found.usbName != null) return found
            delay(BETWEEN_LOOKS_MS)
            found = midi.run()
        }
        return found
    }

    private fun step(step: CheckStep) = _state.update { it.copy(step = step) }

    private fun run(check: suspend () -> Unit) {
        if (running?.isCompleted == false) return
        _state.update { it.copy(problem = null) }
        keepAwake(true)
        // Undispatched, so a second quick press already sees this one running.
        running = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                check()
            } catch (stopped: CancellationException) {
                throw stopped
            } catch (_: Exception) {
                _state.update { it.copy(problem = "Something went wrong during the check. Try it once more.") }
            } finally {
                step(CheckStep.READY)
                keepAwake(false)
            }
        }
    }

    /** Shows the numbers of [side] while [work] goes on, and once more when it ends or is stopped. */
    private suspend fun following(
        side: SoundCheck,
        show: (CheckState, PhoneCheckReport) -> CheckState,
        work: suspend () -> Unit,
    ) = coroutineScope {
        val watching = launch { side.report.collect { report -> _state.update { show(it, report) } } }
        try {
            work()
        } finally {
            watching.cancel()
            _state.update { show(it, side.report.value) }
        }
    }

    private companion object {
        const val LOOKS = 8
        const val BETWEEN_LOOKS_MS = 500L
    }
}
