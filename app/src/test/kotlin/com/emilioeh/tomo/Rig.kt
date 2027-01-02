package com.emilioeh.tomo

import com.emilioeh.tomo.data.audio.Instruments
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.FileWords
import com.emilioeh.tomo.contracts.SoundFile
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.fakes.FakeFm1Link
import com.emilioeh.tomo.fakes.InMemoryOwnSoundStore
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.fakes.InMemorySettingsStore
import com.emilioeh.tomo.play.CHORD_PADS
import com.emilioeh.tomo.profiles.Profiles
import com.emilioeh.tomo.tape.PerformanceFiles
import java.io.File
import java.io.IOException
import java.nio.ShortBuffer
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope

/** Phones without a place for music files. */
object NoExporter : WavExporter {
    override suspend fun export(words: FileWords, mix: PcmSource, file: SoundFile): Result<ExportedWav> = Result.failure(IOException("No room."))
}

/** All of Tomo but the screen: the real sound and models, a pretend FM-1 and a pretend phone around them. */
class Rig(
    scope: CoroutineScope,
    work: CoroutineDispatcher,
    val sessions: SessionStore = InMemorySessionStore(),
    val settings: InMemorySettingsStore = InMemorySettingsStore(),
    exporter: WavExporter = NoExporter,
    firmware: FirmwareId? = null,
    instruments: Instruments = Instruments { true },
    val audio: FakeAudioHost = FakeAudioHost(running = true),
    /** What he makes of his songs, gone when the tests are over. */
    val recordings: PerformanceFiles = tempRecordings(),
    val tips: TipsSeen = TipsInMemory(),
) {
    val link = FakeFm1Link().apply { start() }
    val phone = FakePhoneSound()
    var restarts = 0
    val own = InMemoryOwnSoundStore()
    val model = TomoModel(link, phone, settings, audio, { restarts++ }, scope, sessions, exporter, nanos = { phone.nanos }, work = work, instruments = instruments, performanceFiles = recordings, ownSounds = own, tips = tips, io = work)
    val tape get() = phone.now.tape

    init {
        if (firmware != null) link.plugIn(Profiles.of(firmware))
        phone.performed.clear()
    }

    /** All of the mix or the recording that he has just made: left and right in turns. Null when there is none. */
    fun justMade(): ShortArray? = model.performances.state.value.fresh?.let { id ->
        recordings.open(id).use { made ->
            val all = ShortBuffer.allocate(made.frames * 2)
            var at = 0
            while (at < made.frames) at += made.read(at, all, 5_000).also { check(it > 0) }
            all.array()
        }
    }

    /** Plays on, and Tomo looks at it as often as it does on the phone. */
    fun run(seconds: Double) {
        var left = seconds
        while (left > 0) {
            phone.run(minOf(left, .05))
            model.look()
            left -= .05
        }
    }

    val barSeconds get() = 4 * 60.0 / phone.clock.bpm

    /** Records something on a loop that is one bar long and leaves it playing. */
    fun recordLoop(track: Int, play: () -> Unit = { chord() }) {
        model.tape.tap(track)
        var waited = 0.0
        while (tape.loops[track].state != LoopState.RECORDING && waited < 9 * barSeconds) { run(.05); waited += .05 }
        play()
        run(.3)
        model.tape.tap(track) // ends at the next bar
        while (tape.loops[track].state == LoopState.RECORDING && waited < 12 * barSeconds) { run(.05); waited += .05 }
        run(.5) // what was played last is still on its way in
    }

    fun chord() {
        phone.perform(PlayGesture.PlayChord(CHORD_PADS[1]))
        model.tape.played(PlayGesture.PlayChord(CHORD_PADS[1]))
        run(.2)
        phone.perform(PlayGesture.PlayChord(null))
    }

    /** One of his sounds, from the mic. */
    fun recordSound(seconds: Double = 1.0) {
        model.sound.record(com.emilioeh.tomo.fxsample.SoundFrom.MIC)
        audio.hear(seconds)
        model.look()
        model.sound.keep()
    }
}

fun tempRecordings() = PerformanceFiles(File(TEMP, "songs-${NEXT.incrementAndGet()}"))
private val NEXT = AtomicInteger()
private val TEMP: File by lazy { Files.createTempDirectory("rig").toFile().also { folder -> Runtime.getRuntime().addShutdownHook(Thread { folder.deleteRecursively() }) } }
