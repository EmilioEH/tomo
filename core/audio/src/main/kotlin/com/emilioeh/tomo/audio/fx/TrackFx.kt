package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.PIECE
import com.emilioeh.tomo.audio.tape.TRACKS
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The distortion, warmth, echo and space of each part by itself, and of his own sounds. Every part goes through its own distortion and its own old tape, but
 * they share one echo and one room and only send in as much as each wants, which keeps it light. A part at rest comes out
 * as it went in. Where a part stands between left and right comes before the echo and the room, so what comes back from them
 * stands there, too. Audio thread only.
 */
internal class TrackFx {
    private class Channel(room: DirtRoom) {
        /** One tape for each way the part is played, because they come one after the other: by hand, as notes, as a recording. */
        val tapes = Array(WAYS) { TapeCharacter() }
        val dirts = Array(WAYS) { Dirt(room) }
        val echo = Glide(0f, .03)
        val space = Glide(0f, .05)
        var active = false
        var echoFrom = 0f
        var echoStep = 0f
        var spaceFrom = 0f
        var spaceStep = 0f
        val side = Side()
        val hand = HandFilter(WAYS)
    }

    private val room = DirtRoom()
    private val channels = Array(TRACKS) { Channel(room) }
    private val echo = Echo()
    private val space = Space()
    private val echoLeft = FloatArray(PIECE)
    private val echoRight = FloatArray(PIECE)
    private val spaceLeft = FloatArray(PIECE)
    private val spaceRight = FloatArray(PIECE)
    private val changeLeft = FloatArray(PIECE)
    private val changeRight = FloatArray(PIECE)
    private var echoes = false
    private var rooms = false

    // Notes that are made on the spot follow a finger on the tape later, so meanwhile they send nothing.
    private val open = Glide(1f, .01)
    private var openFrom = 1f
    private var openStep = 0f

    fun set(track: Int, knob: FxKnob, value: Float) {
        if (value.isNaN()) return
        val channel = channels.getOrNull(track) ?: return
        val v = value.coerceIn(0f, 1f)
        when (knob) {
            FxKnob.WARMTH -> for (tape in channel.tapes) tape.much.target = v
            FxKnob.DIRT -> for (dirt in channel.dirts) dirt.much.target = v
            FxKnob.DIRT_KIND -> for (dirt in channel.dirts) dirt.kind = DirtKind.of(v)
            FxKnob.ECHO -> channel.echo.target = v
            FxKnob.SPACE -> channel.space.target = v
            FxKnob.PAN -> channel.side.place.target = v
            else -> Unit
        }
    }

    /** His finger on Live, see [com.emilioeh.tomo.audio.tape.SetHeld]. */
    fun hold(track: Int, filter: Float) {
        if (!filter.isNaN()) channels.getOrNull(track)?.hand?.place?.target = filter.coerceIn(-1f, 1f)
    }

    /** The parts' echo keeps to the same time as the big one. */
    fun setEchoTime(value: Float) {
        if (!value.isNaN()) echo.beats = EchoTime.of(value).beats
    }

    /** For a mix that starts from nothing. */
    fun settle(framesPerBeat: Double) {
        for (channel in channels) {
            for (tape in channel.tapes) tape.much.jump()
            for (dirt in channel.dirts) dirt.settle()
            channel.echo.jump()
            channel.space.jump()
            channel.side.settle()
            channel.hand.settle()
        }
        echo.settle(framesPerBeat)
    }

    fun isActive(track: Int) = channels[track].active

    /** Before anything of a piece is made. [steady] is false while a finger moves the tape. */
    fun begin(frames: Int, steady: Boolean) {
        echoes = false
        rooms = false
        open.target = if (steady) 1f else 0f
        openFrom = open.now
        for (i in 0 until frames) open.next()
        openStep = (open.now - openFrom) / frames
        var any = false
        for (channel in channels) {
            val tape = channel.tapes[0].much
            channel.active = tape.now != 0f || tape.target != 0f || channel.echo.now != 0f || channel.echo.target != 0f || channel.space.now != 0f || channel.space.target != 0f || !channel.dirts[0].resting || channel.side.moves || channel.hand.moves
            if (!channel.active) {
                for (one in channel.tapes) one.much.jump()
                for (one in channel.dirts) one.settle()
                continue
            }
            any = true
            channel.side.begin(frames)
            channel.hand.begin(frames)
            channel.echoFrom = channel.echo.now
            channel.spaceFrom = channel.space.now
            for (i in 0 until frames) {
                channel.echo.next()
                channel.space.next()
            }
            channel.echoStep = (channel.echo.now - channel.echoFrom) / frames
            channel.spaceStep = (channel.space.now - channel.spaceFrom) / frames
        }
        if (!any) return
        echoLeft.fill(0f, 0, frames)
        echoRight.fill(0f, 0, frames)
        spaceLeft.fill(0f, 0, frames)
        spaceRight.fill(0f, 0, frames)
        changeLeft.fill(0f, 0, frames)
        changeRight.fill(0f, 0, frames)
    }

    /** Changes what a part plays in place, and sends its share into the echo and the room. Only when it [isActive]. */
    fun color(track: Int, way: Int, left: FloatArray, right: FloatArray, frames: Int) {
        val channel = channels[track]
        channel.dirts[way].process(left, right, frames)
        channel.tapes[way].process(left, right, frames)
        channel.side.process(left, right, frames)
        channel.hand.process(way, left, right, frames)
        var e = channel.echoFrom
        var s = channel.spaceFrom
        val hasEcho = e != 0f || channel.echoStep != 0f
        val hasSpace = s != 0f || channel.spaceStep != 0f
        if (!hasEcho && !hasSpace) return
        echoes = echoes || hasEcho
        rooms = rooms || hasSpace
        val stepped = way == AS_NOTES
        var share = if (stepped) openFrom else 1f
        val shareStep = if (stepped) openStep else 0f
        for (i in 0 until frames) {
            e += channel.echoStep
            s += channel.spaceStep
            share += shareStep
            val l = left[i]
            val r = right[i]
            echoLeft[i] += l * e * share
            echoRight[i] += r * e * share
            spaceLeft[i] += l * s * share
            spaceRight[i] += r * s * share
            val dry = (1 - .2f * e) * (1 - .3f * s)
            left[i] = l * dry
            right[i] = r * dry
        }
    }

    /** What he plays by hand goes on tape as it is. Only what he hears is changed, and [finish] adds that change. */
    fun colorHand(track: Int, left: FloatArray, right: FloatArray, frames: Int) {
        for (i in 0 until frames) {
            changeLeft[i] -= left[i]
            changeRight[i] -= right[i]
        }
        color(track, BY_HAND, left, right, frames)
        for (i in 0 until frames) {
            changeLeft[i] += left[i]
            changeRight[i] += right[i]
        }
    }

    /** Adds what comes back from the echo and the room. After all parts. */
    fun finish(toLeft: FloatArray, toRight: FloatArray, frames: Int, framesPerBeat: Double) {
        var any = false
        for (channel in channels) any = any || channel.active
        if (any) for (i in 0 until frames) {
            toLeft[i] += changeLeft[i]
            toRight[i] += changeRight[i]
        } else {
            // Nothing is sent any more, but what was sent still rings.
            echoLeft.fill(0f, 0, frames)
            echoRight.fill(0f, 0, frames)
            spaceLeft.fill(0f, 0, frames)
            spaceRight.fill(0f, 0, frames)
        }
        echo.answer(echoLeft, echoRight, echoes, toLeft, toRight, frames, framesPerBeat)
        space.answer(spaceLeft, spaceRight, rooms, toLeft, toRight, frames)
    }

    /**
     * Left or right. Nothing gets lost on the way: the side it leaves goes over to the other one, so a sound that is wide by
     * itself only gets narrower until all of it stands on one side. What was in the middle stays as loud as it was to the ear.
     * In the middle it is not touched at all.
     */
    private class Side {
        val place = Glide(FxKnob.PAN.start, .03)
        val moves get() = on || place.target != MIDDLE

        // How much of left and right goes to the left, and to the right: at the start of a piece, and how that changes in it.
        private val from = FloatArray(4)
        private val to = floatArrayOf(1f, 0f, 0f, 1f)
        private var on = false
        private var seen = MIDDLE

        fun begin(frames: Int) {
            on = place.now != MIDDLE || place.target != MIDDLE
            to.copyInto(from)
            for (i in 0 until frames) place.next()
            if (place.now != seen) find()
            if (place.now != MIDDLE) on = true
        }

        fun settle() {
            place.jump()
            find()
            on = place.now != MIDDLE
        }

        private fun find() {
            seen = place.now
            val far = (seen - MIDDLE) * 2
            val over = sin(abs(far) * PI / 2).toFloat()
            val stays = if (abs(far) >= 1) 0f else cos(far * PI / 2).toFloat()
            val even = 1 / sqrt(1 + over)
            to[0] = if (far <= 0) even else even * stays
            to[1] = if (far < 0) even * over else 0f
            to[2] = if (far > 0) even * over else 0f
            to[3] = if (far >= 0) even else even * stays
        }

        fun process(left: FloatArray, right: FloatArray, frames: Int) {
            if (!on) return
            val step = 1f / frames
            for (i in 0 until frames) {
                val much = (i + 1) * step
                val l = left[i]
                val r = right[i]
                left[i] = l * (from[0] + (to[0] - from[0]) * much) + r * (from[1] + (to[1] - from[1]) * much)
                right[i] = l * (from[2] + (to[2] - from[2]) * much) + r * (from[3] + (to[3] - from[3]) * much)
            }
        }

        private companion object { const val MIDDLE = .5f }
    }

    companion object {
        const val BY_HAND = 0
        const val AS_NOTES = 1
        const val AS_SOUND = 2
        private const val WAYS = 3
    }
}
