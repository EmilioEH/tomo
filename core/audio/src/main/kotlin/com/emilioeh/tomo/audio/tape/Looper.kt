package com.emilioeh.tomo.audio.tape

import com.emilioeh.tomo.audio.LevelMeter
import com.emilioeh.tomo.audio.PIECE
import com.emilioeh.tomo.audio.SAMPLE_RATE
import com.emilioeh.tomo.audio.Transport
import com.emilioeh.tomo.audio.ShapedSound
import com.emilioeh.tomo.audio.bpmOf
import com.emilioeh.tomo.audio.fx.TrackFx
import com.emilioeh.tomo.audio.groove.PartScore
import com.emilioeh.tomo.audio.groove.HisKit
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.contracts.PcmSource
import java.nio.ShortBuffer
import java.util.concurrent.locks.LockSupport
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.round

/** Does what the audio thread has no time for. */
internal interface Helper {
    /** Any thread, before the first [wake]. */
    fun prepare()

    /** Audio thread. Never waits. */
    fun wake()
}

/** One quiet thread that sleeps until it is needed. */
internal class HelperThread(work: () -> Unit) : Helper {
    @Volatile private var wanted = false
    private var started = false
    private val thread = Thread({
        while (true) {
            if (wanted) {
                wanted = false
                work()
            } else {
                LockSupport.park(this)
            }
        }
    }, "tomo-tape").apply { isDaemon = true }

    @Synchronized
    override fun prepare() {
        if (!started) thread.start()
        started = true
    }

    override fun wake() {
        wanted = true
        LockSupport.unpark(thread)
    }
}

/**
 * The four loops. Where a loop is follows from the beat alone, so they can never drift apart, and a new tempo bends
 * them like a cassette. Audio thread only, except where it says otherwise.
 *
 * The engine never makes a piece of sound across a beat, so everything that starts or ends on a beat is exact.
 */
internal class Looper(private val memory: TapeMemory, helper: (() -> Unit) -> Helper = ::HelperThread) {
    private val tracks = Array(TRACKS) { Track() }
    private val recordings = arrayOf(Recording(), Recording())
    private val first = FirstRecording()
    private val helper = helper(::help)
    val bus = RecordBus()

    @Volatile var playing = false
        private set
    @Volatile var loopBars = 4
        private set
    @Volatile var zeroBeat = 0.0
        private set
    @Volatile var source = RecordSource.FM1_AND_SAMPLER
        private set
    @Volatile var changes = 0
        private set

    /** His finger is on the tape, or the loops are still coming back from where he pulled it. */
    val offBeat get() = pull != Pull.OFF

    /** His finger is on the tape. */
    val pulled get() = pull == Pull.FINGER

    /** Before the first command for the tape. Any thread but the audio thread. */
    fun prepare() = helper.prepare()

    /** Something is on its way to tape, so what is lined up in [bus] must stay as it is. */
    val busy get() = first.active || recordings.any { it.active } || tracks.any { it.overdub != Overdub.OFF }
    val recording get() = first.began || recordings.any { it.active && it.started } || tracks.any { it.overdub == Overdub.ON }

    /** The phone's own beat has been on tape for a whole round, so it now comes from there. */
    var beatIsOnTape = false
    private var beatOnTape = false
    private var beatFrames = 0L

    private enum class Overdub { OFF, PREPARING, ON, ENDING }

    private class Track {
        /** What plays. Read by whoever saves, so it is only ever a finished take. */
        @Volatile var take: Take? = null
        @Volatile var spare: Take? = null
        @Volatile var volume = 0.8f

        /** A recorded move of its slider, from 0 to 1. Below 0 there is none now. */
        var moved = -1f
        /** As he wants it, also while that still waits for its bar. */
        val wantedVolume get() = if (waiting != null) waitingVolume else volume
        val wantedMuted get() = waiting?.muted ?: muted
        val loudness get() = (if (moved >= 0) moved else volume).let { it * it * LOUDEST }
        @Volatile var muted = false

        /** What he asked for at the next bar, and how loud it is then. */
        @Volatile var waiting: WaitingMute? = null
        var waitingVolume = 0f

        /** Where it is read from while his finger bends or rolls it. */
        val reading = Reading()

        /** Muted, or another one is the only one to be heard. Audio thread only. */
        var silent = false
        @Volatile var times = 1f
        @Volatile var noRoom = false

        /** The layer being recorded. It plays already, but cannot be saved yet. */
        @Volatile var layer: Take? = null
        @Volatile var overdub = Overdub.OFF
        @Volatile var waitsForSaving = false
        var layerWait = 0
        var layerFade = 0f

        // For the helper: it takes the order, puts the tape in ready, and only then clears wanted.
        @Volatile var wanted = NOTHING
        var wantedFrames = 0
        @Volatile var ready: Reel? = null
        @Volatile var copy: Take? = null
        @Volatile var refused = false

        // Where it plays.
        var from: Take? = null
        var position = 0.0
        var loud = 0f
        var fade = 1f
        var fadeStep = 0f
        var oldTake: Take? = null
        var oldPosition = 0.0
        var oldStep = 0.0
        var oldLeft = 0

        val sounding: Take? get() = layer ?: take
    }

    // ---- what he asks for

    /** True when the tape has to start by itself, with a count-in. */
    fun tap(index: Int, transport: Transport): Boolean {
        val track = tracks.getOrNull(index) ?: return false
        if (first.waiting) cancelFirst()
        val recording = recordings.firstOrNull { it.track == index }
        when {
            track.overdub != Overdub.OFF -> setOverdub(index, false)
            recording == null && track.take == null -> return arm(index, transport)
            recording == null || track.take != null -> track.muted = !track.muted
            recording.started || transport.beatsIn >= recording.startBeat -> {
                val bars = ceil((transport.beatsIn - recording.startBeat) / 4 - 1e-6).coerceAtLeast(1.0)
                recording.endBeat = minOf(recording.endBeat, recording.startBeat + bars * 4)
            }
            else -> cancel(recording)
        }
        return false
    }

    private fun arm(index: Int, transport: Transport): Boolean {
        // One at a time: whatever still waits gives way, and what is recording goes on to its end.
        recordings.forEach { if (it.active && !it.started && transport.beatsIn < it.startBeat) cancel(it) }
        val free = recordings.firstOrNull { !it.active } ?: return false
        val track = tracks[index]
        track.noRoom = false
        val fresh = !playing
        if (fresh) {
            playing = true
            zeroBeat = if (transport.running) nextBar(transport.beatsIn) else 0.0
        } else if (!notesThere && tracks.all { it.take == null } && recordings.none { it.active }) {
            zeroBeat = nextBar(transport.beatsIn)
        }
        val beats = laneBeats(track).toInt()
        val now = maxOf(if (transport.running) transport.beatsIn else -4.0, recordings.maxOf { if (it.active) it.endBeat - 1e-3 else -4.0 })
        // Later than the loop that is recording now, and never closer than the next beat.
        val rounds = ceil((maxOf(now, zeroBeat) - zeroBeat) / beats - 1e-6)
        var start = zeroBeat + rounds * beats
        while (start < now + 1e-6) start += beats
        // From standstill the clock still shows where it stopped, which would look like recording already.
        if (!transport.running) seenBeat = -4.0
        free.arm(index, start, beats)
        track.wantedFrames = beats * round(transport.framesPerBeat).toInt()
        order(track, BLANK)
        return fresh && !transport.running
    }

    /** Waits for the first sound of an empty jam. False when this jam is not empty, or goes round already. */
    fun armFirst(index: Int, transport: Transport): Boolean {
        val track = tracks.getOrNull(index) ?: return false
        if (playing || transport.running || !nothingThere) return false
        if (first.waiting) cancelFirst()
        track.noRoom = false
        track.muted = false
        first.arm(index)
        track.wantedFrames = FirstRecording.FRAMES
        order(track, BLANK)
        return true
    }

    /** The first recording waits or runs, so a tap on any track ends it. */
    val firstWaits get() = first.waiting
    val firstIsFull get() = first.full

    private fun cancelFirst() {
        if (first.active) first.cancel()
    }

    /**
     * He stopped the first recording. [under] is how many frames a sound of his is on its way to tape. False when there
     * was nothing yet. Otherwise the jam goes round, [firstBeat] beats in, with [firstPace] frames to a beat.
     */
    fun endFirst(under: Int): Boolean {
        if (!first.waiting) return false
        if (!first.began) {
            cancelFirst()
            return false
        }
        val track = tracks[first.track]
        val since = first.stop(under)
        val take = first.take!!
        firstPace = take.framesPerBeat
        firstBeat = since / take.framesPerBeat.toDouble()
        track.take = take
        track.times = 1f
        loopBars = maxOf(2, take.bars)
        playing = true
        zeroBeat = 0.0
        return true
    }

    var firstBeat = 0.0
        private set
    var firstPace = 0
        private set

    private fun nextBar(beat: Double) = zeroOf(ceil(beat / 4 - 1e-6) * 4).let { if (it - beat < 1) it + 4 else it }
    private fun zeroOf(beat: Double) = if (beat == 0.0) 0.0 else beat // no minus zero

    private fun cancel(recording: Recording) {
        recording.take?.reel?.users?.decrementAndGet()
        recording.clear()
        if (nothingThere) playing = false
    }

    private val nothingThere get() = !notesThere && tracks.all { it.take == null && it.layer == null } && recordings.none { it.active }

    /** Some part has notes, so there is something to play and to stay in line with even without a recording. */
    var notesThere = false

    /** A track, his sounds, or [EVERYTHING]. */
    @Volatile var only = EVERYTHING
    private fun leftOut(index: Int) = notTheOnly(index) || turnLeavesOut(index)
    private fun notTheOnly(index: Int) = only != EVERYTHING && only != index

    /** Tomo's turn, see [TakeTurn]. */
    @Volatile var turn: TakeTurn? = null
    @Volatile private var turnIsOn = false
    private fun turnLeavesOut(index: Int) = turnIsOn && turn?.keeps(index) == false

    /** At the start of each piece, before anything of it is made. */
    fun turnTo(transport: Transport) {
        val bpm = transport.bpm
        for (track in tracks) {
            val waiting = track.waiting ?: continue
            if (!playing || waiting.isDue(transport.beatsIn, bpm)) land(track, waiting)
        }
        val now = turn
        if (now == null) { turnIsOn = false; return }
        if (!playing || now.isOver(transport.beatsIn, bpm)) {
            turn = null
            turnIsOn = false
        } else turnIsOn = now.isOn(transport.beatsIn, bpm)
    }

    private fun land(track: Track, waiting: WaitingMute) {
        track.volume = track.waitingVolume
        track.muted = waiting.muted
        track.waiting = null
    }

    /** At [beat], or at once when nothing plays. */
    fun setAt(index: Int, volume: Float, waiting: WaitingMute) {
        val track = tracks.getOrNull(index) ?: return
        track.waitingVolume = if (volume.isNaN()) track.volume else volume.coerceIn(0f, 1f)
        if (playing) track.waiting = waiting else land(track, waiting)
    }

    fun forgetAt(index: Int) {
        tracks.getOrNull(index)?.waiting = null
    }

    fun hold(index: Int, bend: Float, roll: Float) {
        val reading = tracks.getOrNull(index)?.reading ?: return
        reading.bend.target = bend
        reading.roll = roll
    }

    fun volumeOf(index: Int): Float = tracks[index].loudness

    /** His own slider stays where it is, for when the move is over. */
    fun move(index: Int, volume: Float) {
        tracks[index].moved = volume
    }

    /** How loud the notes of a part are now. A recording takes their place, from its first beat on. */
    fun partLoudness(index: Int): Float = if (leftOut(index) || isTakenOver(index)) 0f else volumeOf(index)

    /** The same for his own sounds among the notes of a Drums part: they stop with it, and are as loud as the Samples track. */
    fun soundsLoudness(index: Int): Float =
        if (notTheOnly(index) && only != HIS_SOUNDS || turnLeavesOut(index) && turnLeavesOut(HIS_SOUNDS) || isTakenOver(index) || tracks[HIS_SOUNDS].muted) 0f else volumeOf(HIS_SOUNDS)

    private fun isTakenOver(index: Int): Boolean {
        val track = tracks[index]
        if (track.muted || track.sounding != null) return true
        for (recording in recordings) if (recording.track == index && recording.active && seenBeat >= recording.startBeat) return true
        return false
    }

    /** False when there is nothing to play. */
    fun play(transport: Transport): Boolean {
        if (playing) return false
        if (nothingThere) return false
        playing = true
        zeroBeat = if (transport.running) nextBar(transport.beatsIn) else 0.0
        return true
    }

    /** Goes round although there may be nothing to play yet. False when it does already. */
    fun begin(transport: Transport): Boolean {
        if (playing) return false
        playing = true
        zeroBeat = if (transport.running) nextBar(transport.beatsIn) else 0.0
        return true
    }

    /** Goes round with [bars] as if it had begun by itself at beat 0. */
    fun goRound(bars: Int) {
        cancelFirst()
        loopBars = maxOf(2, bars)
        playing = true
        zeroBeat = 0.0
    }

    /** The FM-1 said Start: from bar 1, whatever was going on. */
    fun startAtZero() {
        cancelFirst()
        if (nothingThere) return
        playing = true
        startAt(0.0)
    }

    /** Moves where the loops begin. What waits to record moves along. */
    fun startAt(beat: Double) {
        for (recording in recordings) if (recording.active && !recording.started) {
            val beats = recording.endBeat - recording.startBeat
            recording.startBeat = beat
            while (recording.startBeat < seenBeat) recording.startBeat += beats
            recording.endBeat = recording.startBeat + beats
        }
        zeroBeat = beat
    }

    fun stop() {
        if (first.waiting) cancelFirst()
        if (!playing) return
        for (recording in recordings) if (recording.active) {
            if (recording.started && recording.take != null) finish(recording, early = true) else cancel(recording)
        }
        tracks.forEach { if (it.overdub != Overdub.OFF) endLayer(it) }
        playing = false
        pull = Pull.OFF
        beatFrames = 0
    }

    fun setOverdub(index: Int, on: Boolean) {
        val track = tracks.getOrNull(index) ?: return
        when {
            on && track.overdub == Overdub.OFF && track.take?.finished == true && playing -> {
                track.overdub = Overdub.PREPARING
                track.muted = false
                track.noRoom = false
                val old = track.spare
                track.spare = null
                old?.reel?.users?.decrementAndGet()
                track.wantedFrames = track.take!!.frames
                order(track, COPY)
            }
            !on && track.overdub == Overdub.PREPARING -> {
                track.overdub = Overdub.OFF
                track.waitsForSaving = false
            }
            !on && track.overdub == Overdub.ON -> {
                track.overdub = Overdub.ENDING
                track.layerWait = bus.delay
            }
        }
    }

    fun undo(index: Int) {
        val track = tracks.getOrNull(index) ?: return
        if (first.track == index) {
            if (first.waiting) cancelFirst()
            return // its last moments come first
        }
        recordings.firstOrNull { it.track == index }?.let {
            cancel(it)
            return
        }
        if (track.overdub != Overdub.OFF) endLayer(track)
        if (track.take == null && track.spare == null) return
        val back = track.spare
        track.spare = track.take
        track.take = back
        track.muted = false
        changes++
    }

    fun clear(index: Int) {
        val track = tracks.getOrNull(index) ?: return
        if (first.track == index) {
            if (first.waiting) cancelFirst() else first.forget()
        }
        recordings.firstOrNull { it.track == index }?.let(::cancel)
        if (track.overdub != Overdub.OFF) endLayer(track)
        val had = track.take != null || track.spare != null
        listOfTwo(track.take, track.spare)
        track.take = null
        track.spare = null
        track.muted = false
        track.noRoom = false
        if (had) changes++
        if (nothingThere) playing = false
    }

    private fun listOfTwo(a: Take?, b: Take?) {
        a?.reel?.users?.decrementAndGet()
        b?.reel?.users?.decrementAndGet()
    }

    fun set(index: Int, volume: Float, muted: Boolean) {
        val track = tracks.getOrNull(index) ?: return
        if (!volume.isNaN()) track.volume = volume.coerceIn(0f, 1f)
        track.muted = muted
        track.waiting = null // his newest word counts
    }

    fun setLoopBars(bars: Int) {
        if (bars != 2 && bars != 4 && bars != 8 && bars != 16) return
        if (first.active || recordings.any { it.active }) return // its length is settled
        loopBars = bars
    }

    fun setLength(index: Int, times: Float) {
        val track = tracks.getOrNull(index) ?: return
        if (times != .5f && times != 1f && times != 2f || recordings.any { it.track == index }) return
        track.times = times
    }

    fun setSource(source: RecordSource) {
        this.source = source
    }

    fun put(order: PutTake) {
        clear(order.track)
        val track = tracks.getOrNull(order.track) ?: return
        track.take = order.take
        track.volume = order.volume
        track.muted = order.muted
        track.times = order.times
    }

    private fun laneBeats(track: Track): Double = (loopBars * track.times).coerceIn(1f, MOST_BARS.toFloat()) * 4.0

    // ---- each piece of sound

    /**
     * Call first for every piece. [heard] says which of the sources are loud enough to count as having made the loop,
     * and [beat] whether the phone's own beat is on.
     */
    fun record(transport: Transport, frames: Int, phoneLoud: Boolean, fm1Loud: Boolean, beat: Boolean) {
        // Three frames from the piece before, so the curve between frames has something to stand on.
        for (i in 0 until HISTORY) {
            left[i] = left[lastFrames + i]
            right[i] = right[lastFrames + i]
        }
        bus.take(left, right, HISTORY, frames)
        lastFrames = frames
        if (first.active) recordFirst(frames, phoneLoud, fm1Loud)
        if (!playing) return
        val pace = transport.framesPerBeat
        val now = transport.beatsIn
        val then = now - bus.delay / pace // the beat that the first of these frames belongs to
        val near = 0.6 / pace

        for (recording in recordings) {
            if (!recording.active) continue
            val track = tracks[recording.track]
            if (recording.take == null) collect(recording, track, transport)
            val take = recording.take
            if (take == null) {
                if (now + near >= recording.startBeat) {
                    // No tape yet, so it begins a round later. Without room it never will.
                    val beats = recording.endBeat - recording.startBeat
                    recording.startBeat += beats
                    recording.endBeat += beats
                }
                continue
            }
            val from = (then - recording.startBeat) * take.framesPerBeat
            write(from, take.framesPerBeat / pace, frames) { frame, l, r -> recording.put(frame, l, r) }
            if (now + near >= recording.startBeat && now < recording.endBeat) {
                if (phoneLoud) take.hasPhone = true
                if (fm1Loud) take.hasFm1 = true
                if (beat) beatOnTape = true
            }
            if (now + near >= recording.endBeat && track.take !== take) {
                publish(recording, track)
                if (beatOnTape) beatIsOnTape = true
                beatOnTape = false
            }
            if (then + near >= recording.endBeat) finish(recording, early = false)
        }
        for (track in tracks) if (track.overdub != Overdub.OFF) layer(track, then, pace, frames, phoneLoud, fm1Loud, beat)
    }

    private fun recordFirst(frames: Int, phoneLoud: Boolean, fm1Loud: Boolean) {
        val track = tracks[first.track]
        if (first.needsTape) {
            if (track.wanted != NOTHING) return
            val reel = track.ready
            track.ready = null
            if (reel == null || reel.frames < FirstRecording.FRAMES) {
                reel?.users?.decrementAndGet()
                track.noRoom = true
                cancelFirst()
                return
            }
            first.use(reel)
        }
        if (phoneLoud) first.hasPhone = true
        if (fm1Loud) first.hasFm1 = true
        if (first.put(left, right, HISTORY, frames)) changes++
    }

    /** From here on it plays. Its last few milliseconds are still on their way to tape. */
    private fun publish(recording: Recording, track: Track) {
        val take = recording.take ?: return
        val recorded = ((recording.endBeat - recording.startBeat) / 4 + 0.5).toInt()
        var bars = 1
        while (bars < recorded) bars *= 2
        if (bars < take.bars) take.shorten(bars)
        track.take = take
        track.muted = false
    }

    private fun finish(recording: Recording, early: Boolean) {
        val take = recording.take ?: return
        val track = tracks[recording.track]
        if (track.take !== take) {
            if (early) recording.endBeat = recording.startBeat + ceil((lastBeat - recording.startBeat) / 4 - 1e-6).coerceIn(1.0, take.bars.toDouble()) * 4
            publish(recording, track)
        }
        recording.finish(early)
        take.finished = true
        recording.clear()
        changes++
    }

    private var lastBeat = 0.0

    private fun collect(recording: Recording, track: Track, transport: Transport) {
        if (track.wanted != NOTHING) return
        val reel = track.ready
        track.ready = null
        if (reel != null && reel.frames < track.wantedFrames) {
            reel.users.decrementAndGet() // for an order that he took back
            order(track, BLANK)
        } else if (reel != null) {
            val beats = (recording.endBeat - recording.startBeat).toInt()
            recording.take = Take(reel, track.wantedFrames / beats, beats / 4)
        } else if (track.refused) {
            track.refused = false
            track.noRoom = true
            cancel(recording)
        }
    }

    private fun layer(track: Track, then: Double, pace: Double, frames: Int, phoneLoud: Boolean, fm1Loud: Boolean, beat: Boolean) {
        if (track.overdub == Overdub.PREPARING) {
            if (track.wanted != NOTHING) return
            val copy = track.copy
            track.copy = null
            if (copy == null) {
                track.overdub = Overdub.OFF
                track.noRoom = true
                return
            }
            track.layer = copy
            track.overdub = Overdub.ON
            track.layerWait = bus.delay // what was played before he asked for it stays off the tape
            track.layerFade = 0f
            beatFrames = 0
        }
        val take = track.layer ?: return
        val ending = track.overdub == Overdub.ENDING
        if (track.layerWait > 0) track.layerWait -= frames
        val target = if (ending == (track.layerWait > 0)) 1f else 0f
        val step = target.compareTo(track.layerFade) / Take.FADE.toFloat()
        val lane = laneBeats(track).toLong() * take.framesPerBeat
        var loud = track.layerFade
        if (loud > 0 || target > 0) {
            val from = (then - zeroBeat) * take.framesPerBeat
            write(from, take.framesPerBeat / pace, frames) { frame, l, r ->
                loud = (loud + step).coerceIn(0f, 1f)
                if (loud > 0) take.add((frame.mod(lane) % take.frames).toInt(), l * loud, r * loud)
            }
            if (phoneLoud) take.hasPhone = true
            if (fm1Loud) take.hasFm1 = true
            if (beat && !ending) {
                beatFrames += frames
                if (beatFrames >= take.frames * pace / take.framesPerBeat) {
                    beatIsOnTape = true
                    beatFrames = 0
                }
            }
        }
        track.layerFade = loud
        if (ending && track.layerWait <= 0 && loud <= 0f) endLayer(track)
    }

    private fun endLayer(track: Track) {
        val layer = track.layer
        track.layer = null
        track.overdub = Overdub.OFF
        track.waitsForSaving = false
        beatFrames = 0
        if (layer == null) return
        track.spare = track.take
        track.take = layer
        changes++
    }

    private val left = FloatArray(HISTORY + MOST_FRAMES)
    private val right = FloatArray(HISTORY + MOST_FRAMES)
    private var lastFrames = 0

    /**
     * Gives [put] every whole tape frame that falls into this piece. The first frame of the piece lies at [from], and
     * each one moves the tape by [step]. When both are whole, every frame goes to tape just as it is.
     */
    private inline fun write(from: Double, step: Double, frames: Int, put: (Long, Float, Float) -> Unit) {
        val whole = round(from)
        if (abs(step - 1) < 1e-9 && abs(from - whole) < 1e-3) {
            val first = whole.toLong()
            for (i in 0 until frames) put(first + i, left[HISTORY + i], right[HISTORY + i])
            return
        }
        // Two frames late, because the curve needs one frame ahead.
        val start = from - 2 * step
        val end = start + frames * step
        var frame = ceil(start).toLong()
        while (frame < end) {
            val at = ((frame - start) / step).coerceIn(0.0, frames - 1e-6)
            val i = at.toInt() + 1
            val t = (at - at.toInt()).toFloat()
            put(
                frame,
                com.emilioeh.tomo.audio.curve(left[i - 1], left[i], left[i + 1], left[i + 2], t),
                com.emilioeh.tomo.audio.curve(right[i - 1], right[i], right[i + 1], right[i + 2], t),
            )
            frame++
        }
    }

    // ---- playing

    private enum class Pull { OFF, RETURNING, FINGER }
    private var pull = Pull.OFF
    private var tapeSpeed = 1.0
    private var tapeBeat = 0.0
    private var returnLeft = 0

    private fun comeBack(transport: Transport) {
        pull = Pull.RETURNING
        returnLeft = RETURN_FRAMES
        // Ahead by just as much as it loses while it speeds up, so it arrives exactly on the beat.
        tapeBeat = transport.beatsIn + RETURN_FRAMES * (1 - tapeSpeed) / 2 / transport.framesPerBeat
    }

    // Where his finger is, on the transport's count, and how fast it went the last time it moved.
    private var fingerFrom = 0.0
    private var fingerBeat = 0.0
    private var fingerSpeed = 0.0
    private var fingerStill = 0

    /** His finger holds the tape and has pulled it this far. */
    fun pull(beats: Double, transport: Transport) {
        if (beats.isNaN() || !playing) return
        if (pull != Pull.FINGER) {
            if (transport.beatsIn < zeroBeat) return
            if (pull == Pull.OFF) {
                tapeBeat = transport.beatsIn
                tapeSpeed = 1.0
            }
            pull = Pull.FINGER
            fingerFrom = tapeBeat - beats
            fingerBeat = tapeBeat
            fingerSpeed = 0.0
            fingerStill = 0
            return
        }
        val to = fingerFrom + beats
        if (fingerStill > 0) {
            // His finger is reported some hundred times a second. In between, the tape goes on the way it went.
            val now = (to - fingerBeat) * transport.framesPerBeat / minOf(fingerStill, LOST)
            fingerSpeed += (now - fingerSpeed) * .5
        }
        fingerBeat = to
        fingerStill = 0
    }

    fun letGo(transport: Transport) {
        if (pull == Pull.FINGER) comeBack(transport)
    }

    /** How far the tape is behind the beat, below zero when it is ahead. */
    fun beatsBehind(transport: Transport): Double = if (pull == Pull.OFF) 0.0 else transport.beatsIn - tapeBeat

    /** A piece may not be longer than this, so that the loops are back on the beat to the very frame. */
    val framesToNextChange: Int get() = if (pull == Pull.RETURNING) returnLeft else Int.MAX_VALUE

    /** The tape's speed at the start of the next piece: 1, but for his finger. */
    val speed: Double get() = if (pull == Pull.OFF) 1.0 else tapeSpeed

    /** How much softer a slow tape is at the start of the next piece. */
    val slowLoudness: Float get() = minOf(1.0, abs(speed) * SOFTER_WHEN_SLOW).toFloat()

    /** How much [speed] changes with every frame of a piece this long. */
    fun faster(frames: Int, pace: Double): Double = when (pull) {
        Pull.OFF -> 0.0
        Pull.RETURNING -> (1 - tapeSpeed) / returnLeft
        Pull.FINGER -> {
            val moving = fingerStill < LOST
            val there = fingerBeat - tapeBeat + if (moving) fingerSpeed * fingerStill / pace else 0.0
            val wanted = ((if (moving) fingerSpeed else 0.0) + there * pace / FOLLOW).coerceIn(-FASTEST, FASTEST)
            (wanted - tapeSpeed) * minOf(1.0, frames / HEAVY) / frames
        }
    }

    /** Adds the loops to both. */
    fun render(transport: Transport, toLeft: FloatArray, toRight: FloatArray, frames: Int, fx: TrackFx? = null, meter: LevelMeter? = null) {
        lastBeat = transport.beatsIn
        val pace = transport.framesPerBeat
        val speed = speed
        val faster = faster(frames, pace)
        val beat = if (pull == Pull.OFF) transport.beatsIn else tapeBeat
        for (index in 0 until TRACKS) tracks[index].let { it.silent = it.muted || leftOut(index) }
        transportIsIn = pull != Pull.OFF && transport.beatsIn >= zeroBeat - 1e-4 // he may pull it back past bar 1
        for (index in 0 until TRACKS) {
            val track = tracks[index]
            if (fx == null || !fx.isActive(index) || (track.sounding == null && track.from == null && track.oldTake == null)) {
                play(track, beat, speed / pace, faster / pace, speed, faster, toLeft, toRight, frames, meter?.of(index))
                continue
            }
            ownLeft.fill(0f, 0, frames)
            ownRight.fill(0f, 0, frames)
            play(track, beat, speed / pace, faster / pace, speed, faster, ownLeft, ownRight, frames, meter?.of(index))
            fx.color(index, TrackFx.AS_SOUND, ownLeft, ownRight, frames)
            for (i in 0 until frames) {
                toLeft[i] += ownLeft[i]
                toRight[i] += ownRight[i]
            }
        }
        if (pull != Pull.OFF) {
            tapeBeat += (speed * frames + faster * frames * (frames - 1) / 2) / pace
            tapeSpeed = (speed + faster * frames).coerceIn(-FASTEST, FASTEST)
            if (pull == Pull.FINGER) fingerStill += frames
            if (pull == Pull.RETURNING) {
                returnLeft -= frames
                if (returnLeft <= 0) {
                    pull = Pull.OFF
                    tapeSpeed = 1.0
                }
            }
        }
    }

    private var transportIsIn = false
    private val ownLeft = FloatArray(PIECE)
    private val ownRight = FloatArray(PIECE)

    private fun play(track: Track, beat: Double, beatStep: Double, beatFaster: Double, speed: Double, faster: Double, toLeft: FloatArray, toRight: FloatArray, frames: Int, mono: FloatArray?) {
        val take = track.sounding?.takeIf { playing && (beat >= zeroBeat - 1e-4 || transportIsIn) }
        var step = 0.0
        var stepFaster = 0.0
        var at = 0.0
        if (take != null) {
            step = beatStep * take.framesPerBeat
            stepFaster = beatFaster * take.framesPerBeat
            if (pull == Pull.OFF && abs(step - 1) < 1e-9) step = 1.0
            val lane = laneBeats(track)
            at = ((beat - zeroBeat).mod(lane) * take.framesPerBeat).let { if (step == 1.0 && abs(it - round(it)) < 1e-3) round(it) else it } % take.frames
        }
        if (take !== track.from || (take != null && far(at, track.position, take.frames))) {
            // Somewhere else on the tape, or another tape: the old spot fades out while the new one fades in.
            if (track.from != null && track.loud > 0) {
                track.oldTake = track.from
                track.oldPosition = track.position
                track.oldStep = step.takeIf { it > 0 } ?: 1.0
                track.oldLeft = Take.FADE
            }
            // Coming out of silence, a first beat should not be softened, so that takes only a millisecond.
            if (track.from == null) track.loud = if (track.silent) 0f else track.loudness
            track.from = take
            track.fade = 0f
            track.fadeStep = if (track.oldLeft > 0) 1f / Take.FADE else 1f / (Take.FADE / 10)
        }
        val old = track.oldTake
        if (old != null) {
            for (i in 0 until minOf(frames, track.oldLeft)) {
                val loud = track.loud * track.oldLeft / Take.FADE * minOf(1.0, abs(speed + faster * i) * SOFTER_WHEN_SLOW).toFloat()
                toLeft[i] += loud * old.between(track.oldPosition, 0)
                toRight[i] += loud * old.between(track.oldPosition, 1)
                track.oldPosition += track.oldStep
                if (track.oldPosition >= old.frames) track.oldPosition -= old.frames
                track.oldLeft--
            }
            if (track.oldLeft <= 0) track.oldTake = null
        }
        val target = if (take == null || track.silent) 0f else track.loudness
        val reading = track.reading
        if (take == null) {
            if (track.oldTake == null) track.loud = 0f
            reading.stop()
            return
        }
        var loud = track.loud
        var position = at
        reading.begin(take, at, frames)
        for (i in 0 until frames) {
            loud += (target - loud) * GLIDE
            var now = loud * minOf(1.0, abs(speed + faster * i) * SOFTER_WHEN_SLOW).toFloat()
            if (track.fade < 1) {
                track.fade = minOf(1f, track.fade + track.fadeStep)
                now *= track.fade
            }
            val elsewhere = reading.on
            if (elsewhere) reading.read(take, position, step)
            if (now > 1e-6f) {
                val l = now * if (elsewhere) reading.left else take.between(position, 0)
                val r = now * if (elsewhere) reading.right else take.between(position, 1)
                toLeft[i] += l
                toRight[i] += r
                if (mono != null) mono[i] += l + r
            }
            position += step
            step += stepFaster
            if (position >= take.frames) position -= take.frames else if (position < 0) position += take.frames
        }
        if (abs(target - loud) < 1e-5f) loud = target
        track.loud = loud
        track.position = position
    }

    private fun far(a: Double, b: Double, around: Int): Boolean {
        val off = abs(a - b)
        return minOf(off, around - off) > 1.5
    }

    // ---- the helper's side

    private fun order(track: Track, what: Int) {
        track.refused = false
        track.wanted = what
        helper.wake()
    }

    private fun help() {
        for (track in tracks) when (track.wanted) {
            BLANK -> {
                track.ready?.users?.decrementAndGet() // nobody came for it
                val reel = memory.take(track.wantedFrames)
                track.ready = reel
                track.refused = reel == null
                track.wanted = NOTHING
            }
            COPY -> copy(track)
        }
    }

    private fun copy(track: Track) {
        val from = track.take
        var reel: Reel? = null
        if (from != null) {
            while (true) {
                reel = memory.take(from.frames)
                // Only saving can be in the way of the tape it needs, and that ends soon.
                if (reel != null || !beingSaved || track.overdub != Overdub.PREPARING) break
                track.waitsForSaving = true
                Thread.sleep(20)
            }
            track.waitsForSaving = false
        }
        track.copy?.reel?.users?.decrementAndGet() // nobody came for it
        track.copy = if (from == null || reel == null) null else Take(reel, from.framesPerBeat, from.bars).also { to ->
            to.finished = true
            val source = from.reel.pcm.duplicate()
            source.position(0).limit(from.frames * 2)
            to.reel.pcm.duplicate().put(source)
            from.peaks.copyInto(to.peaks)
            to.hasPhone = from.hasPhone
            to.hasFm1 = from.hasFm1
        }
        track.wanted = NOTHING
    }

    // ---- saving and loading, from any thread but the audio thread

    @Volatile private var saves = 0
    private val beingSaved get() = saves > 0

    fun freeze(notes: List<PartScore?>, sounds: List<PartSound>, onPhone: List<Boolean> = List(TRACKS) { true }, samples: List<SampleEdits?> = emptyList(), shaped: List<ShapedSound?> = emptyList(), kits: List<HisKit?> = emptyList()): FrozenTracks {
        val frozen = tracks.indices.mapNotNull { index ->
            val track = tracks[index]
            val take = keep(track) ?: return@mapNotNull null
            FrozenTrack(index, TakeSource(take), take.bars, bpmOf(take.framesPerBeat.toDouble()), track.wantedVolume, track.wantedMuted, track.times, take)
        }
        synchronized(memory) { saves++ }
        val parts = notes.mapIndexed { index, score -> FrozenPart(score, sounds[index], tracks[index].wantedVolume, tracks[index].wantedMuted, onPhone.getOrElse(index) { true }, shaped.getOrNull(index), kits.getOrNull(index)) }
        return FrozenTracks(loopBars, frozen, parts, samples, only) {
            frozen.forEach { it.take.reel.users.decrementAndGet() }
            synchronized(memory) { saves-- }
        }
    }

    /** The loop of [from] for the empty track [to]. Null when there is none. */
    fun copyFor(from: Int, to: Int): PutTake? {
        val track = tracks.getOrNull(from) ?: return null
        if (to !in tracks.indices || to == from) return null
        val take = keep(track) ?: return null
        return PutTake(to, take, track.wantedVolume, track.wantedMuted, track.times)
    }

    private fun keep(track: Track): Take? {
        while (true) {
            val take = track.take ?: return null
            val users = take.reel.users
            val now = users.get()
            if (now <= 0 || !users.compareAndSet(now, now + 1)) continue
            if (track.take === take) {
                var patience = 100
                while (!take.finished && patience-- > 0) Thread.sleep(5)
                return take
            }
            users.decrementAndGet() // it was swapped at that very moment
        }
    }

    /** Null when there is no room for it. */
    fun takeFrom(source: PcmSource, bars: Int, bpm: Double, hasPhone: Boolean, hasFm1: Boolean): Take? {
        val framesPerBeat = com.emilioeh.tomo.audio.framesPerBeatAt(bpm)
        val sane = bars.takeIf { it in 1..MOST_BARS } ?: return null
        val reel = memory.take(sane * 4 * framesPerBeat) ?: return null
        val take = Take(reel, framesPerBeat, sane)
        val wide = source.channels.coerceAtLeast(1)
        val block = ShortBuffer.allocate(4_096 * wide)
        var at = 0
        while (at < take.frames) {
            block.clear()
            val got = source.read(at, block, minOf(4_096, take.frames - at))
            if (got <= 0) break
            for (i in 0 until got) {
                reel.pcm.put((at + i) * 2, block.get(i * wide))
                reel.pcm.put((at + i) * 2 + 1, block.get(i * wide + if (wide > 1) 1 else 0))
            }
            at += got
        }
        take.findPeaks()
        take.finished = true
        take.hasPhone = hasPhone
        take.hasFm1 = hasFm1
        return take
    }

    fun snapshot(): TapeSnapshot {
        val loops = tracks.mapIndexed { index, track ->
            val recording = recordings.firstOrNull { it.track == index }
            val take = recording?.take ?: track.sounding
            val isFirst = first.track == index && first.waiting
            LoopSnapshot(
                state = when {
                    track.waitsForSaving -> LoopState.SAVING
                    isFirst -> if (first.began) LoopState.RECORDING else LoopState.WAITING
                    recording != null && track.take == null -> if (recording.started || seenBeat >= recording.startBeat) LoopState.RECORDING else LoopState.WAITING
                    track.take == null -> if (track.noRoom) LoopState.NO_ROOM else LoopState.EMPTY
                    track.overdub == Overdub.ON || track.overdub == Overdub.PREPARING -> LoopState.RECORDING
                    track.muted -> LoopState.MUTED
                    else -> LoopState.PLAYING
                },
                bars = track.sounding?.bars ?: 0,
                times = track.times,
                volume = track.volume,
                muted = track.muted,
                overdub = track.overdub == Overdub.ON || track.overdub == Overdub.PREPARING,
                canUndo = track.spare != null || track.take != null || track.layer != null,
                hasPhone = take?.hasPhone ?: false,
                hasFm1 = take?.hasFm1 ?: false,
                peaks = take?.peaks,
                fromBeat = recording?.startBeat ?: 0.0,
                untilBeat = recording?.endBeat ?: 0.0,
                firstSeconds = if (isFirst) first.seconds else null,
                waiting = track.waiting,
            )
        }
        return TapeSnapshot(playing, loopBars, zeroBeat, source, loops, changes, pulled, seenBehind, only, turn, turnIsOn)
    }

    /** What the audio thread is making now, for [snapshot]. */
    @Volatile var seenBeat = 0.0
    @Volatile var seenBehind = 0.0

    private companion object {
        const val DRUMS = 0
        const val NOTHING = 0
        const val BLANK = 1
        const val COPY = 2
        const val HISTORY = 3
        const val MOST_FRAMES = 256
        const val RETURN_FRAMES = SAMPLE_RATE / 5

        /** As fast as a tape goes under his finger, either way. */
        const val FASTEST = 6.0

        /** The tape is this many frames behind his finger, and as heavy as this. Together they swallow every jerk. */
        const val FOLLOW = SAMPLE_RATE * .04
        const val HEAVY = SAMPLE_RATE * .01

        /** After so many frames without news his finger stands still: 25 ms. */
        const val LOST = SAMPLE_RATE / 40
        const val GLIDE = 0.004f // about 5 ms
        const val SOFTER_WHEN_SLOW = 4.0

        /** All the way up is a little louder than it was played; the slider's 0.8 is just as loud. */
        const val LOUDEST = 1 / 0.64f
    }
}

/** The part of a reel that holds a take. */
internal class TakeSource(private val take: Take) : PcmSource {
    override val channels = 2
    override val frames get() = take.frames
    override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
        val count = minOf(frameCount, take.frames - startFrame, dest.remaining() / 2)
        if (startFrame < 0 || count <= 0) return 0
        val from = take.reel.pcm.duplicate()
        from.position(startFrame * 2).limit((startFrame + count) * 2)
        dest.put(from)
        return count
    }
}
