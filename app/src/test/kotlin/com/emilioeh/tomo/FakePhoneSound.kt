package com.emilioeh.tomo

import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.PlayGesture

/** The phone's own sound, without the sound. */
class FakePhoneSound : PhoneSound {
    val performed = mutableListOf<PlayGesture>()
    var audible = true
        private set
    var metronome = false
        private set
    override var clock = BeatClock(running = false, bpm = 96.0, barOneNanos = 0)
        private set

    var sound = SoundCharacter.SOFT_PIANO
        private set

    override fun perform(gesture: PlayGesture): Boolean = performed.add(gesture)
    override fun setTempo(bpm: Int) { clock = clock.copy(bpm = bpm.toDouble()) }
    override fun setRunning(running: Boolean) { clock = clock.copy(running = running) }
    override fun setMetronome(on: Boolean) { metronome = on }
    override fun setSound(sound: SoundCharacter) { this.sound = sound }
    override fun setAudible(audible: Boolean) { this.audible = audible }
}
