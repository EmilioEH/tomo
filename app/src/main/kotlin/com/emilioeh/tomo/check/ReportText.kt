package com.emilioeh.tomo.check

import com.emilioeh.tomo.data.audio.DelayCheck
import com.emilioeh.tomo.data.audio.LongRunCheck
import java.util.Locale

/**
 * What **Share results** sends. The repo is public and these numbers end up in it, so it holds numbers and firmware
 * only: no account, no phone ID, no file names.
 */
fun reportText(state: CheckState): String = buildList {
    add("Tomo setup check")
    add("Tomo ${state.facts.tomoVersion}, Android ${state.facts.androidVersion}")
    if (state.windows.isNotEmpty()) add("Windows (dp): " + state.windows.joinToString { "${it.widthDp} x ${it.heightDp}" })
    add("App memory (MB): ${state.facts.memoryClassMb}, large ${state.facts.largeMemoryClassMb}")

    state.played?.let { add("Played: ${it.seconds / 60} min, gaps ${it.gaps}, FM-1 gaps ${it.fm1Gaps}") }

    add("")
    val clicks = state.phone.speakerToMic
    val tone = state.phone.longRun
    if (clicks == null && tone == null) add("Phone sound: not checked") else add("Phone sound")
    clicks?.let { addDelay("Speaker to mic", "Android's guess", it) }
    tone?.let(::addRun)

    add("")
    val midi = state.midi
    if (midi == null) {
        add(if (state.fm1NotFound) "FM-1: nothing plugged in" else "FM-1: not checked")
    } else {
        add("FM-1")
        add("Name: ${midi.usbName}")
        add("Identity: ${midi.shortIdentity ?: "no answer"} / ${midi.fullIdentity ?: "none"}")
        midi.portOpenMs?.let { add("Port opened in: $it ms") }
        midi.clockSendJitterMsP95?.let { add("Clock send jitter: ${it.oneDecimal()} ms") }
        midi.notes.forEach { add("Note: $it") }
        state.fm1.noteToFm1Sound?.let { addDelay("Note to sound", "Android's guess for USB sound", it) }
        state.fm1.longRun?.let(::addRun)
    }
    state.problem?.let { add(it) }
}.joinToString("\n")

private fun MutableList<String>.addDelay(what: String, guess: String, delay: DelayCheck) {
    val measured = delay.measuredMs
    if (measured == null) {
        add("$what: no number. ${delay.problem.orEmpty()}".trim())
    } else {
        add("$what: ${measured.oneDecimal()} ms, spread ${delay.spreadMs?.oneDecimal()}, heard ${delay.heard} of ${delay.sent}" + delay.missed.inBrackets())
    }
    delay.androidSaysMs?.let { add("$guess: ${it.oneDecimal()} ms") }
}

private fun MutableList<String>.addRun(run: LongRunCheck) {
    add("Tone: ${run.seconds.asClock()} of ${run.wantedSeconds.asClock()}")
    run.route?.let { add("Sound came from: $it") }
    run.mutedReason?.let { add("Kept silent: $it") }
    add("Dropouts out: ${run.outputDropouts}")
    run.outputDriftPpm?.let { add("Clock out: ${it.asPpm()}") }
    add("Listened to: ${run.listenedTo ?: "nothing"}")
    run.inputDropouts?.let { add("Dropouts in: $it") }
    run.inputDriftPpm?.let { add("Clock in: ${it.asPpm()}") }
    run.inputDetail?.let {
        add("Lost in: ${it.lostMs.oneDecimal()} ms, steady to ${it.unsteadyMs.oneDecimal()} ms")
        add("Wait in: ${it.waitLowMs.oneDecimal()} to ${it.waitHighMs.oneDecimal()} ms, grew ${it.waitGrewMs.oneDecimal()} ms")
    }
    run.inputLateJumps?.let { add("Old gap count in: $it") }
    run.problem?.let { add("Ended early: $it") }
}

internal fun Double.oneDecimal() = String.format(Locale.ROOT, "%.1f", this)
internal fun Int.asClock() = String.format(Locale.ROOT, "%d:%02d", this / 60, this % 60)
private fun List<Int>.inBrackets() = if (isEmpty()) "" else joinToString(prefix = " (missed ", postfix = ")")
private fun Double.asPpm() = String.format(Locale.ROOT, "%+.0f ppm", this)
