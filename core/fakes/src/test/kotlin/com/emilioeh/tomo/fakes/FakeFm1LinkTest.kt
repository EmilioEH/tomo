package com.emilioeh.tomo.fakes

import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.ChipSource
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.PlayGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class FakeFm1LinkTest {
    private val fomni = standInProfile(FirmwareId.FOMNI)
    private val aMinor = PlayGesture.PlayChord(Chord(9, ChordQuality.MINOR))

    @Test
    fun fake_link_goes_through_connecting_to_ready() = runTest(UnconfinedTestDispatcher()) {
        val link = FakeFm1Link()
        val seen = mutableListOf<LinkState>()
        backgroundScope.launch { link.state.collect { seen += it } }

        link.start()
        link.plugIn(fomni)

        assertEquals(3, seen.size, "saw $seen")
        assertEquals(LinkState.Unplugged, seen[0])
        assertIs<LinkState.Connecting>(seen[1])
        val ready = assertIs<LinkState.Ready>(seen[2])
        assertEquals(fomni, ready.profile)
        assertEquals("UC25HQ80", ready.chip)
        assertEquals(ChipSource.SET_BY_YOU, ready.chipSource)
    }

    @Test
    fun nothing_happens_before_start_and_a_cable_already_in_is_found_at_start() {
        val link = FakeFm1Link()
        link.plugIn(fomni)
        assertEquals(LinkState.Unplugged, link.state.value)

        link.start()
        assertIs<LinkState.Ready>(link.state.value)
    }

    @Test
    fun unknown_firmware_asks_and_a_choice_makes_it_ready() {
        val link = FakeFm1Link()
        val choices = listOf(FirmwareId.SLOOP, FirmwareId.ORBIT)
        link.start()
        link.plugInUnknown(choices)
        assertEquals(choices, assertIs<LinkState.AskWhichFirmware>(link.state.value).choices)
        assertFalse(link.perform(aMinor), "not ready, so it cannot play")

        link.chooseFirmware(FirmwareId.ORBIT)

        assertEquals(FirmwareId.ORBIT, assertIs<LinkState.Ready>(link.state.value).profile.id)
    }

    @Test
    fun performs_only_when_ready_and_only_what_the_firmware_can_do() {
        val link = FakeFm1Link()
        link.start()
        assertFalse(link.perform(aMinor))

        link.plugIn(fomni)
        assertTrue(link.perform(aMinor))
        assertTrue(link.perform(PlayGesture.Strum(5)))
        assertFalse(link.perform(PlayGesture.Knob("cutoff", 0.5f)), "FoMni-1 has no knob Tomo can turn")
        assertFalse(link.perform(PlayGesture.Throw(72, true)), "only LOOM-8 has throws")
        assertFalse(link.perform(PlayGesture.KeyLight(0, true)), "only Stock V16 has key lights")

        assertEquals(listOf(aMinor, PlayGesture.Strum(5)), link.performed)
    }

    @Test
    fun unplug_releases_everything_once() {
        val link = FakeFm1Link()
        val keys = RecordingKeyListener()
        link.keyListener = keys
        link.start()
        link.plugIn(fomni)
        link.pressKey(channel = 1, note = 60, velocity = 100, nanos = 5)
        link.sendClock(BeatClock(running = true, bpm = 120.0, barOneNanos = 0))

        link.unplug()
        link.unplug()

        assertEquals(1, keys.releaseAllCount)
        assertEquals(emptySet(), keys.held)
        assertEquals(LinkState.Unplugged, link.state.value)
        assertNull(link.externalClock.value)
        assertFalse(link.perform(aMinor))
    }

    @Test
    fun stop_lets_go_and_start_finds_the_fm1_again() {
        val link = FakeFm1Link()
        val keys = RecordingKeyListener()
        link.keyListener = keys
        link.start()
        link.plugIn(fomni)

        link.stop()
        assertEquals(LinkState.Unplugged, link.state.value)
        assertEquals(1, keys.releaseAllCount)
        link.pressKey(1, 60, 100, 5)
        assertEquals(emptySet(), keys.held, "a stopped link hears nothing")

        link.start()
        assertIs<LinkState.Ready>(link.state.value)
    }

    @Test
    fun keys_and_clock_reach_the_app_while_ready() {
        val link = FakeFm1Link()
        val keys = RecordingKeyListener()
        val clock = BeatClock(running = true, bpm = 100.0, barOneNanos = 7)
        link.keyListener = keys
        link.start()
        link.plugIn(fomni)

        link.pressKey(1, 60, 100, 5)
        link.pressKey(1, 60, 0, 9)
        link.sendClock(clock)
        link.driveClock(clock)

        assertEquals(
            listOf(RecordingKeyListener.Note(1, 60, 100, 5), RecordingKeyListener.Note(1, 60, 0, 9)),
            keys.notes,
        )
        assertEquals(clock, link.externalClock.value)
        assertEquals(clock, link.drivenClock)
    }

    @Test
    fun stand_in_profiles_exist_for_every_firmware() {
        for (id in FirmwareId.entries) {
            val profile = standInProfile(id)
            assertEquals(id, profile.id)
            assertEquals(16, profile.whiteKeyLabels.size)
            assertEquals(11, profile.blackKeyLabels.size)
        }
    }

    @Test
    fun part_methods_and_four_channel_listener() {
        val link = FakeFm1Link()
        val partKeys = RecordingKeyListener()
        link.partKeyListener = partKeys
        link.start()

        // FoMni-1 has no separate Groove part channels.
        link.plugIn(fomni)
        assertFalse(link.playPartNote(com.emilioeh.tomo.contracts.GroovePart.BASS, 36, 100, 10L))
        assertFalse(link.setPartVolume(com.emilioeh.tomo.contracts.GroovePart.BASS, 0.5f))
        link.silenceParts()
        link.pressKey(channel = 2, note = 36, velocity = 90, nanos = 10L)
        assertEquals(0, link.partSilences)
        assertTrue(partKeys.notes.isEmpty())

        // Melodee routes CH1-4.
        link.plugIn(standInProfile(FirmwareId.MELODEE))
        assertTrue(link.playPartNote(com.emilioeh.tomo.contracts.GroovePart.BASS, 36, 100, 50_000_000L))
        assertTrue(link.playPartNote(com.emilioeh.tomo.contracts.GroovePart.DRUMS, 36, 0, 90_000_000L))
        assertTrue(link.setPartVolume(com.emilioeh.tomo.contracts.GroovePart.LEAD, 0.7f))
        assertFalse(link.setPartVolume(com.emilioeh.tomo.contracts.GroovePart.LEAD, Float.NaN))
        link.silenceParts()
        link.pressKey(channel = 1, note = 60, velocity = 100, nanos = 1L)
        link.pressKey(channel = 4, note = 36, velocity = 90, nanos = 2L)
        link.pressKey(channel = 10, note = 36, velocity = 90, nanos = 3L) // outside CH1-4
        assertEquals(
            listOf(
                FakeFm1Link.ScheduledPartNote(com.emilioeh.tomo.contracts.GroovePart.BASS, 36, 100, 50_000_000L),
                FakeFm1Link.ScheduledPartNote(com.emilioeh.tomo.contracts.GroovePart.DRUMS, 36, 0, 90_000_000L),
            ),
            link.partNotes,
        )
        assertEquals(listOf(com.emilioeh.tomo.contracts.GroovePart.LEAD to 0.7f), link.partVolumes)
        assertEquals(1, link.partSilences)
        assertEquals(listOf(1 to 60, 4 to 36), partKeys.notes.map { it.channel to it.note })

        val beforeUnplug = partKeys.releaseAllCount
        link.unplug()
        assertEquals(beforeUnplug + 1, partKeys.releaseAllCount)
    }
}
