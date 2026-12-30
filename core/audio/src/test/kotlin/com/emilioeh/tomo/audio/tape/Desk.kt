package com.emilioeh.tomo.audio.tape

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.KotlinDspEngine
import com.emilioeh.tomo.audio.NanoClock
import com.emilioeh.tomo.audio.SetTempo
import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.contracts.PlayGesture

/** The helper does its work at once, so that tests come out the same every time. */
internal class AtOnce(private val work: () -> Unit) : Helper {
    override fun prepare() = Unit
    override fun wake() = work()
}

/**
 * An engine with a clock of its own. [outMs] lies between making a sound and hearing it. What the FM-1 plays goes in
 * through [fm1], with the delays a real cable has.
 */
internal class Desk(
    bpm: Double = 120.0,
    var outMs: Double = 0.0,
    private val fm1LateMs: Double = 0.0,
    memory: TapeMemory = TapeMemory(),
    helper: (() -> Unit) -> Helper = ::AtOnce,
) {
    var frame = 0L
        private set
    val nanos get() = 1_000_000_000_000L + frame * 1_000_000_000L / 48_000
    val engine = KotlinDspEngine(SoundCharacter.SOFT_PIANO, NanoClock { nanos }, memory, helper)
    private val block = FloatArray(BLOCK * 2)
    var left = FloatArray(1 shl 20)
        private set

    /** The FM-1's sound at a moment, in frames of 48 kHz. Null is a pulled cable. */
    var fm1: ((Long) -> Float)? = null
        set(value) {
            field = value
            if (value != null) engine.fm1Input.open(48_000, 2) else engine.fm1Input.close()
        }
    private var fm1Sent = -1L
    private val fm1Block = ShortArray(480 * 2)

    init {
        post(SetTempo(bpm))
        run(1)
    }

    val tape get() = engine.snapshot.tape
    fun loop(index: Int) = tape.loops[index]
    val limiter = engine.snapshot.outputDelayFrames

    /** The frame of the output where a sound shows that was made at the start of bar 1. */
    fun barOneFrame(): Long = (engine.snapshot.clock.barOneNanos - 1_000_000_000_000L - (outMs * 1e6).toLong()) * 48 / 1_000_000 // made, not heard

    fun post(vararg commands: EngineCommand) = commands.forEach { check(engine.post(it)) }
    fun play(gesture: PlayGesture) = check(engine.perform(gesture))

    fun run(frames: Int) = runTo(frame + frames)

    /** For long runs whose sound nobody looks at. */
    var keepsSound = true

    fun runTo(end: Long) {
        while (frame < end) {
            val fm1 = fm1
            if (fm1 != null) {
                if (fm1Sent < 0) fm1Sent = frame / 480 * 480
                while (fm1Sent + 480 + (fm1LateMs * 48).toLong() <= frame) {
                    for (i in 0 until 480) {
                        val v = (fm1(fm1Sent + i) * 32_767).toInt().toShort()
                        fm1Block[i * 2] = v
                        fm1Block[i * 2 + 1] = v
                    }
                    engine.fm1Input.write(fm1Block, 480, 1_000_000_000_000L + fm1Sent * 1_000_000_000L / 48_000)
                    fm1Sent += 480
                }
            } else {
                fm1Sent = -1
            }
            engine.renderBlock(block, BLOCK, nanos + (outMs * 1e6).toLong())
            if (keepsSound) {
                if (left.size < frame + BLOCK) left = left.copyOf(left.size * 2)
                for (i in 0 until BLOCK) left[(frame + i).toInt()] = block[i * 2]
            }
            frame += BLOCK
        }
    }

    fun tapeOf(index: Int): ShortArray = engine.freezeTracks().use { frozen ->
        val source = frozen.tracks.first { it.index == index }.source
        val all = java.nio.ShortBuffer.allocate(source.frames * 2)
        source.read(0, all, source.frames)
        ShortArray(source.frames) { all.get(it * 2) }
    }

    companion object {
        const val BLOCK = 128
    }
}

/** Where sounds begin after [quiet] frames of near silence. */
internal fun onsets(sound: (Int) -> Float, frames: Int, loud: Float = .02f, quiet: Int = 4_000): List<Int> {
    val found = ArrayList<Int>()
    var last = -quiet - 1
    for (i in 0 until frames) if (kotlin.math.abs(sound(i)) > loud) {
        if (i - last > quiet) found += i
        last = i
    }
    return found
}
