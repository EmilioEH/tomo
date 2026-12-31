package com.emilioeh.tomo.groove

import com.emilioeh.tomo.audio.ShapeKnob
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.OwnKind
import com.emilioeh.tomo.contracts.OwnSound
import com.emilioeh.tomo.contracts.OwnSoundStore
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.fxsample.SoundModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class OwnUi(
    /** What he keeps for any song, the newest first. */
    val kept: List<OwnSound> = emptyList(),
    /** The tracks where he can go back to the sound from before he picked another one. */
    val back: Set<GroovePart> = emptySet(),
) {
    fun like(kind: GroovePart): List<OwnSound> = kept.filter { it.like == kind }
}

/** Without a place for them. */
object NothingKept : OwnSoundStore {
    override val all: Flow<List<OwnSound>> = flowOf(emptyList())
    override suspend fun save(sound: OwnSound, pcm: Map<String, PcmSource>): Result<Unit> = Result.failure(UnsupportedOperationException())
    override suspend fun pcm(id: String): Map<String, PcmSource> = emptyMap()
    override suspend fun delete(id: String): Result<Unit> = Result.success(Unit)
}

/** The sounds he makes himself: picking one for a track, keeping one by its name, and the way back. Main thread only. */
class OwnSounds(
    private val groove: GrooveModel,
    private val sound: SoundModel,
    private val store: OwnSoundStore,
    private val scope: CoroutineScope,
    private val tell: (String) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
    private val work: CoroutineDispatcher = Dispatchers.Default,
) {
    private val _state = MutableStateFlow(OwnUi())
    val state: StateFlow<OwnUi> = _state

    init {
        scope.launch { store.all.collect { all -> _state.update { it.copy(kept = all) } } }
    }

    /** What a track sounded like: its sound and its distortion, which come and go together. */
    private class Before(val sound: PartSound, val own: OwnSound?, val dirt: Float, val kind: Float)

    private val before = HashMap<GroovePart, Before>()

    /** What he made of a built-in sound and did not keep, until another song is opened. Trying the one beside it does not lose it. */
    private val tried = HashMap<Pair<GroovePart, PartSound>, OwnSound>()

    private fun dirtOf(part: GroovePart) = sound.state.value.let { it.trackFx(part.ordinal, FxKnob.DIRT) to it.trackFx(part.ordinal, FxKnob.DIRT_KIND) }

    private fun setDirt(part: GroovePart, dirt: Float, kind: Float) {
        if (dirtOf(part) == dirt to kind) return
        sound.setTrackFx(part.ordinal, FxKnob.DIRT_KIND, kind)
        sound.setTrackFx(part.ordinal, FxKnob.DIRT, dirt)
    }

    private fun remember(part: GroovePart) {
        val old = groove.state.value.of(part)
        val (dirt, kind) = dirtOf(part)
        before[part] = Before(old.sound, old.own, dirt, kind)
        old.own?.takeIf { it.id.isEmpty() }?.let { tried[part to old.sound] = it }
        _state.update { it.copy(back = it.back + part) }
    }

    /** One of Tomo's sounds, or what he made of it a moment ago. */
    fun pick(sound: PartSound, part: GroovePart) {
        reading[part.ordinal]?.cancel()
        val old = groove.state.value.of(part)
        if (old.sound == sound && old.own?.id.isNullOrEmpty()) return groove.setSound(sound, part, old.own)
        remember(part)
        // The distortion that came with a kept one goes with it.
        val brought = keptOne(old.own)?.fx.orEmpty()
        if (brought.isNotEmpty() && dirtOf(part) == dirtIn(brought)) setDirt(part, 0f, 0f)
        groove.setSound(sound, part, tried[part to sound])
    }

    /** A kept kit whose recordings are being read, for each track. */
    private val reading = arrayOfNulls<Job>(GroovePart.entries.size)

    /** One that he keeps, with its distortion. The recordings of a kit are read first, and the old sound plays until then. */
    fun pick(kept: OwnSound, part: GroovePart) {
        reading[part.ordinal]?.cancel()
        if (kept.pads.none { it.sample != null }) return use(kept, part)
        reading[part.ordinal] = scope.launch {
            val pcm = store.pcm(kept.id)
            val here = withContext(work) { groove.padSounds.take(kept, pcm) }
            if (here.pads.size < kept.pads.size) tell("One of your sounds in ${kept.name} could not be read, so another drum plays there.")
            use(here, part)
        }
    }

    private fun use(kept: OwnSound, part: GroovePart) {
        val old = groove.state.value.of(part)
        if (old.own?.id == kept.id && !changed(part)) return groove.setSound(old.sound, part, old.own)
        remember(part)
        val (dirt, kind) = dirtIn(kept.fx)
        setDirt(part, dirt, kind)
        groove.setSound(PartSound.named(kept.like, kept.sound), part, kept.copy(fx = emptyMap()))
    }

    /** One step, for the sound and its distortion. */
    fun takeBack(part: GroovePart) {
        val was = before.remove(part) ?: return
        _state.update { it.copy(back = it.back - part) }
        setDirt(part, was.dirt, was.kind)
        groove.setSound(was.sound, part, was.own)
    }

    /** As Tomo made it, or for one that he keeps, as he kept it. */
    fun reset(part: GroovePart) {
        val own = groove.state.value.of(part).own ?: return
        val kept = keptOne(own)
        if (kept != null && changed(part)) return pick(kept, part)
        remember(part)
        tried.remove(part to groove.state.value.of(part).sound)
        groove.useOwn(part, own.copy(id = "", name = "", shape = emptyMap()).takeIf { it.pads.isNotEmpty() })
    }

    /** All drums are those of the first kit again. How he shaped them stays. */
    fun plainDrums(part: GroovePart) {
        val own = groove.state.value.of(part).own?.takeIf { it.pads.isNotEmpty() } ?: return
        remember(part)
        groove.useOwn(part, own.copy(id = "", name = "", kind = OwnKind.INSTRUMENT, pads = emptyList()).takeIf { it.shape.isNotEmpty() })
    }

    private fun dirtIn(fx: Map<String, Float>) = (fx[FxKnob.DIRT.id] ?: 0f) to (fx[FxKnob.DIRT_KIND.id] ?: 0f)

    private fun fxOf(part: GroovePart): Map<String, Float> = dirtOf(part).let { (dirt, kind) -> if (dirt == 0f) emptyMap() else mapOf(FxKnob.DIRT.id to dirt, FxKnob.DIRT_KIND.id to kind) }

    /** The one on the phone that [own] is a copy of. Null when it was never kept, or is gone. */
    fun keptOne(own: OwnSound?): OwnSound? = own?.id?.ifEmpty { null }?.let { id -> _state.value.kept.firstOrNull { it.id == id } }

    /** It is not any more what he kept under this name. */
    fun changed(part: GroovePart): Boolean {
        val own = groove.state.value.of(part).own ?: return false
        val kept = keptOne(own) ?: return false
        return ShapeKnob.moved(own.shape) != ShapeKnob.moved(kept.shape) || own.pads.withoutNames() != kept.pads.withoutNames() || fxOf(part) != kept.fx
    }

    /** There is something of his in it that is not on the phone yet. */
    fun worthKeeping(part: GroovePart): Boolean {
        val now = groove.state.value.of(part)
        return if (keptOne(now.own) != null) changed(part) else now.own != null || dirtOf(part).first > 0
    }

    private var lastId = 0L

    /** Keeps what the track sounds like now for any song. [over] takes the place of the one that it came from. */
    fun keep(part: GroovePart, name: String, over: Boolean = false) {
        val now = groove.state.value.of(part)
        val own = now.own ?: OwnSound(like = now.kind, sound = now.sound.name)
        val old = keptOne(own).takeIf { over }
        lastId = maxOf(this.now(), lastId + 1)
        val new = own.copy(id = old?.id ?: OwnSound.idAt(lastId), name = name.asName().ifEmpty { usualName(part) }, fx = fxOf(part), shape = ShapeKnob.moved(own.shape))
        scope.launch {
            store.save(new, groove.padSounds.of(new)).onSuccess {
                // He may have gone on to another sound by now.
                if (groove.state.value.of(part).let { it.sound == now.sound && it.own?.id.orEmpty() == now.own?.id.orEmpty() }) groove.useOwn(part, groove.state.value.of(part).own.let { (it ?: own).copy(id = new.id, name = new.name) })
                tried.remove(part to now.sound)
                tell(if (old != null) "${new.name} is changed. Songs that use it already stay as they are." else "${new.name} is kept. You find it first in the ${if (new.pads.isEmpty()) "sounds" else "kits"}, in any song.")
            }.onFailure { tell(it.message ?: "Tomo could not keep the sound.") }
        }
    }

    /** "My round bass", and "My round bass 2" when there is one. */
    fun usualName(part: GroovePart): String {
        val now = groove.state.value.of(part)
        val name = if (now.isHisKit) "My kit" else "My ${now.sound.title.replaceFirstChar { it.lowercase() }}".asName()
        val taken = _state.value.kept.map { it.name }
        return if (name in taken) nameOfCopy(name, taken) else name
    }

    fun rename(id: String, name: String) {
        val old = _state.value.kept.firstOrNull { it.id == id } ?: return
        val new = old.copy(name = name.asName().ifEmpty { return })
        if (new == old) return
        scope.launch {
            store.save(new).onSuccess {
                for (part in GroovePart.entries) groove.state.value.of(part).own?.takeIf { it.id == id }?.let { groove.useOwn(part, it.copy(name = new.name)) }
            }.onFailure { tell(it.message ?: "Tomo could not name it.") }
        }
    }

    /** Songs that use it keep their copy. */
    fun delete(id: String) {
        val gone = _state.value.kept.firstOrNull { it.id == id } ?: return
        scope.launch { store.delete(id).onSuccess { tell("${gone.name} is gone from your sounds. Songs that use it still have it.") }.onFailure { tell("Tomo could not remove it.") } }
    }

    /** Another song is open, or this track is another one now. */
    fun forget(part: GroovePart? = null) {
        if (part == null) reading.forEach { it?.cancel() } else reading[part.ordinal]?.cancel()
        if (part == null) { before.clear(); tried.clear() } else { before.remove(part); tried.keys.removeAll { it.first == part } }
        _state.update { it.copy(back = if (part == null) emptySet() else it.back - part) }
    }
}
