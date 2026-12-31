package com.emilioeh.tomo.groove

import com.emilioeh.tomo.audio.groove.HisKit
import com.emilioeh.tomo.audio.groove.KitPad
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.groove.loudnessOf
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.sampler.withLength
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.OwnKind
import com.emilioeh.tomo.contracts.OwnPad
import com.emilioeh.tomo.contracts.OwnSound
import com.emilioeh.tomo.contracts.OwnSoundStore
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.fxsample.MySound
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A kit of his as it is written down, and as it plays. */
class OwnKit(val own: OwnSound, val kit: HisKit) {
    val name: String get() = own.name
}

/** The drum tracks, for whoever changes what they play. */
interface KitPlace {
    /** Null when the track plays one of Tomo's kits. */
    fun kitOn(part: GroovePart): OwnKit?

    /** The kit it began from, or the one it plays. */
    fun baseOf(part: GroovePart): PartSound

    /** What it plays from the next hit on, and what the song keeps. */
    fun put(part: GroovePart, kit: OwnKit)
    fun hear(part: GroovePart, drum: DrumVoice)
}

data class KitUi(
    /** The track whose kit he is changing. Null while he is not. */
    val part: GroovePart? = null,
    /** Whose drums he can pick from now. */
    val drum: DrumVoice = DrumVoice.KICK,
    /** Its recordings are on their way. The old drum plays until they are there. */
    val opening: DrumOf? = null,
    /** How loud he made each drum, where 1 is as loud as the one in the first kit. */
    val loudness: Map<DrumVoice, Float> = emptyMap(),
    /** The ones he keeps, the newest first. */
    val kept: List<OwnSound> = emptyList(),
)

/**
 * His own drum kits. He begins with the one that he hears and changes it drum by drum, while the song plays on. From the first change on
 * it is kept by itself for every song. A song has its own copy, so what he does to a kept one later changes nothing in it. Main thread only.
 */
class KitModel(
    private val place: KitPlace,
    private val store: OwnSoundStore,
    private val scope: CoroutineScope,
    private val work: CoroutineDispatcher,
    /** Gets the recordings of a kit into memory first. */
    private val fetch: (PartSound, () -> Unit) -> Unit,
    private val hisSounds: () -> List<MySound?>,
    private val now: () -> Long,
    private val say: (String) -> Unit,
) {
    private val _state = MutableStateFlow(KitUi())
    val state: StateFlow<KitUi> = _state

    init {
        scope.launch { store.all.collect { all -> _state.update { ui -> ui.copy(kept = all.filter { it.kind == OwnKind.KIT }) } } }
    }

    private val part get() = _state.value.part

    // ---- picking one

    /** He goes on with the kit he hears, his or not. Until he changes something it stays what it is. */
    fun open(part: GroovePart) {
        _state.update { it.copy(part = part, drum = DrumVoice.KICK, opening = null, loudness = emptyMap()) }
        val his = place.kitOn(part) ?: return
        scope.launch {
            val loudness = DrumVoice.entries.associateWith { drum -> his.kit.pads[drum.ordinal].let { it.level / evenLevel(part, drum, it) } }
            if (this@KitModel.part == part && place.kitOn(part) === his) _state.update { it.copy(loudness = loudness) }
        }
    }

    fun close() {
        trying?.cancel()
        _state.update { it.copy(part = null, opening = null) }
    }

    /** A kept one goes on the track, as a copy of the song's own. */
    fun use(part: GroovePart, own: OwnSound) {
        trying?.cancel()
        trying = scope.launch {
            val pcm = store.pcm(own.id)
            val kit = withContext(work) { made(own, pcm) }
            if (kit.own.pads.any { pad -> pad.sample != null && kit.kit.pads[pad.drum.ordinal].sample == null }) say("One of your sounds in ${own.name} could not be read, so a drum of ${place.baseOf(part).title} plays there.")
            whenReady(kit.kit.sounds) {
                place.put(part, kit)
                place.hear(part, DrumVoice.KICK)
            }
        }
    }

    /** As it is written down, with everything it needs to play. Not on the main thread. */
    fun made(own: OwnSound, pcm: Map<String, PcmSource>): OwnKit {
        val sounds = pcm.mapValues { Sound.of(it.value) }
        val kit = own.toKit { sounds[it] }
        return OwnKit(own, HisKit(kit.pads.map { pad -> pad.sample?.let { KitPad(it.withLength(), pad.level) } ?: pad }))
    }

    private fun whenReady(sounds: List<PartSound>, then: () -> Unit) {
        val next = sounds.firstOrNull() ?: return then()
        fetch(next) { whenReady(sounds.drop(1), then) }
    }

    // ---- changing it

    fun choose(drum: DrumVoice) {
        _state.update { it.copy(drum = drum) }
        part?.let { place.hear(it, drum) }
    }

    private var trying: Job? = null

    /** One of Tomo's drums takes the place of the one he picked, and he hears it at once. */
    fun pick(new: DrumOf) {
        val part = part ?: return
        val drum = _state.value.drum
        _state.update { it.copy(opening = new.takeIf { new.kit.pack?.ready == false }) }
        trying?.cancel()
        fetch(new.kit) {
            if (_state.value.run { this.part != part || opening != null && opening != new }) return@fetch // he is one further already
            _state.update { it.copy(opening = null) }
            put(part, drum, new.pad) { level -> OwnPad(drum, new.kit.name, new.from, level = level) }
        }
    }

    /** A sound of his does. The kit gets it as it is now, so nothing he does on its pad later changes the kit. */
    fun pick(slot: Int) {
        val part = part ?: return
        val drum = _state.value.drum
        val sound = hisSounds().getOrNull(slot) ?: return
        _state.update { it.copy(opening = null) }
        val taken = place.kitOn(part)?.own?.pads?.mapNotNull { it.sample?.pcm }.orEmpty()
        val same = place.kitOn(part)?.let { his -> his.own.pads.firstOrNull { pad -> pad.sample != null && his.kit.pads[pad.drum.ordinal].sample?.sound === sound.edits.sound }?.sample?.pcm }
        val key = same ?: (1..taken.size + 1).map { "own-$it" }.first { it !in taken }
        put(part, drum, KitPad(sound.edits)) { level -> OwnPad(drum, sample = sound.edits.asPad(sound.name, key), level = level) }
    }

    private fun put(part: GroovePart, drum: DrumVoice, pad: KitPad, write: (Float) -> OwnPad) {
        val loudness = _state.value.loudness[drum] ?: 1f
        trying?.cancel()
        trying = scope.launch {
            val level = (evenLevel(part, drum, pad) * loudness).coerceIn(0f, OwnPad.LOUDEST)
            change(part, drum, write(level), pad.at(level))
            place.hear(part, drum)
        }
    }

    /** From 0 to 2: 1 is as loud as the drum that was there at first. */
    fun setLoudness(drum: DrumVoice, much: Float) {
        val part = part ?: return
        val pad = (place.kitOn(part)?.kit ?: HisKit(DrumVoice.entries.map { KitPad(place.baseOf(part), it) })).pads[drum.ordinal]
        val loudness = much.coerceIn(0f, 2f)
        _state.update { it.copy(loudness = it.loudness + (drum to loudness)) }
        trying?.cancel()
        trying = scope.launch {
            val level = (evenLevel(part, drum, pad) * loudness).coerceIn(0f, OwnPad.LOUDEST)
            val old = place.kitOn(part)?.own?.pads?.firstOrNull { it.drum == drum }
            change(part, drum, old?.copy(level = level) ?: OwnPad(drum, pad.kit.name, pad.from, level = level), pad.at(level))
        }
    }

    private fun change(part: GroovePart, drum: DrumVoice, pad: OwnPad, plays: KitPad) {
        val base = place.baseOf(part)
        val before = place.kitOn(part)
        val pads = before?.kit?.pads ?: DrumVoice.entries.map { KitPad(base, it) }
        val own = (before?.own ?: kitFrom(base)).with(pad)
        if (before == null && own.pads.isEmpty()) return // it is still all of Tomo's kit
        put(part, OwnKit(own.toKeep(before?.own), HisKit(pads.mapIndexed { i, old -> if (i == drum.ordinal) plays else old })))
    }

    private fun put(part: GroovePart, kit: OwnKit) {
        place.put(part, kit)
        keepSoon(part)
    }

    /**
     * Under which name it is kept. The song's copy may have gone another way than the one he keeps, or he has deleted that: then this is a
     * new one, so that nothing he has goes without a word.
     */
    private fun OwnSound.toKeep(before: OwnSound?): OwnSound {
        val kept = _state.value.kept
        val same = before?.id?.takeIf { it.isNotEmpty() }?.let { id -> id == keeping || kept.any { it.id == id && it.withoutKeys() == before.withoutKeys() } } == true
        if (same) return this
        val names = kept.map { it.name }
        val name = if (before == null || before.name.isEmpty()) (1..99).map { "Kit $it" }.first { it !in names } else if (before.name in names) nameOfCopy(before.name, names) else before.name
        return copy(id = newId(), name = name)
    }

    /** The recordings have other names in a song. */
    private fun OwnSound.withoutKeys() = copy(pads = pads.map { pad -> pad.copy(sample = pad.sample?.copy(pcm = "")) })

    private var lastId = 0L
    private fun newId(): String {
        lastId = maxOf(now(), lastId + 1)
        return OwnSound.idAt(lastId)
    }

    // ---- keeping it

    private var saving: Job? = null

    /** The one that is about to be written, so that the next change goes to the same one. */
    private var keeping: String? = null

    private fun keepSoon(part: GroovePart) {
        val his = place.kitOn(part) ?: return
        if (keeping != null && keeping != his.own.id) saveNow()
        keeping = his.own.id
        waiting = his
        saving?.cancel()
        saving = scope.launch {
            delay(KEEPS_MS)
            saveNow()
        }
    }

    private var waiting: OwnKit? = null

    private fun saveNow() {
        val his = waiting ?: return
        waiting = null
        scope.launch {
            store.save(his.own, his.recordings()).onFailure { say(it.message ?: "Could not keep the kit.") }
            if (keeping == his.own.id && waiting == null) keeping = null
        }
    }

    fun rename(name: String) {
        val part = part ?: return
        val his = place.kitOn(part) ?: return
        val clean = name.asName().ifEmpty { return }
        put(part, OwnKit(his.own.toKeep(his.own).copy(name = clean), his.kit))
    }

    /** One more like it. The track goes on with the copy. */
    fun copy() {
        val part = part ?: return
        val his = place.kitOn(part) ?: return
        put(part, OwnKit(his.own.copy(id = newId(), name = nameOfCopy(his.name, _state.value.kept.map { it.name } + his.name)), his.kit))
        say("${place.kitOn(part)!!.name} is a copy of ${his.name}. Each goes its own way.")
    }

    /** It leaves the row of kits. Songs that have it keep it, this one too. */
    fun delete(own: OwnSound) {
        if (keeping == own.id) { saving?.cancel(); waiting = null; keeping = null }
        scope.launch { store.delete(own.id).fold({ say("${own.name} is gone from your kits. Songs that have it still play it.") }, { say("That could not be deleted.") }) }
    }

    // ---- how loud

    private val measured = HashMap<Pair<PartSound, DrumVoice>, Float>()

    /** The level that makes [pad] as loud as the drum of the first kit, so that no drum jumps out. */
    private suspend fun evenLevel(part: GroovePart, drum: DrumVoice, pad: KitPad): Float {
        val base = place.baseOf(part)
        if (pad.sample == null && pad.kit == base && pad.from == drum) return 1f
        val wanted = loud(KitPad(base, drum))
        val has = loud(pad)
        return if (wanted <= 0 || has <= 0) 1f else (wanted / has).coerceIn(.05f, OwnPad.LOUDEST)
    }

    private suspend fun loud(pad: KitPad): Float {
        val drum = pad.kit to pad.from
        if (pad.sample == null) measured[drum]?.let { return it }
        val much = withContext(work) { loudnessOf(pad) }
        if (pad.sample == null && pad.kit.pack?.ready != false) measured[drum] = much
        return much
    }

    private companion object {
        const val KEEPS_MS = 600L
    }
}

/** The recordings of his own that it needs, by the names it calls them. */
fun OwnKit.recordings(): Map<String, PcmSource> = own.pads.mapNotNull { pad ->
    val sound = kit.pads[pad.drum.ordinal].sample?.sound
    pad.sample?.pcm?.let { key -> sound?.let { key to it } }
}.toMap()
