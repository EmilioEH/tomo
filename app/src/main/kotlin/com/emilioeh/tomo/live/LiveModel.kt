package com.emilioeh.tomo.live

import com.emilioeh.tomo.PhoneSound
import com.emilioeh.tomo.audio.fx.levelOf
import com.emilioeh.tomo.audio.tape.EVERYTHING
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.SetOnly
import com.emilioeh.tomo.audio.tape.SetTrack
import com.emilioeh.tomo.audio.tape.SetTurn
import com.emilioeh.tomo.audio.tape.TakeTurn
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.fxsample.MovesModel
import com.emilioeh.tomo.groove.GrooveModel
import com.emilioeh.tomo.groove.shown
import kotlin.math.floor
import kotlin.random.Random

/**
 * What his fingers do to the big shapes. It is the mixer's own Mute, Only and loudness and nothing else, so both always show
 * the same, and a song that he saved stays as it is until he saves it again. Main thread only.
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

    /** Brings a track in, or takes it out. False when there is nothing in it. While it records, that ends. */
    fun tap(part: GroovePart): Boolean {
        val loop = tape.loops[part.ordinal]
        if (loop.state == LoopState.RECORDING || loop.state == LoopState.WAITING || !has(part)) return parts.tapPart(part)
        // One that only Tomo left out comes in. That is what he sees, and his finger wins.
        val out = tape.isQuiet(part.ordinal)
        if (out) joins(part) else leaves(part)
        endOnly()
        put(part, if (out) loudEnough(loop.volume) else loop.volume, !out)
        onKeep()
        return true
    }

    /** A track that he turned all the way down would come in and not be heard. */
    private fun loudEnough(volume: Float) = if (volume < NOTHING) USUAL else volume

    /** From the mixer he may come with only one track. What he hears stays, and from here on each of the others is simply out. */
    private fun endOnly() {
        val only = tape.only
        if (only == EVERYTHING || held.isNotEmpty()) return
        for (part in there) if (part.ordinal != only) put(part, tape.loops[part.ordinal].volume, true)
        phone.post(SetOnly(EVERYTHING))
    }

    fun allOut() = all(out = true)
    fun allIn() = all(out = false)

    private fun all(out: Boolean) {
        held.clear()
        phone.post(SetTurn(null))
        phone.post(SetOnly(EVERYTHING))
        for (part in there) tape.loops[part.ordinal].volume.let { put(part, if (out) it else loudEnough(it), out) }
        onKeep()
    }

    // ---- hold: only this one

    private class Held(val part: GroovePart, val wasOut: Boolean)

    /** Every finger that holds one, the newest last. */
    private val held = ArrayList<Held>()
    private var onlyBefore = EVERYTHING

    /** For as long as he holds it. */
    fun hold(part: GroovePart) {
        if (!has(part) || held.any { it.part == part }) return
        val loop = tape.loops[part.ordinal]
        if (held.isEmpty()) onlyBefore = tape.only
        held += Held(part, loop.muted)
        joins(part)
        if (loop.muted) put(part, loudEnough(loop.volume), false)
        phone.post(SetOnly(part.ordinal))
    }

    /** All are back as they were. */
    fun letGo(part: GroovePart) {
        val one = held.firstOrNull { it.part == part } ?: return
        held -= one
        if (one.wasOut) put(part, tape.loops[part.ordinal].volume, true)
        phone.post(SetOnly(held.lastOrNull()?.part?.ordinal ?: onlyBefore))
    }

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
        if (!now.tape.playing || !now.clock.running || now.clock.bpm <= 0 || now.tape.turn != null || held.isNotEmpty()) return Answer.NOT_NOW
        val inside = there.filter { !now.tape.isOut(it.ordinal) }
        if (inside.size < 2) return if (inside.size == 1) Answer.ALONE else Answer.NOT_NOW
        val keep = inside.filter { it != keptLast }.random(chance)
        keptLast = keep
        val beat = (phone.nanos - now.clock.barOneNanos) * now.clock.bpm / 60e9 - now.tape.zeroBeat
        // The sound is made a moment before he hears it, so a bar that is about to begin is too late already.
        val from = now.tape.zeroBeat + (floor((beat + SOON) / BAR).coerceAtLeast(-1.0) + 1) * BAR
        phone.post(SetTurn(TakeTurn(1 shl keep.ordinal, from, from + BAR)))
        return Answer.TURN
    }

    /** He takes hold of a track during the turn: it is in at once, and the turn goes on for the others. */
    private fun joins(part: GroovePart) {
        val turn = tape.turn ?: return
        if (!turn.keeps(part.ordinal)) phone.post(SetTurn(TakeTurn(turn.kept or (1 shl part.ordinal), turn.from, turn.until)))
    }

    /** He takes out the one that was kept. Without it there would be nobody, so the turn is over. */
    private fun leaves(part: GroovePart) {
        val turn = tape.turn ?: return
        if (turn.kept == 1 shl part.ordinal) phone.post(SetTurn(null))
    }

    companion object {
        private const val BAR = 4.0
        private const val SOON = .4


        /** So low that nobody hears it. */
        const val NOTHING = .04f

        /** As loud as every track begins. */
        const val USUAL = .8f
    }
}
