package com.emilioeh.tomo

import com.emilioeh.tomo.audio.KotlinDspEngine
import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.play.CHORD_PADS
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The real engine behind the buttons, without a phone. */
class EngineSoundTest {
    private val engine = KotlinDspEngine()
    private val sound = EngineSound(engine)
    private val block = FloatArray(2 * 480)

    private fun loudest(blocks: Int = 20): Float {
        var peak = 0f
        repeat(blocks) {
            engine.renderBlock(block, 480, 0)
            peak = maxOf(peak, block.maxOf { abs(it) })
        }
        return peak
    }

    @Test
    fun a_chord_is_heard_and_let_go() {
        assertEquals(0f, loudest())
        assertTrue(sound.perform(PlayGesture.PlayChord(CHORD_PADS[0])))
        assertTrue(loudest() > .02f)
        sound.setAudible(false)
        loudest()
        assertTrue(loudest() < .001f)
    }

    @Test
    fun tempo_beat_and_sound_reach_the_engine() {
        sound.setTempo(140.0)
        sound.setRunning(true)
        sound.setMetronome(true)
        sound.setSound(SoundCharacter.MUSIC_BOX)
        assertTrue(loudest() > .01f, "the click")
        assertEquals(140.0, sound.clock.bpm, 0.01)
        assertTrue(sound.clock.running)
        assertEquals(SoundCharacter.MUSIC_BOX, engine.snapshot.sound)
        sound.setRunning(false)
        loudest()
        assertFalse(sound.clock.running)
    }

    @Test
    fun the_drums_button_drums() {
        assertTrue(sound.perform(PlayGesture.Rhythm(true)))
        assertEquals(0f, loudest(), "not before the beat runs")
        sound.setRunning(true)
        assertTrue(loudest() > .05f)
    }
}
