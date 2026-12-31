package com.emilioeh.tomo.groove

import com.emilioeh.tomo.audio.groove.KitPad
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.groove.loudnessOf
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.OwnKind
import com.emilioeh.tomo.contracts.OwnPad
import com.emilioeh.tomo.fxsample.MySound
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class KitUi(
    /** The track whose kit he is changing. Null while he is not. */
    val part: GroovePart? = null,
    /** Whose place he fills now. */
    val drum: DrumVoice = DrumVoice.KICK,
    /** Its recordings are on their way. The old drum plays until they are there. */
    val opening: DrumOf? = null,
    /** How loud he made each drum, where 1 is as loud as the one in the first kit. */
    val loudness: Map<DrumVoice, Float> = emptyMap(),
)

/**
 * He changes the kit that he hears drum by drum, while the song plays on. What comes of it belongs to the track, like a sound that he
 * shaped, and he keeps it for every song in the same way: see [OwnSounds]. Main thread only.
 */
class KitModel(
    private val groove: GrooveModel,
    private val scope: CoroutineScope,
    private val work: CoroutineDispatcher,
    /** Gets the recordings of a kit into memory first. */
    private val fetch: (PartSound, () -> Unit) -> Unit,
    private val hisSounds: () -> List<MySound?>,
) {
    private val _state = MutableStateFlow(KitUi())
    val state: StateFlow<KitUi> = _state

    /** Looks how loud he made each drum. */
    private var finding: Job? = null

    /** What he picked last for each drum, until it is in. Each goes in by itself, so he need not wait for one before the next. */
    private val putting = HashMap<DrumVoice, Job>()
    private var turning: Job? = null
    private fun now(part: GroovePart) = groove.state.value.of(part)
    private fun baseOf(part: GroovePart) = now(part).sound
    private fun padOf(part: GroovePart, drum: DrumVoice) = groove.kitOf(now(part))?.pads?.get(drum.ordinal) ?: KitPad(baseOf(part), drum)

    /** He goes on with the kit he hears, his or not. Until he changes something it stays what it is. */
    fun open(part: GroovePart) {
        if (_state.value.part == part) return
        if (part != last) forget()
        last = part
        _state.value = KitUi(part)
        finding = scope.launch {
            val loudness = DrumVoice.entries.associateWith { drum -> padOf(part, drum).let { it.level / evenLevel(part, drum, it) } }
            if (_state.value.part == part) _state.update { it.copy(loudness = loudness + it.loudness) }
        }
    }

    private var last: GroovePart? = null

    /** What he has just picked still goes in. */
    fun close() {
        if (_state.value.part != null) _state.value = KitUi()
    }

    /** Another song is open, or another track. */
    fun forget() {
        close()
        finding?.cancel()
        turning?.cancel()
        putting.values.forEach { it.cancel() }
        putting.clear()
    }

    fun choose(drum: DrumVoice) {
        _state.update { it.copy(drum = drum) }
        _state.value.part?.let { groove.useOwn(it, now(it).own, drum) }
    }

    /** One of Tomo's drums takes the place of the one he picked, and he hears it at once. */
    fun pick(new: DrumOf) {
        val part = _state.value.part ?: return
        val drum = _state.value.drum
        _state.update { it.copy(opening = new.takeIf { new.kit.pack?.ready == false }) }
        put(part, drum, new.pad, opens = {
            val there = CompletableDeferred<Unit>()
            fetch(new.kit) { there.complete(Unit) }
            there.await()
            _state.update { if (it.opening == new) it.copy(opening = null) else it }
        }) { level -> OwnPad(drum, new.kit.name, new.from, level = level) }
    }

    /** A sound of his does. The kit gets it as it is now, so nothing he does on its pad later changes the kit. */
    fun pick(slot: Int) {
        val part = _state.value.part ?: return
        val drum = _state.value.drum
        val sound = hisSounds().getOrNull(slot) ?: return
        _state.update { it.copy(opening = null) }
        put(part, drum, KitPad(sound.edits)) { level -> OwnPad(drum, sample = sound.edits.asPad(sound.name, groove.padSounds.nameOf(sound.edits.sound)), level = level) }
    }

    private fun put(part: GroovePart, drum: DrumVoice, pad: KitPad, opens: suspend () -> Unit = {}, write: (Float) -> OwnPad) {
        val base = baseOf(part)
        val found = finding
        putting[drum]?.cancel()
        putting[drum] = scope.launch {
            opens()
            found?.join()
            val even = evenLevel(part, drum, pad)
            if (baseOf(part) != base) return@launch // he took another kit
            val loudness = _state.value.takeIf { it.part == part }?.loudness?.get(drum) ?: 1f
            change(part, write((even * loudness).coerceIn(0f, OwnPad.LOUDEST)), drum)
        }
    }

    /** From 0 to 2: 1 is as loud as the drum that was there at first. */
    fun setLoudness(drum: DrumVoice, much: Float) {
        val part = _state.value.part ?: return
        val pad = padOf(part, drum)
        val loudness = much.coerceIn(0f, 2f)
        _state.update { it.copy(loudness = it.loudness + (drum to loudness)) }
        if (putting[drum]?.isActive == true) return // it comes in as loud as that
        turning?.cancel()
        turning = scope.launch {
            val level = (evenLevel(part, drum, pad) * loudness).coerceIn(0f, OwnPad.LOUDEST)
            val old = now(part).own?.pads?.firstOrNull { it.drum == drum }
            change(part, old?.copy(level = level) ?: OwnPad(drum, pad.kit.name, pad.from, level = level), drum.takeIf { groove.mayTaste() })
        }
    }

    private fun change(part: GroovePart, pad: OwnPad, hear: DrumVoice?) {
        val now = now(part)
        val own = (now.own ?: kitFrom(now.sound)).with(pad)
        groove.useOwn(part, own.copy(kind = if (own.pads.isEmpty()) OwnKind.INSTRUMENT else OwnKind.KIT).takeUnless { it.id.isEmpty() && it.pads.isEmpty() && it.shape.isEmpty() }, hear)
    }

    /** All four are those of the first kit again. */
    fun startOver(plain: (GroovePart) -> Unit) {
        val part = _state.value.part ?: return
        putting.values.forEach { it.cancel() }
        turning?.cancel()
        plain(part)
        _state.update { it.copy(opening = null, loudness = emptyMap()) }
    }

    // ---- how loud

    private val measured = HashMap<Any, Float>()

    /** The level that makes [pad] as loud as the drum of the first kit, so that no drum jumps out. */
    private suspend fun evenLevel(part: GroovePart, drum: DrumVoice, pad: KitPad): Float {
        val base = baseOf(part)
        if (pad.sample == null && pad.kit == base && pad.from == drum) return 1f
        val wanted = loud(KitPad(base, drum))
        val has = loud(pad)
        return if (wanted <= 0 || has <= 0) 1f else (wanted / has).coerceIn(.05f, OwnPad.LOUDEST)
    }

    private suspend fun loud(pad: KitPad): Float {
        val sample = pad.sample
        // Only what decides how it sounds, so that a big recording is not held on to for this.
        val what: Any = if (sample != null) listOf(System.identityHashCode(sample.sound), sample.start, sample.end, sample.reversed, sample.normalized, sample.pitchCents, sample.keepsLength) else pad.kit to pad.from
        measured[what]?.let { return it }
        val much = withContext(work) { loudnessOf(pad) }
        if (sample != null || pad.kit.pack?.ready != false) measured[what] = much
        return much
    }
}
