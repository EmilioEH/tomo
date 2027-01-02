package com.emilioeh.tomo

import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.groove.SetPartSound
import com.emilioeh.tomo.audio.recorded.Pack
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.data.audio.Instruments
import com.emilioeh.tomo.groove.Lane
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** Picking a sound whose recordings are not in memory yet. */
@OptIn(ExperimentalCoroutinesApi::class)
class PacksTest {
    private val asked = mutableListOf<String>()
    private var answer = CompletableDeferred<Boolean>()

    private fun TestScope.rig() = Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), instruments = Instruments { pack: Pack -> asked += pack.file; answer.await() })

    @Test
    fun the_old_sound_plays_on_until_the_recordings_are_there() = runTest(UnconfinedTestDispatcher()) {
        val rig = rig()
        rig.model.setPartSound(PartSound.UPRIGHT_PIANO)
        assertEquals(PartSound.UPRIGHT_PIANO, rig.model.groove.state.value.of(GroovePart.RHYTHM).sound, "his pick shows at once")
        assertEquals(listOf("upright-piano"), asked)
        assertFalse(rig.phone.posted.any { it == SetPartSound(PartSound.UPRIGHT_PIANO) })
        assertEquals(PartSound.UPRIGHT_PIANO, rig.model.groove.state.value.opening, "the page says why it is not heard yet")
        answer.complete(true)
        assertNull(rig.model.groove.state.value.opening)
        assertTrue(rig.phone.posted.any { it == SetPartSound(PartSound.UPRIGHT_PIANO) })
        assertEquals("UPRIGHT_PIANO", rig.settings.settings.first().previewSound)
    }

    @Test
    fun going_on_to_another_one_drops_the_first() = runTest(UnconfinedTestDispatcher()) {
        val rig = rig()
        rig.model.setPartSound(PartSound.HARP)
        rig.model.setPartSound(PartSound.BELL)
        answer.complete(true)
        assertEquals(SetPartSound(PartSound.BELL), rig.phone.posted.last { it is SetPartSound })
    }

    @Test
    fun he_is_told_when_the_recordings_do_not_open() = runTest(UnconfinedTestDispatcher()) {
        val rig = rig()
        answer.complete(false)
        rig.model.setPartSound(PartSound.WURLITZER)
        assertNotNull(rig.model.ui.value.message)
        assertTrue(rig.phone.posted.any { it == SetPartSound(PartSound.WURLITZER) }, "its spare plays")
    }

    @Test
    fun the_pads_are_called_what_the_kit_has_on_them() = runTest(UnconfinedTestDispatcher()) {
        val rig = rig()
        answer.complete(true)
        rig.model.groove.choose(GroovePart.DRUMS)
        fun names() = rig.model.groove.pads().take(4).map(Lane::label)
        assertEquals(listOf("Kick", "Snare", "Hi-hat", "Clap"), names())
        rig.model.setPartSound(PartSound.JAZZ_KIT)
        assertEquals(listOf("Kick", "Snare", "Ride", "Side stick"), names())
    }
}
