package com.emilioeh.tomo.groove

import com.emilioeh.tomo.PhoneSound
import com.emilioeh.tomo.audio.groove.HeardNote
import com.emilioeh.tomo.audio.groove.LiveTake
import com.emilioeh.tomo.audio.groove.NoteAt
import com.emilioeh.tomo.audio.groove.PartScore
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.groove.PatternBook
import com.emilioeh.tomo.audio.groove.PatternTiming
import com.emilioeh.tomo.audio.groove.PlayPart
import com.emilioeh.tomo.audio.groove.SetPartNotes
import com.emilioeh.tomo.audio.groove.SetPartSound
import com.emilioeh.tomo.audio.groove.timing
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.audio.tape.SetTrack
import com.emilioeh.tomo.audio.tape.StartJam
import com.emilioeh.tomo.audio.tape.TapeSnapshot
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GrooveDoc
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.PartDoc
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.tape.TapeModel
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What is open of a part. */
enum class PartPage(val word: String) { STEPS("Tap steps"), LIVE("Play live"), SOUND("Sound") }

/** One part as the screens draw it. */
class PartNow(val book: PatternBook, val sound: PartSound, val timing: PatternTiming) {
    val bars get() = book.now.bars
    val beats get() = bars * 4
    val hasNotes get() = book.now.takes.isNotEmpty()
    val count get() = book.now.takes.sumOf { it.notes.size }
}

data class GrooveUi(
    val key: Key = Key(0, Scale.MAJOR),
    val parts: List<PartNow> = GroovePart.entries.map { PartNow(PatternBook(it), PartSound.first(it), GroovePattern().timing()) },
    /** The open part's page, or null for all four. */
    val page: PartPage? = null,
    /** Which bar Tap steps shows. */
    val bar: Int = 0,
    /** For each part, the drum, note or chord that he taps in. */
    val lanes: List<Int> = List(4) { 0 },
    /** The note he holds to change it. */
    val picked: NoteAt? = null,
    /** The beat he holds to choose three or four squares for it. */
    val pickedBeat: Int? = null,
    /** He plays and Tomo keeps it. */
    val recording: Boolean = false,
    /** While he records, the open part with what he has played so far. */
    val live: PartNow? = null,
    /** The part that the feels under a finished take are about. */
    val fresh: GroovePart? = null,
    /** The pads under his fingers. */
    val down: Set<Int> = emptySet(),
) {
    val hasNotes get() = parts.any { it.hasNotes }
    fun of(part: GroovePart) = parts[part.ordinal]
}

/** A part as it sounds now, with what he is just playing. */
fun GrooveUi.shown(part: GroovePart): PartNow = live?.takeIf { it.book.part == part } ?: of(part)

/** The notes of the four parts: tapping them in, playing them live, and taking them back. Main thread only. */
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
) {
    private val _state = MutableStateFlow(GrooveUi())
    val state: StateFlow<GrooveUi> = _state

    /** The four loops and the four parts share their loudness, mute and which one is chosen. */
    val part: GroovePart get() = GroovePart.entries[tape.state.value.chosen]
    private val now: PartNow get() = _state.value.of(part)

    // ---- pages

    fun open(part: GroovePart, page: PartPage) {
        rest()
        tape.choose(part.ordinal)
        _state.update { it.copy(page = page, bar = 0, picked = null, pickedBeat = null, fresh = it.fresh.takeIf { fresh -> fresh == part }) }
    }

    fun turnTo(page: PartPage) = open(part, page)

    fun close() {
        rest()
        _state.update { it.copy(page = null, picked = null, pickedBeat = null) }
    }

    fun showBar(bar: Int) = _state.update { it.copy(bar = bar.coerceIn(0, it.of(part).bars - 1), picked = null, pickedBeat = null) }

    /** What the big shape of a part does: mute and unmute what is there, or begin with an empty one. */
    fun tapPart(part: GroovePart) {
        val loop = phone.now.tape.loops[part.ordinal]
        when {
            loop.state != LoopState.EMPTY && loop.state != LoopState.NO_ROOM -> tape.tap(part.ordinal)
            _state.value.of(part).hasNotes -> {
                tape.choose(part.ordinal)
                phone.post(SetTrack(part.ordinal, loop.volume, !loop.muted))
            }
            else -> open(part, PartPage.STEPS)
        }
    }

    /** The small shape beside Play. There an empty one records what he plays, right away. */
    fun tapSmall(part: GroovePart) = if (_state.value.of(part).hasNotes) tapPart(part) else tape.tap(part.ordinal)

    // ---- tapping steps

    fun pickLane(lane: Int) {
        _state.update { it.copy(lanes = it.lanes.toMutableList().also { all -> all[part.ordinal] = lane }, picked = null, pickedBeat = null) }
        taste(lane)
    }

    /** Puts a note on an empty square. [beat] is where the square starts, and [square] how long it is. */
    fun tapSquare(lane: Int, beat: Double, square: Double) {
        val one = lanes().getOrNull(lane) ?: return
        // A chord carries on until the next one. Where it ends in the drawing follows from that.
        val long = if (part == GroovePart.RHYTHM) 4 - beat % 4 else square
        change { it.tapped(one.note(beat, long)) }
        if (!phone.now.tape.playing) taste(lane)
    }

    /** One long note, drawn in one go. */
    fun drawNote(lane: Int, beat: Double, beats: Double) {
        val one = lanes().getOrNull(lane) ?: return
        change { it.tapped(one.note(beat, beats)) }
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
    fun move(at: NoteAt, beat: Double) = change { book -> book.changed(at) { it.copy(beat = beat.mod(book.now.bars * 4.0)) } }

    fun louder(by: Int) = changePicked { it.copy(velocity = (it.velocity + by).coerceIn(QUIETEST, 127)) }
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

    // ---- playing live

    private var take: LiveTake? = null
    private var clicks = false
    private var seenPlaying = false
    private var lastBeat = 0.0

    /** Where he is in the jam when something reaches his ears or his finger at [nanos], in beats since it began. Null while nothing runs. */
    private fun heardBeat(nanos: Long): Double? {
        val now = phone.now
        if (!now.clock.running || !now.tape.playing) return null
        // A touch with a time from another clock says nothing, so then it is now.
        val at = if (abs(nanos - phone.nanos) > ODD_NANOS) phone.nanos else nanos
        return (at - now.clock.barOneNanos - lateMs() * 1_000_000L) * now.clock.bpm / 60e9 - now.tape.zeroBeat
    }

    /** Starts a take, or ends it. */
    fun record(nanos: Long) {
        if (take != null) {
            endTake(nanos)
            return
        }
        val tape = phone.now.tape
        if (tape.loops[part.ordinal].bars > 0) return // a recording has the part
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
        take = LiveTake(part, if (empty) minOf(MOST_BARS, tape.loopBars) else now.bars, empty, from.coerceAtLeast(0.0))
        _state.update { it.copy(recording = true, fresh = null, picked = null, pickedBeat = null) }
    }

    fun endTake(nanos: Long = phone.nanos) {
        val done = take ?: return
        take = null
        if (clicks) click(false)
        clicks = false
        val (bars, notes) = done.finish(heardBeat(nanos) ?: lastBeat)
        _state.update { it.copy(recording = false, live = null, fresh = if (notes.isEmpty()) null else part) }
        if (notes.isEmpty()) send(part) else change { it.played(notes, bars) }
    }

    fun padDown(finger: Long, pad: Int, nanos: Long) {
        val lane = lanes().getOrNull(pad) ?: return
        wake()
        play(lane, VELOCITY)
        fingers[finger] = pad
        val beat = heardBeat(nanos)
        val take = take
        if (take != null && beat != null) {
            take.down(finger, lane.note(0.0, DRUM_BEATS), beat)
            if (part == GroovePart.DRUMS) sendTake(take)
        }
        showPads()
    }

    fun padUp(finger: Long, nanos: Long) {
        val pad = fingers.remove(finger) ?: return
        val lane = lanes().getOrNull(pad)
        if (lane != null && pad !in fingers.values && part != GroovePart.DRUMS && (part != GroovePart.RHYTHM || fingers.isEmpty())) play(lane, 0)
        val beat = heardBeat(nanos)
        val take = take
        if (take != null && beat != null) {
            take.up(finger, beat)
            if (part != GroovePart.DRUMS) sendTake(take)
        }
        showPads()
    }

    private val fingers = LinkedHashMap<Long, Int>()
    private fun showPads() = _state.update { it.copy(down = fingers.values.toSet()) }

    /** No finger is on a pad any more, and a take ends. */
    fun rest() {
        endTake()
        letGo()
    }

    private fun letGo() {
        for (pad in fingers.values) lanes().getOrNull(pad)?.let { play(it, 0) }
        fingers.clear()
        showPads()
    }

    /** What he has played so far goes round already while he plays on. */
    private fun sendTake(take: LiveTake) {
        if (!take.hasNotes) return
        val book = now.book.played(take.notes(), take.bars)
        _state.update { it.copy(live = now.with(book)) }
        send(part, book)
    }

    fun setFeel(feel: Feel) {
        val last = now.book.now.takes.lastIndex
        if (last >= 0) change(step = false) { it.withFeel(last, feel) }
    }

    /** The feel of the newest take, if it was played and not tapped. */
    val feel: Feel? get() = now.book.now.takes.lastOrNull()?.takeIf { !it.tapped }?.feel

    // ---- the part

    fun undo() {
        if (take != null) endTake()
        change { it.undo() }
        _state.update { it.copy(picked = null, pickedBeat = null, fresh = null, bar = it.bar.coerceAtMost(it.of(part).bars - 1)) }
    }

    fun erase() {
        change { it.cleared() }
        _state.update { it.copy(picked = null, pickedBeat = null, fresh = null) }
    }

    fun setSound(sound: PartSound) {
        phone.post(SetPartSound(sound))
        put(sound.part) { PartNow(it.book, sound, it.timing) }
        onKeep()
        val lanes = lanesOf(sound.part, _state.value.key)
        hear(sound.part, lanes[if (sound.part == GroovePart.RHYTHM) 1 else 0])
    }

    /** Runs or stops the jam, also while it is still empty. */
    fun playOrPause() {
        wake()
        if (phone.now.tape.playing) phone.post(SetTapePlaying(false)) else phone.post(StartJam(countIn = false))
    }

    /** Looks at how the sound is now, many times a second. */
    fun look(now: TapeSnapshot) {
        if (take == null) return
        heardBeat(phone.nanos)?.let { lastBeat = it }
        if (now.playing) seenPlaying = true
        else if (seenPlaying) endTake() // something stopped the jam, and what he played is kept
    }

    // ---- the key

    /** All notes move along. A recording stays as it is. */
    fun useKey(key: Key) {
        val before = _state.value.key
        if (key == before) return
        letGo()
        _state.update { it.copy(key = key) }
        for (part in GroovePart.entries) {
            if (key.scale != before.scale && part == GroovePart.RHYTHM) put(part) { now -> now.with(now.book.mapped { it.toMode(key.scale == Scale.MINOR) }) }
            send(part)
        }
        if (_state.value.hasNotes) onKeep()
    }

    // ---- saving

    /** Null when there is not a single note, so that such a jam still opens in an older Tomo. */
    fun describe(): GrooveDoc? {
        val ui = _state.value
        if (!ui.hasNotes) return null
        return GrooveDoc(ui.key.jam, 0, GroovePart.entries.map { PartDoc(it, sound = ui.of(it).sound.name, patterns = listOf(ui.of(it).book.now)) })
    }

    /** The parts of a jam that is opened. Null empties them. The key has to be there already. */
    fun load(doc: GrooveDoc?) {
        letGo()
        take = null
        if (clicks) click(false)
        clicks = false
        _state.update { it.copy(page = null, picked = null, pickedBeat = null, recording = false, live = null, fresh = null, bar = 0) }
        for (part in GroovePart.entries) {
            val saved = doc?.parts?.firstOrNull { it.part == part }
            val pattern = saved?.patterns?.getOrNull(doc.letter) ?: GroovePattern()
            val sound = if (doc == null) _state.value.of(part).sound else PartSound.named(part, saved?.sound)
            phone.post(SetPartSound(sound))
            put(part) { PartNow(PatternBook(part, pattern.takeIf { it.bars in PatternBook.BARS } ?: GroovePattern()), sound, pattern.timing()) }
            send(part)
        }
    }

    // ---- inside

    fun lanes(): List<Lane> = lanesOf(part, _state.value.key)

    private fun change(step: Boolean = true, change: (PatternBook) -> PatternBook) {
        val part = part
        val book = change(now.book)
        if (book === now.book) return
        put(part) { it.with(book) }
        if (step && take == null && _state.value.page == PartPage.STEPS) _state.update { it.copy(fresh = null) }
        send(part)
        onKeep()
    }

    private fun PartNow.with(book: PatternBook) = PartNow(book, sound, book.now.timing())
    private fun put(part: GroovePart, change: (PartNow) -> PartNow) =
        _state.update { ui -> ui.copy(parts = ui.parts.mapIndexed { i, old -> if (i == part.ordinal) change(old) else old }) }

    private fun send(part: GroovePart, book: PatternBook = _state.value.of(part).book) {
        phone.post(SetPartNotes(part, if (book.now.takes.isEmpty()) null else PartScore.of(part, book.now, _state.value.key.jam)))
    }

    private var tasting: Job? = null
    private fun taste(lane: Int) { lanes().getOrNull(lane)?.let { hear(part, it) } }

    /** A short taste of a note, so that he knows what he picked. */
    private fun hear(part: GroovePart, lane: Lane) {
        tasting?.cancel()
        play(lane, VELOCITY, part)
        if (part != GroovePart.DRUMS) tasting = scope.launch { try { delay(TASTE_MS) } finally { play(lane, 0, part) } }
    }

    private fun play(lane: Lane, velocity: Int, part: GroovePart = this.part) {
        val pitch = lane.pitch(_state.value.key.jam)
        phone.post(PlayPart(part, pitch, lane.chord?.let { Chord(pitch.mod(12), it) }, velocity))
    }

    private companion object {
        const val VELOCITY = 100
        const val QUIETEST = 25
        const val MOST_BARS = 4
        const val SHORTEST = 1 / 16.0
        const val DRUM_BEATS = .25
        const val TASTE_MS = 350L
        const val ODD_NANOS = 250_000_000L
    }
}

/** For drawing: how long a note of a one-at-a-time part really sounds, because the next one ends it. */
fun List<HeardNote>.soundingBeats(part: GroovePart, beats: Int): Map<NoteAt, Double> {
    if (part == GroovePart.DRUMS) return emptyMap()
    val sorted = sortedBy { it.beat }
    return sorted.indices.associate { i ->
        val until = if (i < sorted.lastIndex) sorted[i + 1].beat else sorted.first().beat + beats
        sorted[i].at to minOf(sorted[i].note.beats, (until - sorted[i].beat).coerceAtLeast(.05))
    }
}
