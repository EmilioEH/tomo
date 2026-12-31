package com.emilioeh.tomo.tape

import com.emilioeh.tomo.Levels
import com.emilioeh.tomo.PhoneSound
import com.emilioeh.tomo.audio.ExtraTrack
import com.emilioeh.tomo.audio.mixdown
import com.emilioeh.tomo.audio.sampler.SLOTS
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.sampler.findNote
import com.emilioeh.tomo.audio.tape.EVERYTHING
import com.emilioeh.tomo.audio.tape.FrozenTracks
import com.emilioeh.tomo.audio.tape.HIS_SOUNDS
import com.emilioeh.tomo.audio.tape.SetLoopBars
import com.emilioeh.tomo.audio.tape.SetOnly
import com.emilioeh.tomo.audio.tape.StartJam
import com.emilioeh.tomo.audio.tape.TRACKS
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.LoadedSession
import com.emilioeh.tomo.contracts.PartPlayer
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SampleDoc
import com.emilioeh.tomo.contracts.SessionDoc
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.SessionSummary
import com.emilioeh.tomo.contracts.TrackDoc
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.fxsample.MySound
import com.emilioeh.tomo.fxsample.SoundModel
import com.emilioeh.tomo.groove.GrooveModel
import com.emilioeh.tomo.groove.Moment
import com.emilioeh.tomo.groove.shown
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.PROGRESSION_CHORDS
import java.nio.ShortBuffer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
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

data class OpenJam(val id: String, val name: String)

data class JamsUi(
    val saved: List<SessionSummary> = emptyList(),
    /** The saved jam he is working on. */
    val open: OpenJam? = null,
    /** Saving or opening. */
    val busy: String? = null,
    /** How the last thing went, in plain words. */
    val message: String? = null,
    /** What he was playing when Tomo was closed the last time without saving. */
    val lastJam: LoadedSession? = null,
    /** From 0 to 1 while a mix is being made. */
    val mixing: Float? = null,
    val mixingNote: String? = null,
    val mixed: ExportedWav? = null,
)

/** Keeps jams on the phone: the ones he saves, and by itself the one he is in. Main thread only. */
class JamKeeper(
    private val phone: PhoneSound,
    private val tape: TapeModel,
    private val groove: GrooveModel,
    private val sound: SoundModel,
    private val store: SessionStore,
    private val exporter: WavExporter?,
    private val scope: CoroutineScope,
    private val bpm: () -> Double,
    /** Sets the tempo of a jam that is opened. */
    private val useBpm: (Double) -> Unit,
    /** And its key. */
    private val useKey: (Key) -> Unit,
    private val isMetronomeOn: () -> Boolean = { false },
    private val setMetronome: (Boolean) -> Unit = {},
    /** The mixer's slider that belongs to no part. */
    private val levels: () -> Levels = { Levels() },
    private val useLevels: (Levels) -> Unit = {},
    private val onMoment: (Moment) -> Unit = {},
    /** Another jam takes the place of this one. */
    private val onOpen: () -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
    private val zone: ZoneId = ZoneId.systemDefault(),
    /** Copying sound takes a while, so it happens here. */
    private val work: CoroutineDispatcher = Dispatchers.Default,
) {
    private val _state = MutableStateFlow(JamsUi())
    val state: StateFlow<JamsUi> = _state

    /** One thing at a time, in order. */
    private val turn = Mutex()
    private var keeping: Job? = null
    private var mixing: Job? = null
    private var settling: Job? = null

    /** What the pads of his kits in this jam play, by the names in their pads. */
    private var padPcm: Map<String, PcmSource> = emptyMap()

    init {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { store.sessions.collect { saved -> _state.update { it.copy(saved = saved) } } }
        scope.launch {
            val last = store.load(LAST_JAM).getOrNull()?.takeIf { it.doc.tracks.isNotEmpty() || it.doc.samples.isNotEmpty() || it.doc.groove != null }
            _state.update { it.copy(lastJam = last) }
        }
    }

    // ---- by itself

    /** Something new was recorded or changed. A moment later it is on the phone's storage. */
    fun keepSoon() {
        if (settling?.isActive == true) return // it is only what was just opened
        keeping?.cancel()
        keeping = scope.launch {
            delay(KEEP_AFTER_MS)
            turn.withLock {
                fileUnansweredJam()
                write(LAST_JAM, "Your last jam")
            }
        }
    }

    /** He started something new without answering, so what he had becomes a jam of its own. Nothing is lost. */
    private suspend fun fileUnansweredJam() {
        val last = _state.value.lastJam ?: return
        val doc = last.doc.copy(id = newId(), name = "Song from ${dayAndTime(last.doc.savedAtEpochMs)}")
        if (store.save(doc, last.pcm).isSuccess) _state.update { it.copy(lastJam = null) }
    }

    fun takeLastJam() {
        val last = _state.value.lastJam ?: return
        _state.update { it.copy(lastJam = null) }
        scope.launch { turn.withLock { put(last) } }
    }

    fun dropLastJam() {
        _state.update { it.copy(lastJam = null) }
        scope.launch { turn.withLock { store.delete(LAST_JAM) } }
    }

    // ---- because he asked

    fun suggestedName(): String = _state.value.open?.name ?: "Song from ${dayAndTime(now())}"

    /** Over the jam he has open, or as a new one. */
    fun save(name: String, asNew: Boolean = false) {
        val clean = name.trim().take(60).ifEmpty { suggestedName() }
        val id = _state.value.open?.id?.takeIf { !asNew } ?: newId()
        busy("Saving") {
            val problem = write(id, clean)
            if (problem == null) {
                keeping?.cancel()
                store.delete(LAST_JAM)
                _state.update { it.copy(open = OpenJam(id, clean), lastJam = null) }
                onMoment(Moment.SAVED)
                "Saved as $clean."
            } else {
                problem
            }
        }
    }

    fun open(id: String) = busy("Opening") {
        store.load(id).fold({ jam -> put(jam); _state.update { it.copy(open = OpenJam(jam.doc.id, jam.doc.name)) }; null }, { it.message ?: "Tomo could not open this song." })
    }

    fun delete(id: String) = busy("Deleting") {
        store.delete(id).fold(
            { _state.update { if (it.open?.id == id) it.copy(open = null) else it }; "Deleted." },
            { it.message ?: "Tomo could not delete this song." },
        )
    }

    /** Five empty parts, without those he added. His own sounds, the effects and the progression stay. What was there is kept as his last jam until he records again. */
    fun startNew() = busy("One moment") {
        tape.pause()
        withContext(work) { for (track in 0 until TRACKS) phone.loadTrack(track, null, 0, 120.0, .8f, false, 1f, hasPhone = false, hasFm1 = false) }
        onOpen()
        padPcm = emptyMap()
        groove.load(null)
        groove.useProgression(groove.state.value.progression, feeling = groove.state.value.feeling) // the chords stay to play along with, but nothing follows them yet
        sound.moves.load(emptyList())
        phone.post(SetOnly(EVERYTHING))
        useLevels(Levels())
        keeping?.cancel()
        onMoment(Moment.CLEARED)
        _state.update { it.copy(open = null) }
        null
    }

    private fun busy(what: String, work: suspend () -> String?) {
        _state.update { it.copy(busy = what, message = null) }
        scope.launch {
            val words = turn.withLock { work() }
            _state.update { it.copy(busy = null, message = words) }
        }
    }

    fun quietMessage() = _state.update { it.copy(message = null) }

    // ---- a mix to share

    /** Everything he hears, [repeats] times round or once through the song, as a file other apps can open. */
    fun mix(repeats: Int, wholeSong: Boolean = false) {
        val exporter = exporter ?: return
        if (mixing?.isActive == true) return
        val song = if (wholeSong) groove.songScores() else emptyList()
        val places = if (wholeSong) groove.state.value.song else emptyList()
        /** What the FM-1 plays has to be heard first: once for every letter. Null is the one he sees. */
        val passes = if (wholeSong) places.distinct().filter { groove.activeFm1Parts(phone.now.tape, it).isNotEmpty() } else listOf(null).filter { groove.activeFm1Parts(phone.now.tape).isNotEmpty() }
        val hasFm1Parts = passes.isNotEmpty()
        val hearFm1 = hasFm1Parts && phone.now.fm1Heard
        _state.update {
            it.copy(
                mixing = 0f,
                mixingNote = if (hearFm1) "Recording the FM-1's tracks..." else "Making your mix",
                mixed = null,
                message = null,
            )
        }
        mixing = scope.launch {
            val wasPlaying = phone.now.tape.playing
            val wasClick = isMetronomeOn()
            val result = try {
                sound.allMade()
                val extraTracks: List<ExtraTrack> = if (hearFm1) {
                    tape.pause()
                    if (wasClick) setMetronome(false)
                    val tracks = ArrayList<ExtraTrack>()
                    if (wholeSong) {
                        groove.letterByLetter { show ->
                            for ((i, letter) in passes.withIndex()) {
                                show(letter!!)
                                val heard = hearFm1Once(phone.now.tape.loopBars, i, passes.size) ?: break
                                tracks += ExtraTrack(heard, phone.now.tape.loopBars, bpm(), places = places.indices.filterTo(mutableSetOf()) { places[it] == letter })
                                tape.pause()
                            }
                        }
                    } else {
                        val parts = groove.activeFm1Parts(phone.now.tape)
                        val bars = maxOf(phone.now.tape.loopBars, parts.maxOf { groove.state.value.of(it).bars }).coerceIn(1, 16)
                        hearFm1Once(bars, 0, 1)?.let { tracks += ExtraTrack(it, bars, bpm()) }
                        if (!wasPlaying) tape.pause()
                    }
                    if (wasClick) setMetronome(true)
                    if (tracks.size < passes.size) return@launch _state.update { it.copy(message = "Tomo could not record the FM-1's tracks.") }
                    _state.update { it.copy(mixingNote = "Making your mix") }
                    tracks
                } else {
                    emptyList()
                }
                val startShare = if (extraTracks.isNotEmpty()) FM1_SHARE else 0f
                val span = 1f - startShare
                withContext(work) { phone.freezeTracks() }.use { frozen ->
                    val fx = sound.state.value.savedFx
                    val mix = mixdown(frozen, fx, bpm(), repeats, extraTracks, sound.moves.state.value.moves, song)
                    exporter.export(
                        _state.value.open?.name ?: "Tomo ${dayAndTime(now())}",
                        Watched(mix) { done -> _state.update { it.copy(mixing = startShare + done * span) } },
                    )
                }
            } finally {
                if (hearFm1) {
                    if (!wasPlaying) tape.pause()
                    if (wasClick) setMetronome(true)
                }
                _state.update { it.copy(mixing = null, mixingNote = null) }
            }
            val doneMessage = if (hasFm1Parts && !hearFm1) {
                "In your phone's Music, in the folder Tomo. Your FM-1's sound was not coming in, so the phone's sounds stood in."
            } else {
                "In your phone's Music, in the folder Tomo."
            }
            result.fold(
                { file -> _state.update { it.copy(mixed = file, message = doneMessage) } },
                { error -> _state.update { it.copy(message = error.message ?: "Tomo could not make the mix.") } },
            )
        }
    }

    /** Plays the jam once and listens to the FM-1 meanwhile. Null when nothing came. This is the [turn]th of [turns] times. */
    private suspend fun hearFm1Once(bars: Int, turn: Int, turns: Int): PcmSource? {
        val tempo = bpm()
        if (!phone.startFm1Bounce(bars, tempo)) return null
        var over = false
        try {
            phone.post(StartJam(countIn = false))
            val maxPolls = (((bars * 4 * 60_000.0 / tempo) + 10_000.0) / 50.0).toLong().coerceAtLeast(1L)
            var sawPlaying = false
            var polls = 0L
            while (polls < maxPolls) {
                val progress = phone.fm1BounceProgress()
                if (progress < 0f) break
                _state.update { it.copy(mixing = (turn + progress) / turns * FM1_SHARE) }
                if (progress >= 1f) break
                if (phone.now.tape.playing) sawPlaying = true
                else if (sawPlaying) break
                delay(50L)
                polls++
            }
            return phone.finishFm1Bounce().also { over = true }
        } finally {
            if (!over) phone.stopFm1Bounce()
        }
    }

    /** How long the song is, without the last echo. */
    fun secondsOfSong(): Int = secondsOf(groove.state.value.song.size)

    /** How long a mix of [repeats] times round is, without the last echo. */
    fun secondsOf(repeats: Int): Int = (phone.now.tape.loopBars * 4 * 60.0 / bpm() * repeats).roundToInt()

    fun cancelMix() { mixing?.cancel() }
    fun forgetMix() = _state.update { it.copy(mixed = null, message = null) }

    private class Watched(private val mix: PcmSource, private val onDone: (Float) -> Unit) : PcmSource by mix {
        private var shown = 0
        override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
            val got = mix.read(startFrame, dest, frameCount)
            val percent = ((startFrame + got) * 100L / mix.frames.coerceAtLeast(1)).toInt()
            if (percent != shown) { shown = percent; onDone(percent / 100f) }
            return got
        }
    }

    // ---- between Tomo and the file

    /** Null when it worked, or else why not. */
    private suspend fun write(id: String, name: String): String? = withContext(work) { phone.freezeTracks() }.use { frozen ->
        val (doc, pcm) = describe(frozen, id, name)
        store.save(doc, pcm).exceptionOrNull()?.let { it.message ?: "Tomo could not save this song." }
    }

    private fun describe(frozen: FrozenTracks, id: String, name: String): Pair<SessionDoc, Map<String, PcmSource>> {
        val pcm = LinkedHashMap<String, PcmSource>()
        val more = LinkedHashMap<String, Float>()
        val heard = tape.state.value.heard
        val loops = tape.state.value.now.loops
        val tracks = frozen.tracks.map { track ->
            val key = "track-${track.index + 1}"
            pcm[key] = track.source
            more["${track.index}.times"] = track.times
            more["${track.index}.phone"] = if (loops[track.index].hasPhone) 1f else 0f
            more["${track.index}.fm1"] = if (loops[track.index].hasFm1) 1f else 0f
            more["${track.index}.heard"] = heard[track.index].toFloat()
            TrackDoc(track.index, key, track.bars, track.bpm, track.volume, track.muted)
        }
        // A part that is only notes (in any letter A..D) or assigned to the FM-1 keeps its loudness and mute here.
        val notes = GroovePart.entries.map { it.ordinal }
            .filter { (groove.hasNotesOn(GroovePart.entries[it]) || groove.state.value.parts[it].player == PartPlayer.FM1 || it >= HIS_SOUNDS && (loops[it].volume != Levels.LEVEL || loops[it].muted)) && tracks.none { track -> track.index == it } }
            .map { TrackDoc(it, null, 0, bpm(), loops[it].volume, loops[it].muted) }
        val ui = sound.state.value
        val samples = ui.sounds.mapIndexedNotNull { slot, mine ->
            if (mine == null) return@mapIndexedNotNull null
            // Pieces of one recording share it, so it is written once.
            val key = "sound-${ui.sounds.indexOfFirst { it?.edits?.sound === mine.edits.sound } + 1}"
            pcm[key] = mine.edits.sound
            SampleDoc(slot, mine.name, key, mine.edits.start, mine.edits.end, mine.edits.mode, mine.edits.reversed, mine.edits.normalized, mine.edits.pitchCents, mine.edits.keepsLength && mine.edits.pitchCents != 0)
        }
        // The recordings that the pads of his kits play. A pad without its own cannot be kept.
        val notesOf = groove.describe()?.let { all -> all.copy(parts = all.parts.map { part -> part.copy(own = part.own?.let { own -> own.copy(pads = own.pads.filter { pad -> pad.sample?.pcm?.let(padPcm::containsKey) != false }) }) }) }
        notesOf?.parts.orEmpty().flatMap { it.own?.pads.orEmpty() }.mapNotNull { it.sample?.pcm }.forEach { pcm[it] = padPcm.getValue(it) }
        val tunes = ui.sounds.mapIndexedNotNull { slot, mine -> mine?.edits?.tuneCents?.takeIf { it != 0 }?.let { "sound.$slot.tune" to it.toFloat() } }
        val fx = ui.savedFx + more.mapKeys { "track.${it.key}" } + tunes + groove.state.value.progression.mapIndexed { i, pad -> "chords.$i" to pad.toFloat() } + listOf("chords.follow" to 1f).filter { groove.state.value.follows } +
            mapOf("level.whole" to levels().whole)
        return SessionDoc(id = id, name = name, savedAtEpochMs = now(), bpm = bpm(), loopBars = frozen.loopBars, tracks = (tracks + notes).sortedBy { it.index }, samples = samples, fx = fx, groove = notesOf, moves = sound.moves.describe()) to pcm
    }

    private suspend fun put(jam: LoadedSession) {
        val doc = jam.doc
        keeping?.cancel()
        tape.pause()
        onOpen()
        padPcm = doc.groove?.parts.orEmpty().flatMap { it.own?.pads.orEmpty() }.mapNotNull { it.sample?.pcm }.distinct().mapNotNull { key -> jam.pcm[key]?.let { key to it } }.toMap()
        sound.moves.load(doc.moves)
        val sounds = withContext(work) {
            for (index in 0 until TRACKS) {
                val track = doc.tracks.firstOrNull { it.index == index }
                val source = track?.pcm?.let(jam.pcm::get)
                // Before his sounds had a track, a jam kept their loudness like this.
                val volume = track?.volume ?: doc.fx["level.sounds"]?.takeIf { index == HIS_SOUNDS } ?: Levels.LEVEL
                val muted = track?.muted ?: (index == HIS_SOUNDS && (doc.fx["level.soundsMuted"] ?: 0f) > 0)
                fun more(what: String, otherwise: Float) = doc.fx["track.$index.$what"] ?: otherwise
                phone.loadTrack(
                    index, source, track?.bars ?: 0, track?.recordedBpm ?: doc.bpm, volume, muted, more("times", 1f),
                    hasPhone = more("phone", 1f) > 0, hasFm1 = more("fm1", 0f) > 0,
                )
            }
            val opened = HashMap<String, Sound?>()
            List(SLOTS) { slot ->
                val saved = doc.samples.firstOrNull { it.slot == slot } ?: return@List null
                val pcm = opened.getOrPut(saved.pcm) { jam.pcm[saved.pcm]?.let(Sound::of) } ?: return@List null
                val end = saved.endFrame.coerceIn(1, pcm.frames)
                val tune = doc.fx["sound.$slot.tune"]?.toInt() ?: 0
                val edits = SampleEdits(pcm, saved.startFrame.coerceIn(0, end - 1), end, saved.mode, saved.reversed, saved.normalized, tune, saved.pitchCents.coerceIn(-SoundModel.MOST_PITCH, SoundModel.MOST_PITCH), saved.keepsLength)
                MySound.saved(saved.name, edits, pcm.findNote(edits.start, edits.end))
            }
        }
        useBpm(doc.bpm)
        phone.post(SetLoopBars(doc.loopBars))
        doc.groove?.let { useKey(it.key.shown) }
        groove.load(doc.groove)
        groove.useProgression((0 until PROGRESSION_CHORDS).mapNotNull { doc.fx["chords.$it"]?.toInt() }, (doc.fx["chords.follow"] ?: 0f) > 0, doc.groove?.chords.orEmpty())
        keeping?.cancel() // nothing of this is new
        tape.setHeard(List(TRACKS) { (doc.fx["track.$it.heard"] ?: 0f).toInt() })
        sound.load(doc.fx, sounds)
        phone.post(SetOnly(EVERYTHING))
        useLevels(Levels(doc.fx["level.whole"] ?: Levels.LEVEL))
        settling = scope.launch { delay(SETTLES_MS) }
    }

    private var lastId = 0L

    /** Never the same twice, not even for two jams within one moment: the second would take the place of the first. */
    private fun newId(): String {
        lastId = maxOf(now(), lastId + 1)
        return "jam-$lastId"
    }

    private fun dayAndTime(ms: Long) = DateTimeFormatter.ofPattern("MMM d, h.mm a", Locale.US).withZone(zone).format(Instant.ofEpochMilli(ms))

    companion object {
        const val LAST_JAM = "last-jam"
        /** How much of the bar that fills is for hearing the FM-1. */
        private const val FM1_SHARE = 0.7f

        /** Longer than this is not one mix any more. */
        const val LONGEST_MIX_SECONDS = 15 * 60
        private const val KEEP_AFTER_MS = 1_500L
        private const val SETTLES_MS = 1_000L
    }
}
