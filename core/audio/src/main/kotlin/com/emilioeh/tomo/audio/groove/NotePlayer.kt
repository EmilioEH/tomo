package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.DrumVoices
import com.emilioeh.tomo.audio.LevelMeter
import com.emilioeh.tomo.audio.PIECE
import com.emilioeh.tomo.audio.PreviewSynth
import com.emilioeh.tomo.audio.ShapedSound
import com.emilioeh.tomo.audio.Transport
import com.emilioeh.tomo.audio.fx.Bend
import com.emilioeh.tomo.audio.fx.TrackFx
import com.emilioeh.tomo.audio.sampler.ITS_PAD
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.SamplePlayer
import com.emilioeh.tomo.audio.tape.HIS_SOUNDS
import com.emilioeh.tomo.audio.tape.Looper
import com.emilioeh.tomo.audio.tape.TRACKS
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.SampleMode
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Plays the notes of all parts, round after round, next to the loops and with their loudness. Where a note falls
 * follows from the beat alone, so notes and loops stay together. Audio thread only.
 */
internal class NotePlayer(
    /** Only where a finger can pull the tape. */
    remembers: Boolean = true,
) {
    private val lanes = Array(TRACKS) { Lane(GroovePart.entries[it]) }
    private val heard = if (remembers) HeardTape() else null
    private var late = false
    private val left = FloatArray(PIECE)
    private val right = FloatArray(PIECE)
    private var playing = false
    private var lastBeat = 0.0
    private var queuedBeat = Double.POSITIVE_INFINITY
    private var queuedScores: List<PartScore?>? = null

    val hasNotes: Boolean get() {
        for (lane in lanes) if ((lane.score?.size ?: 0) > 0) return true
        return false
    }

    /** The notes that wait for their beat have not had it yet. */
    val hasQueue: Boolean get() = queuedScores != null

    val hasQueuedNotes: Boolean get() {
        val queued = queuedScores ?: return false
        for (score in queued) if ((score?.size ?: 0) > 0) return true
        return false
    }

    /** The jam goes round since a moment already, so the notes it missed are struck at once instead of not at all. */
    fun catchUp() {
        late = true
    }

    fun set(part: GroovePart, score: PartScore?) {
        lanes[part.ordinal].score = score
    }

    fun setOnPhone(part: GroovePart, onPhone: Boolean) {
        lanes[part.ordinal].onPhone = onPhone
    }

    fun queueSwap(atBeat: Double, scores: List<PartScore?>?) {
        if (scores == null) {
            queuedScores = null
            queuedBeat = Double.POSITIVE_INFINITY
        } else {
            queuedScores = scores
            queuedBeat = atBeat
        }
    }

    /** His finger on Live: a bend in half steps, and how many beats there are between the hits of a roll. */
    fun hold(track: Int, bend: Float, roll: Float) {
        lanes.getOrNull(track)?.hold(bend, roll)
    }

    fun setSample(slot: Int, sample: SampleEdits?) {
        for (lane in lanes) lane.setSample(slot, sample)
    }
    fun samples(): List<SampleEdits?> = lanes[HIS_SOUNDS].sounds()

    fun use(part: GroovePart, sound: PartSound, shaped: ShapedSound? = null, kit: HisKit? = null) = lanes[part.ordinal].use(sound, shaped, kit)

    /** Played by hand, so it sounds at once. */
    fun touch(part: GroovePart, pitch: Int, chord: Chord?, velocity: Int, octaves: Int) = lanes[part.ordinal].touch(pitch, chord, velocity, octaves)

    /** Adds what is played by hand to both. */
    fun renderHands(looper: Looper, toLeft: FloatArray, toRight: FloatArray, frames: Int, fx: TrackFx, meter: LevelMeter? = null) {
        for (lane in lanes) lane.renderHand(looper.volumeOf(lane.index), toLeft, toRight, frames, fx, meter)
    }

    fun letGoOfHands() {
        for (lane in lanes) lane.letGoOfHand()
    }

    /** What the parts play now. Any thread. */
    fun scores(): List<PartScore?> = lanes.map { it.score }
    fun sounds(): List<PartSound> = lanes.map { it.sound }
    fun kits(): List<HisKit?> = lanes.map { it.kit }
    fun shaped(): List<ShapedSound?> = lanes.map { it.shaped }
    fun onPhone(): List<Boolean> = lanes.map { it.onPhone }

    /** Plays what is due now and says how many frames there are until the next note starts or ends. */
    fun play(transport: Transport, looper: Looper): Int {
        if (!looper.playing || !transport.running) {
            if (playing) for (lane in lanes) lane.letGo()
            playing = false
            return Int.MAX_VALUE
        }
        val now = transport.beatsIn
        val frame = 1 / transport.framesPerBeat
        if (!playing) {
            for (lane in lanes) lane.start(if (late) looper.zeroBeat else now, looper.partLoudness(lane.index), looper.soundsLoudness(lane.index))
        } else if (now < lastBeat - 2 * frame || now > lastBeat + 2 * PIECE * frame) {
            for (lane in lanes) lane.letGo() // the clock it follows jumped, so where they should end is anyone's guess
        }
        var wait = Int.MAX_VALUE
        val queued = queuedScores
        if (queued != null) {
            if (now >= queuedBeat - 1e-6) {
                for (i in 0 until TRACKS) {
                    val next = queued.getOrNull(i)
                    if (lanes[i].score !== next) {
                        lanes[i].score = next
                        lanes[i].letGo()
                    }
                }
                queuedScores = null
                queuedBeat = Double.POSITIVE_INFINITY
                looper.notesThere = hasNotes
            } else {
                wait = minOf(wait, transport.framesUntil(queuedBeat))
            }
        }
        playing = true
        lastBeat = now
        for (lane in lanes) wait = minOf(wait, lane.play(transport, now, frame, looper.zeroBeat, looper.loopBars * 4.0, late))
        late = false
        return wait
    }

    /** Adds the parts to both. Call before the looper's own render, because the tape moves on there. */
    fun render(transport: Transport, looper: Looper, toLeft: FloatArray, toRight: FloatArray, frames: Int, fx: TrackFx, meter: LevelMeter? = null) {
        left.fill(0f, 0, frames)
        right.fill(0f, 0, frames)
        for (lane in lanes) lane.render(if (lane.sounds) looper.partLoudness(lane.index) else 0f, looper.soundsLoudness(lane.index), left, right, frames, fx, meter, looper.slowLoudness)
        val pace = transport.framesPerBeat
        val speed = looper.speed
        val faster = looper.faster(frames, pace)
        heard?.remember(left, right, frames)
        // Coming back from his finger they fade in, while the loops get up to speed.
        if (!looper.pulled && speed != 1.0) for (i in 0 until frames) {
            val loud = ((speed + faster * i) * SOFTER_WHEN_SLOW).coerceIn(0.0, 1.0).toFloat()
            left[i] *= loud
            right[i] *= loud
        }
        heard?.process(left, right, frames, looper.pulled, looper.beatsBehind(transport) * pace, speed, faster, looper.loopBars * 4 * pace)
        for (i in 0 until frames) {
            toLeft[i] += left[i]
            toRight[i] += right[i]
        }
    }

    /** One track. The first five are always the same kind, and the others are what their sound is for. */
    private class Lane(part: GroovePart) {
        val index = part.ordinal
        private val any = index > HIS_SOUNDS
        @Volatile var score: PartScore? = null
        @Volatile var onPhone: Boolean = true

        /** The FM-1 may play the drums, but his own sounds are only here. */
        val sounds: Boolean get() = onPhone || score?.hasSounds == true

        @Volatile var sound = PartSound.first(part)
            private set

        /** How he shaped [sound]. */
        @Volatile var shaped: ShapedSound? = null
            private set

        /** His own kit, in place of the drums of [sound]. */
        @Volatile var kit: HisKit? = null
            private set

        private val drums = if (any || part == GroovePart.DRUMS) DrumVoices() else null
        private val synth = newSynth()

        /** His own sounds: the notes of Samples, and on Drums the ones under the drums. */
        private val samples = if (any || part == GroovePart.SAMPLES || part == GroovePart.DRUMS) SamplePlayer() else null

        private fun newSynth() = (sound.keys ?: if (any) PartSound.SOFT_PIANO.keys else null)?.let { PreviewSynth(it, it) }

        // His own notes have voices of their own, so they never cut off the loop's.
        private val handDrums = if (any || part == GroovePart.DRUMS) DrumVoices() else null
        private val hand = newSynth()

        /** What he plays on the first Samples track is heard by itself, like everything he taps on the Sound page. */
        private val handSamples = if (any) SamplePlayer() else null

        /** Every note before this beat has had its turn. */
        private var from = 0.0
        private var next = 0
        private var nextBeat = 0.0
        private var among = 0
        private var loud = 0f
        private var soundsLoud = 0f

        // What sounds now and when it ends. A chord counts as one, under the key CHORD.
        private val keys = IntArray(MOST_HELD)
        private val ends = DoubleArray(MOST_HELD)
        private var held = 0

        private val left = FloatArray(PIECE)
        private val right = FloatArray(PIECE)
        private val ownLeft = FloatArray(PIECE)
        private val ownRight = FloatArray(PIECE)

        private val made = Bend { l, r, frames ->
            l.fill(0f, 0, frames)
            r.fill(0f, 0, frames)
            drums?.render(l, r, frames)
            synth?.render(l, r, frames)
        }
        private val sampled = samples?.let { player ->
            Bend { l, r, frames ->
                l.fill(0f, 0, frames)
                r.fill(0f, 0, frames)
                player.render(l, r, frames)
            }
        }

        // The drums that come again and again under his finger.
        private var roll = 0f
        private val rolled = IntArray(MOST_ROLLED)
        private val rolledHard = IntArray(MOST_ROLLED)
        private var rolledCount = -1

        fun hold(bend: Float, roll: Float) {
            made.much.target = bend
            sampled?.much?.target = bend
            this.roll = roll
            if (roll <= 0) rolledCount = -1
        }

        fun setSample(slot: Int, sample: SampleEdits?) {
            samples?.set(slot, sample)
            handSamples?.set(slot, sample)
        }
        fun sounds(): List<SampleEdits?> = samples!!.sounds()

        fun use(sound: PartSound, shaped: ShapedSound?, kit: HisKit?) {
            if (sound.part != this.sound.part) {
                letGo()
                letGoOfHand()
            }
            this.sound = sound
            this.shaped = shaped
            this.kit = kit
            drums?.use(sound.kit, shaped?.drums, kit)
            handDrums?.use(sound.kit, shaped?.drums, kit)
            val keys = shaped?.keys ?: sound.keys ?: return
            synth?.use(keys, keys)
            hand?.use(keys, keys)
        }

        fun start(beat: Double, loudness: Float, sounds: Float) {
            from = beat
            loud = loudness
            soundsLoud = sounds
        }

        fun letGo() {
            synth?.letGoOfEverything()
            samples?.silence()
            held = 0
        }

        fun play(transport: Transport, now: Double, frame: Double, zero: Double, jamBeats: Double, late: Boolean): Int {
            if (!sounds) {
                if (held > 0) letGo()
                from = now
                return Int.MAX_VALUE
            }
            // Pieces end where notes fall, so nothing can have been missed; after a jump it goes on from here.
            if (!late) from = from.coerceIn(now - 1.5 * frame, now + 2 * frame)
            while (true) {
                find(zero, jamBeats)
                if (rolls) findRoll(zero)
                var ending = -1
                for (i in 0 until held) if (ending < 0 || ends[i] < ends[ending]) ending = i
                val ends = ending >= 0 && ends[ending] <= nextBeat
                if (!ends && nextBeat == NEVER) return Int.MAX_VALUE
                val wait = transport.framesUntil(if (ends) this.ends[ending] else nextBeat)
                if (wait > 0) return wait
                if (ends) end(ending) else if (rolls) hitAgain() else hit()
            }
        }

        /** Finds the first note from [from] on. */
        private fun find(zero: Double, jamBeats: Double) {
            nextBeat = NEVER
            val score = score ?: return
            // A pattern that is longer than the jam keeps what does not fit.
            val beats = minOf(score.beats, jamBeats)
            val count = score.before(beats)
            among = count
            if (count == 0) return
            val start = maxOf(from, zero)
            var round = floor((start - zero) / beats)
            next = score.before(start - zero - round * beats)
            // Adding and taking away again may be off by a hair.
            while (next > 0 && zero + round * beats + score.at[next - 1] >= start) next--
            while (true) {
                if (next >= count) {
                    next = 0
                    round++
                }
                nextBeat = zero + round * beats + score.at[next]
                if (nextBeat >= start) return
                next++
            }
        }

        private val rolls get() = roll > 0 && score?.kind == GroovePart.DRUMS

        /** In place of the next note of the pattern, which is passed over: the next time that the roll strikes. */
        private fun findRoll(zero: Double) {
            val score = score ?: return
            if (nextBeat == NEVER) return
            if (rolledCount < 0) {
                // What was heard last is what came before the next one, all that fell together.
                val last = if (next > 0) next - 1 else among - 1
                rolledCount = 0
                for (i in 0 until among) if (score.at[i] == score.at[last] && rolledCount < MOST_ROLLED) {
                    rolled[rolledCount] = score.pitch[i]
                    rolledHard[rolledCount++] = score.velocity[i]
                }
            }
            nextBeat = maxOf(zero, zero + ceil((from - zero) / roll - 1e-9) * roll)
        }

        private fun hitAgain() {
            for (i in 0 until rolledCount) hitDrum(rolled[i], rolledHard[i])
            from = nextBeat + roll / 2
        }

        /** Starts the note that was found, and all that fall on the same beat. */
        private fun hit() {
            val score = score ?: return
            val beat = score.at[next]
            var i = next
            while (i < score.size && score.at[i] == beat) {
                when (score.kind) {
                    GroovePart.DRUMS -> hitDrum(score.pitch[i], score.velocity[i])
                    GroovePart.SAMPLES -> sample(score, i)
                    else -> note(score, i)
                }
                i++
            }
            from = Math.nextUp(nextBeat)
        }

        private fun hitDrum(pitch: Int, velocity: Int) {
            if (pitch >= SOUND_PITCH) samples?.on(slotIn(pitch), ITS_PAD, velocity, once = true)
            else if (onPhone) drums?.hit(DRUMS[pitch], velocity)
        }

        /** A sound that is only heard while it is held ends with the note. One that goes on by itself would never end, so it plays once. */
        private fun sample(score: PartScore, i: Int) {
            val samples = samples ?: return
            val pitch = score.pitch[i]
            val slot = slotIn(pitch)
            val key = keyIn(pitch)
            for (k in held - 1 downTo 0) if (keys[k] == pitch) forget(k)
            samples.on(slot, key, score.velocity[i], once = key == ITS_PAD && samples.modeOf(slot) == SampleMode.LOOP)
            hold(pitch, score, i)
        }

        private fun note(score: PartScore, i: Int) {
            val synth = synth ?: return
            val chord = score.chord[i]
            val key = if (chord != null) CHORD else score.pitch[i]
            // Only the same key makes way, and a chord for a chord.
            for (k in held - 1 downTo 0) if (keys[k] == key) forget(k)
            if (chord != null) synth.chord(chord, score.velocity[i], audible = true, octaves = score.octaves) else synth.press(key, score.velocity[i])
            hold(key, score, i)
        }

        private fun hold(key: Int, score: PartScore, i: Int) {
            if (held == MOST_HELD) end(0)
            keys[held] = key
            ends[held] = nextBeat + score.long[i]
            held++
        }

        private fun end(k: Int) {
            val key = keys[k]
            if (key == CHORD) synth?.chord(null, 0, audible = true) else if (key >= SOUND_PITCH) samples?.off(slotIn(key), keyIn(key)) else synth?.letGo(key)
            forget(k)
        }

        private fun forget(k: Int) {
            held--
            for (i in k until held) {
                keys[i] = keys[i + 1]
                ends[i] = ends[i + 1]
            }
        }

        fun touch(pitch: Int, chord: Chord?, velocity: Int, octaves: Int) {
            when {
                sound.part == GroovePart.SAMPLES -> if (velocity > 0) handSamples?.on(slotIn(pitch), keyIn(pitch), velocity) else handSamples?.off(slotIn(pitch), keyIn(pitch))
                sound.part == GroovePart.DRUMS -> if (velocity > 0) handDrums?.hit(DRUMS[pitch], velocity)
                chord != null || pitch < 0 -> hand?.chord(chord.takeIf { velocity > 0 }, velocity, audible = true, octaves = octaves)
                velocity > 0 -> hand?.press(pitch, velocity)
                else -> hand?.letGo(pitch)
            }
        }

        fun letGoOfHand() {
            hand?.letGoOfEverything()
            handSamples?.silence()
        }

        fun renderHand(loudness: Float, toLeft: FloatArray, toRight: FloatArray, frames: Int, fx: TrackFx, meter: LevelMeter?) {
            // What he taps on Samples comes from elsewhere, and silence in between would tear the effects on it.
            if (handDrums == null && hand == null && handSamples == null) return
            left.fill(0f, 0, frames)
            right.fill(0f, 0, frames)
            handDrums?.render(left, right, frames)
            hand?.render(left, right, frames)
            handSamples?.render(left, right, frames)
            for (i in 0 until frames) {
                left[i] *= loudness
                right[i] *= loudness
                toLeft[i] += left[i]
                toRight[i] += right[i]
            }
            meter?.add(index, left, right, frames)
            if (fx.isActive(index)) fx.colorHand(index, left, right, frames)
        }

        fun render(loudness: Float, sounds: Float, toLeft: FloatArray, toRight: FloatArray, frames: Int, fx: TrackFx, meter: LevelMeter?, slow: Float) {
            made.make(left, right, frames)
            // All the way down is silence, and silence costs its distortion nothing.
            if (abs(loudness - loud) < 1e-6f) loud = loudness
            val loudBefore = loud
            for (i in 0 until frames) {
                loud += (loudness - loud) * GLIDE
                left[i] *= loud
                right[i] *= loud
            }
            if (sampled != null) {
                // Under the drums they are as loud as the Samples track, and on it that is the loudness of the track itself.
                val under = sound.part == GroovePart.DRUMS
                sampled.make(ownLeft, ownRight, frames)
                val from = loudBefore
                for (i in 0 until frames) {
                    soundsLoud += (sounds - soundsLoud) * GLIDE
                    val much = if (under) soundsLoud else from + (loud - from) * (i + 1) / frames
                    left[i] += ownLeft[i] * much
                    right[i] += ownRight[i] * much
                }
            }
            meter?.add(index, left, right, frames, slow)
            if (fx.isActive(index)) fx.color(index, TrackFx.AS_NOTES, left, right, frames)
            for (i in 0 until frames) {
                toLeft[i] += left[i]
                toRight[i] += right[i]
            }
        }
    }

    private companion object {
        const val NEVER = Double.POSITIVE_INFINITY
        const val CHORD = -1
        const val MOST_HELD = 16
        const val MOST_ROLLED = 8
        const val GLIDE = 0.004f // about 5 ms
        const val SOFTER_WHEN_SLOW = 4.0
        val DRUMS = DrumVoice.entries.toTypedArray()
    }
}
