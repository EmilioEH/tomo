package com.emilioeh.tomo.audio.tape

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.audio.groove.HisKit
import com.emilioeh.tomo.audio.ShapedSound
import com.emilioeh.tomo.audio.groove.PartScore
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.contracts.PcmSource

const val TRACKS = 8
const val MOST_BARS = 16

/** What a big loop pad does: record when empty, stop recording while it records, and mute or unmute when it plays. */
data class TapTrack(val track: Int) : EngineCommand

/** Starts all loops at bar 1, or stops them. Stopping keeps a recording that had begun. */
data class SetTapePlaying(val playing: Boolean) : EngineCommand

/** Starts the jam even when it is still empty, so that he can tap or play along. [countIn] gives him a bar to get ready. */
data class StartJam(val countIn: Boolean) : EngineCommand

/** Stops the loops at [beat] on the transport's clock, to the very frame: the end of a song. Infinity takes that back, and so does anything else that stops them. */
data class StopTapeAt(val beat: Double) : EngineCommand

/**
 * For an empty jam that stands still: the recording waits for the first sound, and [TapTrack] ends it. How long he played
 * makes the loop's bars and the tempo, and it goes round at once.
 */
data class RecordFirst(val track: Int) : EngineCommand

/** The jam goes round with this tempo and length as if bar 1 had been at [barOneNanos], the time on the phone's clock when he touched it. */
data class GoRound(val bpm: Double, val bars: Int, val barOneNanos: Long, val oneIsPlayed: Boolean) : EngineCommand

/** His finger is on the tape and has pulled it [beats] further since it came down, or back when below zero. */
data class PullTape(val beats: Double) : EngineCommand

/** The loops jump back in on the beat. */
data object LetGoOfTape : EngineCommand

/** Adds what is played now on top of a loop, round after round, until it is turned off. */
data class SetOverdub(val track: Int, val on: Boolean) : EngineCommand

/** Back to how the loop was before the last recording on it, and with a second one, forward again. */
data class Undo(val track: Int) : EngineCommand
data class ClearTrack(val track: Int) : EngineCommand
data class SetTrack(val track: Int, val volume: Float, val muted: Boolean) : EngineCommand

/** Only this one is heard: a track, or [EVERYTHING] again. The mutes stay as they are. */
data class SetOnly(val what: Int) : EngineCommand

const val EVERYTHING = -1

/**
 * Tomo's own turn: from one beat to another only the tracks in [kept] are heard, one bit for each. Nobody's mutes or loudness
 * change for that, so afterwards everything is as it was. The beats are the clock's.
 */
class TakeTurn(val kept: Int, val from: Double, val until: Double) {
    fun keeps(track: Int): Boolean = kept shr track and 1 == 1

    /**
     * Whether it goes on at this beat. A beat begins a little before itself here, because what he played by hand may come
     * early, and the first beat with everyone has to be there with its full start.
     */
    fun isOn(beat: Double, bpm: Double): Boolean = (EARLY_SECONDS * bpm / 60).let { early -> beat >= from - early && beat < until - early }
    fun isOver(beat: Double, bpm: Double): Boolean = beat >= until - EARLY_SECONDS * bpm / 60
    fun leavesOut(track: Int, beat: Double, bpm: Double): Boolean = !keeps(track) && isOn(beat, bpm)
}

/** Null ends it. */
data class SetTurn(val turn: TakeTurn?) : EngineCommand

/** The track of his own sounds. Its loudness and effects are also those of the sounds he plays by hand. */
const val HIS_SOUNDS = 4

/** How loud all of it is together. .8 leaves it as it is. */
data class SetWholeLevel(val volume: Float) : EngineCommand

/** 2, 4, 8 or 16. Loops that are longer keep what does not fit. */
data class SetLoopBars(val bars: Int) : EngineCommand

/** How long this loop is against the others: a half, 1 or 2. */
data class SetTrackLength(val track: Int, val times: Float) : EngineCommand

enum class RecordSource { FM1_AND_SAMPLER, FM1_ONLY, SAMPLER_ONLY }
data class SetRecordSource(val source: RecordSource) : EngineCommand

internal class PutTake(val track: Int, val take: Take?, val volume: Float, val muted: Boolean, val times: Float) : EngineCommand

enum class LoopState { EMPTY, WAITING, RECORDING, PLAYING, MUTED, SAVING, NO_ROOM }

class LoopSnapshot(
    val state: LoopState,
    /** How long the recording is, 0 without one. */
    val bars: Int,
    val times: Float,
    val volume: Float,
    val muted: Boolean,
    val overdub: Boolean,
    val canUndo: Boolean,
    val hasPhone: Boolean,
    val hasFm1: Boolean,
    /** [PEAKS] values from 0 to 1. Null without a recording. It fills up while recording. */
    val peaks: FloatArray?,
    /** While waiting or recording: where it begins and ends, in the clock's beats. */
    val fromBeat: Double,
    val untilBeat: Double,
    /** How long a first recording is already. It has no bars yet, so [fromBeat] and [untilBeat] say nothing. */
    val firstSeconds: Float? = null,
    /** He brought it in or took it out, and that waits for its bar. */
    val waiting: WaitingMute? = null,
)

class TapeSnapshot(
    val playing: Boolean,
    val loopBars: Int,
    /** Where the loops begin, in the clock's beats. */
    val zeroBeat: Double,
    val source: RecordSource,
    val loops: List<LoopSnapshot>,
    /** Goes up whenever a recording is finished, undone or erased. */
    val changes: Int,
    /** His finger is on the tape. */
    val pulled: Boolean = false,
    /** How far the tape is behind the beat while he pulls it, below zero when it is ahead. */
    val beatsBehind: Double = 0.0,
    /** What [SetOnly] said last. */
    val only: Int = EVERYTHING,
    /** Tomo's turn, from when it is asked for until it is over, and whether it goes on now. */
    val turn: TakeTurn? = null,
    val turnIsOn: Boolean = false,
) {
    /** Muted, or something else is the only one to be heard. */
    fun isQuiet(track: Int): Boolean = isOut(track) || turnIsOn && turn?.keeps(track) == false

    /** The same by his own doing, whatever Tomo does. */
    fun isOut(track: Int): Boolean = loops[track].muted || (only != EVERYTHING && only != track)

    /** The same at some beat to come, with what waits until then. */
    fun isOutAt(track: Int, beat: Double, bpm: Double): Boolean =
        (loops[track].waiting?.takeIf { it.isDue(beat, bpm) }?.muted ?: loops[track].muted) || (only != EVERYTHING && only != track)
    val hasLoops: Boolean get() = loops.any { it.bars > 0 }
}

/** A loop that holds still while it is saved. */
class FrozenTrack internal constructor(
    val index: Int, val source: PcmSource, val bars: Int, val bpm: Double, val volume: Float, val muted: Boolean, val times: Float,
    internal val take: Take,
)

/** The notes of a part, as they are now. They play where the track with the same index has no recording. */
class FrozenPart internal constructor(
    internal val notes: PartScore?,
    internal val sound: PartSound,
    val volume: Float,
    val muted: Boolean,
    val onPhone: Boolean = true,
    /** How he shaped [sound]. */
    internal val shaped: ShapedSound? = null,
    internal val kit: HisKit? = null,
)

/** What [Looper] gives for saving. Close it, or its loops cannot take another layer. */
class FrozenTracks internal constructor(
    val loopBars: Int, val tracks: List<FrozenTrack>, val parts: List<FrozenPart>, internal val samples: List<SampleEdits?> = emptyList(), internal val only: Int = EVERYTHING,
    private val letGo: () -> Unit,
) : AutoCloseable {
    private var open = true

    @Synchronized
    override fun close() {
        if (open) letGo()
        open = false
    }
}
