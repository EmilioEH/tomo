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
import com.emilioeh.tomo.audio.groove.QueuePartsAt
import com.emilioeh.tomo.audio.groove.SetPartNotes
import com.emilioeh.tomo.audio.groove.SetPartPlayer
import com.emilioeh.tomo.audio.groove.SetPartSound
import com.emilioeh.tomo.audio.groove.midiNotes
import com.emilioeh.tomo.audio.groove.timing
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.audio.tape.SetTrack
import com.emilioeh.tomo.audio.tape.StartJam
import com.emilioeh.tomo.audio.tape.TapeSnapshot
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GrooveDoc
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.PartDoc
import com.emilioeh.tomo.contracts.PartPlayer
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.tape.TapeModel
import kotlin.math.abs
import kotlin.math.floor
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
class PartNow(
    val book: PatternBook,
    val sound: PartSound,
    val timing: PatternTiming,
    val player: PartPlayer = PartPlayer.PHONE,
) {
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
    /** Which pattern letter is active: 0 = A .. 3 = D. */
    val letter: Int = 0,
    /** Pattern letter queued to swap in at the next Bar 1 while playing. */
    val queuedLetter: Int? = null,
    /** True when any part in any letter A..D holds notes. */
    val hasAnyNotes: Boolean = false,
    /** Active firmware's Groove part MIDI channels (empty when unplugged or on FoMni-1). */
    val fm1Channels: Map<GroovePart, Int> = emptyMap(),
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
    fun isOnFm1(part: GroovePart): Boolean = of(part).player == PartPlayer.FM1 && part in fm1Channels
}

/** A part as it sounds now, with what he is just playing. */
fun GrooveUi.shown(part: GroovePart): PartNow = live?.takeIf { it.book.part == part } ?: of(part)

/** The notes of the four parts: tapping them in, playing them live, A-D patterns, ideas, and FM-1 routing. Main thread only. */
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
    private val fm1Channels: () -> Map<GroovePart, Int> = { emptyMap() },
    private val sendFm1Note: (GroovePart, Int, Int, Long) -> Boolean = { _, _, _, _ -> false },
    private val onFm1Score: (GroovePart, PartScore?) -> Unit = { _, _ -> },
    private val onFm1Part: (GroovePart, Boolean) -> Unit = { _, _ -> },
    private val onQueueSwap: (Double, List<PartScore?>?) -> Unit = { _, _ -> },
    private val onReleaseFm1Part: (GroovePart) -> Unit = { },
) {
    private val banks: MutableList<MutableList<PatternBook>> =
        MutableList(LETTERS) { GroovePart.entries.map { PatternBook(it) }.toMutableList() }
    private val visited: MutableSet<Int> = mutableSetOf(0)
    private var currentLetter = 0
    private var queuedTarget: Int? = null
    private var queuedSwapBeat = Double.POSITIVE_INFINITY
    private var queuedScores: List<PartScore?>? = null
    private val ideaNext = IntArray(4)
    private var ideaStreak: GroovePart? = null

    private val _state = MutableStateFlow(GrooveUi(fm1Channels = fm1Channels()))
    val state: StateFlow<GrooveUi> = _state

    /** The four loops and the four parts share their loudness, mute and which one is chosen. */
    val part: GroovePart get() = GroovePart.entries[tape.state.value.chosen]
    private val now: PartNow get() = _state.value.of(part)

    fun isOnFm1(part: GroovePart): Boolean = _state.value.of(part).player == PartPlayer.FM1 && part in fm1Channels()

    val hasActiveFm1Parts: Boolean
        get() = GroovePart.entries.any { isOnFm1(it) && _state.value.of(it).hasNotes }

    /** Unmuted FM-1-played note parts that are not hidden behind a recorded audio loop. */
    fun activeFm1Parts(tape: TapeSnapshot): List<GroovePart> =
        GroovePart.entries.filter { isOnFm1(it) && _state.value.of(it).hasNotes && !tape.loops[it.ordinal].muted && tape.loops[it.ordinal].bars == 0 }

    /** True if [part] has notes in any pattern letter A..D. */
    fun hasNotesOn(part: GroovePart): Boolean = banks.any { it[part.ordinal].now.takes.isNotEmpty() }

    // ---- pages

    fun open(part: GroovePart, page: PartPage) {
        rest()
        ideaStreak = null
        tape.choose(part.ordinal)
        _state.update { it.copy(page = page, bar = 0, picked = null, pickedBeat = null, fresh = it.fresh.takeIf { fresh -> fresh == part }) }
    }

    fun turnTo(page: PartPage) = open(part, page)

    fun close() {
        rest()
        ideaStreak = null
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

    // ---- A, B, C, D patterns

    fun chooseLetter(target: Int) {
        val dest = target.coerceIn(0, LETTERS - 1)
        ideaStreak = null
        if (take != null) endTake()
        if (dest == currentLetter) {
            cancelSwap()
            return
        }
        if (dest !in visited) {
            for (p in GroovePart.entries) {
                banks[dest][p.ordinal] = PatternBook(p, banks[currentLetter][p.ordinal].now)
            }
            visited += dest
        }
        val snap = phone.now
        val since = if (snap.clock.running && snap.tape.playing) {
            (phone.nanos - snap.clock.barOneNanos) * snap.clock.bpm / 60e9 - snap.tape.zeroBeat
        } else {
            -1.0
        }
        if (!snap.tape.playing || !snap.clock.running || since < 0.0) {
            applyLetter(dest, postScores = true)
        } else {
            val loopBeats = snap.tape.loopBars * 4.0
            val nextBarOne = snap.tape.zeroBeat + (floor((since + 0.05) / loopBeats) + 1.0) * loopBeats
            val scores = GroovePart.entries.map { p -> scoreOf(p, banks[dest][p.ordinal]) }
            queuedTarget = dest
            queuedSwapBeat = nextBarOne
            queuedScores = scores
            _state.update { it.copy(queuedLetter = dest) }
            phone.post(QueuePartsAt(nextBarOne, scores))
            onQueueSwap(nextBarOne, scores)
        }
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

    private fun applyLetter(dest: Int, postScores: Boolean) {
        val scores = queuedScores ?: GroovePart.entries.map { p -> scoreOf(p, banks[dest][p.ordinal]) }
        currentLetter = dest
        queuedTarget = null
        queuedSwapBeat = Double.POSITIVE_INFINITY
        queuedScores = null
        _state.update { ui ->
            val nextParts = GroovePart.entries.map { p ->
                val book = banks[dest][p.ordinal]
                val old = ui.of(p)
                PartNow(book, old.sound, book.now.timing(), old.player)
            }
            ui.copy(
                letter = dest,
                queuedLetter = null,
                parts = nextParts,
                hasAnyNotes = computeHasAnyNotes(),
                picked = null,
                pickedBeat = null,
                fresh = null,
                bar = ui.bar.coerceAtMost(nextParts[part.ordinal].bars - 1),
            )
        }
        if (postScores) {
            phone.post(QueuePartsAt(Double.POSITIVE_INFINITY, null))
            onQueueSwap(Double.POSITIVE_INFINITY, null)
            GroovePart.entries.forEachIndexed { i, p ->
                phone.post(SetPartNotes(p, scores[i]))
                onFm1Score(p, scores[i])
            }
        }
        onKeep()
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

    /** Fills the active part with the next curated starter pattern in the jam's key. */
    fun tryIdea() {
        if (take != null) endTake()
        val p = part
        val ideas = ideasFor(p, _state.value.key)
        val index = ideaNext[p.ordinal] % ideas.size
        ideaNext[p.ordinal] = (index + 1) % ideas.size
        val idea = ideas[index]
        val keepTop = ideaStreak == p
        change(fromIdea = true) { if (keepTop) it.swappedTop(idea) else it.replaced(idea) }
        ideaStreak = p
        if (idea.bars > phone.now.tape.loopBars) tape.setBars(idea.bars)
        _state.update { it.copy(bar = 0, picked = null, pickedBeat = null, fresh = null) }
    }

    // ---- playing live

    private var take: LiveTake? = null
    private var clicks = false
    private var seenPlaying = false
    private var lastBeat = 0.0
    private val fm1Fingers = mutableSetOf<Long>()
    private val fm1HandRhythmNotes = mutableListOf<Int>()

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
        ideaStreak = null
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
        fm1Fingers.clear()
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

    /** Incoming 4-channel FM-1 key press/release while Groove is recording on that part's channel. */
    fun onFm1Key(channel: Int, note: Int, velocity: Int, nanos: Long) {
        val targetPart = fm1Channels().entries.firstOrNull { it.value == channel }?.key ?: return
        val activeTake = take ?: return
        if (targetPart != part) return
        val beat = heardBeat(nanos) ?: return
        val finger = -1_000L - channel * 256L - note
        if (velocity > 0) {
            val grooveNote = if (targetPart == GroovePart.DRUMS) {
                val voice = drumVoiceFor(note)
                GrooveNote(0.0, DRUM_BEATS, velocity.coerceIn(1, 127), drum = voice)
            } else {
                GrooveNote(0.0, DRUM_BEATS, velocity.coerceIn(1, 127), place = _state.value.key.jam.place(note))
            }
            fm1Fingers += finger
            activeTake.down(finger, grooveNote, beat)
            if (part == GroovePart.DRUMS) sendTake(activeTake)
        } else {
            fm1Fingers -= finger
            activeTake.up(finger, beat)
            if (part != GroovePart.DRUMS) sendTake(activeTake)
        }
    }

    fun onFm1KeysReleased() {
        if (fm1Fingers.isEmpty()) return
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
    private fun showPads() = _state.update { it.copy(down = fingers.values.toSet()) }

    /** No finger is on a pad any more, and a take ends. */
    fun rest() {
        endTake()
        letGo()
    }

    private fun letGo() {
        endTaste()
        for (pad in fingers.values) lanes().getOrNull(pad)?.let { play(it, 0) }
        fingers.clear()
        releaseFm1HandRhythm()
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
        ideaStreak = null
        if (take != null) endTake()
        change { it.undo() }
        _state.update { it.copy(picked = null, pickedBeat = null, fresh = null, bar = it.bar.coerceAtMost(it.of(part).bars - 1)) }
    }

    fun erase() {
        ideaStreak = null
        change { it.cleared() }
        _state.update { it.copy(picked = null, pickedBeat = null, fresh = null) }
    }

    fun setSound(sound: PartSound) {
        phone.post(SetPartSound(sound))
        put(sound.part) { PartNow(it.book, sound, it.timing, it.player) }
        onKeep()
        val lanes = lanesOf(sound.part, _state.value.key)
        hear(sound.part, lanes[if (sound.part == GroovePart.RHYTHM) 1 else 0])
    }

    fun setPlayer(part: GroovePart, player: PartPlayer) {
        val before = _state.value.of(part).player
        if (player == before) return
        letGo()
        put(part) { PartNow(it.book, it.sound, it.timing, player) }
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

    /** Runs or stops the jam, also while it is still empty. */
    fun playOrPause() {
        wake()
        if (phone.now.tape.playing) phone.post(SetTapePlaying(false)) else phone.post(StartJam(countIn = false))
    }

    /** Looks at how the sound is now, many times a second. */
    fun look(now: TapeSnapshot) {
        val target = queuedTarget
        if (target != null) {
            val clock = phone.now.clock
            val transportBeat = if (clock.running && clock.bpm > 0.0) {
                (phone.nanos - clock.barOneNanos) * clock.bpm / 60e9
            } else {
                Double.POSITIVE_INFINITY
            }
            if (!now.playing || transportBeat >= queuedSwapBeat) {
                applyLetter(target, postScores = !now.playing)
            }
        }
        if (take == null) return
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
        _state.update { it.copy(key = key) }
        if (key.scale != before.scale) {
            for (l in 0 until LETTERS) {
                val r = GroovePart.RHYTHM.ordinal
                banks[l][r] = banks[l][r].mapped { it.toMode(key.scale == Scale.MINOR) }
            }
        }
        for (p in GroovePart.entries) {
            if (key.scale != before.scale && p == GroovePart.RHYTHM) {
                val book = banks[currentLetter][p.ordinal]
                put(p) { now -> now.with(book) }
            }
            send(p)
        }
        val qt = queuedTarget
        if (qt != null && phone.now.tape.playing) {
            val nextScores = GroovePart.entries.map { p -> scoreOf(p, banks[qt][p.ordinal]) }
            queuedScores = nextScores
            phone.post(QueuePartsAt(queuedSwapBeat, nextScores))
            onQueueSwap(queuedSwapBeat, nextScores)
        }
        if (_state.value.hasAnyNotes) onKeep()
    }

    // ---- saving

    /** Null when there are no notes in any letter and every part uses the phone, so recordings-only jams stay schema 1. */
    fun describe(): GrooveDoc? {
        val ui = _state.value
        val hasAnyNotes = computeHasAnyNotes()
        val hasFm1Player = ui.parts.any { it.player == PartPlayer.FM1 }
        if (!hasAnyNotes && !hasFm1Player) return null
        return GrooveDoc(
            key = ui.key.jam,
            letter = currentLetter,
            parts = GroovePart.entries.map { p ->
                val partUi = ui.of(p)
                PartDoc(
                    part = p,
                    player = partUi.player,
                    sound = partUi.sound.name,
                    patterns = banks.map { it[p.ordinal].now },
                )
            },
        )
    }

    /** The parts of a jam that is opened. Null empties them. The key has to be there already. */
    fun load(doc: GrooveDoc?) {
        letGo()
        cancelSwap()
        ideaStreak = null
        take = null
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
        val channels = fm1Channels()
        for (l in 0 until LETTERS) {
            for (p in GroovePart.entries) {
                val saved = doc?.parts?.firstOrNull { it.part == p }
                val pattern = saved?.patterns?.getOrNull(l)?.takeIf { it.bars in PatternBook.BARS } ?: GroovePattern()
                banks[l][p.ordinal] = PatternBook(p, pattern)
            }
        }
        _state.update { ui ->
            val parts = GroovePart.entries.map { p ->
                val saved = doc?.parts?.firstOrNull { it.part == p }
                val sound = if (doc == null) ui.of(p).sound else PartSound.named(p, saved?.sound)
                val player = if (doc == null) PartPlayer.PHONE else saved?.player ?: PartPlayer.PHONE
                val book = banks[letter][p.ordinal]
                PartNow(book, sound, book.now.timing(), player)
            }
            ui.copy(
                parts = parts,
                letter = letter,
                queuedLetter = null,
                hasAnyNotes = computeHasAnyNotes(),
                fm1Channels = channels,
                page = null,
                picked = null,
                pickedBeat = null,
                recording = false,
                live = null,
                fresh = null,
                bar = 0,
            )
        }
        for (p in GroovePart.entries) {
            val partUi = _state.value.of(p)
            val activeOnFm1 = partUi.player == PartPlayer.FM1 && p in channels
            phone.post(SetPartSound(partUi.sound))
            phone.post(SetPartPlayer(p, !activeOnFm1))
            onFm1Part(p, activeOnFm1)
            send(p)
        }
    }

    // ---- inside

    fun lanes(): List<Lane> = lanesOf(part, _state.value.key)

    private fun computeHasAnyNotes(): Boolean = banks.any { bank -> bank.any { it.now.takes.isNotEmpty() } }

    private fun scoreOf(part: GroovePart, book: PatternBook): PartScore? =
        if (book.now.takes.isEmpty()) null else PartScore.of(part, book.now, _state.value.key.jam)

    private fun change(step: Boolean = true, fromIdea: Boolean = false, change: (PatternBook) -> PatternBook) {
        if (!fromIdea) ideaStreak = null
        val p = part
        val book = change(now.book)
        if (book === now.book) return
        banks[currentLetter][p.ordinal] = book
        put(p) { it.with(book) }
        _state.update { it.copy(hasAnyNotes = computeHasAnyNotes()) }
        if (step && take == null && _state.value.page == PartPage.STEPS) _state.update { it.copy(fresh = null) }
        send(p)
        onKeep()
    }

    private fun PartNow.with(book: PatternBook) = PartNow(book, sound, book.now.timing(), player)
    private fun put(part: GroovePart, change: (PartNow) -> PartNow) =
        _state.update { ui -> ui.copy(parts = ui.parts.mapIndexed { i, old -> if (i == part.ordinal) change(old) else old }) }

    private fun send(part: GroovePart, book: PatternBook = _state.value.of(part).book) {
        val score = scoreOf(part, book)
        phone.post(SetPartNotes(part, score))
        onFm1Score(part, score)
    }

    private var tasting: Job? = null
    private var tasted: Pair<GroovePart, Lane>? = null
    private fun taste(lane: Int) { lanes().getOrNull(lane)?.let { hear(part, it) } }

    /** A short taste of a note, so that he knows what he picked. */
    private fun hear(part: GroovePart, lane: Lane) {
        endTaste()
        play(lane, VELOCITY, part)
        if (part == GroovePart.DRUMS) return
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
        val pitch = lane.pitch(_state.value.key.jam)
        val chord = lane.chord?.let { Chord(pitch.mod(12), it) }
        // Letting go reaches the phone too: the note may have begun there before the FM-1 took over the part.
        if (velocity == 0 || !isOnFm1(part)) phone.post(PlayPart(part, pitch, chord, velocity))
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
                        releaseFm1HandRhythm()
                        for (n in chord.midiNotes()) {
                            sendFm1Note(part, n, velocity, 0L)
                            fm1HandRhythmNotes += n
                        }
                    } else {
                        releaseFm1HandRhythm()
                    }
                }
                else -> sendFm1Note(part, pitch, velocity, 0L)
            }
        }
    }

    private fun releaseFm1HandRhythm() {
        for (n in fm1HandRhythmNotes) sendFm1Note(GroovePart.RHYTHM, n, 0, 0L)
        fm1HandRhythmNotes.clear()
    }

    private companion object {
        const val LETTERS = 4
        const val VELOCITY = 100
        const val QUIETEST = 25
        const val MOST_BARS = 4
        const val SHORTEST = 1 / 16.0
        const val DRUM_BEATS = .25
        const val DRUM_GATE_MS = 40L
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
