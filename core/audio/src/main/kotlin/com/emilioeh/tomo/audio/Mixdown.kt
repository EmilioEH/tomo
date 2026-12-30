package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.Rack
import com.emilioeh.tomo.audio.groove.NotePlayer
import com.emilioeh.tomo.audio.tape.FrozenTracks
import com.emilioeh.tomo.audio.tape.Helper
import com.emilioeh.tomo.audio.tape.Looper
import com.emilioeh.tomo.audio.tape.PutTake
import com.emilioeh.tomo.audio.tape.TapeMemory
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.PcmSource
import java.nio.ShortBuffer
import kotlin.math.round

/**
 * The loops with their effects as one piece of music, made far faster than it plays and without touching what plays.
 * [repeats] counts rounds of the longest loop. The echoes at the end are part of it. Read it from front to back;
 * going back starts the work again. Keep [tracks] open until the last read.
 */
fun mixdown(tracks: FrozenTracks, fx: Map<String, Float>, bpm: Double, repeats: Int): PcmSource = Mixdown(tracks, fx, bpm, repeats)

private class Mixdown(private val tracks: FrozenTracks, private val fx: Map<String, Float>, private val bpm: Double, repeats: Int) : PcmSource {
    override val channels = 2
    private val music: Int
    override val frames: Int

    private var transport = Transport()
    private var looper = Looper(NONE) { NOBODY }
    private var notes = NotePlayer()
    private var rack = Rack()
    private var limiter = Limiter()
    private var made = 0 // frames given out so far
    private var stopped = false
    private val left = FloatArray(PIECE)
    private val right = FloatArray(PIECE)

    init {
        val longest = tracks.tracks.filter { !it.muted }.maxOfOrNull { (tracks.loopBars * it.times).coerceIn(1f, 16f).toInt() } ?: tracks.loopBars
        music = maxOf(longest, tracks.loopBars) * 4 * framesPerBeatAt(bpm) * repeats.coerceIn(1, 16)
        val rings = (fx[FxKnob.ECHO.id] ?: 0f) > 0 || (fx[FxKnob.SPACE.id] ?: 0f) > 0
        frames = music + if (rings) RINGING else SAMPLE_RATE / 10
        begin()
    }

    private fun begin() {
        transport = Transport().apply { setTempo(bpm); start() }
        notes = NotePlayer()
        looper = Looper(NONE) { NOBODY }.apply {
            setLoopBars(tracks.loopBars)
            tracks.parts.forEachIndexed { index, part ->
                notes.set(GroovePart.entries[index], part.notes)
                notes.use(part.sound)
                set(index, part.volume, part.muted)
            }
            notesThere = notes.hasNotes
            for (track in tracks.tracks) put(PutTake(track.index, track.take, track.volume, track.muted, track.times))
            startAtZero()
        }
        rack = Rack().apply {
            for (knob in FxKnob.entries) set(knob, fx[knob.id] ?: knob.start)
            settle(transport.framesPerBeat)
        }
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
        notes.render(looper, left, right, count)
        looper.render(transport, left, right, count)
        rack.process(left, right, count, transport.framesPerBeat)
        limiter.process(left, right, count)
        transport.advance(count)
        return count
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
