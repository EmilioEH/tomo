package com.emilioeh.tomo.fxsample

import com.emilioeh.tomo.PhoneSound
import com.emilioeh.tomo.audio.fx.DirtKind
import com.emilioeh.tomo.audio.fx.EchoTime
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.FxPreset
import com.emilioeh.tomo.audio.fx.SetFx
import com.emilioeh.tomo.audio.fx.SetTrackFx
import com.emilioeh.tomo.audio.fx.TRACK_FX
import com.emilioeh.tomo.audio.fx.TRACK_MOVES
import com.emilioeh.tomo.audio.fx.WHOLE_KNOBS
import com.emilioeh.tomo.audio.fx.MOVABLE
import com.emilioeh.tomo.audio.fx.idOn
import com.emilioeh.tomo.audio.fx.levelOf
import com.emilioeh.tomo.audio.sampler.ITS_PAD
import com.emilioeh.tomo.audio.sampler.SHORTEST_PIECE
import com.emilioeh.tomo.audio.sampler.SLOTS
import com.emilioeh.tomo.audio.sampler.TRY_SLOT
import com.emilioeh.tomo.audio.sampler.cutsAtSounds
import com.emilioeh.tomo.audio.sampler.evenCuts
import com.emilioeh.tomo.audio.sampler.pieces
import com.emilioeh.tomo.audio.sampler.restNear
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.SampleOff
import com.emilioeh.tomo.audio.sampler.SampleOn
import com.emilioeh.tomo.audio.sampler.SetSample
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.sampler.findNote
import com.emilioeh.tomo.audio.sampler.tuneFor
import com.emilioeh.tomo.audio.sampler.withLength
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.TRACKS
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KnobSpec
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.contracts.SettingsStore
import com.emilioeh.tomo.contracts.XyPreset
import com.emilioeh.tomo.data.audio.CaptureOwner
import com.emilioeh.tomo.data.audio.FileSound
import com.emilioeh.tomo.data.audio.SoundCatcher
import com.emilioeh.tomo.groove.asName
import com.emilioeh.tomo.groove.nameOfCopy
import kotlin.math.abs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class MySound(
    val name: String,
    val edits: SampleEdits,
    /** The note it was recorded with, or null when it has none, like a clap. */
    val note: Double? = null,
    /** The keys play in tune, as soon as there is a note. His pad always sounds as it was recorded. */
    val inTune: Boolean = true,
) {
    fun tuned(note: Double? = this.note, inTune: Boolean = this.inTune, edits: SampleEdits = this.edits) =
        MySound(name, edits.copy(tuneCents = if (inTune && note != null) tuneFor(note + edits.pitchCents / 100.0) else 0), note, inTune)

    /** The note its pad plays, wherever he has moved it. */
    val noteNow: Double? get() = note?.plus(edits.pitchCents / 100.0)

    companion object {
        /** A jam from before sounds were tuned stays as he knows it, until he turns that on. */
        fun saved(name: String, edits: SampleEdits, note: Double?) = MySound(name, edits, note, inTune = note == null || edits.tuneCents != 0 || tuneFor(note + edits.pitchCents / 100.0) == 0)
    }
}

enum class SoundFrom(val words: String, val short: String) { MIC("the mic", "Mic"), APP("another app", "App") }

/** A recording that is going on. */
data class Catching(val from: SoundFrom, val slot: Int, val seconds: Float = 0f, val wave: List<Float> = emptyList(), val silentSeconds: Float = 0f,
    /** It waits for the first sound, and keeps nothing yet. */
    val waiting: Boolean = false,
)

/** Something the X/Y pad can move: one of the phone's effects, or a knob on the FM-1. */
data class XyTarget(val id: String, val name: String, val low: String, val high: String, val onFm1: Boolean)

/** One of his sounds while he cuts it into pieces. Nothing of it is on a pad yet. */
data class Split(
    val slot: Int,
    val name: String,
    val whole: SampleEdits,
    /** How many pads are empty. */
    val room: Int,
    val cuts: List<Int> = emptyList(),
    /** 0 is one piece for each sound in it, and otherwise this many of the same length. Null once he changed it himself. */
    val way: Int? = 0,
    /** The piece he heard last. */
    val picked: Int = 0,
    /** He taps the cuts while it plays, or is about to. */
    val tapping: Boolean = false,
    /** It plays since then. */
    val tapFrom: Long? = null,
) {
    val pieces: List<SampleEdits> get() = whole.pieces(cuts)
    val sent: Int get() = minOf(cuts.size + 1, room)
}

data class SoundUi(
    val fx: Map<FxKnob, Float> = WHOLE_KNOBS.associateWith { it.start },
    /** What one part has for itself, from 0 to 3, and his own sounds as [com.emilioeh.tomo.audio.tape.HIS_SOUNDS]. Nothing where it is not here. */
    val trackFx: Map<Pair<Int, FxKnob>, Float> = emptyMap(),
    val sounds: List<MySound?> = List(SLOTS) { null },
    val chosen: Int = 0,
    /** Folded, eight pads are shown at a time. */
    val secondEight: Boolean = false,
    val split: Split? = null,
    /** The pads that the last split filled, as long as it can be taken back. */
    val filled: List<Int> = emptyList(),
    /** How high the chosen sound is can be changed now, in place of its ends and how it is played. */
    val pitching: Boolean = false,
    /** The chosen sound is laid out over piano keys instead of pads. */
    val keys: Boolean = false,
    val pressed: Set<Int> = emptySet(),
    val catching: Catching? = null,
    val opening: Boolean = false,
    /** Something went wrong or needs saying, in plain words. */
    val message: String? = null,
    val x: XyTarget = PHONE_TARGETS.first { it.id == FxKnob.FILTER.id },
    val y: XyTarget = PHONE_TARGETS.first { it.id == FxKnob.SPACE.id },
    /** What the X/Y pad can move now. The FM-1's knobs are only there when Tomo can turn them. */
    val targets: List<XyTarget> = PHONE_TARGETS,
    /** Where he last put the FM-1's knobs. Tomo cannot see how they stand before that. */
    val fm1Knobs: Map<String, Float> = emptyMap(),
) {
    val sound: MySound? get() = sounds[chosen]
    fun trackFx(track: Int, knob: FxKnob): Float = trackFx[track to knob] ?: knob.atRest

    /** All effects as a jam keeps them. */
    val savedFx: Map<String, Float> get() = fx.mapKeys { it.key.id } + trackFx.mapKeys { (of, _) -> of.second.idOn(of.first) }
    val vibe: FxPreset? get() = FxPreset.entries.firstOrNull { preset -> preset.knobs.all { (knob, value) -> knob == FxKnob.ECHO_TIME && fx.getValue(FxKnob.ECHO) == 0f || knob == FxKnob.DIRT_KIND && fx.getValue(FxKnob.DIRT) == 0f || abs(fx.getValue(knob) - value) < .005f } }
    val dirtKind: DirtKind get() = DirtKind.of(fx.getValue(FxKnob.DIRT_KIND))
    fun dirtKind(track: Int): DirtKind = DirtKind.of(trackFx(track, FxKnob.DIRT_KIND))
    val echoTime: EchoTime get() = EchoTime.of(fx.getValue(FxKnob.ECHO_TIME))

    fun positionOf(target: XyTarget): Float = if (target.onFm1) fm1Knobs[target.id] ?: .5f else fx.entries.first { it.key.id == target.id }.value
}

/** The screen's own words for the effects. */
val FxKnob.word: String
    get() = when (this) {
        FxKnob.FILTER -> "Filter"
        FxKnob.RESONANCE -> "Resonance"
        FxKnob.WARMTH -> "Saturation"
        FxKnob.PUNCH -> "Compressor"
        FxKnob.ECHO -> "Delay"
        FxKnob.ECHO_TIME -> "Delay time"
        FxKnob.SPACE -> "Reverb"
        FxKnob.DIRT -> "Distortion"
        FxKnob.DIRT_KIND -> "Kind of distortion"
        FxKnob.PAN -> "Pan"
    }

val DirtKind.word: String
    get() = when (this) {
        DirtKind.CRUNCH -> "Crunch"
        DirtKind.FUZZ -> "Fuzz"
        DirtKind.CRUSHED -> "Crushed"
    }

val PHONE_TARGETS = listOf(
    XyTarget(FxKnob.FILTER.id, "Filter", "Muffled", "Thin", false),
    XyTarget(FxKnob.SPACE.id, "Reverb", "Close up", "Lots of space", false),
    XyTarget(FxKnob.ECHO.id, "Delay", "No echo", "Lots of echo", false),
    XyTarget(FxKnob.WARMTH.id, "Saturation", "Clean", "Warm", false),
    XyTarget(FxKnob.DIRT.id, "Distortion", "Clean", "Dirty", false),
    XyTarget(FxKnob.PUNCH.id, "Compressor", "Soft", "Punchy", false),
    XyTarget(FxKnob.RESONANCE.id, "Resonance", "Smooth", "Whistling", false),
)

fun KnobSpec.asTarget() = XyTarget("fm1:$id", label, "Less", "More", true)

/** Effects, his own sounds, and recording new ones. Main thread only. */
class SoundModel(
    private val phone: PhoneSound,
    private val catcher: SoundCatcher?,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
    private val turnFm1Knob: (id: String, position: Float) -> Unit,
    /** The phone gets quiet, so the mic does not hear Tomo itself. */
    private val hush: () -> Unit,
    /** Recording is over and the phone may sound again. */
    private val unhush: () -> Unit,
    /** One of his sounds sounded. */
    private val onPlayed: () -> Unit,
    /** Something changed that a jam keeps. */
    private val onKeep: () -> Unit,
    /** Knobs that go along with the jam. */
    val moves: MovesModel,
    /** For what takes a moment. */
    private val work: CoroutineDispatcher = Dispatchers.Default,
) {
    private val _state = MutableStateFlow(SoundUi())
    val state: StateFlow<SoundUi> = _state

    // ---- effects

    fun setFx(knob: FxKnob, value: Float) {
        val inside = value.coerceIn(0f, 1f)
        _state.update { it.copy(fx = it.fx + (knob to inside)) }
        phone.post(SetFx(knob, inside))
    }

    /** Distortion, warmth, echo or space for one part alone, and where it stands between left and right. */
    fun setTrackFx(track: Int, knob: FxKnob, value: Float) {
        val inside = value.coerceIn(0f, 1f)
        _state.update { it.copy(trackFx = it.trackFx + ((track to knob) to inside)) }
        phone.post(SetTrackFx(track, knob, inside))
        onKeep()
    }

    /** What only one track has, its slider moves too, for the one that is its copy. */
    fun copyTrackFx(from: Int, to: Int) {
        val his = _state.value.trackFx.filterKeys { (of, _) -> of == from }.mapKeys { it.key.second }
        for (knob in (TRACK_FX + his.keys).distinct()) setTrackFx(to, knob, his[knob] ?: knob.atRest)
        val start = "track.$from."
        moves.copy(MOVABLE.filter { it.startsWith(start) }.associateWith { "track.$to." + it.removePrefix(start) } + (levelOf(from) to levelOf(to)))
    }

    /** A new song begins like that, and with the loudness of each track as it was made. */
    fun putAllInTheMiddle() {
        for (track in 0 until TRACKS) if (_state.value.trackFx(track, FxKnob.PAN) != FxKnob.PAN.atRest) setTrackFx(track, FxKnob.PAN, FxKnob.PAN.atRest)
    }

    /** A track that he adds has none yet. */
    fun clearTrackFx(track: Int) {
        moves.forget(TRACK_MOVES.map { it.idOn(track) } + levelOf(track))
        for (knob in TRACK_FX) phone.post(SetTrackFx(track, knob, knob.atRest))
        _state.update { it.copy(trackFx = it.trackFx.filterKeys { (of, _) -> of != track }) }
    }

    fun setVibe(preset: FxPreset) = preset.knobs.forEach { (knob, value) -> setFx(knob, value) }

    // ---- the X/Y pad

    private var firmware: FirmwareProfile? = null
    private var xySets: Map<String, List<XyPreset>> = emptyMap()

    /** Another FM-1, or none: each firmware has its own set. */
    fun useFirmware(profile: FirmwareProfile?) {
        firmware = profile
        _state.update { it.copy(targets = PHONE_TARGETS + profile?.knobs.orEmpty().filter { knob -> knob.live }.map { knob -> knob.asTarget() }, fm1Knobs = emptyMap()) }
        useSavedXy()
    }

    fun useXySets(sets: Map<String, List<XyPreset>>) {
        if (sets == xySets) return
        xySets = sets
        useSavedXy()
    }

    private val xyKey get() = firmware?.id?.name ?: PHONE_ONLY

    private fun useSavedXy() = _state.update { ui ->
        val saved = xySets[xyKey]?.firstOrNull()
        fun find(id: String?, fallback: FxKnob) = ui.targets.firstOrNull { it.id == id } ?: PHONE_TARGETS.first { it.id == fallback.id }
        ui.copy(x = find(saved?.xKnobId, FxKnob.FILTER), y = find(saved?.yKnobId, FxKnob.SPACE))
    }

    fun setXy(x: XyTarget, y: XyTarget) {
        _state.update { it.copy(x = x, y = y) }
        val key = xyKey
        scope.launch { settings.update { it.copy(xyPresets = it.xyPresets + (key to listOf(XyPreset("${x.name} and ${y.name}", x.id, y.id)))) } }
    }

    /** Both from 0 to 1, up is more. */
    fun moveXy(x: Float, y: Float) {
        val ui = _state.value
        for ((target, to) in listOf(ui.x to x, ui.y to y)) {
            val knob = WHOLE_KNOBS.firstOrNull { !target.onFm1 && it.id == target.id }
            if (knob != null) moves.touch(knob.id, to, ui.fx.getValue(knob)) { setFx(knob, it) }
            move(target, to)
        }
    }

    /** The finger left the X/Y pad. */
    fun leaveXy() = _state.value.let { ui -> listOf(ui.x, ui.y).filter { !it.onFm1 }.forEach { moves.letGo(it.id) } }

    private fun move(target: XyTarget, to: Float) {
        val inside = to.coerceIn(0f, 1f)
        if (target.onFm1) turn(target.id.removePrefix("fm1:"), inside) else setFx(WHOLE_KNOBS.first { it.id == target.id }, inside)
    }

    fun turn(knob: String, position: Float) {
        _state.update { it.copy(fm1Knobs = it.fm1Knobs + ("fm1:$knob" to position)) }
        turnFm1Knob(knob, position)
    }

    // ---- playing his sounds

    private val fingers = HashMap<Long, Pair<Int, Int>>() // finger to slot and note

    fun choose(slot: Int) {
        if (slot != _state.value.chosen) endTaste()
        _state.update {
            val inside = slot.coerceIn(0, SLOTS - 1)
            it.copy(chosen = inside, secondEight = inside >= 8, split = it.split?.takeIf { split -> split.slot == inside })
        }
    }
    fun setKeys(on: Boolean) = _state.update { it.copy(keys = on) }
    fun showEight(second: Boolean) = _state.update { it.copy(secondEight = second, keys = false) }

    /** Without a [note] it sounds as it was recorded. */
    fun down(finger: Long, slot: Int, note: Int = ITS_PAD) {
        up(finger)
        if (_state.value.sounds[slot] == null) return
        fingers[finger] = slot to note
        phone.post(SampleOn(slot, note))
        onPlayed()
        showPressed()
    }

    fun up(finger: Long) {
        val (slot, note) = fingers.remove(finger) ?: return
        phone.post(SampleOff(slot, note))
        showPressed()
    }

    fun letGo() {
        fingers.keys.toList().forEach(::up)
        endTaste()
    }

    private fun showPressed() = _state.update { it.copy(pressed = fingers.values.map { (slot, note) -> if (note == ITS_PAD) slot else note }.toSet()) }

    // ---- changing a sound

    private fun change(edit: (SampleEdits) -> SampleEdits) {
        val ui = _state.value
        val sound = ui.sound ?: return
        put(ui.chosen, sound.copy(edits = edit(sound.edits)))
    }

    fun trim(from: Float, to: Float) {
        change { it.trimmed(from, to) }
        findNoteOf(_state.value.chosen, after = 400) // what is left may have another note
    }

    /** The keys play in tune, or just higher and lower than it was recorded. */
    fun setInTune(on: Boolean) {
        val ui = _state.value
        put(ui.chosen, ui.sound?.tuned(inTune = on) ?: return)
    }

    // ---- higher and lower

    fun setPitching(on: Boolean) {
        endTaste()
        _state.update { it.copy(pitching = on) }
    }

    /** A hundred for each half step. Every note that is played with this sound goes along. */
    fun setPitch(cents: Int) {
        val ui = _state.value
        val sound = ui.sound ?: return
        val inside = cents.coerceIn(-MOST_PITCH, MOST_PITCH)
        if (inside == sound.edits.pitchCents) return
        put(ui.chosen, sound.tuned(edits = sound.edits.copy(pitchCents = inside)))
        taste(ui.chosen)
    }

    /** Higher is also shorter, like a tape, or it stays as long as it was. */
    fun setKeepsLength(on: Boolean) {
        change { it.copy(keepsLength = on) }
        if (_state.value.sound?.edits?.pitchCents != 0) taste(_state.value.chosen)
    }

    private var tasting: Job? = null

    /** Once, so that he hears what he did. Not over the same sound that rings already, and not into a recording. */
    private fun taste(slot: Int) {
        val now = phone.now
        if (now.soundsPlaying and (1 shl slot) != 0 || now.tape.loops.any { it.overdub || it.state == LoopState.RECORDING }) return
        tasting?.cancel()
        tasting = scope.launch {
            making[slot]?.join()
            val edits = _state.value.sounds[slot]?.edits ?: return@launch
            phone.post(SetSample(TRY_SLOT, edits.copy(mode = SampleMode.ONE_SHOT)))
            phone.post(SampleOn(TRY_SLOT))
            onPlayed()
        }
    }

    private fun endTaste() {
        tasting?.cancel()
        if (tasting != null && _state.value.split == null) phone.post(SetSample(TRY_SLOT, null))
        tasting = null
    }

    private val making = arrayOfNulls<Job>(SLOTS)

    /** One after the other, because a long one takes a lot of memory for a moment. */
    private val oneByOne = Mutex()

    /** Waits until every sound is as he set it, for what has to be exact. */
    suspend fun allMade() = making.forEach { it?.join() }

    /** Until it is there, the sound is like a tape. Two pads with the same piece at the same height share it. */
    private fun makeLength(slot: Int, after: Long) {
        making[slot]?.cancel()
        val edits = _state.value.sounds[slot]?.edits?.takeIf { it.waitsForLength } ?: return
        making[slot] = scope.launch {
            delay(after)
            val made = oneByOne.withLock {
                _state.value.sounds.firstNotNullOfOrNull { other -> other?.edits?.inLength?.let { edits.copy(inLength = it) }?.takeIf { !it.waitsForLength } } ?: withContext(work) { edits.withLength() }
            }
            val now = _state.value.sounds[slot] ?: return@launch
            if (now.edits.copy(tuneCents = 0, inLength = null) != edits.copy(tuneCents = 0, inLength = null)) return@launch
            if (made.waitsForLength) return@launch say("Your phone has no room to keep this one's length, so it plays like a tape.")
            val done = now.copy(edits = now.edits.copy(inLength = made.inLength))
            _state.update { it.copy(sounds = it.sounds.toMutableList().also { all -> all[slot] = done }) }
            phone.post(SetSample(slot, done.edits))
        }
    }

    // ---- one more of the same

    /** On the next empty pad, with everything he did to it. Both share one recording. */
    fun copySound() {
        val ui = _state.value
        val sound = ui.sound ?: return
        val slot = (ui.sounds.indices.drop(ui.chosen) + ui.sounds.indices).firstOrNull { ui.sounds[it] == null }
            ?: return say("All $SLOTS pads are full. Erase one first, and the copy has somewhere to go.")
        letGo()
        put(slot, sound.copy(name = nameOfCopy(sound.name, ui.sounds.map { it?.name })))
        choose(slot)
    }

    private val looking = arrayOfNulls<Job>(SLOTS)

    private fun findNoteOf(slot: Int, after: Long = 0) {
        looking[slot]?.cancel()
        val edits = _state.value.sounds[slot]?.edits ?: return
        looking[slot] = scope.launch {
            delay(after)
            val note = withContext(work) { edits.sound.findNote(edits.start, edits.end) }
            val now = _state.value.sounds[slot] ?: return@launch
            if (now.edits.sound === edits.sound && now.edits.start == edits.start && now.edits.end == edits.end && now.note != note) put(slot, now.tuned(note))
        }
    }

    // ---- one recording on several pads

    fun startSplit() {
        val ui = _state.value
        val sound = ui.sound ?: return
        letGo()
        val room = ui.sounds.count { it == null }
        if (room == 0) return say("All $SLOTS pads are full. Erase one first, and the pieces have somewhere to go.")
        _state.update { it.copy(split = Split(ui.chosen, sound.name, sound.edits, room), message = null) }
        cutBy(0)
    }

    /** 0 cuts before each sound in it, and 2, 4 or 8 makes that many of the same length. */
    fun cutBy(way: Int) {
        val split = _state.value.split ?: return
        stopTapping()
        _state.update { it.copy(split = split.copy(way = way, tapping = false, tapFrom = null)) }
        scope.launch {
            val cuts = withContext(work) { if (way == 0) split.whole.cutsAtSounds(split.room - 1) else split.whole.evenCuts(way) }
            _state.update { ui -> ui.copy(split = ui.split?.let { if (it.whole == split.whole && it.way == way) it.copy(cuts = cuts, picked = 0) else it }) }
        }
    }

    // He taps the cuts by ear, while the whole recording plays.
    private var tapEnd: Job? = null
    private var starts: List<Int> = emptyList()

    fun startTapping() {
        val split = _state.value.split ?: return
        stopTapping()
        starts = emptyList()
        _state.update { it.copy(split = split.copy(way = null, cuts = emptyList(), picked = 0, tapping = true, tapFrom = null)) }
        scope.launch { starts = withContext(work) { split.whole.cutsAtSounds(MOST_STARTS) } }
    }

    /** The first tap plays it, and every one after that cuts where he hears something new. */
    fun tapCut(nanos: Long) {
        val split = _state.value.split?.takeIf { it.tapping } ?: return
        val from = split.tapFrom
        if (from == null) {
            phone.post(SetSample(TRY_SLOT, split.whole.copy(mode = SampleMode.ONE_SHOT, reversed = false)))
            phone.post(SampleOn(TRY_SLOT))
            onPlayed()
            _state.update { it.copy(split = split.copy(tapFrom = phone.nanos)) }
            tapEnd = scope.launch {
                delay(((split.whole.end - split.whole.start) / 48 / split.whole.pace).toLong() + 250)
                _state.update { ui -> ui.copy(split = ui.split?.copy(tapping = false, tapFrom = null)) }
            }
            return
        }
        // A finger is always a little late. Where a sound begins close by, that is what he meant.
        val heard = split.whole.start + (((nanos - from) * 48 / 1_000_000 - FINGER_LATE) * split.whole.pace).toInt()
        val frame = starts.minByOrNull { abs(it - heard) }?.takeIf { abs(it - heard) < CLOSE_BY } ?: split.whole.restNear(heard.coerceIn(split.whole.start, split.whole.end - 1), 480)
        val edges = listOf(split.whole.start) + split.cuts + split.whole.end
        if (split.cuts.size + 1 >= split.room || edges.any { abs(it - frame) < SHORTEST_PIECE }) return
        _state.update { it.copy(split = split.copy(cuts = (split.cuts + frame).sorted())) }
    }

    private fun stopTapping() {
        if (_state.value.split?.tapFrom != null) phone.post(SetSample(TRY_SLOT, null))
        tapEnd?.cancel()
        tapEnd = null
    }

    /** Taps it, to hear only this piece. */
    fun hearPiece(piece: Int) {
        val split = _state.value.split ?: return
        val edits = split.pieces.getOrNull(piece) ?: return
        _state.update { it.copy(split = split.copy(picked = piece)) }
        tasting?.cancel()
        tasting = scope.launch {
            val ready = if (edits.waitsForLength) withContext(work) { edits.withLength() } else edits
            phone.post(SetSample(TRY_SLOT, ready.copy(mode = SampleMode.ONE_SHOT)))
            phone.post(SampleOn(TRY_SLOT))
            onPlayed()
        }
    }

    /** Pulls a cut to [frame], but never past its neighbors. */
    fun moveCut(cut: Int, frame: Int) = changeCuts { split ->
        val low = (split.cuts.getOrNull(cut - 1) ?: split.whole.start) + SHORTEST_PIECE
        val high = (split.cuts.getOrNull(cut + 1) ?: split.whole.end) - SHORTEST_PIECE
        if (cut !in split.cuts.indices || low > high) split
        else split.copy(cuts = split.cuts.toMutableList().also { it[cut] = split.whole.restNear(frame.coerceIn(low, high), 48) })
    }

    /** Where the clearest new sound in it begins, or else in the middle. */
    fun cutPiece(piece: Int) = changeCuts { split ->
        val edits = split.pieces.getOrNull(piece) ?: return@changeCuts split
        val cut = edits.cutsAtSounds(1).ifEmpty { edits.evenCuts(2) }.firstOrNull() ?: return@changeCuts split
        split.copy(cuts = (split.cuts + cut).sorted(), picked = piece)
    }

    /** Takes away the cut after a piece, or before the last one. */
    fun joinPiece(piece: Int) = changeCuts { split ->
        val cut = piece.coerceAtMost(split.cuts.lastIndex)
        if (cut < 0) split else split.copy(cuts = split.cuts.filterIndexed { i, _ -> i != cut }, picked = cut)
    }

    private fun changeCuts(change: (Split) -> Split) {
        val split = _state.value.split ?: return
        val next = change(split)
        if (next != split) _state.update { it.copy(split = next.copy(way = null)) }
    }

    fun closeSplit() {
        stopTapping()
        tasting?.cancel()
        phone.post(SetSample(TRY_SLOT, null))
        _state.update { it.copy(split = null) }
    }

    /** Each piece on an empty pad of its own. The whole recording stays where it is, and so does every other sound. */
    fun sendPieces() {
        val split = _state.value.split ?: return
        val pieces = split.pieces
        if (pieces.size < 2) return
        closeSplit()
        val free = _state.value.sounds.indices.filter { _state.value.sounds[it] == null }
        val filled = free.zip(pieces).mapIndexed { i, (slot, edits) ->
            put(slot, MySound("${split.name} ${'A' + i}", edits.copy(tuneCents = 0)))
            findNoteOf(slot)
            slot
        }
        choose(filled.first())
        _state.update { it.copy(filled = filled, keys = false) }
    }

    /** The pieces leave their pads again. */
    fun undoSplit() {
        val filled = _state.value.filled
        filled.forEach { put(it, null) }
        _state.update { it.copy(filled = emptyList()) }
    }

    fun setMode(mode: SampleMode) = change { it.copy(mode = mode) }
    fun setBackwards(on: Boolean) = change { it.copy(reversed = on) }
    fun setLouder(on: Boolean) = change { it.copy(normalized = on) }
    fun erase() = put(_state.value.chosen, null)

    fun rename(name: String) {
        val ui = _state.value
        val sound = ui.sound ?: return
        val clean = name.asName()
        if (clean.isNotEmpty()) put(ui.chosen, sound.copy(name = clean))
    }

    private fun put(slot: Int, sound: MySound?) {
        val before = _state.value.sounds[slot]
        // A piece he changed or replaced himself is his, so there is nothing to take back any more.
        val sameSound = before != null && sound != null && before.edits.copy(tuneCents = 0, inLength = null) == sound.edits.copy(tuneCents = 0, inLength = null) && before.name == sound.name
        _state.update { it.copy(sounds = it.sounds.toMutableList().also { all -> all[slot] = sound }, filled = if (slot in it.filled && !sameSound) emptyList() else it.filled) }
        if (before?.edits != sound?.edits) phone.post(SetSample(slot, sound?.edits))
        // While he pulls at its ends, not for every bit of the way.
        makeLength(slot, after = if (before != null && sound != null && (before.edits.start != sound.edits.start || before.edits.end != sound.edits.end)) 300 else 60)
        onKeep()
    }

    /** Everything at once, from a saved jam or for a new one. */
    fun load(saved: Map<String, Float>, sounds: List<MySound?>) {
        letGo()
        WHOLE_KNOBS.forEach { setFx(it, saved[it.id] ?: it.start) }
        val ownFx = (0 until TRACKS).flatMap { track -> TRACK_FX.map { (track to it) to (saved[it.idOn(track)] ?: it.atRest).coerceIn(0f, 1f) } }
        ownFx.forEach { (of, value) -> phone.post(SetTrackFx(of.first, of.second, value)) }
        _state.update { it.copy(sounds = sounds, message = null, split = null, filled = emptyList(), trackFx = ownFx.filter { (of, value) -> value != of.second.atRest }.toMap()) }
        sounds.forEachIndexed { slot, sound ->
            phone.post(SetSample(slot, sound?.edits))
            makeLength(slot, after = 0) // he can play already
        }
    }

    // ---- recording new ones

    /** The chosen one if it is free, or else the first free one, or else the chosen one again. */
    private fun freeSlot(ui: SoundUi): Int = if (ui.sound == null) ui.chosen else ui.sounds.indexOfFirst { it == null }.takeIf { it >= 0 } ?: ui.chosen

    fun record(from: SoundFrom) {
        if (_state.value.catching != null) return
        letGo()
        val slot = freeSlot(_state.value)
        val began = catcher?.start(if (from == SoundFrom.MIC) CaptureOwner.FOLD_MIC else CaptureOwner.APP_PLAYBACK, waits = true) == true
        if (!began) return say("Your phone has no room for a recording right now. Close another app and try again.")
        if (from == SoundFrom.MIC) hush()
        _state.update { it.copy(chosen = slot, catching = Catching(from, slot, waiting = true), message = null) }
    }

    /** The model asks for it many times a second. */
    fun look() {
        val catching = _state.value.catching ?: return
        val recorder = catcher?.recorder ?: return
        if (recorder.full) return keep()
        _state.update { it.copy(catching = catching.copy(seconds = recorder.seconds, wave = recorder.recent().toList(), silentSeconds = recorder.silentSeconds, waiting = recorder.waiting)) }
    }

    /** What he records is too soft to begin by itself. */
    fun startNow() { catcher?.recorder?.startNow() }

    /** Also when Android ended it, so nothing he recorded is lost. */
    fun keep() {
        val catching = _state.value.catching ?: return
        val sound = catcher?.stop()
        finish(catching)
        if (sound == null || sound.peak < .002f) {
            return say(if (catching.from == SoundFrom.APP) "There was nothing to hear. Some apps don't allow recording." else "Tomo heard nothing. Try again a little closer to the phone.")
        }
        val names = _state.value.sounds.map { it?.name }
        val name = (1..SLOTS + 1).map { "${catching.from.short} $it" }.first { it !in names }
        put(catching.slot, MySound(name, sound.withoutSilentStart()))
        findNoteOf(catching.slot)
    }

    fun throwAway() {
        val catching = _state.value.catching ?: return
        catcher?.stop()
        finish(catching)
    }

    private fun finish(catching: Catching) {
        _state.update { it.copy(catching = null) }
        if (catching.from == SoundFrom.MIC) unhush()
    }

    /** [read] opens the file he picked, or gives null when he picked none. */
    fun openFile(read: suspend () -> FileSound?) {
        if (_state.value.opening) return
        _state.update { it.copy(opening = true, message = null) }
        scope.launch {
            val file = read()
            _state.update { it.copy(opening = false) }
            when (file) {
                null -> Unit
                is FileSound.Problem -> say(file.words)
                is FileSound.Ready -> {
                    val slot = freeSlot(_state.value)
                    choose(slot)
                    put(slot, MySound(file.name, SampleEdits(file.sound)))
                    findNoteOf(slot)
                    if (file.longer) say("This file is longer than 30 seconds, so Tomo took the first 30.")
                }
            }
        }
    }

    fun say(words: String?) = _state.update { it.copy(message = words) }

    companion object {
        const val PHONE_ONLY = "PHONE"

        /** Two octaves either way. */
        const val MOST_PITCH = 2_400

        // In frames: how late a finger is on average, how far off it may be, and how many sounds are worth finding.
        private const val FINGER_LATE = 48 * 70
        private const val CLOSE_BY = 48 * 130
        private const val MOST_STARTS = 64
    }
}

/** What the screen says while nothing but silence comes in. */
fun Catching.silenceWords(): String? = when {
    silentSeconds < 3 -> null
    from == SoundFrom.APP -> "Nothing to hear yet. If music is playing, this app doesn't allow recording."
    else -> "Tomo hears nothing at all. Is something covering the mic?"
}

/** Starts right where something begins, so the pad answers at once. He can still pull the start back. */
internal fun Sound.withoutSilentStart(): SampleEdits {
    val parts = (frames / 480).coerceAtLeast(1) // 10 ms each
    val wave = wave(parts)
    val loud = wave.indexOfFirst { it > peak * .08f }.coerceAtLeast(0)
    val start = ((loud - 1).coerceAtLeast(0).toLong() * frames / parts).toInt()
    val last = wave.indexOfLast { it > peak * .03f }
    val end = ((last + 3L).coerceAtMost(parts.toLong()) * frames / parts).toInt()
    return if (end - start < 4_800) SampleEdits(this) else SampleEdits(this, start, end)
}
