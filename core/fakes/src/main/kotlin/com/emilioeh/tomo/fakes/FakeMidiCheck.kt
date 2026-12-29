package com.emilioeh.tomo.fakes

import com.emilioeh.tomo.contracts.MidiCheck
import com.emilioeh.tomo.contracts.MidiCheckReport
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.delay

/** Gives [report] after [takesMs]. With no report, nothing is plugged in. */
class FakeMidiCheck(
    @Volatile var report: MidiCheckReport? = null,
    private val takesMs: Long = 0,
) : MidiCheck {
    private val sent = CopyOnWriteArrayList<Long>()

    /** When each test note was asked for, oldest first. */
    val testNotes: List<Long> get() = sent.toList()

    /** Lets a test make the sound the FM-1 would have made. */
    @Volatile
    var onTestNote: (Long) -> Unit = {}

    override suspend fun run(): MidiCheckReport {
        delay(takesMs)
        return report ?: MidiCheckReport(null, null, null, null, null, listOf("No FM-1 plugged in."))
    }

    override fun playTestNote(atNanos: Long): Boolean {
        if (report == null) return false
        sent += atNanos
        onTestNote(atNanos)
        return true
    }
}
