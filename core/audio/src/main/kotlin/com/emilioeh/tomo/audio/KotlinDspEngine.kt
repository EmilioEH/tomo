package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.fx.Bend
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.Glide
import com.emilioeh.tomo.audio.fx.Moves
import com.emilioeh.tomo.audio.fx.Rack
import com.emilioeh.tomo.audio.fx.SetFx
import com.emilioeh.tomo.audio.fx.SetMove
import com.emilioeh.tomo.audio.fx.SetTrackFx
import com.emilioeh.tomo.audio.fx.TrackFx
import com.emilioeh.tomo.audio.groove.NotePlayer
import com.emilioeh.tomo.audio.groove.PlayPart
import com.emilioeh.tomo.audio.groove.QueuePartsAt
import com.emilioeh.tomo.audio.groove.SetPartNotes
import com.emilioeh.tomo.audio.groove.SetPartPlayer
import com.emilioeh.tomo.audio.groove.SetPartSound
import com.emilioeh.tomo.audio.sampler.SampleOff
import com.emilioeh.tomo.audio.sampler.SampleOn
import com.emilioeh.tomo.audio.sampler.SamplePlayer
import com.emilioeh.tomo.audio.sampler.SetSample
import com.emilioeh.tomo.audio.sampler.SilenceSamples
import com.emilioeh.tomo.audio.tape.ClearTrack
import com.emilioeh.tomo.audio.tape.FASTEST_ROLL
import com.emilioeh.tomo.audio.tape.ForgetTrackAt
import com.emilioeh.tomo.audio.tape.FrozenTracks
import com.emilioeh.tomo.audio.tape.GoRound
import com.emilioeh.tomo.audio.tape.HIS_SOUNDS
import com.emilioeh.tomo.audio.tape.Helper
import com.emilioeh.tomo.audio.tape.HelperThread
import com.emilioeh.tomo.audio.tape.LetGoOfTape
import com.emilioeh.tomo.audio.tape.Looper
import com.emilioeh.tomo.audio.tape.PullTape
import com.emilioeh.tomo.audio.tape.PutTake
import com.emilioeh.tomo.audio.tape.RecordBus
import com.emilioeh.tomo.audio.tape.RecordFirst
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.audio.tape.SetHeld
import com.emilioeh.tomo.audio.tape.SetLoopBars
import com.emilioeh.tomo.audio.tape.SetOnly
import com.emilioeh.tomo.audio.tape.SetOverdub
import com.emilioeh.tomo.audio.tape.SetRecordSource
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.audio.tape.SetTrack
import com.emilioeh.tomo.audio.tape.SetTrackAt
import com.emilioeh.tomo.audio.tape.SetTrackLength
import com.emilioeh.tomo.audio.tape.SetTurn
import com.emilioeh.tomo.audio.tape.SetWholeLevel
import com.emilioeh.tomo.audio.tape.StartJam
import com.emilioeh.tomo.audio.tape.StopTapeAt
import com.emilioeh.tomo.audio.tape.TRACKS
import com.emilioeh.tomo.audio.tape.TapTrack
import com.emilioeh.tomo.audio.tape.TapeMemory
import com.emilioeh.tomo.audio.tape.Undo
import com.emilioeh.tomo.audio.tape.WaitingMute
import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.PlayGesture
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val SAMPLE_RATE = 48_000

/** The most frames any part of the engine makes in one go. Longer blocks are made in pieces. */
internal const val PIECE = 256

/** Only so that a test can bring its own clock without boxing numbers on the audio thread. */
internal fun interface NanoClock { fun nanos(): Long }

/** The engine in plain Kotlin. Messages take effect at the start of the next block. */
class KotlinDspEngine internal constructor(
    sound: SoundCharacter,
    private val time: NanoClock,
    memory: TapeMemory = TapeMemory(),
    helper: (() -> Unit) -> Helper = ::HelperThread,
) : TomoAudioEngine {
    constructor(sound: SoundCharacter = SoundCharacter.SOFT_PIANO) : this(sound, NanoClock(System::nanoTime))

    private val fm1 = RingInput()
    override val fm1Input: PcmInput get() = fm1

    private val queue = CommandQueue<EngineCommand>(1_024)
    private val letGoLost = AtomicBoolean()

    private val transport = Transport()
    private var ownBpm = 120.0
    private var beatWanted = false
    private val metronome = Metronome()
    private var metronomeOn = false
    private var sound = sound
    private val synth = PreviewSynth(sound)
    private val drums = DrumVoices()
    private val beatDrums = DrumVoices()
    private val beatLoop = BeatLoop()
    private var audible = true
    private val samples = SamplePlayer()
    private val looper = Looper(memory, helper)
    private val notes = NotePlayer()
    private val rack = Rack()
    private val trackFx = TrackFx()
    private val moves = Moves(rack, trackFx, looper)
    private val monitor = Glide(0f, .01)
    private val soundsLevel = Glide(1f, .01)
    private val wholeLevel = Glide(1f, .01)
    private val limiter = Limiter()

    // How loud everything is, for Tomo to dance to. The FM-1 is by itself, because he may hear it earlier than the phone.
    private val meter = LevelMeter(TRACKS + 1)
    private val fm1Meter = LevelMeter(1)
    override val levels: HeardLevels get() = meter.levels
    override val fm1Levels: HeardLevels get() = fm1Meter.levels
    private var pieceHeardAt = 0L

    private var performing: Performing? = null
    private var otherSound: SoundRing? = null
    private val otherLevel = Glide(1f, .005)

    private val left = FloatArray(PIECE)
    private val right = FloatArray(PIECE)
    private val insideLeft = FloatArray(PIECE)
    private val insideRight = FloatArray(PIECE)
    private val sampleLeft = FloatArray(PIECE)
    private val sampleRight = FloatArray(PIECE)
    private val beatLeft = FloatArray(PIECE)
    private val beatRight = FloatArray(PIECE)
    private val fm1Left = FloatArray(PIECE)
    private val fm1Right = FloatArray(PIECE)

    // How far behind the beat each source is, in frames.
    private var trimFrames = 0.0
    private var fm1HiddenFrames = 0.0
    private var wayOutFrames = -1.0
    private var fm1Frames = -1.0
    private var insideBehind = 0
    private var fm1Behind = 0

    // One-pass FM-1 bounce capture for sharing mixes when parts play on the FM-1.
    @Volatile private var bounceBuffer: ShortArray? = null
    @Volatile private var bounceTotal = 0
    @Volatile private var bounceWritten = 0
    private var audioBounceBuffer: ShortArray? = null
    private var audioBounceTotal = 0
    private var audioBounceWritten = 0
    private var audioBounceWaiting = false

    override fun post(command: EngineCommand): Boolean {
        if (command is TapTrack || command is SetOverdub || command is RecordFirst) looper.prepare()
        return queue.offer(command)
    }

    override fun freezeTracks(): FrozenTracks = looper.freeze(notes.scores(), notes.sounds(), notes.onPhone(), notes.samples(), notes.shaped(), notes.kits())

    override fun startFm1Bounce(bars: Int, bpm: Double): Boolean {
        if (bars !in 1..16 || !bpm.isFinite() || bpm <= 0.0) return false
        val total = (bars * 4 * framesPerBeatAt(bpm)).coerceAtLeast(1)
        val buffer = ShortArray(total * 2)
        bounceBuffer = buffer
        bounceTotal = total
        bounceWritten = 0
        if (!queue.offer(StartFm1Bounce(buffer, total))) {
            bounceBuffer = null
            bounceTotal = 0
            return false
        }
        return true
    }

    override fun fm1BounceProgress(): Float {
        val total = bounceTotal
        if (total <= 0 || bounceBuffer == null) return -1f
        return (bounceWritten.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    override fun finishFm1Bounce(): PcmSource? {
        val buf = bounceBuffer
        val total = bounceTotal
        val done = bounceWritten >= total && total > 0
        stopFm1Bounce()
        return if (buf != null && done) StereoShortSource(buf, total) else null
    }

    override fun stopFm1Bounce() {
        bounceWritten = 0
        bounceTotal = 0
        bounceBuffer = null
        queue.offer(StopFm1Bounce)
    }

    override fun loadTrack(index: Int, source: PcmSource?, bars: Int, bpm: Double, volume: Float, muted: Boolean, times: Float, hasPhone: Boolean, hasFm1: Boolean): Boolean {
        val take = source?.let { looper.takeFrom(it, bars, bpm, hasPhone, hasFm1) ?: return false }
        if (queue.offer(PutTake(index, take, volume, muted, times))) return true
        take?.reel?.users?.decrementAndGet()
        return false
    }

    override fun copyTrack(from: Int, to: Int): Boolean {
        val order = looper.copyFor(from, to) ?: return false
        if (queue.offer(order)) return true
        order.take?.reel?.users?.decrementAndGet()
        return false
    }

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
        measureDelays(heardAtNanos, frames)
        if (looper.firstIsFull) endFirst()
        takeCommands()
        followTheClock(heardAtNanos)
        val beatsInAtStart = transport.beatsIn
        val paceAtStart = transport.framesPerBeat
        var levelLeft = 0f
        var levelRight = 0f
        var done = 0
        while (done < frames) {
            // A piece ends where the next drum or beat falls, so each one starts on its exact frame.
            val untilEnd = framesUntilTheEnd()
            val hits = minOf(beatLoop.play(transport, beatDrums), notes.play(transport, looper), untilEnd)
            val count = minOf(minOf(PIECE, frames - done), minOf(hits, transport.framesToNextBeat(), looper.framesToNextChange))
            pieceHeardAt = heardAtNanos + (done + limiter.delayFrames) * 1_000_000_000L / SAMPLE_RATE
            makePiece(count)
            for (i in 0 until count) {
                output[(done + i) * 2] = left[i]
                output[(done + i) * 2 + 1] = right[i]
                levelLeft = maxOf(levelLeft, abs(left[i]))
                levelRight = maxOf(levelRight, abs(right[i]))
            }
            done += count
        }
        val sinceBarOne = beatsInAtStart * paceAtStart * 1e9 / SAMPLE_RATE - limiter.delayFrames * 1e9 / SAMPLE_RATE
        publish(heardAtNanos - sinceBarOne.toLong(), levelLeft, levelRight)
    }

    private var songEnd = Double.POSITIVE_INFINITY

    /** Stops where the song ends, before anything of the next round is heard. */
    private fun framesUntilTheEnd(): Int {
        if (songEnd == Double.POSITIVE_INFINITY) return Int.MAX_VALUE
        if (looper.playing && transport.running) {
            val left = transport.framesUntil(songEnd)
            if (left > 0) return left
            stopTheTape()
        }
        songEnd = Double.POSITIVE_INFINITY
        return Int.MAX_VALUE
    }

    private fun makePiece(frames: Int) {
        insideLeft.fill(0f)
        insideRight.fill(0f)
        beatLeft.fill(0f)
        beatRight.fill(0f)
        moves.play(transport.beatsIn - looper.zeroBeat, looper.playing)
        soundsLevel.target = looper.volumeOf(HIS_SOUNDS)
        trackFx.begin(frames, steady = !looper.pulled && looper.speed == 1.0)
        meter.begin(frames)
        meter.mark(insideLeft, insideRight, frames)
        synth.render(insideLeft, insideRight, frames)
        meter.addNew(GroovePart.RHYTHM.ordinal, insideLeft, insideRight, frames)
        drums.render(insideLeft, insideRight, frames)
        meter.addNew(GroovePart.DRUMS.ordinal, insideLeft, insideRight, frames)
        renderSamples(frames)
        meter.add(HIS_SOUNDS, sampleLeft, sampleRight, frames)
        notes.renderHands(looper, insideLeft, insideRight, frames, trackFx, meter)
        beatDrums.render(beatLeft, beatRight, frames)
        meter.add(GroovePart.DRUMS.ordinal, beatLeft, beatRight, frames)
        val fm1Here = fm1.render(fm1Left, fm1Right, frames)
        if (fm1Here) {
            fm1Meter.begin(frames)
            fm1Meter.add(0, fm1Left, fm1Right, frames)
            // He hears the FM-1 itself, or through the phone when that is on.
            fm1Meter.end(frames, if (monitor.target > 0 || fm1Frames < 0) pieceHeardAt else pieceHeardAt - (fm1Frames * 1e9 / SAMPLE_RATE).toLong())
        }

        val bus = looper.bus
        val source = looper.source
        val phone = source != RecordSource.FM1_ONLY
        val fm1OnTape = source != RecordSource.SAMPLER_ONLY && fm1Here
        if (phone) {
            bus.add(insideLeft, insideRight, frames, insideBehind)
            bus.add(beatLeft, beatRight, frames, behind = 0) // it was on the beat already, nobody had to hear it first
        }
        if (fm1OnTape) bus.add(fm1Left, fm1Right, frames, fm1Behind)
        val bounce = audioBounceBuffer
        if (bounce != null) {
            var first = 0
            if (audioBounceWaiting && looper.playing) {
                // What the FM-1 plays on bar 1 arrives this much later than the phone makes its own bar 1.
                val due = (looper.zeroBeat - transport.beatsIn) * transport.framesPerBeat + fm1Behind
                if (due < frames) {
                    first = due.roundToInt().coerceIn(0, frames)
                    audioBounceWaiting = false
                }
            }
            if (!audioBounceWaiting && audioBounceWritten < audioBounceTotal) {
                val count = minOf(frames - first, audioBounceTotal - audioBounceWritten)
                val base = audioBounceWritten * 2
                for (i in 0 until count) {
                    val l = if (fm1Here) (fm1Left[first + i] * 32_767f).toInt().coerceIn(-32_768, 32_767).toShort() else 0
                    val r = if (fm1Here) (fm1Right[first + i] * 32_767f).toInt().coerceIn(-32_768, 32_767).toShort() else 0
                    bounce[base + i * 2] = l
                    bounce[base + i * 2 + 1] = r
                }
                audioBounceWritten += count
                if (bounceBuffer === bounce) bounceWritten = audioBounceWritten
                if (audioBounceWritten >= audioBounceTotal) audioBounceBuffer = null
            }
        }
        val playing = looper.playing
        looper.record(
            transport, frames,
            phoneLoud = phone && (isLoud(insideLeft, frames) || isLoud(beatLeft, frames)),
            fm1Loud = fm1OnTape && isLoud(fm1Left, frames),
            beat = phone && beatLoop.on,
        )
        if (playing && !looper.playing) keepRunningIfWanted() // there was no room for the only recording
        if (looper.beatIsOnTape) {
            looper.beatIsOnTape = false
            beatLoop.stop()
            keepRunningIfWanted()
        }

        for (i in 0 until frames) {
            left[i] = insideLeft[i] + beatLeft[i]
            right[i] = insideRight[i] + beatRight[i]
        }
        if (monitor.now != 0f || monitor.target != 0f) for (i in 0 until frames) {
            val loud = monitor.next()
            left[i] += fm1Left[i] * loud
            right[i] += fm1Right[i] * loud
        }
        looper.turnTo(transport)
        notes.render(transport, looper, left, right, frames, trackFx, meter)
        looper.render(transport, left, right, frames, trackFx, meter)
        trackFx.finish(left, right, frames, transport.framesPerBeat)
        rack.process(left, right, frames, transport.framesPerBeat)

        while (true) {
            val beat = transport.takeBeat(frames)
            if (beat < 0) break
            // He always hears the bar that counts him in.
            val countIn = transport.beatsIn < -0.5 && looper.playing
            if ((metronomeOn && !looper.offBeat) || countIn) metronome.tick(beat, firstOfBar = transport.beat == 0)
        }
        transport.advance(frames)
        val performing = performing
        performing?.hear(left, right, frames)
        metronome.render(left, right, frames)
        for (i in 0 until frames) {
            val loud = wholeLevel.next()
            left[i] *= loud
            right[i] *= loud
            performing?.loud(i, loud)
        }
        if (performing != null && !performing.keep(fm1Left, fm1Right, monitor.target > 0, frames)) this.performing = null
        val other = otherSound
        if (other != null) {
            meter.mark(left, right, frames)
            other.addTo(left, right, frames, otherLevel)
            meter.addNew(HeardLevels.NO_TRACK, left, right, frames)
            if (other.done || otherLevel.target == 0f && otherLevel.now == 0f) otherSound = null
        }
        meter.end(frames, pieceHeardAt, wholeLevel.now)
        limiter.process(left, right, frames)
    }

    /** His own sounds, with their loudness from the mixer. */
    private fun renderSamples(frames: Int) {
        sampleLeft.fill(0f, 0, frames)
        sampleRight.fill(0f, 0, frames)
        samples.render(sampleLeft, sampleRight, frames)
        for (i in 0 until frames) {
            val loud = soundsLevel.next()
            sampleLeft[i] *= loud
            sampleRight[i] *= loud
            insideLeft[i] += sampleLeft[i]
            insideRight[i] += sampleRight[i]
        }
        if (trackFx.isActive(HIS_SOUNDS)) trackFx.colorHand(HIS_SOUNDS, sampleLeft, sampleRight, frames)
    }

    private fun isLoud(sound: FloatArray, frames: Int): Boolean {
        var i = 0 // counting in steps with a range would make an object
        while (i < frames) {
            if (abs(sound[i]) > .004f) return true
            i += 4
        }
        return false
    }

    // ---- lining up what is recorded

    /** [heardAtNanos] is when the block that is made now is heard, so the clock on the wall gives the way out. */
    private fun measureDelays(heardAtNanos: Long, frames: Int) {
        heardAt = heardAtNanos
        val seconds = frames.toDouble() / SAMPLE_RATE
        val out = framesOf(heardAtNanos - time.nanos()) + limiter.delayFrames
        wayOutFrames = smooth(wayOutFrames, out, seconds)
        val sounded = fm1.soundedAtNanos
        fm1Frames = if (sounded == 0L) -1.0 else smooth(fm1Frames, framesOf(heardAtNanos - sounded) + limiter.delayFrames, seconds)
        if (!looper.busy) {
            useDelays()
        } else if (fm1.starts != fm1Starts && sounded != 0L) {
            fm1Behind = fm1BehindNow().coerceAtMost(looper.bus.delay) // it was gone for a moment, so it lines up anew
            fm1Starts = fm1.starts
        }
    }

    private var fm1Starts = 0

    private fun fm1BehindNow() = (fm1Frames + trimFrames + fm1HiddenFrames).toInt().coerceIn(0, RecordBus.MOST_DELAY)

    /** Never while something is recorded, which keeps the delays it started with. */
    private fun useDelays() {
        insideBehind = (maxOf(0.0, wayOutFrames) + trimFrames).toInt().coerceIn(0, RecordBus.MOST_DELAY)
        fm1Behind = if (fm1Frames < 0) insideBehind else fm1BehindNow()
        fm1Starts = fm1.starts
        val delay = maxOf(insideBehind, fm1Behind)
        // A little more than needed, so that small changes ask for no other delay.
        if (delay + ROOM / 2 > looper.bus.delay || delay + 3 * ROOM < looper.bus.delay) looper.bus.setDelay(delay + ROOM)
    }

    private fun framesOf(nanos: Long) = nanos * (SAMPLE_RATE / 1e9)

    private fun smooth(before: Double, now: Double, seconds: Double): Double = when {
        now < 0 || now > SAMPLE_RATE -> before // no such delay exists, so the times were wrong
        before < 0 || abs(now - before) > SAMPLE_RATE / 20 -> now
        else -> before + (now - before) * minOf(1.0, seconds / .5)
    }

    // ---- the FM-1's clock

    private var following: BeatClock? = null
    private var tapped = false
    private var clockIsNew = false

    private fun followTheClock(heardAtNanos: Long) {
        val clock = following ?: return
        val heard = heardAtNanos + limiter.delayFrames * 1_000_000_000L / SAMPLE_RATE
        if (clock.running || tapped) {
            transport.chase(clock, heard, atOnce = clockIsNew)
            clockIsNew = false
        } else if (transport.running) {
            transport.setTempo(clock.bpm)
        }
    }

    private fun follow(clock: BeatClock?) {
        val before = following
        if (clock == null) {
            following = null
            tapped = false
            if (before != null) transport.setTempo(ownBpm)
            return
        }
        when {
            clock.running && before?.running != true -> {
                tapped = false
                following = clock
                clockIsNew = true
                transport.start()
                looper.startAtZero()
            }
            !clock.running && before?.running == true -> {
                following = clock
                stopTheTape()
            }
        }
        // A tap set bar 1, so only the tempo is taken from the clock.
        following = if (tapped && before != null && !clock.running) reanchored(before, clock.bpm) else clock
    }

    private fun reanchored(before: BeatClock, bpm: Double): BeatClock {
        if (bpm == before.bpm) return before
        val now = time.nanos()
        val beats = (now - before.barOneNanos) * before.bpm / 60e9
        return BeatClock(false, bpm, now - (beats * 60e9 / bpm).toLong())
    }

    private fun syncBarOne(nanos: Long) {
        val clock = following ?: return
        if (clock.running) {
            // The FM-1 leads already, so only where the loops begin moves.
            looper.startAt(kotlin.math.round((nanos - clock.barOneNanos) * clock.bpm / 60e9))
            return
        }
        tapped = true
        clockIsNew = true
        following = BeatClock(false, clock.bpm, nanos)
        transport.start()
        looper.startAtZero()
    }

    // ---- messages

    private fun takeCommands() {
        while (true) {
            when (val command = queue.poll() ?: break) {
                is Perform -> play(command.gesture)
                is SampleOn -> samples.on(command.slot, command.note, command.velocity)
                is SampleOff -> samples.off(command.slot, command.note)
                is SetFx -> {
                    moves.set(command.knob, command.value)
                    if (command.knob == FxKnob.ECHO_TIME) trackFx.setEchoTime(command.value)
                }
                is SetTrackFx -> moves.set(command.track, command.knob, command.value)
                is SetMove -> moves.use(command.slot, command.move)
                is SetTempo -> if (!command.bpm.isNaN()) {
                    ownBpm = command.bpm
                    if (following == null) transport.setTempo(command.bpm)
                }
                is SetRunning -> {
                    beatWanted = command.running
                    if (command.running) startTheBeat() else keepRunningIfWanted()
                }
                is SetMetronome -> metronomeOn = command.on
                is SetPreviewAudible -> {
                    audible = command.audible
                    if (!audible) {
                        synth.letGoOfEverything(HAND_OVER_FRAMES)
                        drums.stop(HAND_OVER_FRAMES)
                        beatDrums.stop(HAND_OVER_FRAMES)
                        beatLoop.stop()
                    }
                }
                is SetSound -> {
                    sound = command.sound
                    synth.use(sound.keys, sound.strings)
                }
                is PlayPart -> notes.touch(command.part, command.pitch, command.chord, command.velocity, command.octaves)
                is SetPartSound -> {
                    notes.use(command.part, command.sound, command.shaped, command.kit)
                    // Kid Lock and the old harp play with what the parts sound like.
                    if (command.part == GroovePart.DRUMS) {
                        drums.use(command.sound.kit, command.shaped?.drums, command.kit)
                        beatDrums.use(command.sound.kit, command.shaped?.drums, command.kit)
                    } else if (command.part == GroovePart.RHYTHM) {
                        val shaped = command.shaped
                        if (shaped?.keys != null) synth.use(shaped.keys, shaped.strings ?: shaped.keys) else command.sound.keys?.let { synth.use(it, command.sound.strings ?: it) }
                    }
                }
                is SetSample -> { samples.set(command.slot, command.sample); notes.setSample(command.slot, command.sample) }
                is SetWholeLevel -> wholeLevel.target = levelOf(command.volume)
                is SetOnly -> looper.only = command.what
                is SetTurn -> looper.turn = command.turn
                SilenceSamples -> samples.silence()
                is SetMonitor -> monitor.target = if (command.on) 1f else 0f
                is SetDelays -> {
                    trimFrames = command.trimMs * SAMPLE_RATE / 1e3
                    fm1HiddenFrames = command.fm1HiddenMs * SAMPLE_RATE / 1e3
                    if (!looper.busy) useDelays()
                }
                is Follow -> follow(command.clock)
                is SyncBarOne -> syncBarOne(command.nanos)
                is RecordFirst -> if (following == null) looper.armFirst(command.track, transport)
                is GoRound -> goRound(command)
                is TapTrack -> if (looper.firstWaits) {
                    endFirst()
                } else if (looper.tap(command.track, transport)) {
                    transport.start(countIn = 4)
                    beatLoop.restart()
                } else {
                    keepRunningIfWanted()
                }
                is SetTapePlaying -> if (command.playing) {
                    if (looper.play(transport) && !transport.running) startTheBeat()
                } else {
                    stopTheTape()
                }
                is StartPerformance -> {
                    performing?.stop() // there is one at a time, and nobody asks for two
                    performing = command.taking.also { it.begin(if (fm1Frames < 0) 0 else fm1Behind, monitor.target > 0) }
                }
                StopPerformance -> performing?.stop()
                is PlaySound -> if (command.ring == null) otherLevel.target = 0f else {
                    otherSound = command.ring
                    otherLevel.target = 1f
                    otherLevel.jump()
                }
                is StopTapeAt -> songEnd = command.beat
                is StartJam -> if (looper.begin(transport) && !transport.running) {
                    transport.start(countIn = if (command.countIn) 4 else 0)
                    beatLoop.restart()
                }
                is SetOverdub -> looper.setOverdub(command.track, command.on)
                is Undo -> { looper.undo(command.track); keepRunningIfWanted() }
                is ClearTrack -> { looper.clear(command.track); keepRunningIfWanted() }
                is SetTrack -> {
                    looper.set(command.track, command.volume, command.muted)
                    if (command.track == HIS_SOUNDS) soundsLevel.target = looper.volumeOf(HIS_SOUNDS)
                }
                is SetTrackAt -> {
                    looper.setAt(command.track, command.volume, WaitingMute(command.muted, command.beat))
                    if (command.track == HIS_SOUNDS) soundsLevel.target = looper.volumeOf(HIS_SOUNDS)
                }
                is ForgetTrackAt -> looper.forgetAt(command.track)
                is SetHeld -> hold(command)
                is SetLoopBars -> looper.setLoopBars(command.bars)
                is SetTrackLength -> looper.setLength(command.track, command.times)
                is SetPartNotes -> {
                    notes.set(command.part, command.notes)
                    looper.notesThere = notes.hasNotes || notes.hasQueuedNotes
                }
                is SetPartPlayer -> notes.setOnPhone(command.part, command.onPhone)
                is QueuePartsAt -> {
                    notes.queueSwap(command.atBeat, command.scores)
                    looper.notesThere = notes.hasNotes || notes.hasQueuedNotes
                }
                is StartFm1Bounce -> {
                    audioBounceBuffer = command.buffer
                    audioBounceTotal = command.totalFrames
                    audioBounceWritten = 0
                    audioBounceWaiting = true
                }
                StopFm1Bounce -> {
                    audioBounceBuffer = null
                    audioBounceTotal = 0
                    audioBounceWritten = 0
                    audioBounceWaiting = false
                }
                is SetRecordSource -> looper.setSource(command.source)
                is PullTape -> looper.pull(command.beats, transport)
                LetGoOfTape -> looper.letGo(transport)
                is PutTake -> {
                    looper.put(command)
                    if (command.track == HIS_SOUNDS) soundsLevel.target = looper.volumeOf(HIS_SOUNDS)
                    keepRunningIfWanted()
                }
                else -> error("nobody handles $command")
            }
        }
        if (letGoLost.get() && letGoLost.getAndSet(false)) synth.letGoOfEverything()
    }

    private fun hold(how: SetHeld) {
        val bend = if (how.bend.isNaN()) 0f else how.bend.coerceIn(-Bend.MOST, Bend.MOST)
        val roll = if (how.roll.isNaN() || how.roll <= 0) 0f else how.roll.coerceIn(FASTEST_ROLL, 4f)
        trackFx.hold(how.track, how.filter)
        notes.hold(how.track, bend, roll)
        looper.hold(how.track, bend, roll)
    }

    /** Like a track's: .8 is as it was made, and the ear hears equal steps. */
    private fun levelOf(volume: Float) = (volume.coerceIn(0f, 1f) / .8f).let { it * it }

    /** He stopped his first recording, so now it is known how fast the jam is. */
    private fun endFirst() {
        if (!looper.endFirst(under = looper.bus.delay - insideBehind)) return
        ownBpm = bpmOf(looper.firstPace.toDouble())
        transport.setTempo(ownBpm)
        transport.startAt(looper.firstBeat)
        beatLoop.restart()
    }

    private fun goRound(command: GoRound) {
        if (looper.playing || following != null || !(command.bpm > 0)) return
        ownBpm = command.bpm
        transport.setTempo(command.bpm)
        looper.goRound(command.bars)
        // By the smoothed way out, because blocks are asked for in bursts.
        val now = if (wayOutFrames < 0) time.nanos() else heardAt + ((limiter.delayFrames - wayOutFrames) * 1e9 / SAMPLE_RATE).toLong()
        val beat = (now - command.barOneNanos) * transport.bpm / 60e9
        transport.startAt(beat)
        beatLoop.restart()
        if (!command.oneIsPlayed && beat > 0 && beat * 60 / transport.bpm < LATE_SECONDS) notes.catchUp()
    }

    private var heardAt = 0L

    private fun startTheBeat() {
        if (transport.running) return
        beatLoop.restart()
        transport.start()
    }

    private fun stopTheTape() {
        looper.stop()
        tapped = false
        keepRunningIfWanted()
    }

    /** The beat stops with the last thing that needs it. */
    private fun keepRunningIfWanted() {
        if (!beatWanted && !looper.playing && !beatLoop.on && following?.running != true && !tapped) transport.stop()
    }

    private fun play(gesture: PlayGesture) {
        when (gesture) {
            // Quiet or not, the strings remember the chord.
            is PlayGesture.PlayChord -> synth.chord(gesture.chord, gesture.velocity, audible)
            is PlayGesture.Strum -> if (audible) synth.pluck(gesture.zone, gesture.velocity)
            is PlayGesture.Pad -> if (gesture.velocity <= 0) synth.letGo(gesture.note) else if (audible) synth.press(gesture.note, gesture.velocity)
            is PlayGesture.Drum -> if (audible) drums.hit(gesture.voice, gesture.velocity)
            PlayGesture.LetGoOfEverything -> {
                synth.letGoOfEverything()
                notes.letGoOfHands()
                samples.silence()
            }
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
    @Volatile private var seenBeatOn = false
    @Volatile private var seenSounds = 0
    @Volatile private var seenOut = -1.0
    @Volatile private var seenFm1 = -1.0

    private fun publish(barOneNanos: Long, levelLeft: Float, levelRight: Float) {
        version.incrementAndGet()
        seenRunning = transport.running
        seenBpm = transport.bpm
        seenBarOne = barOneNanos
        seenMetronome = metronomeOn
        seenSound = sound
        seenBeat = transport.beat
        seenLeft = levelLeft
        seenRight = levelRight
        seenBeatOn = beatLoop.on
        seenSounds = samples.sounding
        seenOut = wayOutFrames
        seenFm1 = fm1Frames
        looper.seenBeat = transport.beatsIn
        looper.seenBehind = looper.beatsBehind(transport)
        version.incrementAndGet()
    }

    override val snapshot: EngineSnapshot
        get() {
            while (true) {
                val before = version.get()
                val copy = EngineSnapshot(
                    BeatClock(seenRunning, seenBpm, seenBarOne), seenMetronome, seenSound, seenBeat, seenLeft, seenRight, limiter.delayFrames,
                    looper.snapshot(), seenBeatOn, seenSounds, seenFm1 >= 0,
                    seenOut.takeIf { it >= 0 }?.let { it * 1e3 / SAMPLE_RATE }, seenFm1.takeIf { it >= 0 }?.let { it * 1e3 / SAMPLE_RATE },
                )
                if (before and 1 == 0 && version.get() == before) return copy
                Thread.onSpinWait()
            }
        }

    private companion object {
        const val ROOM = 480 // 10 ms

        /** A first note that is later than this would only stumble. */
        const val LATE_SECONDS = .2
        const val HAND_OVER_FRAMES = SAMPLE_RATE / 20 // 50 ms
    }
}
