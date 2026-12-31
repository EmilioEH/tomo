package com.emilioeh.tomo

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.EngineSnapshot
import com.emilioeh.tomo.audio.SetPreviewAudible
import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.audio.engineByHand
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.PlayGesture

/** The phone's real sound with nobody listening. Its time stands still until a test calls [run]. */
class FakePhoneSound : PhoneSound {
    val performed = mutableListOf<PlayGesture>()
    val posted = mutableListOf<EngineCommand>()

    private var frames = 0L
    override val nanos get() = START + frames * 1_000_000_000 / 48_000
    val engine = engineByHand { nanos }
    private val block = FloatArray(BLOCK * 2)

    /** What came out in the last [run], left side. */
    var heard = FloatArray(0)
        private set

    init { step() }

    override val now: EngineSnapshot get() = engine.snapshot
    override val levels get() = engine.levels
    override val fm1Levels get() = engine.fm1Levels
    val metronome get() = now.metronomeOn
    val sound: SoundCharacter get() = now.sound
    val audible get() = posted.filterIsInstance<SetPreviewAudible>().lastOrNull()?.audible ?: true
    val tape get() = now.tape

    override fun perform(gesture: PlayGesture): Boolean {
        performed += gesture
        return engine.perform(gesture)
    }

    override fun post(command: EngineCommand): Boolean {
        posted += command
        return engine.post(command).also { step() }
    }

    override fun freezeTracks() = engine.freezeTracks()
    override fun loadTrack(index: Int, source: PcmSource?, bars: Int, bpm: Double, volume: Float, muted: Boolean, times: Float, hasPhone: Boolean, hasFm1: Boolean) =
        engine.loadTrack(index, source, bars, bpm, volume, muted, times, hasPhone, hasFm1).also { step() }
    override fun copyTrack(from: Int, to: Int) = engine.copyTrack(from, to).also { step() }
    override fun startFm1Bounce(bars: Int, bpm: Double): Boolean = engine.startFm1Bounce(bars, bpm).also { step() }
    override fun fm1BounceProgress(): Float = engine.fm1BounceProgress()
    override fun finishFm1Bounce(): PcmSource? = engine.finishFm1Bounce().also { step() }
    override fun stopFm1Bounce() { engine.stopFm1Bounce(); step() }

    /** Plays on for so long. */
    fun run(seconds: Double) {
        val blocks = (seconds * 48_000 / BLOCK).toInt().coerceAtLeast(1)
        heard = FloatArray(blocks * BLOCK)
        repeat(blocks) { at ->
            step()
            for (i in 0 until BLOCK) heard[at * BLOCK + i] = block[i * 2]
        }
    }

    private fun step() {
        engine.renderBlock(block, BLOCK, nanos)
        frames += BLOCK
    }

    private companion object {
        const val BLOCK = 128
        const val START = 1_000_000_000_000L
    }
}
