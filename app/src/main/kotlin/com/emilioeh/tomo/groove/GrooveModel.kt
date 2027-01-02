package com.emilioeh.tomo.groove

import androidx.compose.ui.graphics.Color
import com.emilioeh.tomo.PhoneSound
import com.emilioeh.tomo.audio.ShapeKnob
import com.emilioeh.tomo.audio.ShapedSound
import com.emilioeh.tomo.audio.groove.FirstTake
import com.emilioeh.tomo.audio.groove.HeardNote
import com.emilioeh.tomo.audio.groove.HisKit
import com.emilioeh.tomo.audio.groove.LiveTake
import com.emilioeh.tomo.audio.groove.NoteAt
import com.emilioeh.tomo.audio.groove.PartScore
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.groove.PatternBook
import com.emilioeh.tomo.audio.groove.PatternTiming
import com.emilioeh.tomo.audio.groove.PlayPart
import com.emilioeh.tomo.audio.groove.QueuePartsAt
import com.emilioeh.tomo.audio.groove.SWING
import com.emilioeh.tomo.audio.groove.SWINGS
import com.emilioeh.tomo.audio.groove.SetPartNotes
import com.emilioeh.tomo.audio.groove.SetPartPlayer
import com.emilioeh.tomo.audio.groove.SetPartSound
import com.emilioeh.tomo.audio.groove.Under
import com.emilioeh.tomo.audio.groove.heardIn
import com.emilioeh.tomo.audio.groove.midiNotes
import com.emilioeh.tomo.audio.groove.octavesOf
import com.emilioeh.tomo.audio.groove.quantizeBefore
import com.emilioeh.tomo.audio.groove.soundPitch
import com.emilioeh.tomo.audio.groove.swings
import com.emilioeh.tomo.audio.groove.timing
import com.emilioeh.tomo.audio.groove.writtenIn
import com.emilioeh.tomo.audio.sampler.ITS_PAD
import com.emilioeh.tomo.audio.tape.ClearTrack
import com.emilioeh.tomo.audio.tape.GoRound
import com.emilioeh.tomo.audio.tape.LetGoOfTape
import com.emilioeh.tomo.audio.tape.LoopSnapshot
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.RecordFirst
import com.emilioeh.tomo.audio.tape.SetOverdub
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.audio.tape.SetOnly
import com.emilioeh.tomo.audio.tape.SetTrack
import com.emilioeh.tomo.audio.tape.EVERYTHING
import com.emilioeh.tomo.audio.tape.StartJam
import com.emilioeh.tomo.audio.tape.StopTapeAt
import com.emilioeh.tomo.audio.tape.TapTrack
import com.emilioeh.tomo.audio.tape.TapeSnapshot
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.ChordStep
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GrooveDoc
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.OwnSound
import com.emilioeh.tomo.contracts.PartDoc
import com.emilioeh.tomo.contracts.PartPlayer
import com.emilioeh.tomo.contracts.Quantize
import com.emilioeh.tomo.play.CHORD_PADS
import com.emilioeh.tomo.play.FEELING_BEATS
import com.emilioeh.tomo.play.Flavor
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.PROGRESSION_CHORDS
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.play.chordOn
import com.emilioeh.tomo.play.inScale
import com.emilioeh.tomo.play.movedTo
import com.emilioeh.tomo.play.padsFor
import com.emilioeh.tomo.play.progressionChords
import com.emilioeh.tomo.play.progressionPads
import com.emilioeh.tomo.play.sane
import com.emilioeh.tomo.tape.TapeModel
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.mix
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Something that Tomo in the corner reacts to. */
enum class Moment { TOOK, SAVED, SWAPPED, CLEARED }

/** One part as the screens draw it. */
class PartNow(
    val book: PatternBook,
    val sound: PartSound,
    val timing: PatternTiming,
    val player: PartPlayer = PartPlayer.PHONE,
    /** The first five always are. The others once he adds them. */
    val there: Boolean = book.part.ordinal < FIRST_PARTS,
    /** What he taps in. Only the squares follow it: every note stays where it is. */
    val steps: StepSize = StepSize.SIXTEENTHS,
    /** The whole track is heard so many octaves higher. Its notes do not know, so the way back is exact. */
    val octave: Int = 0,
    /** The jam's, for what swings on it. */
    val swing: Double = SWING,
    /** His own word for it. Null: what it is always called. */
    val name: String? = null,
    /** What he made of [sound], kept or not yet. Null: it is as Tomo made it. */
    val own: OwnSound? = null,
    /** What he picked for the whole track. Null: nothing yet, so each take is heard as it says itself. */
    val quantize: Quantize? = null,
) {
    /** How its notes sit on the beat, also when that comes from before he could pick it for a whole track. */
    val quantized: Quantize get() = quantize ?: book.now.quantizeBefore

    /** What its sound is called. */
    val soundName: String get() = own?.name?.ifEmpty { null } ?: if (isHisKit) "Your kit" else sound.title

    /** Some of its drums are others than its kit has. */
    val isHisKit: Boolean get() = own?.pads.orEmpty().isNotEmpty()

    /** What lies where [drum] is, in a word. */
    fun drumName(drum: DrumVoice): String = own?.pads?.firstOrNull { it.drum == drum }?.let { pad -> pad.sample?.name ?: PartSound.of(GroovePart.DRUMS).firstOrNull { it.name == pad.kit }?.pads?.get((pad.from ?: drum).ordinal)?.let(::drumWord) } ?: drumWord(sound.pads[drum.ordinal])

    /** Which of the first five it is like, which its sound says. */
    val kind: GroovePart get() = sound.part

    fun with(book: PatternBook = this.book, sound: PartSound = this.sound, player: PartPlayer = this.player, there: Boolean = this.there, steps: StepSize = this.steps, octave: Int = this.octave, swing: Double = this.swing, name: String? = this.name, /** Another sound has nothing of the one before. */ own: OwnSound? = this.own.takeIf { sound == this.sound }, quantize: Quantize? = this.quantize) =
        PartNow(book, sound, if (book.now === this.book.now && swing == this.swing && quantize == this.quantize) timing else book.now.timing(swing, quantize), player, there, steps, octave, swing, name, own, quantize)
    val bars get() = book.now.bars
    val beats get() = bars * 4
    val hasNotes get() = book.now.takes.isNotEmpty()
    val count get() = book.now.takes.sumOf { it.notes.size }
}

/** How far one step goes when he taps notes in, and how many of them a beat has. */
enum class StepSize(val squares: Int, val title: String) {
    FOURTHS(1, "4ths"), EIGHTHS(2, "8ths"), SIXTEENTHS(4, "16ths"), THIRTY_SECONDS(8, "32nds"), TRIPLETS(3, "Triplets");

    companion object {
        fun of(squares: Int): StepSize = entries.firstOrNull { it.squares == squares } ?: SIXTEENTHS
    }
}

/** Drums, Bass, Rhythm, Lead and Samples. */
const val FIRST_PARTS = 5

/** A song has no more places than this. */
const val MOST_PLACES = 32

data class GrooveUi(
    val key: Key = Key(0, Scale.MAJOR),
    val parts: List<PartNow> = GroovePart.entries.map { PartNow(PatternBook(it), PartSound.first(it), GroovePattern().timing()) },
    /** The chosen part's squares are open, instead of all parts. */
    val steps: Boolean = false,
    /** Which bar Tap steps shows. */
    val bar: Int = 0,
    /** Which pattern letter is active: 0 = A .. 3 = D. */
    val letter: Int = 0,
    /** Pattern letter queued to swap in at the next Bar 1 while playing. */
    val queuedLetter: Int? = null,
    /** The letters one after the other, each for one round of the jam. */
    val song: List<Int> = emptyList(),
    /** The letters belong to the song now: a tap puts one at its end, and Play goes through it once. */
    val songOn: Boolean = false,
    /** Which place of the song is heard. */
    val songAt: Int? = null,
    /** The letters he has been to. The others are still blank and wait to be a copy of the one he comes from. */
    val opened: Set<Int> = setOf(0),
    /** True when any part in any letter A..D holds notes. */
    val hasAnyNotes: Boolean = false,
    /** Active firmware's Groove part MIDI channels (empty when unplugged or on FoMni-1). */
    val fm1Channels: Map<GroovePart, Int> = emptyMap(),
    /** For each part, the drum, note or chord that he taps in. */
    val lanes: List<Int> = List(GroovePart.entries.size) { 0 },
    /** The note he holds to change it. */
    val picked: NoteAt? = null,
    /** The beat he holds to choose three or four squares for it. */
    val pickedBeat: Int? = null,
    /** He plays and Tomo keeps it. */
    val recording: Boolean = false,
    /** The first take of an empty jam: it waits for his first note, and what he plays makes the loop's length and speed. */
    val first: Boolean = false,
    /** That first note has not come yet. */
    val waiting: Boolean = false,
    /** While he records, the open part with what he has played so far. */
    val live: PartNow? = null,
    /** The part that the feels under a finished take are about. */
    val fresh: GroovePart? = null,
    /** The pads under his fingers. */
    val down: Set<Int> = emptySet(),
    /** Record keeps the sound itself, not notes that can be changed. */
    val keepsSound: Boolean = false,
    /** The recordings that are on their way into memory. The sound before them plays on. */
    val opening: PartSound? = null,
    /** What the chord pads add to their chord. */
    val flavor: Flavor? = null,
    /** A chord on the pads goes on after the finger is gone, until the next one. */
    val hold: Boolean = false,
    /** The parts he plays note by note: all strings are notes of the key, for a melody, and there are no chords. */
    val notesOn: Set<GroovePart> = emptySet(),
    /** What the other parts play is marked on the pads, the strings and the strip. */
    val marks: Boolean = false,
    /** The one drum that is heard of a track while he shapes it. Never saved. */
    val soloDrum: Pair<GroovePart, DrumVoice>? = null,
    /** Four chords to follow, by their pads. Empty when he follows none, or a [feeling]. */
    val progression: List<Int> = emptyList(),
    /** Chords to follow that may leave the key, with how long each lasts. They lie on the pads themselves then. */
    val feeling: List<ChordStep> = emptyList(),
    /** Which of them his fingers have come to while nothing plays. */
    val progressionAt: Int = 0,
    /** Bass, Rhythm, Lead and those like them go along with those chords. */
    val follows: Boolean = false,
    /** How long the jam is, which says how long each of the chords is. */
    val loopBars: Int = 4,
    /** Where the second half of a beat starts in what swings, from .5 for not at all. */
    val swing: Double = SWING,
    /** The tracks that have notes under any letter, and those of them whose notes all swing. */
    val withNotes: Set<GroovePart> = emptySet(),
    val swinging: Set<GroovePart> = emptySet(),
    /** His own sounds, by their pads. */
    val soundNames: List<String?> = emptyList(),
) {
    /** What there is, in the order of the bar. */
    val tracks: List<GroovePart> = parts.filter { it.there }.map { it.book.part }
    val canAdd: Boolean get() = tracks.size < parts.size

    /** Which of the first five [part] is, or is like. */
    fun kind(part: GroovePart): GroovePart = of(part).kind
    private fun nth(part: GroovePart): Int = tracks.filter { kind(it) == kind(part) }.indexOf(part) + 1

    /** His own word for it, or else [usualName]. */
    fun name(part: GroovePart): String = of(part).name ?: usualName(part)

    /** "Bass", or "Bass 2" for the second one. */
    fun usualName(part: GroovePart): String = if (part.ordinal < FIRST_PARTS) part.word else "${kind(part).word} ${nth(part)}"

    /** One he added has a shade of the color of what it is like. */
    fun color(part: GroovePart): Color = kind(part).color.let { color ->
        if (part.ordinal < FIRST_PARTS) color else when (nth(part)) {
            2 -> mix(color, Color.White, .42f)
            3 -> mix(color, Tomo.Night, .3f)
            else -> mix(color, Color.White, .68f)
        }
    }

    fun showsNotes(part: GroovePart): Boolean = part in notesOn
    /** His sounds are not chords, so for them each string is a note anyway. */
    fun hasAllNotes(part: GroovePart): Boolean = part in notesOn || kind(part) == GroovePart.SAMPLES

    val hasNotes get() = parts.any { it.hasNotes }

    /** The chords, when there are any. */
    val hasChords: Boolean get() = progression.isNotEmpty() || feeling.isNotEmpty()

    /** What lies on the eight chord pads. */
    val padChords: List<Chord> = if (feeling.isEmpty()) chordsOf(key) else padsFor(feeling, key)
    val chordsNow: Follow? = if (!hasChords) null else Follow(progressionChords, chordsOf(key), key.jam, loopBars, feeling)
    private val heardOf = arrayOfNulls<PartNow>(parts.size)

    /** What a part really plays: what he put in, or that along with the chords. */
    fun heard(part: GroovePart): PartNow {
        val his = shown(part)
        if (!follows || chordsNow == null) return his
        return heardOf[part.ordinal] ?: his.with(PatternBook(part, following(part, his.book.now))).also { heardOf[part.ordinal] = it }
    }

    fun following(part: GroovePart, pattern: GroovePattern, rhythm: PartNow = shown(GroovePart.RHYTHM)): GroovePattern {
        val chords = chordsNow
        if (!follows || chords == null) return pattern
        return pattern.following(kind(part), chords, rhythm.timing.notes, rhythm.beats)
    }
    fun of(part: GroovePart) = parts[part.ordinal]
    fun isOnFm1(part: GroovePart): Boolean = of(part).player == PartPlayer.FM1 && part in fm1Channels

    /** What lies on the drum pads of a part, which depends on its kit. */
    fun drumPads(part: GroovePart): List<String> = if (isOnFm1(part)) PartSound.DRUM_KIT.pads.map(::drumWord) else DrumVoice.entries.map(of(part)::drumName)
}

/** A part as it sounds now, with what he is just playing. */
fun GrooveUi.shown(part: GroovePart): PartNow = live?.takeIf { it.book.part == part } ?: of(part)

/** The notes of all parts: tapping them in, playing them live, A-D patterns, ideas, and FM-1 routing. Main thread only. */
class GrooveModel(
    private val phone: PhoneSound,
    private val tape: TapeModel,
    private val scope: CoroutineScope,
    /** How much later he hears things than the phone thinks, in ms. */
    private val lateMs: () -> Int,
    /** Turns the click on for a take that has nothing to play along with, and off again. */
    private val click: (Boolean) -> Unit,
    /** He touched something that should sound. */
    private val wake: () -> Unit,
    private val onKeep: () -> Unit,
    /** Gets what a sound needs into memory and then goes on. */
    private val fetch: (PartSound, then: () -> Unit) -> Unit = { _, then -> then() },
    private val fm1Channels: () -> Map<GroovePart, Int> = { emptyMap() },
    private val sendFm1Note: (GroovePart, Int, Int, Long) -> Boolean = { _, _, _, _ -> false },
    private val onFm1Score: (GroovePart, PartScore?) -> Unit = { _, _ -> },
    private val onFm1Part: (GroovePart, Boolean) -> Unit = { _, _ -> },
    private val onQueueSwap: (Double, List<PartScore?>?) -> Unit = { _, _ -> },
    private val onReleaseFm1Part: (GroovePart) -> Unit = { },
    /** His own sounds, that lie under the drums. */
    private val soundName: (slot: Int) -> String? = { null },
    private val soundDown: (finger: Long, slot: Int, key: Int) -> Unit = { _, _, _ -> },
    private val soundUp: (finger: Long) -> Unit = { },
    /** The sound that the strings of a Samples track play. */
    private val pickedSound: () -> Int = { 0 },
    private val onMoment: (Moment) -> Unit = { },
    /** A new track is there, and it has nothing of the last one in its place. */
    private val onAdded: (GroovePart) -> Unit = { },
    /** Nothing else says how fast the jam is: no click, no drums of the phone's own, and Tomo does not follow the FM-1. */
    private val hisToLead: () -> Boolean = { false },
    /** What he played made the jam this fast. The sound knows it already. */
    private val onTempo: (Double) -> Unit = { },
    /** For what takes a moment. */
    private val work: CoroutineDispatcher = Dispatchers.Default,
    /** The recordings in his kits. */
    val padSounds: PadSounds = PadSounds(),
) {
    private val banks: MutableList<MutableList<PatternBook>> =
        MutableList(LETTERS) { GroovePart.entries.map { PatternBook(it) }.toMutableList() }
    private val visited: MutableSet<Int> = mutableSetOf(0)
    private var currentLetter = 0
    private var queuedTarget: Int? = null
    private var queuedSwapBeat = Double.POSITIVE_INFINITY
    private var queuedScores: List<PartScore?>? = null
    private val ideaNext = IntArray(GroovePart.entries.size)
    private var ideaStreak: GroovePart? = null

    private val _state = MutableStateFlow(GrooveUi(fm1Channels = fm1Channels()))
    val state: StateFlow<GrooveUi> = _state

    /** The loops and the parts share their loudness, mute and which one is chosen. */
    val part: GroovePart get() = GroovePart.entries[tape.state.value.chosen]
    private val now: PartNow get() = _state.value.of(part)

    /** What the chosen part is like: one of the first five. */
    private val kind: GroovePart get() = now.kind

    fun isOnFm1(part: GroovePart): Boolean = _state.value.of(part).player == PartPlayer.FM1 && part in fm1Channels()

    val hasActiveFm1Parts: Boolean
        get() = GroovePart.entries.any { part -> isOnFm1(part) && (_state.value.of(part).hasNotes || _state.value.songOn && _state.value.song.any { banks[it][part.ordinal].now.takes.isNotEmpty() }) }

    /** Unmuted FM-1-played note parts of a letter that are not hidden behind a recorded audio loop. */
    fun activeFm1Parts(tape: TapeSnapshot, letter: Int = currentLetter): List<GroovePart> =
        GroovePart.entries.filter { isOnFm1(it) && banks[letter][it.ordinal].now.takes.isNotEmpty() && !tape.loops[it.ordinal].muted && tape.loops[it.ordinal].bars == 0 }

    /** True if [part] has notes in any pattern letter A..D. */
    fun hasNotesOn(part: GroovePart): Boolean = banks.any { it[part.ordinal].now.takes.isNotEmpty() }

    // ---- pages

    /** The part that every page is about from now on. A take in another part ends, and is kept. */
    fun choose(part: GroovePart) {
        if (part == this.part) return
        // While it still waits for his first note, it waits for one in the other part instead.
        val waits = first?.waiting == true
        if (waits) dropFirst()
        endAnyTake()
        letGo()
        ideaStreak = null
        tape.choose(part.ordinal)
        _state.update { it.copy(bar = 0, picked = null, pickedBeat = null, fresh = null) }
        if (waits) startFirst()
    }

    /** The squares of a part. */
    fun openSteps(part: GroovePart = this.part) {
        choose(part)
        if (first?.waiting == true) dropFirst()
        letGo()
        _state.update { it.copy(steps = true, bar = it.bar.coerceAtMost(it.of(part).bars - 1), picked = null, pickedBeat = null) }
    }

    /** He sees them on Arrange. A take goes on. */
    fun showSteps(on: Boolean) = _state.update { it.copy(steps = on, bar = it.bar.coerceAtMost(it.of(part).bars - 1), picked = null, pickedBeat = null) }

    fun close() {
        letGo()
        _state.update { it.copy(steps = false, picked = null, pickedBeat = null) }
    }

    fun showBar(bar: Int) = _state.update { it.copy(bar = bar.coerceIn(0, it.of(part).bars - 1), picked = null, pickedBeat = null) }

    /** There is a recording or there are notes. */
    fun hasSomething(part: GroovePart): Boolean = phone.now.tape.loops[part.ordinal].bars > 0 || _state.value.of(part).hasNotes

    /** What the big shape of a part does: mute and unmute what is there. False when it is empty. */
    fun tapPart(part: GroovePart): Boolean {
        val loop = phone.now.tape.loops[part.ordinal]
        when {
            loop.state == LoopState.RECORDING || loop.state == LoopState.WAITING -> endAnyTake()
            !hasSomething(part) -> return false
            else -> setMuted(part, !loop.muted)
        }
        return true
    }

    fun setMuted(part: GroovePart, muted: Boolean) {
        phone.post(SetTrack(part.ordinal, phone.now.tape.loops[part.ordinal].volume, muted))
        onKeep()
    }

    // ---- A, B, C, D patterns

    fun chooseLetter(target: Int) {
        if (_state.value.songOn) return
        val dest = target.coerceIn(0, LETTERS - 1)
        ideaStreak = null
        endTake()
        if (dest == currentLetter) {
            cancelSwap()
            return
        }
        if (dest !in visited) {
            for (p in GroovePart.entries) {
                banks[dest][p.ordinal] = PatternBook(p, banks[currentLetter][p.ordinal].now)
            }
            visited += dest
            _state.update { it.copy(opened = visited.toSet()) }
        }
        if (beatNow()?.let { it >= phone.now.tape.zeroBeat } != true) {
            applyLetter(dest, postScores = true)
        } else {
            queue(dest, nextBarOne())
            _state.update { it.copy(queuedLetter = dest) }
        }
    }

    /** Where the jam is on the clock's count, or null while it stands still. */
    private fun beatNow(): Double? = phone.now.run { if (tape.playing && clock.running && clock.bpm > 0) (phone.nanos - clock.barOneNanos) * clock.bpm / 60e9 else null }

    /** Where the jam begins again, seen from now. */
    private fun nextBarOne(): Double {
        val tape = phone.now.tape
        val round = tape.loopBars * 4.0
        return tape.zeroBeat + (floor((((beatNow() ?: 0.0) - tape.zeroBeat).coerceAtLeast(0.0) + 0.05) / round) + 1.0) * round
    }

    private fun queue(letter: Int, atBeat: Double) {
        val scores = scoresUnder(letter)
        queuedTarget = letter
        queuedSwapBeat = atBeat
        queuedScores = scores
        phone.post(QueuePartsAt(atBeat, scores))
        onQueueSwap(atBeat, scores)
    }

    private fun cancelSwap() {
        if (queuedTarget == null) return
        queuedTarget = null
        queuedSwapBeat = Double.POSITIVE_INFINITY
        queuedScores = null
        _state.update { it.copy(queuedLetter = null) }
        phone.post(QueuePartsAt(Double.POSITIVE_INFINITY, null))
        onQueueSwap(Double.POSITIVE_INFINITY, null)
    }

    /** Quietly is for the song: Tomo does not turn around for it, and there is nothing new to keep. */
    private fun applyLetter(dest: Int, postScores: Boolean, quietly: Boolean = false) {
        val scores = queuedScores ?: scoresUnder(dest)
        currentLetter = dest
        scores.toTypedArray().copyInto(sent)
        queuedTarget = null
        queuedSwapBeat = Double.POSITIVE_INFINITY
        queuedScores = null
        _state.update { ui ->
            val nextParts = GroovePart.entries.map { p ->
                val book = banks[dest][p.ordinal]
                val old = ui.of(p)
                old.with(book)
            }
            ui.copy(
                letter = dest,
                queuedLetter = null,
                parts = nextParts,
                hasAnyNotes = computeHasAnyNotes(), withNotes = withNotes(), swinging = swinging(),
                picked = null,
                pickedBeat = null,
                fresh = null,
                bar = ui.bar.coerceAtMost(nextParts[part.ordinal].bars - 1),
            )
        }
        if (postScores) {
            if (!quietly) onMoment(Moment.SWAPPED)
            phone.post(QueuePartsAt(Double.POSITIVE_INFINITY, null))
            onQueueSwap(Double.POSITIVE_INFINITY, null)
            GroovePart.entries.forEachIndexed { i, p ->
                phone.post(SetPartNotes(p, scores[i]))
                onFm1Score(p, scores[i])
            }
        }
        if (!quietly) onKeep()
    }

    // ---- the song

    /** The song on its way. [next] is the place that comes after the one that is heard, and nothing of the song was heard before it [began]. */
    private class SongRun(var next: Int, var began: Boolean, var zero: Double, var bars: Int) {
        /** The end is planned: here everything stops. */
        var end = Double.POSITIVE_INFINITY
        var swapped = Double.NEGATIVE_INFINITY
        var beat = Double.NEGATIVE_INFINITY
    }

    private var run: SongRun? = null

    /** Something else needs the jam to go round as it is, like recording the FM-1 for a mix. */
    private var songRests = false

    /** With it on, Play goes through the song once. When the jam plays already, the song begins at the next bar 1. */
    fun setSongOn(on: Boolean) {
        if (on == _state.value.songOn) return
        ideaStreak = null
        if (on) {
            endAnyTake()
            cancelSwap()
        } else {
            leaveSong()
        }
        _state.update { it.copy(songOn = on, picked = null, pickedBeat = null) }
        if (!on) return
        if (phone.now.tape.playing) run = newRun(0) else toFirstPlace()
    }

    /** Puts a letter at the end. One that he has never opened is still blank, so there is nothing to put. */
    fun addToSong(letter: Int): Boolean {
        val ui = _state.value
        if (letter !in ui.opened || ui.song.size >= MOST_PLACES) return false
        songIs(ui.song + letter)
        return true
    }

    /** Takes out one place. When it is the one he hears, that goes on to its end. */
    fun takeOutOfSong(place: Int) {
        val song = _state.value.song
        if (place !in song.indices) return
        run?.let { if (place < it.next) it.next-- }
        _state.update { ui -> ui.copy(songAt = ui.songAt?.let { if (place < it) it - 1 else it.takeIf { place != it } }) }
        songIs(song.filterIndexed { i, _ -> i != place })
    }

    private fun songIs(song: List<Int>) {
        _state.update { it.copy(song = song) }
        val run = run
        when {
            run == null -> toFirstPlace()
            song.isEmpty() -> { run.next = 0; run.began = false; planAgain(run) } // goes round as it is
            else -> planAgain(run)
        }
        onKeep()
    }

    private fun newRun(next: Int) = phone.now.tape.run { SongRun(next, began = next > 0, zeroBeat, loopBars) }

    /** While nothing plays, he sees what Play begins with. */
    private fun toFirstPlace() {
        val ui = _state.value
        if (ui.songOn && !songRests && !phone.now.tape.playing) ui.song.firstOrNull()?.let { if (it != currentLetter) applyLetter(it, postScores = true, quietly = true) }
    }

    private fun leaveSong() {
        val run = run ?: return
        dropPlans(run)
        this.run = null
        _state.update { it.copy(songAt = null) }
    }

    private fun dropPlans(run: SongRun) {
        cancelSwap()
        if (run.end.isInfinite()) return
        run.end = Double.POSITIVE_INFINITY
        phone.post(StopTapeAt(Double.POSITIVE_INFINITY))
        onQueueSwap(Double.POSITIVE_INFINITY, null)
    }

    /** What comes next is another one now, or it comes at another time. Too close to it, the old plan stands. */
    private fun planAgain(run: SongRun) {
        val due = minOf(queuedSwapBeat, run.end)
        if (due.isInfinite() || due - (beatNow() ?: return) < TOO_CLOSE) return
        dropPlans(run)
        plan(run)
    }

    /** A whole round ahead, so that a slow moment of the phone never plays a letter twice. */
    private fun plan(run: SongRun) {
        val at = nextBarOne()
        run.zero = phone.now.tape.zeroBeat
        run.bars = phone.now.tape.loopBars
        val letter = _state.value.song.getOrNull(run.next)
        if (letter != null) return queue(letter, at)
        if (!run.began) return
        run.end = at
        phone.post(StopTapeAt(at))
        onQueueSwap(at, List(GroovePart.entries.size) { null }) // the FM-1 gets its notes a little ahead, and here there are none
    }

    /** Goes along with what is heard, many times a second. */
    private fun followSong(playing: Boolean) {
        val beat = beatNow().takeIf { playing }
        val before = run
        if (beat == null || before != null && beat < before.beat - 1) { // it stopped, or it began again
            if (before != null) endSong()
            if (beat == null) return
        }
        val run = run ?: newRun(if (_state.value.song.firstOrNull() == currentLetter) 1 else 0).also { new ->
            run = new
            _state.update { it.copy(songAt = 0.takeIf { new.began }) }
        }
        run.beat = beat!!
        queuedTarget?.let { letter ->
            if (beat < queuedSwapBeat) return@let
            run.swapped = queuedSwapBeat
            applyLetter(letter, postScores = false, quietly = true)
            // He may have taken it out in the last moment.
            val here = run.next.takeIf { _state.value.song.getOrNull(it) == letter }
            if (here != null) { run.next = here + 1; run.began = true }
            _state.update { it.copy(songAt = here) }
        }
        val tape = phone.now.tape
        if (run.zero != tape.zeroBeat || run.bars != tape.loopBars) planAgain(run)
        if (queuedTarget == null && run.end.isInfinite() && beat >= run.swapped + SETTLED) plan(run)
    }

    /** It is over or he stopped it, and the next Play begins at the first place again. */
    private fun endSong() {
        leaveSong()
        val first = _state.value.song.firstOrNull() ?: currentLetter
        // Also when it is the same letter, because at the end the FM-1 was left with nothing.
        applyLetter(first, postScores = true, quietly = true)
    }

    /** What each place plays, for a mix. Equal letters are one and the same. */
    fun songScores(): List<List<PartScore?>> = _state.value.song.toSet().associateWith(::scoresUnder).let { all -> _state.value.song.map(all::getValue) }

    /** While [work] runs, the letters stand still, and it may show any of them. Then he has the one from before again. */
    suspend fun <T> letterByLetter(work: suspend (show: (Int) -> Unit) -> T): T {
        val before = currentLetter
        songRests = true
        leaveSong()
        cancelSwap()
        return try {
            work { applyLetter(it, postScores = true, quietly = true) }
        } finally {
            if (currentLetter != before) applyLetter(before, postScores = true, quietly = true)
            songRests = false
        }
    }

    // ---- tapping steps

    fun pickLane(lane: Int) {
        _state.update { it.copy(lanes = it.lanes.toMutableList().also { all -> all[part.ordinal] = lane }, picked = null, pickedBeat = null) }
        taste(lane)
    }

    /** Puts a note on an empty square. [beat] is where the square starts, and [square] how long it is. */
    fun tapSquare(lane: Int, beat: Double, square: Double) {
        val one = lanes().getOrNull(lane) ?: return
        // A chord carries on until the next one. Where it ends in the drawing follows from that.
        val long = if (kind == GroovePart.RHYTHM) 4 - beat % 4 else square
        change { it.tapped(one.note(beat, long), chordsUnder, now.quantize) }
        if (!phone.now.tape.playing) taste(lane)
    }

    /** One long note, drawn in one go. */
    fun drawNote(lane: Int, beat: Double, beats: Double) {
        val one = lanes().getOrNull(lane) ?: return
        change { it.tapped(one.note(beat, beats), chordsUnder, now.quantize) }
        if (!phone.now.tape.playing) taste(lane)
    }

    fun remove(at: NoteAt) {
        change { it.removed(at) }
        _state.update { it.copy(picked = null, pickedBeat = null) }
    }

    fun pick(at: NoteAt?) = _state.update { it.copy(picked = at, pickedBeat = null) }
    fun pickBeat(beat: Int?) = _state.update { it.copy(picked = null, pickedBeat = beat) }

    /** He pulls the end of a note. */
    fun stretch(at: NoteAt, beats: Double) = change { book -> book.changed(at) { it.copy(beats = beats.coerceIn(SHORTEST, book.now.bars * 4.0)) } }

    /** He moves a note, to wherever he wants it. */
    fun move(at: NoteAt, beat: Double) = change { it.moved(at, beat, now.quantize) }

    /** How loud the note he picked is, 0 to 1. All of it until [volumeIsSet] is one step for undo. */
    fun setPickedVolume(volume: Float) {
        val at = _state.value.picked ?: return
        val from = volumeSlide?.takeIf { it.second === now.book }?.first ?: now.book
        change { from.changed(at) { it.copy(velocity = (volume * 127).roundToInt().coerceIn(QUIETEST, 127)) } }
        volumeSlide = from to now.book
    }

    /** He let go of it. */
    fun volumeIsSet() { volumeSlide = null }

    /** How the notes were before he took hold of the slider, and as it left them last. */
    private var volumeSlide: Pair<PatternBook, PatternBook>? = null
    fun longer(times: Double) = changePicked { it.copy(beats = (it.beats * times).coerceIn(SHORTEST, now.beats.toDouble())) }
    fun removePicked() { _state.value.picked?.let(::remove) }

    private fun changePicked(change: (GrooveNote) -> GrooveNote) {
        val at = _state.value.picked ?: return
        change { it.changed(at, change) }
    }

    /** One bar more: 1, 2, then 4. The new ones are empty. */
    fun addBars() {
        val bars = (now.bars * 2).takeIf { it <= MOST_BARS } ?: return
        change { it.withBars(bars) }
        if (phone.now.tape.loopBars < bars) tape.setBars(bars)
        showBar(bars / 2)
    }

    fun setBars(bars: Int) {
        change { it.withBars(bars) }
        if (phone.now.tape.loopBars < bars) tape.setBars(bars)
        showBar(_state.value.bar)
    }

    fun setThrees(beat: Int, on: Boolean) = change { it.withThrees(beat, on) }

    /** Other squares for the whole track, under every letter. Not one note moves for it. */
    fun setSteps(size: StepSize) {
        if (size == now.steps) return
        set(part) { it.with(steps = size) }
        _state.update { it.copy(picked = null, pickedBeat = null) }
        onKeep()
    }

    /** Which of his sounds there are, by their pads. */
    private fun ownPads() = _state.value.soundNames.let { all -> all.indices.filter { all[it] != null } }

    /** Nothing can be made of sounds that are not there. */
    val hasIdeas: Boolean get() = kind != GroovePart.SAMPLES || ownPads().isNotEmpty()

    /** Without a progression they only know the key. With one they are made of its chords, as they go round in a song of [loopBars]. */
    private fun ideas(loopBars: Int): List<GroovePattern> {
        val ui = _state.value
        val made = if (ui.hasChords) chordIdeas(kind, Follow(ui.progressionChords, chordsOf(ui.key), ui.key.jam, loopBars, ui.feeling), Style.of(ui.feeling)) else null
        return made ?: ideasFor(kind, ui.key, ownPads())
    }

    /** He let the track swing before he tried any idea on it. */
    private var swungBefore = false

    /** Fills the active part with the next idea. */
    fun tryIdea() {
        if (first?.waiting == true) dropFirst()
        endTake()
        val p = part
        // In a single bar four chords would have a beat each, which is no song.
        val ideas = ideas(maxOf(SHORTEST_IDEA, phone.now.tape.loopBars))
        if (ideas.isEmpty()) return
        val index = ideaNext[p.ordinal] % ideas.size
        ideaNext[p.ordinal] = (index + 1) % ideas.size
        val idea = ideas[index]
        val keepTop = ideaStreak == p
        if (!keepTop) swungBefore = now.book.now.swings
        val swings = swungBefore || othersSwing(p) || _state.value.hasChords && Style.of(_state.value.feeling).swings
        change(fromIdea = true) { old -> (if (keepTop) old.swappedTop(idea) else old.replaced(idea)).let { if (swings) it.withFeel(it.now.takes.lastIndex, Feel.SWUNG) else it } }
        ideaStreak = p
        if (idea.bars > phone.now.tape.loopBars) tape.setBars(idea.bars)
        _state.update { it.copy(bar = 0, picked = null, pickedBeat = null, fresh = null) }
    }

    /** All that the other tracks play here swings, so what comes along does too. */
    private fun othersSwing(part: GroovePart): Boolean = _state.value.parts.filter { it.book.part != part && it.hasNotes }.let { others -> others.isNotEmpty() && others.all { it.book.now.swings } }

    // ---- playing live

    private var take: LiveTake? = null
    private var clicks = false
    private var seenPlaying = false
    private var lastBeat = 0.0
    private val fm1Fingers = mutableSetOf<Long>()
    private val fm1HandNotes = mutableListOf<Pair<GroovePart, Int>>()

    /** Where he is in the jam when something reaches his ears or his finger at [nanos], in beats since it began. Null while nothing runs. */
    fun heardBeat(nanos: Long = phone.nanos): Double? {
        val now = phone.now
        if (!now.clock.running || !now.tape.playing) return null
        return (sane(nanos) - now.clock.barOneNanos - lateMs() * 1_000_000L) * now.clock.bpm / 60e9 - now.tape.zeroBeat
    }

    /** A touch with a time from another clock says nothing, so then it is now. */
    private fun sane(nanos: Long) = if (abs(nanos - phone.nanos) > ODD_NANOS) phone.nanos else nanos

    // ---- the first take of an empty jam

    private var first: FirstTake? = null

    /** The first recording of a sound: asked for, then going on, and then its tempo is known. */
    private enum class FirstSound { NONE, ASKED, GOES_ON }
    private var firstSound = FirstSound.NONE

    /** Nothing is in the jam and nothing runs, so he may just begin. */
    private fun waitsForHim(): Boolean {
        val now = phone.now
        return hisToLead() && !now.clock.running && !now.tape.playing && now.tape.loops.all { it.state == LoopState.EMPTY || it.state == LoopState.NO_ROOM } && !_state.value.hasAnyNotes
    }

    private fun startFirst() {
        first = FirstTake(kind)
        _state.update { it.copy(recording = true, first = true, waiting = true, fresh = null, picked = null, pickedBeat = null) }
    }

    private fun dropFirst() {
        first = null
        _state.update { it.copy(recording = false, first = false, waiting = false) }
    }

    /** What he played goes round at once, just as he played it. */
    private fun endFirst(nanos: Long) {
        val done = first?.finish(nanos)
        dropFirst()
        if (done == null) return
        change { it.played(done.notes, done.bars, chordsUnder) }
        onTempo(done.bpm)
        phone.post(GoRound(done.bpm, done.bars, done.barOneNanos - lateMs() * 1_000_000L, done.oneIsPlayed))
        // A progression that leaves the key needs its four bars. What he played goes round inside them.
        if (_state.value.feeling.isNotEmpty() && done.bars < FEELING_BEATS / 4) tape.setBars(FEELING_BEATS / 4)
        _state.update { it.copy(fresh = part) }
        onMoment(Moment.TOOK)
    }

    private fun firstDown(finger: Long, note: GrooveNote, nanos: Long, string: Boolean = false) {
        first?.down(finger, note, sane(nanos), string) ?: return
        if (_state.value.waiting) _state.update { it.copy(waiting = false) }
    }

    /** Something is being kept right now, as notes or as sound. */
    val isRecording: Boolean get() = take != null || first != null || phone.now.tape.loops.any { it.state == LoopState.RECORDING || it.state == LoopState.WAITING }

    fun setKeepsSound(on: Boolean) {
        if (on == _state.value.keepsSound) return
        endAnyTake()
        _state.update { it.copy(keepsSound = on) }
    }

    /** The one record button: starts a take in the chosen part, or ends it. */
    fun record(nanos: Long) {
        if (_state.value.songOn) return // the letter under his fingers would change
        ideaStreak = null
        wake()
        if (phone.now.tape.pulled) phone.post(LetGoOfTape)
        if (take != null || first != null) {
            endTake(nanos)
            return
        }
        val tape = phone.now.tape
        val loop = tape.loops[part.ordinal]
        if (loop.bars > 0 || loop.state == LoopState.RECORDING || loop.state == LoopState.WAITING || _state.value.keepsSound) return recordSound(loop, tape.playing)
        if (loop.muted) phone.post(SetTrack(part.ordinal, loop.volume, false))
        if (waitsForHim()) return startFirst()
        val alone = GroovePart.entries.none { it != part && !tape.loops[it.ordinal].muted && (tape.loops[it.ordinal].bars > 0 || _state.value.of(it).hasNotes) }
        if (alone && !now.hasNotes) {
            clicks = true
            click(true)
        }
        val from = heardBeat(nanos) ?: 0.0
        if (!tape.playing) phone.post(StartJam(countIn = true))
        seenPlaying = false
        lastBeat = from
        val empty = !now.hasNotes
        take = LiveTake(kind, if (empty) minOf(MOST_BARS, tape.loopBars) else now.bars, empty, from.coerceAtLeast(0.0)) { note, playedAt, homeAt ->
            // What he hears now is what comes back over this very chord, whichever round he played it in.
            val chords = _state.value.chordsNow?.takeIf { _state.value.follows && kind != GroovePart.DRUMS && kind != GroovePart.SAMPLES }
            chords?.refit(note, playedAt, homeAt) ?: note
        }
        _state.update { it.copy(recording = true, fresh = null, picked = null, pickedBeat = null) }
    }

    /** The sound itself: the first time as a loop of its own, and after that as a layer on top. */
    private fun recordSound(loop: LoopSnapshot, playing: Boolean) {
        val track = part.ordinal
        when {
            loop.overdub -> phone.post(SetOverdub(track, false))
            loop.bars > 0 -> {
                if (!playing) phone.post(SetTapePlaying(true))
                phone.post(SetOverdub(track, true))
            }
            loop.state == LoopState.EMPTY && waitsForHim() -> {
                if (loop.muted) phone.post(SetTrack(track, loop.volume, false))
                firstSound = FirstSound.ASKED
                phone.post(RecordFirst(track))
            }
            else -> phone.post(TapTrack(track))
        }
    }

    /** Ends whatever is recorded, wherever it goes, and keeps it. */
    fun endAnyTake() {
        endTake()
        phone.now.tape.loops.forEachIndexed { track, loop ->
            if (loop.overdub) phone.post(SetOverdub(track, false))
            else if (loop.state == LoopState.RECORDING || loop.state == LoopState.WAITING) phone.post(TapTrack(track))
        }
    }

    fun endTake(nanos: Long = phone.nanos) {
        if (first != null) {
            fm1Fingers.clear()
            return endFirst(sane(nanos))
        }
        val done = take ?: return
        take = null
        fm1Fingers.clear()
        if (clicks) click(false)
        clicks = false
        val (bars, notes) = done.finish(heardBeat(nanos) ?: lastBeat)
        val under = _state.value.chordsNow?.under(done.firstBar(bars)) ?: Under.NOTHING
        _state.update { it.copy(recording = false, live = null, fresh = null) }
        if (notes.isEmpty()) return send(part)
        change { it.played(notes, bars, under) }
        _state.update { it.copy(fresh = part) } // until he changes something
        onMoment(Moment.TOOK)
    }

    /** The pads of the chosen part: drums and his own sounds, notes, or chords. */
    fun pads(): List<Lane> = padsOf(kind, _state.value.key, _state.value.flavor, _state.value.drumPads(part), _state.value.padChords, soundName)

    // ---- flavors: a tap leaves one on, and holding one is only for the chords he plays meanwhile

    private var flavorKept: Flavor? = null
    private var flavorNanos = 0L
    private var flavorUsed = false

    fun flavorDown(flavor: Flavor, nanos: Long) {
        flavorNanos = nanos
        flavorUsed = false
        _state.update { it.copy(flavor = flavor) }
        // A chord that sounds already gets it too.
        val (finger, pad) = fingers.entries.lastOrNull() ?: return
        val lane = pads().getOrNull(pad)?.takeIf { it.chord != null } ?: return
        flavorUsed = true
        play(lane, VELOCITY)
        lastChord = lane
        firstDown(finger, lane.note(0.0, DRUM_BEATS), nanos)
        heardBeat(nanos)?.let { take?.down(finger, lane.note(0.0, DRUM_BEATS), it) }
    }

    fun flavorUp(flavor: Flavor, nanos: Long) {
        if (_state.value.flavor != flavor) return // another one is down by now
        if (!flavorUsed && nanos - flavorNanos < FLAVOR_TAP_NANOS) flavorKept = flavor.takeIf { it != flavorKept }
        _state.update { it.copy(flavor = flavorKept) }
    }

    /** The chosen part is played note by note, or with chords. For Samples it is as a tune, or on the pads. */
    fun setAllNotes(on: Boolean) {
        letGo()
        _state.update { it.copy(notesOn = if (on) it.notesOn + part else it.notesOn - part) }
    }

    fun setMarks(on: Boolean) = _state.update { it.copy(marks = on) }

    /** What was heard alone before, if anything. */
    private var onlyBefore = EVERYTHING

    /** Only this one drum is heard, and nothing else of the song, until he leaves it: null. His notes stay as they are. */
    fun soloDrum(part: GroovePart, drum: DrumVoice?) {
        val before = _state.value.soloDrum
        val next = drum?.let { part to it }
        if (next == before || next == null && before?.first != part) return
        if (before == null) onlyBefore = phone.now.tape.only
        _state.update { it.copy(soloDrum = next) }
        for (one in setOfNotNull(before?.first, next?.first)) send(one)
        requeue()
        phone.post(SetOnly(if (next == null) onlyBefore else part.ordinal))
    }

    // ---- chords to follow

    /** They only light up, and Tomo plays none of them by itself. Empty takes them away. */
    fun setProgression(pads: List<Int>) {
        useProgression(pads, _state.value.follows)
        keepChords()
    }

    /** The same for chords that may leave the key. They need four bars to be themselves, so a shorter jam becomes that long. */
    fun setFeeling(steps: List<ChordStep>) {
        useProgression(emptyList(), _state.value.follows, steps)
        if (_state.value.feeling.isNotEmpty() && phone.now.tape.loopBars < FEELING_BEATS / 4) tape.setBars(FEELING_BEATS / 4)
        keepChords()
    }

    /** Where the chords stand under notes that he puts in now. */
    private val chordsUnder get() = _state.value.chordsNow?.under(0) ?: Under.NOTHING

    /** Whether the tracks go along with the chords. */
    fun setFollows(on: Boolean) {
        useProgression(_state.value.progression, on, _state.value.feeling)
        keepChords()
    }

    private fun keepChords() {
        if (_state.value.hasAnyNotes || phone.now.tape.loops.any { it.bars > 0 }) onKeep()
    }

    /** Those of a jam that is opened. */
    fun useProgression(pads: List<Int>, follows: Boolean = false, feeling: List<ChordStep> = emptyList()) {
        hearing?.cancel()
        val steps = feeling.sane()
        // Other chords lie on the pads then, and what is down would never be let go.
        if (steps != _state.value.feeling) letGo()
        val before = _state.value
        val four = pads.takeIf { steps.isEmpty() && it.size == PROGRESSION_CHORDS && it.all { pad -> pad in CHORD_PADS.indices } }.orEmpty()
        // Without chords there is nothing to follow.
        _state.update { it.copy(progression = four, feeling = steps, progressionAt = 0, follows = follows && (four.isNotEmpty() || steps.isNotEmpty())) }
        if (before.follows || _state.value.follows) sendAll()
    }

    private var hearing: Job? = null

    /** All of them once, one after the other, with the sound of Rhythm. Not into a jam that plays, where he hears more than enough. */
    fun hearProgression() {
        hearing?.cancel()
        if (phone.now.tape.playing || _state.value.recording) return
        wake()
        val now = _state.value
        val lanes = padsOf(GroovePart.RHYTHM, now.key, flavor = null, chords = now.padChords) { null }
        hearing = scope.launch {
            now.progressionPads.forEachIndexed { i, pad ->
                hear(GroovePart.RHYTHM, lanes[pad])
                delay(if ((now.feeling.getOrNull(i)?.beats ?: 4) < 4) HEAR_SHORT_MS else HEAR_CHORD_MS)
            }
        }
    }

    /** With nothing playing, the lights go along with what he plays. */
    private fun follow(pad: Int) {
        val now = _state.value
        if (!now.hasChords || phone.now.tape.playing) return
        val pads = now.progressionPads
        val next = (now.progressionAt + 1) % pads.size
        if (pads[next] == pad) _state.update { it.copy(progressionAt = next) }
    }

    fun setHold(on: Boolean) {
        _state.update { it.copy(hold = on) }
        if (!on) endHeldChord()
    }

    /** The pad that goes on although no finger is on it, and the finger that began it. */
    private var held: Lane? = null
    private var heldPad: Int? = null
    private var heldFinger = 0L

    private fun endHeldChord() {
        val lane = held ?: return
        val finger = heldFinger
        held = null
        heldPad = null
        if (!isStillDown(lane)) play(lane, 0)
        first?.up(finger, phone.nanos)
        heardBeat(phone.nanos)?.let { take?.up(finger, it) }
        showPads()
    }

    /** Another finger still plays the same. There is only one chord at a time, so any finger on a chord counts. */
    private fun isStillDown(lane: Lane): Boolean = fingers.values.any { pad -> pads().getOrNull(pad)?.let { if (lane.chord != null) it.chord != null else it.place == lane.place && it.drum == lane.drum && it.sound == lane.sound } == true }

    fun padDown(finger: Long, pad: Int, nanos: Long) {
        val lane = pads().getOrNull(pad) ?: return
        wake()
        endHeldChord()
        if (lane.sound != null) sampleDown(part, finger, lane.sound) else play(lane, VELOCITY)
        if (lane.strings != null) {
            flavorUsed = true
            lastChord = lane
            follow(pad)
        }
        fingers[finger] = pad
        firstDown(finger, lane.note(0.0, DRUM_BEATS), nanos)
        val beat = heardBeat(nanos)
        val take = take
        if (take != null && beat != null) {
            take.down(finger, lane.note(0.0, DRUM_BEATS), beat)
            if (kind == GroovePart.DRUMS) sendTake(take)
        }
        showPads()
    }

    fun padUp(finger: Long, nanos: Long) {
        val pad = fingers.remove(finger) ?: return
        val lane = pads().getOrNull(pad)
        val last = lane != null && !isStillDown(lane)
        val goesOn = kind != GroovePart.DRUMS && kind != GroovePart.SAMPLES && _state.value.hold && last && fingers.isEmpty()
        when {
            lane == null -> Unit
            lane.sound != null -> sampleUp(part, finger, lane.sound)
            goesOn -> { held = lane; heldPad = pad; heldFinger = finger }
            last && kind != GroovePart.DRUMS -> play(lane, 0)
        }
        if (!goesOn) first?.up(finger, sane(nanos))
        val beat = heardBeat(nanos)
        val take = take
        if (take != null && beat != null && !goesOn) {
            take.up(finger, beat)
            if (kind != GroovePart.DRUMS) sendTake(take)
        }
        showPads()
    }

    // ---- his own sounds

    /** The first Samples track and the pads under the drums sound like his taps on the Sound page. One he added has its own effects. */
    private fun sampleDown(part: GroovePart, finger: Long, slot: Int, key: Int = ITS_PAD, velocity: Int = VELOCITY) =
        if (part.ordinal >= FIRST_PARTS && kind == GroovePart.SAMPLES) phone.post(PlayPart(part, soundPitch(slot, key), null, velocity)) else soundDown(finger, slot, key)

    private fun sampleUp(part: GroovePart, finger: Long, slot: Int, key: Int = ITS_PAD) =
        if (part.ordinal >= FIRST_PARTS && kind == GroovePart.SAMPLES) phone.post(PlayPart(part, soundPitch(slot, key), null, 0)) else soundUp(finger)

    /** A tap on the Sound page, which goes into a take of a Samples track like one on Play. [key] is a MIDI note, or [ITS_PAD]. */
    fun tapSound(finger: Long, slot: Int, key: Int, nanos: Long) {
        soundDown(finger, slot, key)
        if (kind != GroovePart.SAMPLES || !isRecording) return
        val note = GrooveNote(0.0, DRUM_BEATS, place = if (key == ITS_PAD) null else _state.value.key.jam.place(key), sound = slot)
        firstDown(finger, note, nanos)
        heardBeat(nanos)?.let { take?.down(finger, note, it) }
    }

    fun letGoOfSound(finger: Long, nanos: Long) {
        soundUp(finger)
        first?.up(finger, sane(nanos))
        val take = take ?: return
        take.up(finger, heardBeat(nanos) ?: return)
        sendTake(take)
    }

    /** What his sounds are called now. */
    fun useSounds(names: List<String?>) = _state.update { it.copy(soundNames = names) }

    // ---- the strings under the chords

    private var lastChord: Lane? = null
    private var strings = 0

    /** A string that a finger holds: its note, and its number in the take. */
    private class HeldString(val part: GroovePart, val pitch: Int, val number: Long, val sound: Int? = null)
    private val heldStrings = HashMap<Long, HeldString>()

    /** The chord that the strings belong to: the one he plays, or else the one that goes round, or else his last one. */
    fun stringChord(beat: Double? = heardBeat(phone.nanos)): Chord {
        val key = _state.value.key
        fun chordOf(lane: Lane) = Chord(lane.pitch(key.jam).mod(12), lane.strings ?: ChordQuality.MAJOR)
        (fingers.values.lastOrNull()?.let { pads().getOrNull(it) } ?: held)?.takeIf { it.strings != null }?.let { return chordOf(it) }
        for (from in listOf(GroovePart.RHYTHM, part)) {
            val now = _state.value.heard(from)
            val chords = now.timing.notes.filter { it.note.chord != null }.sortedBy { it.beat }
            if (beat == null || chords.isEmpty()) continue
            val at = beat.mod(now.beats.toDouble())
            val note = (chords.lastOrNull { it.beat <= at } ?: chords.last()).note
            return Chord(key.jam.note(note.place!!).mod(12), note.chord!!)
        }
        val follows = _state.value.progressionChords
        if (follows.isNotEmpty() && (beat != null || lastChord == null)) return follows[beat?.let { _state.value.chordOn(it, phone.now.tape.loopBars) } ?: _state.value.progressionAt]
        return lastChord?.let(::chordOf) ?: Chord(key.root, if (key.scale == Scale.MINOR) ChordQuality.MINOR else ChordQuality.MAJOR)
    }

    /**
     * A finger on one of the strings, which go from low to high. With the chord's notes it rings by itself. With all notes
     * it sounds for as long as the finger stays, until [stringUp]. In a take it is a note like any other.
     */
    fun strum(finger: Long, string: Int, nanos: Long) {
        val part = part
        val kind = kind
        if (kind == GroovePart.DRUMS) return
        val sound = if (kind == GroovePart.SAMPLES) pickedSound().takeIf { soundName(it) != null } ?: return else null
        wake()
        stringUp(finger, nanos)
        val beat = heardBeat(nanos)
        val all = _state.value.hasAllNotes(part)
        val pitch = if (all) _state.value.key.string(kind, string) else stringChord(beat).string(kind, string)
        val number = STRING_FINGERS - strings++
        if (sound != null) sampleDown(part, number, sound, pitch) else soundNote(part, pitch, STRING_VELOCITY)
        val note = GrooveNote(0.0, STRING_BEATS, STRING_VELOCITY, place = _state.value.key.jam.place(pitch), sound = sound)
        if (isRecording) {
            firstDown(number, note, nanos, string = true)
            if (beat != null) take?.down(number, note, beat)
        }
        if (all) {
            heldStrings[finger] = HeldString(part, pitch, number, sound)
            return
        }
        // It ends as the note that began, also when he moves the track in between.
        val heard = heardIn(_state.value.of(part).octave, pitch)
        scope.launch {
            delay(STRING_MS)
            soundHeard(part, heard, 0)
        }
        first?.up(number, sane(nanos) + STRING_MS * 1_000_000L)
        val take = take ?: return
        if (beat == null) return
        take.up(number, beat + STRING_BEATS)
        sendTake(take)
    }

    fun stringUp(finger: Long, nanos: Long) {
        val one = heldStrings.remove(finger) ?: return
        if (one.sound != null) sampleUp(one.part, one.number, one.sound, one.pitch)
        else if (heldStrings.values.none { it.part == one.part && it.pitch == one.pitch }) soundNote(one.part, one.pitch, 0)
        first?.up(one.number, sane(nanos))
        val take = take ?: return
        take.up(one.number, heardBeat(nanos) ?: return)
        sendTake(take)
    }

    private fun letGoOfStrings() = heldStrings.keys.toList().forEach { stringUp(it, phone.nanos) }

    private fun soundNote(part: GroovePart, written: Int, velocity: Int) = soundHeard(part, heardIn(_state.value.of(part).octave, written), velocity)

    private fun soundHeard(part: GroovePart, pitch: Int, velocity: Int) {
        if (velocity == 0 || !isOnFm1(part)) phone.post(PlayPart(part, pitch, null, velocity))
        if (isOnFm1(part)) sendFm1Note(part, pitch, velocity, 0L)
    }

    // ---- the FM-1's keys

    private var lastKeyChannel = -1
    private var lastKeyNanos = 0L

    /** The first key on another track picks that part. Two tracks at once are the FM-1 playing by itself, so then nothing moves. */
    private fun followKey(channel: Int, part: GroovePart, nanos: Long) {
        val alone = lastKeyChannel == channel || nanos - lastKeyNanos > ONE_TRACK_NANOS
        if (alone && part != this.part && (!isRecording || first?.waiting == true) && !_state.value.steps) choose(part)
        if (alone) lastKeyChannel = channel
        lastKeyNanos = nanos
    }

    /** A key on the FM-1, on the channel of one of the parts. While that part records, it goes into the take. [mayPick] is false in Kid Lock. */
    fun onFm1Key(channel: Int, note: Int, velocity: Int, nanos: Long, mayPick: Boolean = true) {
        val targetPart = fm1Channels().entries.firstOrNull { it.value == channel }?.key ?: return
        if (velocity > 0 && mayPick) followKey(channel, targetPart, nanos)
        if (take == null && first == null) return
        if (targetPart != part) return
        val finger = -1_000L - channel * 256L - note
        if (velocity > 0) {
            val grooveNote = if (targetPart == GroovePart.DRUMS) {
                val voice = drumVoiceFor(note)
                GrooveNote(0.0, DRUM_BEATS, velocity.coerceIn(1, 127), drum = voice)
            } else {
                GrooveNote(0.0, DRUM_BEATS, velocity.coerceIn(1, 127), place = _state.value.key.jam.place(writtenIn(now.octave, note)))
            }
            fm1Fingers += finger
            firstDown(finger, grooveNote, nanos)
            val activeTake = take ?: return
            val beat = heardBeat(nanos) ?: return
            activeTake.down(finger, grooveNote, beat)
            if (part == GroovePart.DRUMS) sendTake(activeTake)
        } else {
            fm1Fingers -= finger
            first?.up(finger, sane(nanos))
            val activeTake = take ?: return
            val beat = heardBeat(nanos) ?: return
            activeTake.up(finger, beat)
            if (part != GroovePart.DRUMS) sendTake(activeTake)
        }
    }

    fun onFm1KeysReleased() {
        if (fm1Fingers.isEmpty()) return
        first?.let { one -> fm1Fingers.forEach { one.up(it, phone.nanos) } }
        val activeTake = take
        val beat = heardBeat(phone.nanos) ?: lastBeat
        if (activeTake != null) {
            for (finger in fm1Fingers.toList()) {
                activeTake.up(finger, beat)
            }
            sendTake(activeTake)
        }
        fm1Fingers.clear()
    }

    private fun drumVoiceFor(note: Int): DrumVoice =
        DrumVoice.entries.firstOrNull { it.note == note } ?: when (note) {
            35 -> DrumVoice.KICK
            40 -> DrumVoice.SNARE
            44, 46 -> DrumVoice.CLOSED_HAT
            else -> DrumVoice.entries[note.mod(DrumVoice.entries.size)]
        }

    private val fingers = LinkedHashMap<Long, Int>()
    private fun showPads() = _state.update { it.copy(down = fingers.values.toSet() + setOfNotNull(heldPad)) }

    /** No finger is on a pad any more, and a take ends. */
    fun rest() {
        endTake()
        letGo()
    }

    /** No finger is on a pad any more. A take goes on. */
    fun letGo() {
        endTaste()
        hearing?.cancel()
        val beat = heardBeat(phone.nanos)
        for ((finger, pad) in fingers.toList()) {
            pads().getOrNull(pad)?.let { if (it.sound != null) sampleUp(part, finger, it.sound) else play(it, 0) }
            if (beat != null) take?.up(finger, beat)
            first?.up(finger, phone.nanos)
        }
        fingers.clear()
        letGoOfStrings()
        endHeldChord()
        releaseFm1Hand()
        showPads()
    }

    /** What he has played so far goes round already while he plays on. */
    private fun sendTake(take: LiveTake) {
        if (!take.hasNotes) return
        val book = now.book.played(take.notes(), take.bars, _state.value.chordsNow?.under(take.firstBar(take.bars)) ?: Under.NOTHING)
        _state.update { it.copy(live = now.with(book)) }
        send(part, book)
    }

    /** How a whole track sits on the beat, under every letter and for what he still plays. Not one note changes for it, so Off is just what he played. */
    fun setQuantize(part: GroovePart, quantize: Quantize) {
        val new = quantize.copy(strength = quantize.strength.coerceIn(0, 100))
        if (new == _state.value.of(part).quantize) return
        set(part) { it.with(quantize = new) }
        send(part)
        requeue()
        onKeep()
    }

    /** How much the whole jam swings. Only what swings moves, and only in how it is heard. */
    fun setSwing(swing: Double) {
        val new = (swing * 100).roundToInt().coerceIn((SWINGS.start * 100).roundToInt(), (SWINGS.endInclusive * 100).roundToInt()) / 100.0
        if (new == _state.value.swing) return
        _state.update { ui -> ui.copy(swing = new, parts = ui.parts.map { it.with(swing = new) }, live = ui.live?.with(swing = new)) }
        sendAll()
        onKeep()
    }

    /** All that is on a track, under every letter. */
    fun letSwing(part: GroovePart, on: Boolean) {
        endTake()
        // Swing is about the beats, so what he played stays as much or as little on them as it was.
        // A letter without any of that says nothing about it, so the one he sees comes first, and then the others.
        if (_state.value.of(part).quantize == null) (listOf(banks[currentLetter]) + banks).map { it[part.ordinal].now }.firstOrNull { pattern -> pattern.takes.any { !it.tapped } }?.let { played ->
            put(part) { it.with(quantize = played.quantizeBefore) }
        }
        for (bank in banks) bank[part.ordinal] = bank[part.ordinal].withSwing(on)
        val book = banks[currentLetter][part.ordinal]
        put(part) { it.with(book) }
        _state.update { it.copy(swinging = swinging()) }
        send(part)
        requeue()
        onKeep()
    }

    // ---- the part

    fun undo() {
        ideaStreak = null
        if (first != null) return dropFirst() // there is nothing before it
        endTake()
        change { it.undo() }
        _state.update { it.copy(picked = null, pickedBeat = null, fresh = null, bar = it.bar.coerceAtMost(it.of(part).bars - 1)) }
    }

    fun erase() {
        ideaStreak = null
        dropFirst()
        endTake()
        change { it.cleared() }
        _state.update { it.copy(picked = null, pickedBeat = null, fresh = null) }
        onMoment(Moment.CLEARED)
    }

    /** The sound he had the last time, before anything is played. */
    fun startWith(sound: PartSound) {
        phone.post(SetPartSound(sound))
        fetch(sound) {}
        put(sound.part) { it.with(sound = sound, own = null) }
    }

    /** The old sound plays on until the new one is there, which takes a moment for recordings. [own] is what he made of it. */
    fun setSound(sound: PartSound, part: GroovePart = sound.part, own: OwnSound? = null) {
        put(part) { it.with(sound = sound, own = own) }
        onKeep()
        _state.value = _state.value.copy(opening = sound.takeIf { it.pack?.ready == false })
        fetchAll(part) {
            if (_state.value.opening == sound) _state.value = _state.value.copy(opening = null)
            if (_state.value.of(part).let { it.sound != sound || it.own != own }) return@fetchAll // he is one further already
            sendSound(part)
            hearSound(part)
        }
    }

    private fun hearSound(part: GroovePart, lane: Int = if (_state.value.kind(part) == GroovePart.RHYTHM) 1 else 0) = hear(part, lanesOf(_state.value.kind(part), _state.value.key)[lane])

    // ---- shaping it

    /** What a part sounds like, as he shaped it. */
    fun sendSound(part: GroovePart) {
        phone.post(made(part, _state.value.of(part)))
        // Until its sounds are as high as he set them, they are like a tape.
        if (padSounds.waits(_state.value.of(part).own)) make(part)
    }

    private fun made(part: GroovePart, now: PartNow): SetPartSound {
        val kit = kitOf(now)
        return SetPartSound(now.sound, part, now.own?.let { ShapeKnob.moved(it.shape) }?.takeIf { it.isNotEmpty() }?.let { ShapedSound(now.sound, it, kit) }, kit)
    }

    /** His own drums on this track. Null when all are those of its sound. */
    fun kitOf(now: PartNow): HisKit? = now.own?.takeIf { it.pads.isNotEmpty() && now.kind == GroovePart.DRUMS }?.toKit(padSounds::edits)

    /** All built-in sounds that a track plays with. */
    fun soundsOf(now: PartNow): List<PartSound> = listOf(now.sound) + kitOf(now)?.sounds.orEmpty()

    /** Runs [then] once all recordings that a track needs are there. */
    private fun fetchAll(part: GroovePart, then: () -> Unit) {
        fun next(left: List<PartSound>) { if (left.isEmpty()) then() else fetch(left[0]) { next(left.drop(1)) } }
        next(soundsOf(_state.value.of(part)))
    }

    /** Waits until every track sounds as he set it, for what has to be exact. */
    suspend fun allMade() = making.forEach { it?.join() }

    private val making = arrayOfNulls<Job>(GroovePart.entries.size)
    private var heardAt = 0L

    /** While he slides and nothing plays, he hears a note now and then. */
    fun mayTaste(): Boolean = (!phone.now.tape.playing && phone.nanos - heardAt > SHAPED_NANOS).also { if (it) heardAt = phone.nanos }

    /** He turns one of its sliders. What he put back where it began is gone. The jam plays on, and without one he hears a note now and then. */
    fun shape(part: GroovePart, knob: String, value: Float) {
        val now = _state.value.of(part)
        val shape = ShapeKnob.moved(now.own?.shape.orEmpty() + (knob to value.coerceIn(0f, 1f)))
        useOwn(part, (now.own ?: OwnSound(like = now.kind, sound = now.sound.name)).copy(shape = shape).takeUnless { it.id.isEmpty() && shape.isEmpty() && it.pads.isEmpty() })
        if (mayTaste()) {
            // Of one drum alone, that one.
            val drum = knob.substringBefore('.', "").toIntOrNull()
            if (drum == null) hearSound(part) else hearSound(part, drum)
        }
    }

    /** The same sound with something else made of it. He hears [drum] as soon as it is there. */
    fun useOwn(part: GroovePart, own: OwnSound?, drum: DrumVoice? = null) {
        if (drum != null) toHear[part.ordinal] = drum
        if (own != _state.value.of(part).own) {
            set(part) { it.with(own = own) }
            onKeep()
        } else if (drum == null) return
        make(part)
    }

    /** The drum that he picked last, for as long as it is being made. */
    private val toHear = arrayOfNulls<DrumVoice>(GroovePart.entries.size)

    /** Making one takes a moment, and while he slides there are many. So one after the other, and always the newest. */
    private fun make(part: GroovePart) {
        if (making[part.ordinal]?.isActive == true) return
        making[part.ordinal] = scope.launch {
            do {
                val before = _state.value.of(part)
                val made = withContext(work) {
                    before.own?.let(padSounds::make)
                    made(part, before)
                }
                val now = _state.value.of(part)
                if (now.sound != before.sound) return@launch // that one comes by itself
                phone.post(made)
            } while (now.own != before.own)
            toHear[part.ordinal]?.let { hearSound(part, it.ordinal) }
            toHear[part.ordinal] = null
        }
    }

    /** Moves everything on a track, and what he plays on it from now on. */
    fun setOctave(octave: Int, part: GroovePart = this.part) {
        val before = _state.value.of(part)
        val new = octave.coerceIn(octavesOf(before.kind))
        if (new == before.octave) return
        letGo() // under the old one, or a note would go on for ever
        set(part) { it.with(octave = new) }
        send(part, _state.value.shown(part).book)
        requeue()
        onKeep()
        if (!phone.now.tape.playing) hear(part, lanesOf(before.kind, _state.value.key)[if (before.kind == GroovePart.RHYTHM) 1 else 0])
    }

    fun setPlayer(part: GroovePart, player: PartPlayer) {
        val before = _state.value.of(part).player
        if (player == before) return
        letGo()
        put(part) { it.with(player = player) }
        val activeOnFm1 = isOnFm1(part)
        if (player == PartPlayer.PHONE && before == PartPlayer.FM1) {
            onReleaseFm1Part(part)
        }
        phone.post(SetPartPlayer(part, !activeOnFm1))
        onFm1Part(part, activeOnFm1)
        onKeep()
    }

    /** Called whenever the FM-1 connects, disconnects, or switches firmware. */
    fun onLinkChanged() {
        val channels = fm1Channels()
        _state.update { it.copy(fm1Channels = channels) }
        for (p in GroovePart.entries) {
            val activeOnFm1 = _state.value.of(p).player == PartPlayer.FM1 && p in channels
            phone.post(SetPartPlayer(p, !activeOnFm1))
            onFm1Part(p, activeOnFm1)
        }
    }

    /** When the next letter takes over, in the clock's beats. */
    val swapBeat: Double get() = queuedSwapBeat

    /** There is something to play. */
    fun canPlay(tape: TapeSnapshot): Boolean = tape.playing || tape.hasLoops || _state.value.hasNotes || songHasNotes()

    private fun songHasNotes() = _state.value.run { songOn && song.any { letter -> banks[letter].any { it.now.takes.isNotEmpty() } } }

    /** Runs or stops the jam. An empty one has nothing to run. */
    fun playOrPause() {
        wake()
        if (first != null) return endTake() // he wants to hear it
        if (!canPlay(phone.now.tape)) return
        if (phone.now.tape.playing) endAnyTake() else toFirstPlace()
        if (phone.now.tape.playing) phone.post(SetTapePlaying(false)) else phone.post(StartJam(countIn = false))
    }

    /** Looks at how the sound is now, many times a second. */
    fun look(now: TapeSnapshot) {
        if (now.loopBars != _state.value.loopBars) {
            _state.update { it.copy(loopBars = now.loopBars) }
            if (_state.value.follows) sendAll()
        }
        val target = queuedTarget
        if (_state.value.songOn) {
            if (!songRests) followSong(now.playing)
        } else if (target != null) {
            if (!now.playing || (beatNow() ?: Double.POSITIVE_INFINITY) >= queuedSwapBeat) {
                applyLetter(target, postScores = !now.playing)
            }
        }
        first?.let { if (it.full(phone.nanos)) endFirst(phone.nanos) }
        when (firstSound) {
            FirstSound.NONE -> Unit
            FirstSound.ASKED -> if (now.loops.any { it.firstSeconds != null }) firstSound = FirstSound.GOES_ON
            FirstSound.GOES_ON -> if (now.loops.none { it.firstSeconds != null }) {
                firstSound = FirstSound.NONE
                if (now.playing) {
                    onTempo(phone.now.clock.bpm)
                    onMoment(Moment.TOOK)
                }
            }
        }
        if (take == null) {
            // Everything was taken back, so the next first note may set the pace again.
            if (now.playing && !_state.value.hasAnyNotes && now.loops.all { it.state == LoopState.EMPTY } && phone.now.tape.playing && hisToLead()) phone.post(SetTapePlaying(false))
            return
        }
        heardBeat(phone.nanos)?.let { lastBeat = it }
        if (now.playing) seenPlaying = true
        else if (seenPlaying) endTake() // something stopped the jam, and what he played is kept
    }

    // ---- the key

    /** All notes move along across all four letters. A recording stays as it is. */
    fun useKey(key: Key) {
        val before = _state.value.key
        if (key == before) return
        letGo()
        _state.update { it.copy(key = key, progression = it.progression.movedTo(key.scale, before.scale), feeling = it.feeling.inScale(key.scale, before.scale)) }
        if (key.scale != before.scale) {
            for (l in 0 until LETTERS) {
                for (p in GroovePart.entries) if (_state.value.kind(p) == GroovePart.RHYTHM) banks[l][p.ordinal] = banks[l][p.ordinal].mapped { it.toMode(key.scale == Scale.MINOR) }
            }
        }
        for (p in GroovePart.entries) {
            if (key.scale != before.scale && _state.value.kind(p) == GroovePart.RHYTHM) {
                val book = banks[currentLetter][p.ordinal]
                put(p) { now -> now.with(book) }
            }
        }
        sendAll()
        if (_state.value.hasAnyNotes) onKeep()
    }

    /** Every part again, and those of a letter that waits for its turn. */
    private fun sendAll() {
        for (p in GroovePart.entries) send(p)
        requeue()
    }

    private fun requeue() {
        val qt = queuedTarget
        if (qt != null && phone.now.tape.playing) {
            queue(qt, queuedSwapBeat)
        }
    }

    // ---- more tracks

    /** One more track like one of the first five, with a sound that no other has yet. He goes on in it at once. */
    fun add(like: GroovePart) {
        val ui = _state.value
        val part = ui.parts.firstOrNull { !it.there }?.book?.part ?: return
        val taken = ui.parts.filter { it.there }.map { it.sound }
        val sound = PartSound.of(like).let { all -> all.firstOrNull { it !in taken } ?: all.first() }
        empty(part)
        put(part) { it.with(sound = sound, there = true, steps = StepSize.SIXTEENTHS, octave = 0, name = null, own = null, quantize = null) }
        phone.post(SetPartSound(sound, part))
        fetch(sound) { if (_state.value.of(part).sound == sound) phone.post(SetPartSound(sound, part)) }
        onAdded(part)
        choose(part)
        onKeep()
    }

    /**
     * One more track just like [from]: its sound, its notes under every letter, and all that is about them. From then on each goes its
     * own way. The FM-1 has only four tracks, so the phone plays this one. Null when there is no room. Its loudness, effects and
     * recording are not in here.
     */
    fun copyTrack(from: GroovePart): GroovePart? {
        endTake()
        val ui = _state.value
        val old = ui.of(from).takeIf { it.there } ?: return null
        val to = ui.parts.firstOrNull { !it.there }?.book?.part ?: return null
        letGo()
        ideaStreak = null
        for (bank in banks) bank[to.ordinal] = PatternBook(to, bank[from.ordinal].now)
        put(to) { old.with(banks[currentLetter][to.ordinal], player = PartPlayer.PHONE, name = old.name?.let { name -> nameOfCopy(name, ui.tracks.map(ui::name)) }) }
        _state.update {
            it.copy(
                hasAnyNotes = computeHasAnyNotes(), withNotes = withNotes(), swinging = swinging(),
                notesOn = if (from in it.notesOn) it.notesOn + to else it.notesOn - to,
                lanes = it.lanes.toMutableList().also { lanes -> lanes[to.ordinal] = lanes[from.ordinal] },
            )
        }
        sendSound(to)
        fetchAll(to) { if (_state.value.of(to).sound == old.sound) sendSound(to) }
        phone.post(SetPartPlayer(to, true))
        send(to)
        requeue()
        onKeep()
        return to
    }

    /** What he calls a track from now on. Nothing brings the usual name back. */
    fun rename(part: GroovePart, name: String) {
        val clean = name.asName().takeIf { it.isNotEmpty() && it != _state.value.usualName(part) }
        if (clean == _state.value.of(part).name) return
        set(part) { it.with(name = clean) }
        onKeep()
    }

    /** Takes a track that he added out again, with its notes and its recording. */
    fun removeTrack(part: GroovePart) {
        if (part.ordinal < FIRST_PARTS || !_state.value.of(part).there) return
        endAnyTake()
        if (part == this.part) choose(_state.value.tracks.let { it[it.indexOf(part) - 1] })
        empty(part)
        put(part) { it.with(there = false, steps = StepSize.SIXTEENTHS, octave = 0, name = null, own = null, quantize = null) }
        _state.update { it.copy(hasAnyNotes = computeHasAnyNotes(), withNotes = withNotes(), swinging = swinging(), notesOn = it.notesOn - part) }
        onMoment(Moment.CLEARED)
        onKeep()
    }

    private fun empty(part: GroovePart) {
        if (run == null) cancelSwap()
        for (bank in banks) bank[part.ordinal] = PatternBook(part)
        put(part) { it.with(banks[currentLetter][part.ordinal]) }
        send(part)
        requeue()
        phone.post(ClearTrack(part.ordinal))
        phone.post(SetTrack(part.ordinal, PLAIN_VOLUME, false))
    }

    // ---- saving

    /** Null when there are no notes in any letter, no chords to follow, no song, no other step size, octave or swing, no name or sound of his own, and every part uses the phone, so recordings-only jams stay schema 1. */
    fun describe(): GrooveDoc? {
        val ui = _state.value
        val hasAnyNotes = computeHasAnyNotes()
        val hasFm1Player = ui.parts.any { it.player == PartPlayer.FM1 }
        if (!hasAnyNotes && !hasFm1Player && ui.tracks.size == FIRST_PARTS && !ui.hasChords && ui.song.isEmpty() && ui.swing == SWING && ui.parts.none { it.there && (it.octave != 0 || it.steps != StepSize.SIXTEENTHS || it.name != null || it.own != null || it.quantize != null) }) return null
        return GrooveDoc(
            key = ui.key.jam,
            letter = currentLetter,
            parts = ui.tracks.map { p ->
                val partUi = ui.of(p)
                PartDoc(
                    part = p,
                    player = partUi.player,
                    sound = partUi.sound.name,
                    patterns = banks.map { it[p.ordinal].now },
                    like = partUi.kind.takeIf { p.ordinal >= FIRST_PARTS },
                    squares = partUi.steps.squares,
                    octave = partUi.octave,
                    name = partUi.name,
                    own = partUi.own,
                    quantize = partUi.quantize,
                )
            },
            swing = ui.swing,
            song = ui.song,
            chords = ui.feeling,
        )
    }

    /** The parts of a jam that is opened. Null empties them, and takes out those he added. The key has to be there already. */
    fun load(doc: GrooveDoc?) {
        letGo()
        leaveSong()
        cancelSwap()
        ideaStreak = null
        take = null
        first = null
        firstSound = FirstSound.NONE
        fm1Fingers.clear()
        if (clicks) click(false)
        clicks = false
        val letter = doc?.letter?.coerceIn(0, LETTERS - 1) ?: 0
        currentLetter = letter
        visited.clear()
        visited += letter
        if (doc != null) {
            for (l in 0 until LETTERS) {
                if (doc.parts.any { p -> p.patterns.getOrNull(l)?.takes?.isNotEmpty() == true }) {
                    visited += l
                }
            }
        }
        val song = doc?.song.orEmpty().filter { it in 0 until LETTERS }.take(MOST_PLACES)
        visited += song // an empty letter in it is a rest, and stays one
        val channels = fm1Channels()
        for (l in 0 until LETTERS) {
            for (p in GroovePart.entries) {
                val saved = doc?.parts?.firstOrNull { it.part == p }
                val there = p.ordinal < FIRST_PARTS || saved?.like != null
                val pattern = saved?.patterns?.getOrNull(l)?.takeIf { there && it.bars in PatternBook.BARS }?.let { it.copy(takes = it.takes.map { take -> take.copy(over = take.over.sane(FEELING_BEATS)) }) } ?: GroovePattern()
                banks[l][p.ordinal] = PatternBook(p, pattern)
            }
        }
        // A new jam starts with the usual one again.
        val swing = (doc?.swing ?: SWING).coerceIn(SWINGS)
        _state.update { ui ->
            val parts = GroovePart.entries.map { p ->
                val saved = doc?.parts?.firstOrNull { it.part == p }
                // A track that he added says what it is like. Without that it is not there.
                val like = if (p.ordinal < FIRST_PARTS) p else saved?.like?.takeIf { it.ordinal < FIRST_PARTS }
                val sound = if (doc == null && p.ordinal < FIRST_PARTS) ui.of(p).sound else PartSound.named(like ?: GroovePart.DRUMS, saved?.sound)
                val player = if (doc == null) PartPlayer.PHONE else saved?.player ?: PartPlayer.PHONE
                val book = banks[letter][p.ordinal]
                PartNow(book, sound, book.now.timing(swing, saved?.quantize), player, there = like != null, swing = swing, steps = StepSize.of(saved?.squares ?: 4), octave = (saved?.octave ?: 0).coerceIn(octavesOf(sound.part)), name = saved?.name?.asName()?.ifEmpty { null }, own = saved?.own?.takeIf { it.like == sound.part }, quantize = saved?.quantize)
            }
            ui.copy(
                parts = parts,
                letter = letter,
                song = song,
                songOn = false,
                songAt = null,
                opened = visited.toSet(),
                swing = swing,
                queuedLetter = null,
                hasAnyNotes = computeHasAnyNotes(), withNotes = withNotes(), swinging = swinging(),
                fm1Channels = channels,
                steps = false,
                picked = null,
                pickedBeat = null,
                recording = false,
                first = false,
                waiting = false,
                live = null,
                fresh = null,
                bar = 0,
                notesOn = emptySet(),
            )
        }
        for (p in GroovePart.entries) {
            val partUi = _state.value.of(p)
            val activeOnFm1 = partUi.player == PartPlayer.FM1 && p in channels
            sendSound(p)
            fetchAll(p) {}
            phone.post(SetPartPlayer(p, !activeOnFm1))
            onFm1Part(p, activeOnFm1)
            send(p)
        }
    }

    // ---- inside

    fun lanes(): List<Lane> = lanesOf(kind, _state.value.key, sounds = _state.value.soundNames, chords = _state.value.padChords)

    /** Also what is under the letters he does not see. */
    private fun withNotes(): Set<GroovePart> = GroovePart.entries.filterTo(mutableSetOf()) { p -> banks.any { it[p.ordinal].now.takes.isNotEmpty() } }
    private fun swinging(): Set<GroovePart> = withNotes().filterTo(mutableSetOf()) { p -> banks.all { bank -> bank[p.ordinal].now.let { it.takes.isEmpty() || it.swings } } }
    private fun computeHasAnyNotes(): Boolean = banks.any { bank -> bank.any { it.now.takes.isNotEmpty() } }

    private fun scoreOf(part: GroovePart, book: PatternBook, letter: Int = currentLetter): PartScore? {
        if (book.now.takes.isEmpty()) return null
        val ui = _state.value
        val rhythm = if (letter == currentLetter) ui.shown(GroovePart.RHYTHM) else ui.of(GroovePart.RHYTHM).with(banks[letter][GroovePart.RHYTHM.ordinal])
        return PartScore.of(ui.kind(part), ui.following(part, book.now, rhythm), ui.key.jam, ui.of(part).octave, ui.swing, ui.of(part).quantize, ui.soloDrum?.takeIf { it.first == part }?.second)
    }

    /** What the parts play of the letter he sees. */
    private val sent = arrayOfNulls<PartScore>(GroovePart.entries.size)

    /** The same letter again is the very same notes, so that one that is held rings on into the next round. */
    private fun scoresUnder(letter: Int): List<PartScore?> = if (letter == currentLetter) sent.toList() else GroovePart.entries.map { p -> scoreOf(p, banks[letter][p.ordinal], letter) }

    private fun change(step: Boolean = true, fromIdea: Boolean = false, change: (PatternBook) -> PatternBook) {
        if (!fromIdea) ideaStreak = null
        val p = part
        val book = change(now.book)
        if (book === now.book) return
        banks[currentLetter][p.ordinal] = book
        put(p) { it.with(book) }
        _state.update { it.copy(hasAnyNotes = computeHasAnyNotes(), withNotes = withNotes(), swinging = swinging()) }
        if (step && take == null) _state.update { it.copy(fresh = null) }
        if (p == GroovePart.RHYTHM && _state.value.follows) {
            sendAll() // the others may have been played over its chords
        } else {
            send(p)
            requeue()
        }
        onKeep()
    }

    private fun put(part: GroovePart, change: (PartNow) -> PartNow) =
        _state.update { ui -> ui.copy(parts = ui.parts.mapIndexed { i, old -> if (i == part.ordinal) change(old) else old }) }

    /** Also for what he is just playing. */
    private fun set(part: GroovePart, change: (PartNow) -> PartNow) {
        put(part, change)
        _state.update { ui -> ui.copy(live = ui.live?.let { if (it.book.part == part) change(it) else it }) }
    }

    private fun send(part: GroovePart, book: PatternBook = _state.value.of(part).book) {
        val score = scoreOf(part, book)
        sent[part.ordinal] = score
        phone.post(SetPartNotes(part, score))
        onFm1Score(part, score)
    }

    private var tasting: Job? = null
    private var tasted: Pair<GroovePart, Lane>? = null
    private fun taste(lane: Int) { lanes().getOrNull(lane)?.let { hear(part, it) } }

    /** A short taste of a note, so that he knows what he picked. */
    private fun hear(part: GroovePart, lane: Lane) {
        endTaste()
        if (lane.sound != null && lane.place == null) {
            sampleDown(part, TASTE_FINGER, lane.sound)
            sampleUp(part, TASTE_FINGER, lane.sound)
            return
        }
        play(lane, VELOCITY, part)
        if (_state.value.kind(part) == GroovePart.DRUMS) return
        tasted = part to lane
        tasting = scope.launch {
            delay(TASTE_MS)
            endTaste()
        }
    }

    private fun endTaste() {
        val (part, lane) = tasted ?: return
        tasted = null
        tasting?.cancel()
        play(lane, 0, part)
    }

    private fun play(lane: Lane, velocity: Int, part: GroovePart = this.part) {
        if (lane.sound != null) return
        val octave = _state.value.of(part).octave
        val pitch = lane.pitch(_state.value.key.jam).let { if (lane.drum == null) heardIn(octave, it) else it }
        val chord = lane.chord?.let { Chord(pitch.mod(12), it) }
        // Letting go reaches the phone too: the note may have begun there before the FM-1 took over the part.
        if (velocity == 0 || !isOnFm1(part)) phone.post(PlayPart(part, pitch, chord, velocity, octave))
        if (isOnFm1(part)) {
            when {
                part == GroovePart.DRUMS -> {
                    val drumNote = lane.drum?.note ?: return
                    if (velocity > 0) {
                        sendFm1Note(part, drumNote, velocity, 0L)
                        scope.launch {
                            delay(DRUM_GATE_MS)
                            sendFm1Note(part, drumNote, 0, 0L)
                        }
                    }
                }
                chord != null -> {
                    if (velocity > 0) {
                        releaseFm1Hand()
                        for (n in chord.midiNotes(octave)) {
                            sendFm1Note(part, n, velocity, 0L)
                            fm1HandNotes += part to n
                        }
                    } else {
                        releaseFm1Hand()
                    }
                }
                else -> sendFm1Note(part, pitch, velocity, 0L)
            }
        }
    }

    private fun releaseFm1Hand() {
        for ((part, n) in fm1HandNotes) sendFm1Note(part, n, 0, 0L)
        fm1HandNotes.clear()
    }

    private companion object {
        const val LETTERS = 4

        /** In beats: nearer than this to its turn, what is planned is as good as heard, because the sound is made a little ahead. */
        const val TOO_CLOSE = .3
        const val SETTLED = .25
        const val VELOCITY = 100
        const val HEAR_CHORD_MS = 520L
        const val HEAR_SHORT_MS = 400L
        const val FLAVOR_TAP_NANOS = 350_000_000L
        const val QUIETEST = 25
        const val MOST_BARS = 4
        /** The shortest song, in bars, that an idea over a progression is made for. */
        const val SHORTEST_IDEA = 2
        const val SHORTEST = 1 / 16.0
        const val DRUM_BEATS = .25
        const val DRUM_GATE_MS = 40L
        const val TASTE_MS = 350L
        const val STRING_MS = 450L
        const val STRING_BEATS = .75
        const val STRING_VELOCITY = 84
        const val STRING_FINGERS = -100_000L
        const val ONE_TRACK_NANOS = 1_500_000_000L
        const val TASTE_FINGER = -99_999L
        const val PLAIN_VOLUME = .8f
        const val ODD_NANOS = 3_000_000_000L
        const val SHAPED_NANOS = 400_000_000L
    }
}

/** For drawing: how long a note really sounds. Only the next chord ends a chord; single notes and strings ring beside it. */
fun List<HeardNote>.soundingBeats(kind: GroovePart, beats: Int): Map<NoteAt, Double> {
    if (kind == GroovePart.DRUMS) return emptyMap()
    val chords = filter { it.note.chord != null }.sortedBy { it.beat }
    return filter { it.note.chord == null }.associate { it.at to it.note.beats } + chords.indices.associate { i ->
        val until = if (i < chords.lastIndex) chords[i + 1].beat else chords.first().beat + beats
        chords[i].at to minOf(chords[i].note.beats, (until - chords[i].beat).coerceAtLeast(.05))
    }
}
