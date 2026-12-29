package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.contracts.OutputRoute
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OutputChoiceTest {
    private val phone = FakeBackend().apply { there = setOf(OutputRoute.SPEAKER, OutputRoute.FM1_RETURN, OutputRoute.BLUETOOTH) }
    private val control = FakeControl()
    private val threads = FakeThreads()
    private val host = AndroidAudioHost(phone, control, threads)
    private val status get() = host.status.value
    private val loud = FloatArray(8) { 1f }

    init {
        host.start { output, _, _ -> output.fill(1f) }
        threads.go()
    }

    @Test
    fun moves_the_sound_where_he_wants_it() {
        assertEquals(OutputRoute.SPEAKER, status.wanted)
        host.useOutput(OutputRoute.FM1_RETURN)
        threads.go(2)
        assertEquals(OutputRoute.FM1_RETURN, status.route)
        assertContentEquals(loud, phone.output.last)
        assertNull(status.mutedReason)
        assertEquals(2, phone.outputs.size)
        host.useOutput(OutputRoute.FM1_RETURN)
        assertEquals(2, phone.outputs.size, "nothing to change")
    }

    @Test
    fun what_disappears_makes_it_silent_until_he_or_tomo_chooses_again() {
        host.useOutput(OutputRoute.BLUETOOTH)
        threads.go(2)
        phone.there = setOf(OutputRoute.SPEAKER)
        phone.route = OutputRoute.SPEAKER // Android goes on through the speaker by itself
        phone.onChanged()
        assertEquals(OutputRoute.BLUETOOTH, status.lostOutput)
        assertNotNull(status.mutedReason)
        threads.go(2)
        assertContentEquals(FloatArray(8), phone.output.last)

        phone.there = setOf(OutputRoute.SPEAKER, OutputRoute.BLUETOOTH)
        phone.onChanged()
        threads.go(2)
        assertContentEquals(FloatArray(8), phone.output.last, "does not start again by itself")

        host.useOutput(OutputRoute.SPEAKER)
        threads.go(2)
        assertNull(status.lostOutput)
        assertContentEquals(loud, phone.output.last)
    }

    @Test
    fun choosing_before_the_sound_is_on_is_kept() {
        host.stop()
        host.useOutput(OutputRoute.BLUETOOTH)
        host.start { output, _, _ -> output.fill(1f) }
        assertEquals(OutputRoute.BLUETOOTH, phone.asked)
        assertTrue(status.running)
    }
}
