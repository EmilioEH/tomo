package com.emilioeh.tomo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class AwakeTest {
    private val log = mutableListOf<String>()
    private var busy = false
    private fun TestScope.awake() = Awake(backgroundScope, { busy }, { log += "on" }, { log += "let go" }, { log += "off" })
    private fun TestScope.wait(seconds: Int) { advanceTimeBy(seconds * 1_000L); runCurrent() }

    @Test
    fun folding_does_not_restart_sound_or_midi() = runTest {
        val awake = awake()
        awake.shown()
        repeat(5) {
            awake.hidden() // Android takes the old window away and makes a new one
            wait(2)
            awake.shown()
        }
        wait(600)
        assertEquals(listOf("on"), log)
    }

    @Test
    fun leaving_tomo_ends_the_sound_after_a_while() = runTest {
        val awake = awake()
        awake.shown()
        awake.hidden()
        wait(59)
        assertEquals(listOf("on", "let go"), log)
        wait(2)
        assertEquals(listOf("on", "let go", "off"), log)
        awake.shown()
        assertEquals(listOf("on", "let go", "off", "on"), log)
    }

    @Test
    fun a_held_chord_ends_soon_after_leaving_but_not_while_folding() = runTest {
        val awake = awake()
        awake.shown()
        awake.hidden()
        wait(2)
        assertEquals(listOf("on"), log)
        wait(2)
        assertEquals(listOf("on", "let go"), log)
        awake.shown()
        wait(600)
        assertEquals(listOf("on", "let go"), log)
    }

    @Test
    fun a_beat_that_is_playing_goes_on() = runTest {
        busy = true
        val awake = awake()
        awake.shown()
        awake.hidden()
        wait(600)
        assertEquals(listOf("on"), log)
        busy = false
        wait(61)
        assertEquals(listOf("on", "off"), log)
    }

    @Test
    fun swiping_tomo_away_ends_it_at_once() = runTest {
        val awake = awake()
        awake.shown()
        awake.end()
        awake.end()
        assertEquals(listOf("on", "off"), log)
    }
}
