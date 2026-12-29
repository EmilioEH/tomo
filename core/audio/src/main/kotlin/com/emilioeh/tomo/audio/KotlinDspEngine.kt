package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.PlayGesture
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

internal const val SAMPLE_RATE = 48_000

/** The most frames any part of the engine makes in one go. Longer blocks are made in pieces. */
internal const val PIECE = 256

/** The engine in plain Kotlin. Messages take effect at the start of the next block. */
class KotlinDspEngine(sound: SoundCharacter = SoundCharacter.SOFT_PIANO) : TomoAudioEngine {
    override val fm1Input: PcmInput = NoInputYet
    override val captureInput: PcmInput = NoInputYet

    private val queue = CommandQueue<EngineCommand>(1_024)
    private val letGoLost = AtomicBoolean()

    private val transport = Transport()
    private val metronome = Metronome()
    private var metronomeOn = false
    private val synth = PreviewSynth(sound)
    private val drums = DrumVoices()
    private val beatLoop = BeatLoop()
    private var audible = true
    private val limiter = Limiter()
    private val left = FloatArray(PIECE)
    private val right = FloatArray(PIECE)

    override fun post(command: EngineCommand): Boolean = queue.offer(command)

    override fun perform(gesture: PlayGesture): Boolean = when (gesture) {
        is PlayGesture.PlayChord -> send(gesture, letsGo = gesture.chord == null)
        is PlayGesture.Strum -> gesture.zone in 0 until STRINGS && send(gesture, letsGo = false)
        is PlayGesture.Pad -> gesture.note in 0..127 && send(gesture, letsGo = gesture.velocity <= 0)
        is PlayGesture.Drum -> send(gesture, letsGo = false)
        PlayGesture.LetGoOfEverything -> send(gesture, letsGo = true)
        is PlayGesture.Rhythm -> send(gesture, letsGo = false)
        is PlayGesture.Throw, is PlayGesture.Scene, is PlayGesture.Knob, is PlayGesture.KeyLight -> false
    }

    private fun send(gesture: PlayGesture, letsGo: Boolean): Boolean {
        if (queue.offer(Perform(gesture))) return true
        // A lost note is a pity, a lost let-go is a note that never ends. So let go of everything instead.
        if (letsGo) letGoLost.set(true)
        return letsGo
    }

    override fun renderBlock(output: FloatArray, frames: Int, heardAtNanos: Long) {
        takeCommands()
        val beatsInAtStart = transport.beatsIn
        var levelLeft = 0f
        var levelRight = 0f
        var done = 0
        while (done < frames) {
            // A piece ends where the next drum of the beat falls, so each one starts on its exact frame.
            val count = minOf(PIECE, frames - done, beatLoop.play(transport, drums))
            makePiece(count)
            for (i in 0 until count) {
                output[(done + i) * 2] = left[i]
                output[(done + i) * 2 + 1] = right[i]
                levelLeft = maxOf(levelLeft, abs(left[i]))
                levelRight = maxOf(levelRight, abs(right[i]))
            }
            done += count
        }
        val sinceBarOne = beatsInAtStart * 60e9 / transport.bpm - limiter.delayFrames * 1e9 / SAMPLE_RATE
        publish(heardAtNanos - sinceBarOne.toLong(), levelLeft, levelRight)
    }

    private fun makePiece(frames: Int) {
        left.fill(0f)
        right.fill(0f)
        synth.render(left, right, frames)
        drums.render(left, right, frames)
        while (true) {
            val beat = transport.takeBeat(frames)
            if (beat < 0) break
            if (metronomeOn) metronome.tick(beat, firstOfBar = transport.beat == 0)
        }
        transport.advance(frames)
        metronome.render(left, right, frames)
        limiter.process(left, right, frames)
    }

    private fun takeCommands() {
        while (true) {
            when (val command = queue.poll() ?: break) {
                is SetTempo -> transport.setTempo(command.bpm)
                is SetRunning -> {
                    if (command.running && !transport.running) beatLoop.restart()
                    transport.setRunning(command.running)
                }
                is SetMetronome -> metronomeOn = command.on
                is SetPreviewAudible -> {
                    audible = command.audible
                    if (!audible) {
                        synth.letGoOfEverything(HAND_OVER_FRAMES)
                        drums.stop(HAND_OVER_FRAMES)
                        beatLoop.stop()
                    }
                }
                is SetSound -> synth.sound = command.sound
                is Perform -> play(command.gesture)
            }
        }
        if (letGoLost.get() && letGoLost.getAndSet(false)) synth.letGoOfEverything()
    }

    private fun play(gesture: PlayGesture) {
        when (gesture) {
            // Quiet or not, the strings remember the chord.
            is PlayGesture.PlayChord -> synth.chord(gesture.chord, gesture.velocity, audible)
            is PlayGesture.Strum -> if (audible) synth.pluck(gesture.zone, gesture.velocity)
            is PlayGesture.Pad -> if (gesture.velocity <= 0) synth.letGo(gesture.note) else if (audible) synth.press(gesture.note, gesture.velocity)
            is PlayGesture.Drum -> if (audible) drums.hit(gesture.voice, gesture.velocity)
            PlayGesture.LetGoOfEverything -> synth.letGoOfEverything()
            is PlayGesture.Rhythm -> if (gesture.playing && audible) beatLoop.start(transport) else beatLoop.stop()
            else -> Unit
        }
    }

    // --- The snapshot. The audio thread may not make objects, so it leaves numbers and the reader makes the copy. ---

    /** Odd while the numbers are being changed. */
    private val version = AtomicInteger()

    @Volatile private var seenRunning = false
    @Volatile private var seenBpm = transport.bpm
    @Volatile private var seenBarOne = 0L
    @Volatile private var seenMetronome = false
    @Volatile private var seenSound = sound
    @Volatile private var seenBeat = -1
    @Volatile private var seenLeft = 0f
    @Volatile private var seenRight = 0f

    private fun publish(barOneNanos: Long, levelLeft: Float, levelRight: Float) {
        version.incrementAndGet()
        seenRunning = transport.running
        seenBpm = transport.bpm
        seenBarOne = barOneNanos
        seenMetronome = metronomeOn
        seenSound = synth.sound
        seenBeat = transport.beat
        seenLeft = levelLeft
        seenRight = levelRight
        version.incrementAndGet()
    }

    override val snapshot: EngineSnapshot
        get() {
            while (true) {
                val before = version.get()
                val copy = EngineSnapshot(
                    BeatClock(seenRunning, seenBpm, seenBarOne), seenMetronome, seenSound, seenBeat, seenLeft, seenRight, limiter.delayFrames,
                )
                if (before and 1 == 0 && version.get() == before) return copy
                Thread.onSpinWait()
            }
        }

    private companion object {
        const val HAND_OVER_FRAMES = SAMPLE_RATE / 20 // 50 ms
    }
}

/** Until C9 brings the resampler, the engine takes no sound in. */
private object NoInputYet : PcmInput {
    override fun open(sampleRate: Int, channels: Int) = Unit
    override fun write(samples: ShortArray, frames: Int) = 0
    override fun close() = Unit
}
