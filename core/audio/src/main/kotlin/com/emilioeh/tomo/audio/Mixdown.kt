package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.MOVABLE
import com.emilioeh.tomo.audio.fx.Move
import com.emilioeh.tomo.audio.fx.Moves
import com.emilioeh.tomo.audio.fx.Rack
import com.emilioeh.tomo.audio.fx.TRACK_KNOBS
import com.emilioeh.tomo.audio.fx.TrackFx
import com.emilioeh.tomo.audio.fx.idOn
import com.emilioeh.tomo.audio.groove.NotePlayer
import com.emilioeh.tomo.audio.tape.FrozenTracks
import com.emilioeh.tomo.audio.tape.Helper
import com.emilioeh.tomo.audio.tape.Looper
import com.emilioeh.tomo.audio.tape.PutTake
import com.emilioeh.tomo.audio.tape.TRACKS
import com.emilioeh.tomo.audio.tape.TapeMemory
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.PcmSource
import java.nio.ShortBuffer
import kotlin.math.round

/** Captured stereo audio (such as a one-pass FM-1 recording) looped into [mixdown] before effects. */
class ExtraTrack(val source: PcmSource, val bars: Int, val bpm: Double, val volume: Float = 0.8f)

/**
 * The loops with their effects as one piece of music, made far faster than it plays and without touching what plays.
 * [repeats] counts rounds of the longest loop. The echoes at the end are part of it. Read it from front to back;
 * going back starts the work again. Keep [tracks] open until the last read.
 */
fun mixdown(tracks: FrozenTracks, fx: Map<String, Float>, bpm: Double, repeats: Int, extraTracks: List<ExtraTrack> = emptyList(), moves: Map<String, Move> = emptyMap()): PcmSource =
    Mixdown(tracks, fx, bpm, repeats, extraTracks, moves)

private class Mixdown(
    private val tracks: FrozenTracks,
    private val fx: Map<String, Float>,
    private val bpm: Double,
    repeats: Int,
    private val extraTracks: List<ExtraTrack>,
    private val knobMoves: Map<String, Move>,
) : PcmSource {
    override val channels = 2
    private val music: Int
    override val frames: Int

    private var transport = Transport()
    private var looper = Looper(NONE) { NOBODY }
    private var notes = NotePlayer(remembers = false)
    private var rack = Rack()
    private var trackFx = TrackFx()
    private var moves = Moves(rack, trackFx, looper)
    private var limiter = Limiter()
    private var made = 0 // frames given out so far
    private var stopped = false
    private val left = FloatArray(PIECE)
    private val right = FloatArray(PIECE)
    private val extraBuffers = extraTracks.map { extra ->
        val total = extra.source.frames
        val data = ShortArray(total * 2)
        val buf = ShortBuffer.allocate(minOf(4_096, total.coerceAtLeast(1)) * extra.source.channels.coerceAtLeast(1))
        val ch = extra.source.channels.coerceAtLeast(1)
        var at = 0
        while (at < total) {
            buf.clear()
            val got = extra.source.read(at, buf, minOf(4_096, total - at))
            if (got <= 0) break
            for (i in 0 until got) {
                data[(at + i) * 2] = buf.get(i * ch)
                data[(at + i) * 2 + 1] = buf.get(i * ch + if (ch > 1) 1 else 0)
            }
            at += got
        }
        LoadedExtra(data, total, extra.bars.coerceAtLeast(1) * 4.0, extra.bpm, extra.volume)
    }

    private class LoadedExtra(val pcm: ShortArray, val frames: Int, val beats: Double, val bpm: Double, val volume: Float)

    init {
        val longest = tracks.tracks.filter { !it.muted }.maxOfOrNull { (tracks.loopBars * it.times).coerceIn(1f, 16f).toInt() } ?: tracks.loopBars
        val extraBars = extraTracks.maxOfOrNull { it.bars } ?: 0
        music = maxOf(longest, tracks.loopBars, extraBars) * 4 * framesPerBeatAt(bpm) * repeats.coerceIn(1, 16)
        val rings = listOf(FxKnob.ECHO, FxKnob.SPACE).any { knob -> (fx[knob.id] ?: 0f) > 0 || (0 until TRACKS).any { (fx[knob.idOn(it)] ?: 0f) > 0 } } ||
            knobMoves.any { (what, move) -> (what.endsWith(FxKnob.ECHO.id) || what.endsWith(FxKnob.SPACE.id)) && move.values.any { it > 0 } }
        frames = music + if (rings) RINGING else SAMPLE_RATE / 10
        begin()
    }

    private fun begin() {
        transport = Transport().apply { setTempo(bpm); start() }
        notes = NotePlayer(remembers = false)
        val useBounce = extraTracks.isNotEmpty()
        looper = Looper(NONE) { NOBODY }.apply {
            setLoopBars(tracks.loopBars)
            tracks.parts.forEachIndexed { index, part ->
                val includeOnPhone = part.onPhone || !useBounce
                notes.set(GroovePart.entries[index], part.notes)
                notes.setOnPhone(GroovePart.entries[index], includeOnPhone)
                notes.use(GroovePart.entries[index], part.sound)
                set(index, part.volume, part.muted)
            }
            tracks.samples.forEachIndexed(notes::setSample)
            only = tracks.only
            notesThere = notes.hasNotes
            for (track in tracks.tracks) put(PutTake(track.index, track.take, track.volume, track.muted, track.times))
            startAtZero()
        }
        rack = Rack()
        trackFx = TrackFx()
        moves = Moves(rack, trackFx, looper).apply {
            for (knob in FxKnob.entries) set(knob, fx[knob.id] ?: knob.start)
            for (track in 0 until TRACKS) for (knob in TRACK_KNOBS) set(track, knob, fx[knob.idOn(track)] ?: 0f)
            for ((what, move) in knobMoves) use(MOVABLE.indexOf(what), move)
            play(0.0, playing = true)
        }
        trackFx.setEchoTime(fx[FxKnob.ECHO_TIME.id] ?: FxKnob.ECHO_TIME.start)
        rack.settle(transport.framesPerBeat)
        trackFx.settle(transport.framesPerBeat)
        limiter = Limiter()
        made = 0
        stopped = false
        var early = 0 // the limiter holds sound back, and here nobody has to wait for it
        while (early < limiter.delayFrames) early += make(limiter.delayFrames - early)
    }

    override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
        if (startFrame < made) begin()
        while (made < startFrame) {
            val skip = minOf(PIECE, startFrame - made)
            made += make(skip)
        }
        val count = minOf(frameCount, frames - made, dest.remaining() / 2).coerceAtLeast(0)
        var done = 0
        while (done < count) {
            val piece = make(minOf(PIECE, count - done))
            for (i in 0 until piece) {
                val fade = minOf(1f, (frames - made - i) / FADE)
                dest.put(round(left[i] * fade * 32_767).toInt().toShort())
                dest.put(round(right[i] * fade * 32_767).toInt().toShort())
            }
            made += piece
            done += piece
        }
        return count
    }

    /** Makes up to [most] frames and tells how many. */
    private fun make(most: Int): Int {
        val untilEnd = transport.framesUntil(music.toDouble() / transport.framesPerBeat)
        if (untilEnd <= 0 && !stopped) {
            looper.stop()
            stopped = true
        }
        val count = minOf(minOf(most, PIECE), minOf(transport.framesToNextBeat(), notes.play(transport, looper)))
        left.fill(0f)
        right.fill(0f)
        if (!stopped) moves.play(transport.beatsIn, playing = true)
        trackFx.begin(count, steady = true)
        notes.render(transport, looper, left, right, count, trackFx)
        if (!stopped && extraBuffers.isNotEmpty()) mixExtras(count)
        looper.render(transport, left, right, count, trackFx)
        trackFx.finish(left, right, count, transport.framesPerBeat)
        rack.process(left, right, count, transport.framesPerBeat)
        limiter.process(left, right, count)
        transport.advance(count)
        return count
    }

    private fun mixExtras(count: Int) {
        val startBeat = transport.beatsIn
        val beatPerFrame = 1.0 / transport.framesPerBeat
        for (extra in extraBuffers) {
            if (extra.frames <= 0) continue
            val framesPerBeat = framesPerBeatAt(extra.bpm).toDouble()
            for (i in 0 until count) {
                val beat = (startBeat + i * beatPerFrame).mod(extra.beats)
                val pos = (beat * framesPerBeat).coerceIn(0.0, (extra.frames - 1).toDouble())
                val f0 = pos.toInt()
                val f1 = (f0 + 1).coerceAtMost(extra.frames - 1)
                val frac = (pos - f0).toFloat()
                val l = extra.pcm[f0 * 2] + (extra.pcm[f1 * 2] - extra.pcm[f0 * 2]) * frac
                val r = extra.pcm[f0 * 2 + 1] + (extra.pcm[f1 * 2 + 1] - extra.pcm[f0 * 2 + 1]) * frac
                left[i] += l * (1f / 32_767f)
                right[i] += r * (1f / 32_767f)
            }
        }
    }

    private companion object {
        const val RINGING = SAMPLE_RATE * 5
        const val FADE = SAMPLE_RATE / 10f
        val NONE = TapeMemory(0)
        val NOBODY = object : Helper {
            override fun prepare() = Unit
            override fun wake() = Unit
        }
    }
}
