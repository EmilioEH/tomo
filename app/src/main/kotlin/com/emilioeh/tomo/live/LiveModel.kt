package com.emilioeh.tomo.live

import com.emilioeh.tomo.PhoneSound
import com.emilioeh.tomo.audio.fx.levelOf
import com.emilioeh.tomo.audio.tape.EVERYTHING
import com.emilioeh.tomo.audio.tape.ForgetTrackAt
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.SetHeld
import com.emilioeh.tomo.audio.tape.SetOnly
import com.emilioeh.tomo.audio.tape.SetTrack
import com.emilioeh.tomo.audio.tape.SetTrackAt
import com.emilioeh.tomo.audio.tape.SetTurn
import com.emilioeh.tomo.audio.tape.TakeTurn
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.fxsample.MovesModel
import com.emilioeh.tomo.groove.GrooveModel
import com.emilioeh.tomo.groove.shown
import kotlin.math.floor
import kotlin.random.Random

/**
 * What his fingers do to the big pads. Tap, Solo and slide are the mixer's own Mute, Solo and Volume, so both always show the
 * same. What a hold does is only there as long as he holds it, and never saved. Main thread only.
 */
class LiveModel(
    private val phone: PhoneSound,
    private val parts: GrooveModel,
    private val moves: MovesModel,
    private val chance: Random = Random.Default,
    /** The song he is in has changed. */
    private val onKeep: () -> Unit,
) {
    private val tape get() = phone.now.tape
    private val there get() = parts.state.value.tracks.filter(::has)
    private fun has(part: GroovePart) = tape.loops[part.ordinal].bars > 0 || parts.state.value.shown(part).hasNotes
    private fun put(part: GroovePart, volume: Float, out: Boolean) { phone.post(SetTrack(part.ordinal, volume, out)) }

    /**
     * Brings a track in, or takes it out, with the next bar. A second tap before that takes it back. While nothing plays there is
     * no bar to wait for. False when there is nothing in it. While it records, that ends.
     */
    fun tap(part: GroovePart): Boolean {
        val loop = tape.loops[part.ordinal]
        if (loop.state == LoopState.RECORDING || loop.state == LoopState.WAITING || !has(part)) return parts.tapPart(part)
        if (loop.waiting != null) {
            phone.post(ForgetTrackAt(part.ordinal))
            onKeep()
            return true
        }
        if (!tape.isOut(part.ordinal) && tape.isQuiet(part.ordinal)) {
            // Only Tomo left it out. It is in again at once, because the turn is over with the bar anyway.
            joins(part)
            return true
        }
        val out = tape.isOut(part.ordinal)
        endOnly()
        if (out) joins(part) else leaves(part)
        putAtBar(part, if (out) loudEnough(loop.volume) else loop.volume, !out)
        onKeep()
        return true
    }

    /** A track that he turned all the way down would come in and not be heard. */
    private fun loudEnough(volume: Float) = if (volume < NOTHING) USUAL else volume

    private fun putAtBar(part: GroovePart, volume: Float, out: Boolean) {
        val bar = nextBar(LATE_SECONDS) ?: return put(part, volume, out)
        phone.post(SetTrackAt(part.ordinal, volume, out, bar))
    }

    /** The beat on the clock where the next bar begins that can still be made in time, or null while nothing goes. */
    private fun nextBar(lateSeconds: Double): Double? {
        val now = phone.now
        if (!now.tape.playing || !now.clock.running || now.clock.bpm <= 0) return null
        val beat = (phone.nanos - now.clock.barOneNanos) * now.clock.bpm / 60e9 - now.tape.zeroBeat
        // The sound is made a moment before he hears it, so a bar that is about to begin is too late already.
        return now.tape.zeroBeat + (floor((beat + lateSeconds * now.clock.bpm / 60) / BAR).coerceAtLeast(-1.0) + 1) * BAR
    }

    /** While only one was to be heard, what he hears stays, and from here on each of the others is simply out. */
    private fun endOnly() {
        val only = tape.only
        if (only == EVERYTHING) return
        for (part in there) if (part.ordinal != only) put(part, tape.loops[part.ordinal].volume, true)
        soloWasOut = null
        phone.post(SetOnly(EVERYTHING))
    }

    fun allOut() = all(out = true)
    fun allIn() = all(out = false)

    /** With the next bar as well, like every tap. */
    private fun all(out: Boolean) {
        if (!tape.turnIsOn) phone.post(SetTurn(null))
        endOnly()
        for (part in there) tape.loops[part.ordinal].volume.let { putAtBar(part, if (out) it else loudEnough(it), out) }
        onKeep()
    }

    // ---- Solo: only this one

    /** The one that is heard alone was out before. Then it is out again afterwards. */
    private var soloWasOut: GroovePart? = null

    fun isSolo(part: GroovePart) = tape.only == part.ordinal

    /** Only this one is heard, at once, or all are back as they were. */
    fun solo(part: GroovePart, on: Boolean) {
        if (!has(part) || on == isSolo(part)) return
        soloWasOut?.let { put(it, tape.loops[it.ordinal].volume, true) }
        soloWasOut = null
        if (on) {
            val loop = tape.loops[part.ordinal]
            joins(part)
            if (loop.muted) {
                soloWasOut = part
                put(part, loudEnough(loop.volume), false)
            }
        }
        phone.post(SetOnly(if (on) part.ordinal else EVERYTHING))
    }

    // ---- hold, then slide: filter, and pitch bend or a roll

    /** What he can do to a track with a finger that stays on it. */
    enum class Hold { /** Up and down bends its pitch. */ BEND, /** Up makes its last drum roll. */ ROLL, /** It sounds outside the phone, or there is nothing in it. */ NOTHING }

    fun holdOf(part: GroovePart): Hold = when {
        !has(part) || parts.state.value.isOnFm1(part) && tape.loops[part.ordinal].bars == 0 -> Hold.NOTHING
        parts.state.value.kind(part) == GroovePart.DRUMS -> Hold.ROLL
        else -> Hold.BEND
    }

    /** His finger went [across] and [up] so far since it rested, each from -1 to 1. Says what that does now. */
    fun held(part: GroovePart, across: Float, up: Float): HeldNow {
        val kind = holdOf(part)
        if (kind == Hold.NOTHING) return HeldNow.REST
        val now = HeldNow.of(kind, across, up)
        phone.post(SetHeld(part.ordinal, now.filter, now.bend, now.roll?.beats ?: 0f))
        return now
    }

    /** The track is as it was, and the beat in its place. Nothing of it is kept. */
    fun letGo(part: GroovePart) = phone.post(SetHeld(part.ordinal))

    // ---- slide: how loud

    /** One finger that slides. */
    inner class Slide(private val part: GroovePart) {
        private val what = levelOf(part.ordinal)
        private val before = tape.loops[part.ordinal].volume
        private val out = tape.isOut(part.ordinal)

        /** One that is out begins at nothing, so that sliding up fades it in. */
        private val from = if (out) 0f else moves.now(what) ?: before
        private var begun = !out

        init { if (!out) joins(part) }

        /** [by] is how far up his finger is from where it came down: 1 is all there is. Says how loud that is, or null for one that is still out. */
        fun to(by: Float): Float? {
            if (!begun) {
                if (by <= 0f) return null // further out than out
                begun = true
                joins(part)
                endOnly()
            }
            val value = (from + by).coerceIn(0f, 1f)
            moves.touch(what, value, before) { put(part, it, false) }
            put(part, value, false)
            return value
        }

        fun end() {
            if (!begun) return
            moves.letGo(what)
            onKeep()
        }
    }

    fun slide(part: GroovePart): Slide? = if (has(part)) Slide(part) else null

    // ---- Tomo's turn

    /** What a tap on Tomo comes to. */
    enum class Answer { /** It has the next bar. */ TURN, /** There is only one track in, so nobody to send out. */ ALONE, /** Nothing goes, or its turn is on already. */ NOT_NOW }

    private var keptLast: GroovePart? = null

    /**
     * For the next bar only one of the tracks that are in is heard, and with the bar after it all of them are back. Which one it
     * keeps is a surprise, and never the same twice. No loudness and no mute changes for it, so it can leave nothing behind.
     */
    fun giveTurn(): Answer {
        val now = phone.now
        if (!now.tape.playing || !now.clock.running || now.clock.bpm <= 0 || now.tape.turn != null) return Answer.NOT_NOW
        val from = nextBar(LATE_SECONDS) ?: return Answer.NOT_NOW
        val inside = there.filter { !now.tape.isOutAt(it.ordinal, from, now.clock.bpm) }
        if (inside.size < 2) return if (inside.size == 1) Answer.ALONE else Answer.NOT_NOW
        val keep = inside.filter { it != keptLast }.random(chance)
        keptLast = keep
        phone.post(SetTurn(TakeTurn(1 shl keep.ordinal, from, from + BAR)))
        return Answer.TURN
    }

    /** He takes hold of a track during the turn: it is in at once, and the turn goes on for the others. */
    private fun joins(part: GroovePart) {
        val turn = tape.turn ?: return
        if (!turn.keeps(part.ordinal)) phone.post(SetTurn(TakeTurn(turn.kept or (1 shl part.ordinal), turn.from, turn.until)))
    }

    /** He takes out the one that is kept. In a turn that is still to come there would be nobody, so there is none. */
    private fun leaves(part: GroovePart) {
        val turn = tape.turn?.takeIf { !tape.turnIsOn } ?: return
        if (turn.kept == 1 shl part.ordinal) phone.post(SetTurn(null))
    }

    companion object {
        private const val BAR = 4.0
        private const val LATE_SECONDS = .15

        /** So low that nobody hears it. */
        const val NOTHING = .04f

        /** As loud as every track begins. */
        const val USUAL = .8f
    }
}
