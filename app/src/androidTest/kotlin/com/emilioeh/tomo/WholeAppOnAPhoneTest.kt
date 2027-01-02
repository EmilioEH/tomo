package com.emilioeh.tomo

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.emilioeh.tomo.audio.SetMetronome
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.sampler.SampleOn
import com.emilioeh.tomo.audio.tape.EVERYTHING
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.contracts.SongAbout
import com.emilioeh.tomo.contracts.SoundFile
import com.emilioeh.tomo.data.audio.FileSound
import com.emilioeh.tomo.groove.word
import com.emilioeh.tomo.play.CHORD_PADS
import com.emilioeh.tomo.ui.Page
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * All of Tomo on a real or a pretend phone, with Android's own sound, files and storage. `.github/workflows/phone.yml`
 * starts the steps one by one and ends Tomo in between, because some of them are about what is still there afterwards.
 */
@RunWith(AndroidJUnit4::class)
class WholeAppOnAPhoneTest {
    private val here = InstrumentationRegistry.getInstrumentation()
    private val context = here.targetContext
    private val graph get() = (context.applicationContext as TomoApp).graph
    private val model get() = graph.model
    private val tape get() = model.phone.now.tape

    @Before
    fun open() {
        here.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.RECORD_AUDIO)
        // Never closed here: closing waits for a still screen, and while a beat runs Tomo has none.
        ActivityScenario.launch(MainActivity::class.java)
        until("the sound runs") { on { graph.life.checking.value }.not() && model.phone.now.clock.bpm > 0 }
        SystemClock.sleep(1_500) // the opening
    }

    // ---- 1

    @Test
    fun reads_every_kind_of_sound_file() {
        val lines = StringBuilder()
        for (rate in listOf(44, 48)) for (kind in listOf("wav", "mp3", "m4a", "ogg")) {
            val file = File(context.cacheDir, "tone-$rate.$kind")
            if (kind == "wav") file.writeBytes(wav(rate * 1_000 + if (rate == 44) 100 else 0))
            else here.context.assets.open(file.name).use { from -> file.outputStream().use(from::copyTo) }
            val sound = runBlocking { graph.files.open(Uri.fromFile(file)) }
            assertTrue("${file.name}: $sound", sound is FileSound.Ready)
            val frames = (sound as FileSound.Ready).sound.frames
            lines.appendLine("${file.name}: ${frames / 48.0} ms, loudest ${sound.sound.peak}")
            assertTrue("${file.name} is $frames frames", abs(frames - 72_000) < 4_800)
            assertTrue("${file.name} is quiet", sound.sound.peak > .05f)
        }
        val nothing = File(context.cacheDir, "nothing.mp3").apply { writeText("This is no sound at all.") }
        assertTrue(runBlocking { graph.files.open(Uri.fromFile(nothing)) } is FileSound.Problem)
        note("files.txt", lines.toString())
    }

    // ---- 2

    /** The recordings that come with Tomo, through this phone's own decoder and to the ear. */
    @Test
    fun every_instrument_opens_and_sounds() {
        val lines = StringBuilder()
        on { model.jams.startNew() }
        for (sound in PartSound.entries.filter { it.pack != null }) {
            sound.pack!!.forget()
            val from = SystemClock.elapsedRealtime()
            on { model.setPartSound(sound) }
            until("$sound is there", 60) { sound.pack!!.ready }
            lines.appendLine("$sound: there after ${SystemClock.elapsedRealtime() - from} ms")
            note("instruments.txt", lines.toString())
            assertNull("$sound", on { model.ui.value.message })
        }
        page(Page.PLAY)
        for (part in GroovePart.entries.take(5)) {
            on { model.openTrack(part) }
            SystemClock.sleep(900)
            shot("sounds-${part.word.lowercase()}")
        }
        // Tried out by a finger, among a track's own options.
        on { model.setPartSound(PartSound.SOFT_ORGAN); model.openTrack(GroovePart.RHYTHM) }
        SystemClock.sleep(900)
        press("Instrument: …")
        SystemClock.sleep(700)
        reach("Upright piano")
        press("Upright piano")
        until("the piano is picked", 60) { on { model.groove.state.value.of(GroovePart.RHYTHM).sound } == PartSound.UPRIGHT_PIANO && PartSound.UPRIGHT_PIANO.pack!!.ready }
    }

    @Test
    fun plays_everything_at_once_saves_it_and_makes_a_mix() {
        page(Page.PLAY)
        shot("play")
        assertTrue("the page is there, not only Tomo", brightShare() > .15)
        shell("dumpsys gfxinfo ${context.packageName} reset")
        SystemClock.sleep(6_000)
        note("frames-play.txt", frames())
        for (part in GroovePart.entries.slice(1..4)) {
            press(part.word)
            SystemClock.sleep(600)
            shot("play-${part.name.lowercase()}")
        }
        press("Drums")
        press("Open the mixer")
        SystemClock.sleep(600)
        shot("mixer")
        press("Effects")
        SystemClock.sleep(600)
        shot("mixer-effects")
        press("Close the mixer")
        // Holding a track opens all about it, and the pads over that still play.
        hold("Bass")
        SystemClock.sleep(900)
        shot("track-options")
        on { model.closeOver() }
        page(Page.FM1)
        SystemClock.sleep(1_500)
        shot("fm1")
        arrange()
        for (track in 0..3) {
            on { model.tape.tap(track) }
            until("loop ${track + 1} records", 30) { tape.loops[track].state == LoopState.RECORDING }
            if (track == 0) shot("recording")
            on {
                if (track % 2 == 0) model.play.chordDown(1, CHORD_PADS[track]) else model.play.drumDown(1, DrumVoice.KICK)
                model.tape.tap(track)
            }
            until("loop ${track + 1} plays", 30) { tape.loops[track].state == LoopState.PLAYING }
            on { model.play.letGo() }
        }
        assertEquals("Chords", on { model.tape.state.value.nameOf(0) })
        shot("loops")

        val file = File(context.cacheDir, "tone.wav").apply { writeBytes(wav(48_000)) }
        repeat(6) { slot ->
            on { graph.openFile(Uri.fromFile(file)) }
            until("sound ${slot + 1}") { on { model.sound.state.value.sounds[slot] } != null }
            on { model.sound.setMode(SampleMode.LOOP) }
        }
        page(Page.SAMPLE)
        shot("sound")
        on {
            (FxKnob.entries - FxKnob.PAN).forEach { model.sound.setFx(it, if (it == FxKnob.FILTER) .6f else .5f) }
            repeat(6) { model.phone.post(SampleOn(it, 48 + it * 5)) }
        }
        until("six sounds") { Integer.bitCount(model.phone.now.soundsPlaying) >= 1 }

        val before = graph.life.played()
        val seconds = InstrumentationRegistry.getArguments().getString("seconds")?.toInt() ?: 60
        val end = SystemClock.elapsedRealtime() + seconds * 1_000L
        var fold = 0
        while (SystemClock.elapsedRealtime() < end) {
            shell(if (fold++ % 2 == 0) "wm size 2449x1848" else "wm size 1247x1971")
            val page = Page.entries[fold % Page.entries.size]
            page(page)
            SystemClock.sleep(8_000)
            shot("busy-$fold-${page.name.lowercase()}")
        }
        note("load.txt", "before: $before\nafter: ${graph.life.played()}\n$seconds seconds of 4 loops, 6 sounds and every effect, with ${fold} folds\n")
        assertEquals("the loops went on through all of it", LoopState.PLAYING, tape.loops[3].state)
        assertTrue(tape.playing)

        on { model.sound.letGo(); model.setBpm(96); model.jams.save("Kitchen") }
        until("saved") { on { model.jams.state.value.open?.name } == "Kitchen" }
        on { model.jams.mix(1) }
        until("a mix", 60) { on { model.performances.state.value.fresh } != null }
        on { model.jams.describe(model.jams.state.value.open!!.id, "Kitchen", SongAbout("Mo Tester", "only for me")) }
        until("its artist") { on { model.jams.state.value.about.artist } == "Mo Tester" }
        val made = on { model.performances.state.value.kept.first() }
        on { model.performances.describe(made.id) { it.copy(name = "Kitchen, late", artist = "Mo Tester") } }
        // As other apps get it: both kinds of file, with the name, the artist and the cover inside.
        for (kind in SoundFile.entries) {
            var sent: ExportedWav? = null
            val began = SystemClock.uptimeMillis()
            on { model.performances.sendAs(kind); model.performances.send(model.performances.state.value.kept.first()) { sent = it } }
            until("a file: $kind", 60) { on { sent } != null || on { model.performances.state.value.message } != null }
            assertNull(on { model.performances.state.value.message })
            val file = Uri.parse(on { sent!! }.contentUri)
            val took = SystemClock.uptimeMillis() - began
            val bytes = context.contentResolver.openFileDescriptor(file, "r")!!.use { it.statSize }
            MediaMetadataRetriever().run {
                setDataSource(context, file)
                val long = extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong() / 1e3
                val title = extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                val artist = extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                note("mix-$kind.txt", "${on { sent!! }.fileName}, $bytes bytes, $long seconds, asked for ${model.jams.secondsOf(1)}, made in $took ms. Title $title, artist $artist, cover ${embeddedPicture?.size} bytes\n")
                assertTrue("$long", long >= model.jams.secondsOf(1))
                if (kind == SoundFile.M4A) {
                    assertEquals("Kitchen, late", title)
                    assertEquals("Mo Tester", artist)
                    assertTrue("a cover", (embeddedPicture?.size ?: 0) > 2_000)
                }
                release()
            }
        }
        page(Page.SONGS)
        on { model.showSong(THIS_SONG) }
        SystemClock.sleep(1_000)
        shot("catalog-song")
        on { model.showSong(null) }
        SystemClock.sleep(1_000)
        shot("catalog")
    }

    // ---- 3, after Tomo was ended

    @Test
    fun a_saved_jam_is_still_there_the_next_time() {
        until("the jam in the list") { on { model.jams.state.value.saved.any { it.name == "Kitchen" } } }
        assertNull("it was saved, so nothing is left over", on { model.jams.state.value.lastJam })
        assertEquals(LoopState.EMPTY, tape.loops[0].state)
        on { model.jams.open(model.jams.state.value.saved.first { it.name == "Kitchen" }.id) }
        until("the loops are back") { tape.loops.take(4).none { it.state == LoopState.EMPTY } }
        until("the sounds are back") { on { model.sound.state.value.sounds.count { it != null } } == 6 }
        assertEquals(.5f, on { model.sound.state.value.fx.getValue(FxKnob.WARMTH) }, .001f)
        arrange()
        shot("opened-again")

        // Something new, and then Tomo is ended without saving.
        on { model.jams.startNew() }
        until("empty loops") { tape.loops.all { it.state == LoopState.EMPTY } }
        SystemClock.sleep(2_000)
        on { model.tape.tap(0) }
        until("recording", 30) { tape.loops[0].state == LoopState.RECORDING }
        on { model.play.chordDown(1, CHORD_PADS[0]); model.tape.tap(0) }
        until("playing", 30) { tape.loops[0].state == LoopState.PLAYING }
        on { model.play.letGo() }
        SystemClock.sleep(6_000)
    }

    // ---- 4, after Tomo was ended again

    @Test
    fun the_jam_he_did_not_save_is_offered() {
        until("your last jam") { on { model.jams.state.value.lastJam } != null }
        arrange()
        shot("last-jam")
        on { model.jams.takeLastJam() }
        until("it plays") { tape.loops[0].state != LoopState.EMPTY }
    }

    // ---- with a real touch, all the way from the glass to the note

    @Test
    fun what_he_taps_loops_exactly_as_he_tapped_it() {
        shell("wm size 1247x1971")
        SystemClock.sleep(3_000)
        on { model.jams.startNew(); model.play.letGo(); if (tape.playing) model.groove.playOrPause() }
        arrange()
        on { model.groove.openSteps(GroovePart.DRUMS) }
        SystemClock.sleep(700)
        press("Kick, beat 1, square 1")
        press("Kick, beat 3, square 1")
        until("two kicks") { on { model.groove.state.value.of(GroovePart.DRUMS).count } == 2 }
        shot("steps")
        press("Play the song")
        until("it plays") { tape.playing }
        on { model.groove.close() }
        free()
        press("Record Drums")
        until("it records") { on { model.groove.state.value.recording } }

        // One tap each time he would hear these beats. No tap is on a square, and Tomo must not put them there.
        val trim = on { model.ui.value.trims[model.ui.value.output] ?: TomoModel.startTrim(model.ui.value.output) }
        val wanted = listOf(.6, 1.37, 2.71, 3.4)
        val sent = mutableListOf<Double>() // a slow pretend phone sends the next one late
        val at = where("Snare") // first, because a slow pretend phone takes seconds to find it
        val round = on { (floor(beatNow(trim) / 4) + 1) * 4 }
        for (beat in wanted) {
            while (beatNow(trim) < round + beat) Thread.sleep(1)
            sent += beatNow(trim) - round
            touch(at)
        }
        press("Stop recording Drums")
        val got = on { model.groove.state.value.of(GroovePart.DRUMS).timing.notes.filter { it.note.drum == DrumVoice.SNARE }.map { it.beat }.sorted() }
        val off = got.zip(sent).map { (a, b) -> (a - b) * 60_000 / model.phone.clock.bpm }
        note("groove.txt", "wanted $wanted, sent $sent, kept $got, off by ${off.map { "%.1f".format(it) }} ms\n")
        shot("after-a-take")
        assertEquals(wanted.size, got.size)
        assertTrue("off by $off ms", off.all { abs(it) < 12 })
        arrange()
        on { model.groove.openSteps() }
        SystemClock.sleep(700)
        shot("steps-by-hand")
        SystemClock.sleep(4_000) // it is kept by itself
    }

    /** Nothing counts him in: what he plays first makes the loop. Then he drags it like tape, and the keys play his sound in tune. */
    @Test
    fun his_first_take_leads_and_the_loop_can_be_dragged() {
        shell("wm size 1247x1971")
        SystemClock.sleep(3_000)
        on { model.jams.startNew(); model.play.letGo(); if (tape.playing) model.groove.playOrPause() }
        until("an empty jam") { !tape.playing && !on { model.groove.state.value.hasAnyNotes } }
        free()
        on { model.groove.choose(GroovePart.DRUMS) }
        SystemClock.sleep(500)
        press("Record Drums")
        until("it waits for him") { on { model.groove.state.value.waiting } }
        SystemClock.sleep(2_000)
        assertTrue("it still waits", on { model.groove.state.value.waiting } && !model.phone.now.clock.running)
        shot("first-waits")
        val at = where("Kick")
        val stop = where("Stop recording Drums")
        val sent = mutableListOf<Long>()
        val began = System.nanoTime() + 200_000_000L
        for (i in 0 until 8) { // two bars at 100 beats a minute, one beat at a time
            while (System.nanoTime() < began + i * 600_000_000L) Thread.sleep(1)
            sent += System.nanoTime()
            touch(at)
        }
        while (System.nanoTime() < began + 8 * 600_000_000L) Thread.sleep(1)
        val stopped = System.nanoTime()
        touch(stop)
        until("it goes round") { tape.playing }
        val bpm = model.phone.now.clock.bpm
        val kept = on { model.groove.state.value.of(GroovePart.DRUMS).timing.notes.map { it.beat }.sorted() }
        val off = kept.map { it * 60_000 / bpm }.zip(sent.map { (it - sent[0]) / 1e6 }).map { (a, b) -> a - b }
        note("first-take.txt", "$bpm beats a minute, ${on { model.groove.state.value.of(GroovePart.DRUMS).bars }} bars, kept $kept, off by ${off.map { "%.1f".format(it) }} ms, ${on { model.ui.value.tempo }}\n")
        shot("first-goes-round")
        assertEquals(8, kept.size)
        // A slow pretend phone holds up these taps too, so what counts is when they really came.
        val sentBpm = 8 * 60e9 / (stopped - sent[0])
        assertTrue("$bpm, sent at $sentBpm", abs(bpm - sentBpm) < 3)
        assertTrue("off by $off ms", off.all { abs(it) < 12 })

        val strip = where("2 bars. Drums: 8 notes")
        val down = SystemClock.uptimeMillis()
        fun finger(action: Int, share: Float) = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, strip.left + strip.width() * share, strip.exactCenterY(), 0).let {
            it.source = InputDevice.SOURCE_TOUCHSCREEN
            assertTrue(here.uiAutomation.injectInputEvent(it, true))
        }
        finger(MotionEvent.ACTION_DOWN, .8f)
        until("he has the tape") { tape.pulled }
        for (i in 0..30) { finger(MotionEvent.ACTION_MOVE, .8f - i * .02f); SystemClock.sleep(30) }
        val behind = tape.beatsBehind
        shot("tape-pulled")
        finger(MotionEvent.ACTION_UP, .2f)
        until("back on the beat") { !tape.pulled && tape.beatsBehind == 0.0 }
        note("tape.txt", "pulled back to $behind beats behind\n")
        assertTrue("$behind", behind > 3)

        val file = File(context.cacheDir, "tone.wav").apply { writeBytes(wav(48_000)) }
        on { graph.openFile(Uri.fromFile(file)) }
        until("the note of his sound") { on { model.sound.state.value.sound?.note } != null }
        assertEquals(300, on { model.sound.state.value.sound!!.edits.tuneCents })
        on { model.sound.setKeys(true) }
        page(Page.SAMPLE)
        SystemClock.sleep(1_500)
        shot("in-tune")
    }

    /** Folded, with a finger: a sound goes up, keeps its length and gets a copy. So does a track with his name on it, and it is all saved. */
    @Test
    fun names_copies_and_a_sound_that_goes_up() {
        shell("wm size 1247x1971")
        SystemClock.sleep(3_000)
        on { model.jams.startNew(); if (tape.playing) model.groove.playOrPause() }
        val file = File(context.cacheDir, "tone.wav").apply { writeBytes(wav(48_000)) }
        on { graph.openFile(Uri.fromFile(file)) }
        until("the note of his sound") { on { model.sound.state.value.sound?.note } != null }
        fun edits() = on { model.sound.state.value.sound!!.edits }
        page(Page.SAMPLE)
        SystemClock.sleep(1_000)
        press("Pitch: as recorded. Change it")
        SystemClock.sleep(700)
        repeat(3) { press("A half step higher"); SystemClock.sleep(300) }
        until("three half steps up") { edits().pitchCents == 300 }
        shot("pitch")
        val began = SystemClock.uptimeMillis()
        press("Keep its length")
        until("it keeps its length") { edits().keepsLength && !edits().waitsForLength }
        note("pitch.txt", "${edits().seconds} seconds kept their length after ${SystemClock.uptimeMillis() - began} ms, the tap too\n")
        shot("pitch-keeps-length")
        val name = on { model.sound.state.value.sound!!.name }
        press("Put a copy of $name on an empty pad")
        until("a copy") { on { model.sound.state.value.sounds.count { it != null } } == 2 }

        free()
        on {
            model.groove.rename(GroovePart.BASS, "Whale song")
            model.groove.openSteps(GroovePart.BASS)
            model.groove.tapSquare(0, 0.0, .25)
            model.groove.close()
            model.openTrack(GroovePart.BASS, TrackTab.TRACK)
        }
        SystemClock.sleep(1_000)
        press("Make a copy of Whale song")
        until("a copied track") { on { model.groove.state.value.let { it.tracks.size == 6 && it.name(GroovePart.SIXTH) == "Whale song 2" && it.of(GroovePart.SIXTH).hasNotes } } }
        SystemClock.sleep(700)
        shot("track-copied")
        on { model.showTrackTab(TrackTab.TRACK) }
        press("Rename Whale song 2")
        SystemClock.sleep(1_500)
        shot("track-rename")
        on { model.closeSheet(); model.closeOver(); model.jams.save("Whales") }
        until("it is saved") { on { model.jams.state.value.let { it.open?.name == "Whales" && it.busy == null } } }
        val id = on { model.jams.state.value.open!!.id }
        on { model.jams.startNew() }
        until("nothing is left") { on { model.groove.state.value.tracks.size } == 5 }
        on { model.jams.open(id) }
        until("it is back") { on { model.groove.state.value.tracks.size == 6 && model.groove.state.value.name(GroovePart.BASS) == "Whale song" } }
        assertEquals(listOf(300, 300), on { model.sound.state.value.sounds.mapNotNull { it?.edits?.pitchCents } })
        // The song opens first, and then what keeps its length is made.
        until("both keep their length") { on { model.sound.state.value.sounds.filterNotNull().all { it.edits.keepsLength && !it.edits.waitsForLength } } }
        on { model.jams.startNew() }
    }

    /** Folded, with a finger: a bass gets fuzz and another shape, he keeps it, and seven tracks play with distortion on all of them. */
    @Test
    fun a_sound_he_shapes_and_keeps() {
        shell("wm size 1247x1971")
        SystemClock.sleep(3_000)
        on { model.jams.startNew(); if (tape.playing) model.groove.playOrPause() }
        on {
            model.groove.openSteps(GroovePart.BASS)
            repeat(8) { model.groove.tapSquare(it % 3, it * .5, .5) }
            model.groove.close()
            model.openTrack(GroovePart.BASS, TrackTab.EFFECTS)
            if (!tape.playing) model.groove.playOrPause()
        }
        SystemClock.sleep(1_000)
        press("Fuzz on Bass")
        fun dirt() = on { model.sound.state.value.trackFx(1, FxKnob.DIRT) }
        until("fuzz") { dirt() > .3f }
        shot("track-effects")
        press("Sound of Bass")
        SystemClock.sleep(700)
        press("Tone of Bass") // one tap changes nothing
        on { model.groove.shape(GroovePart.BASS, "bright", .9f); model.groove.shape(GroovePart.BASS, "length", .2f) }
        SystemClock.sleep(700)
        shot("track-shape")
        press("More: Vibrato, Unison, Glide and the rest") // opens below, and brings him there
        SystemClock.sleep(1_500)
        reach("Save this sound, for any song")
        press("Save this sound, for any song")
        SystemClock.sleep(1_500)
        shot("keep-sound")
        on { model.closeSheet(); model.own.keep(GroovePart.BASS, "Angry whale") }
        until("it is kept") { on { model.own.state.value.kept.any { it.name == "Angry whale" } } }
        press("Instrument: Angry whale. Change it")
        SystemClock.sleep(700)
        reach("Warm bass")
        press("Warm bass")
        until("another sound, and clean") { on { model.groove.state.value.of(GroovePart.BASS).own } == null && dirt() == 0f }
        reach("Angry whale, your own", back = true)
        press("Angry whale, your own")
        until("his sound with its fuzz") { on { model.groove.state.value.of(GroovePart.BASS).soundName } == "Angry whale" && dirt() > .3f }
        SystemClock.sleep(700)
        shot("track-sounds")
        // Seven tracks at once: as they are, with distortion, shaped, and with both.
        on {
            model.closeOver()
            repeat(3) { model.addTrack(listOf(GroovePart.DRUMS, GroovePart.RHYTHM, GroovePart.LEAD)[it]) }
            for (part in model.groove.state.value.tracks - GroovePart.SAMPLES) {
                model.groove.openSteps(part)
                repeat(8) { model.groove.tapSquare(it % 3, it * .5, .5) }
            }
            model.groove.close()
        }
        fun all(dirt: Float, shape: Float) = on {
            for (part in model.groove.state.value.tracks - GroovePart.SAMPLES) {
                if (model.groove.state.value.kind(part) == GroovePart.DRUMS) model.groove.shape(part, "tone", if (shape == 0f) .5f else shape) else model.groove.shape(part, "thick", shape)
                model.sound.setTrackFx(part.ordinal, FxKnob.DIRT, dirt)
            }
        }
        val gaps = StringBuilder("Seven tracks, 8 seconds each\n")
        for ((words, dirt, shape) in listOf(Triple("plain", 0f, 0f), Triple("distortion", .6f, 0f), Triple("shaped", 0f, .8f), Triple("both", .6f, .8f))) {
            all(dirt, shape)
            SystemClock.sleep(2_000)
            val before = graph.life.played()
            SystemClock.sleep(8_000)
            gaps.append("$words: $before to ${graph.life.played()}\n")
        }
        note("seven-tracks.txt", gaps.toString())
        on { if (tape.playing) model.groove.playOrPause(); model.jams.save("Whale fuzz") }
        until("it is saved") { on { model.jams.state.value.let { it.open?.name == "Whale fuzz" && it.busy == null } } }
    }

    /** Right after the one before it, with Tomo closed in between. */
    @Test
    fun his_kept_sound_is_there_the_next_time() {
        until("what he kept") { on { model.own.state.value.kept.any { it.name == "Angry whale" } } }
        val kept = on { model.own.state.value.kept.first { it.name == "Angry whale" } }
        assertEquals(.9f, kept.shape.getValue("bright"), .001f)
        assertTrue(kept.fx.getValue("dirt") > .3f)
        on { model.own.delete(kept.id) }
        until("it is gone") { on { model.own.state.value.kept.none { it.id == kept.id } } }
        val id = on { model.jams.state.value.saved.first { it.name == "Whale fuzz" }.id }
        on { model.jams.open(id) }
        until("the song still has it") { on { model.groove.state.value.of(GroovePart.BASS).let { it.soundName == "Angry whale" && it.own?.shape?.get("bright") == .9f } } }
        assertTrue(on { model.sound.state.value.trackFx(1, FxKnob.DIRT) } > .3f)
        on { model.jams.startNew() }
    }

    /** Folded, with a finger: a kit with the drums of two others and a sound of his, made while it plays, kept, mixed and saved. */
    @Test
    fun a_drum_kit_he_puts_together() {
        shell("wm size 1247x1971")
        SystemClock.sleep(3_000)
        on { model.jams.startNew(); if (tape.playing) model.groove.playOrPause() }
        val file = File(context.cacheDir, "tone.wav").apply { writeBytes(wav(48_000)) }
        on { graph.openFile(Uri.fromFile(file)) }
        until("the note of his sound") { on { model.sound.state.value.sound?.note } != null }
        on {
            model.sound.rename("Door")
            model.setPartSound(PartSound.JAZZ_KIT, GroovePart.DRUMS)
            model.groove.openSteps(GroovePart.DRUMS)
            repeat(8) { model.groove.tapSquare(it % 4, it * .5, .5) }
            model.groove.close()
            model.openTrack(GroovePart.DRUMS, TrackTab.INSTRUMENT)
            if (!tape.playing) model.groove.playOrPause()
        }
        fun drums() = on { model.groove.state.value.of(GroovePart.DRUMS) }
        SystemClock.sleep(1_500)
        press("Make your own kit from Jazz")
        SystemClock.sleep(700)
        shot("kit-new")
        val acoustic = where("Kick from Acoustic")
        val began = SystemClock.uptimeMillis()
        touch(acoustic)
        until("another kick") { drums().own?.pads?.any { it.kit == "ACOUSTIC_KIT" } == true }
        note("kit.txt", "the first drum from a kit that was not open took ${SystemClock.uptimeMillis() - began} ms, the tap too\n")
        press("Change Ride")
        SystemClock.sleep(500)
        press("Hi-hat from Hip hop")
        until("another hat") { drums().own?.pads?.size == 2 }
        press("Change Side stick")
        SystemClock.sleep(500)
        on { model.kit.pick(model.sound.state.value.chosen) } // his own ones may lie further down
        until("his sound") { drums().own?.pads?.any { it.sample?.name == "Door" } == true }
        SystemClock.sleep(700)
        shot("kit-his")
        press("Save my kit, for any song")
        SystemClock.sleep(1_500)
        on { model.closeSheet(); model.own.keep(GroovePart.DRUMS, "Door kit") }
        until("it is kept") { on { model.own.state.value.kept.any { it.name == "Door kit" } } }
        val before = graph.life.played()
        SystemClock.sleep(8_000)
        note("kit-plays.txt", "8 seconds of his kit\nbefore: $before\nafter: ${graph.life.played()}\n")
        press("Back to all kits")
        SystemClock.sleep(700)
        shot("kit-in-the-row")
        on { if (tape.playing) model.groove.playOrPause(); model.closeOver(); model.jams.save("Door song") }
        until("it is saved") { on { model.jams.state.value.let { it.open?.name == "Door song" && it.busy == null } } }
        // His kit on two of seven tracks, all with distortion and shaped.
        on {
            model.copyTrack(GroovePart.DRUMS)
            repeat(2) { model.addTrack(listOf(GroovePart.RHYTHM, GroovePart.LEAD)[it]) }
            model.closeOver()
        }
        until("a copy of his kit") { on { model.groove.state.value.let { ui -> ui.tracks.size == 8 && ui.tracks.count { ui.of(it).isHisKit } == 2 } } }
        on {
            for (part in model.groove.state.value.tracks - GroovePart.SAMPLES) {
                val drums = model.groove.state.value.kind(part) == GroovePart.DRUMS
                if (!drums) { model.groove.openSteps(part); repeat(8) { model.groove.tapSquare(it % 3, it * .5, .5) } }
                model.groove.shape(part, if (drums) "tone" else "thick", .8f)
                model.sound.setTrackFx(part.ordinal, FxKnob.DIRT, .6f)
            }
            model.groove.close()
            model.groove.playOrPause()
        }
        until("they play") { tape.playing }
        SystemClock.sleep(2_000)
        val seven = graph.life.played()
        SystemClock.sleep(8_000)
        note("kit-in-seven-tracks.txt", "8 seconds of seven tracks, two with his kit, all shaped and with distortion\nbefore: $seven\nafter: ${graph.life.played()}\n")
        on { model.groove.playOrPause(); model.jams.startNew() }
    }

    /** Right after the one before it, with Tomo closed in between. */
    @Test
    fun his_drum_kit_is_there_the_next_time() {
        until("what he kept") { on { model.own.state.value.kept.any { it.name == "Door kit" } } }
        on { model.jams.startNew() }
        until("a new song") { on { model.jams.state.value.busy == null } }
        val kept = on { model.own.state.value.kept.first { it.name == "Door kit" } }
        fun door(part: GroovePart) = on { model.groove.kitOf(model.groove.state.value.of(part))?.pads?.get(3)?.sample }
        on { model.setPartSound(kept, GroovePart.DRUMS) }
        until("his kit in another song") { door(GroovePart.DRUMS) != null }
        on { model.own.delete(kept.id) }
        until("it is gone") { on { model.own.state.value.kept.none { it.id == kept.id } } }
        val id = on { model.jams.state.value.saved.first { it.name == "Door song" }.id }
        on { model.jams.startNew() }
        until("nothing of it is left") { door(GroovePart.DRUMS) == null }
        on { model.jams.open(id) }
        until("the song still has it") { on { model.groove.state.value.of(GroovePart.DRUMS).soundName } == "Door kit" && door(GroovePart.DRUMS) != null }
        on { model.jams.startNew() }
    }

    /** Folded, with a finger: four chords to follow light up, move on with his fingers and with the jam, and are saved. */
    @Test
    fun a_progression_lights_up_and_is_saved() {
        shell("wm size 1247x1971")
        SystemClock.sleep(3_000)
        on { model.jams.startNew(); model.play.letGo(); if (tape.playing) model.groove.playOrPause() }
        free()
        press("Rhythm")
        SystemClock.sleep(600)
        press("Set up the song: C major, 96 beats a minute")
        SystemClock.sleep(900)
        shot("song")
        press("Chord progression: …")
        SystemClock.sleep(700)
        press("Sunny: C major G major A minor F major")
        until("four chords") { on { model.groove.state.value.progression } == listOf(1, 2, 5, 0) }
        SystemClock.sleep(600)
        shot("progression")
        on { model.closeOver() }
        SystemClock.sleep(700)
        press("C major")
        press("G major")
        until("his fingers move it on") { on { model.groove.state.value.progressionAt } == 1 }
        SystemClock.sleep(500)
        shot("progression-free")
        on { model.groove.tryIdea(); model.groove.playOrPause() }
        until("it plays") { tape.playing }
        SystemClock.sleep(3_500)
        shot("progression-plays")
        press("Lead")
        SystemClock.sleep(500)
        press("Single notes for a melody")
        SystemClock.sleep(700)
        shot("progression-notes")
        on { model.jams.save("Four") }
        until("saved") { on { model.jams.state.value.open?.name } == "Four" }
        on { model.groove.setProgression(emptyList()) }
        on { model.jams.open(model.jams.state.value.saved.first { it.name == "Four" }.id) }
        until("it is back") { on { model.groove.state.value.progression } == listOf(1, 2, 5, 0) }
        on { model.groove.setProgression(emptyList()); model.jams.delete(model.jams.state.value.saved.first { it.name == "Four" }.id); model.jams.startNew() }
        until("it is gone") { on { model.jams.state.value.saved.none { it.name == "Four" } } }
        SystemClock.sleep(3_000)
    }

    /** Folded, with a finger: a jazz progression lies on the pads, a bass line of one bar goes along with it, and both are saved. */
    @Test
    fun a_jazz_progression_is_on_the_pads_and_is_saved() {
        shell("wm size 1247x1971")
        SystemClock.sleep(3_000)
        on { model.jams.startNew(); model.play.letGo(); if (tape.playing) model.groove.playOrPause() }
        free()
        press("Rhythm")
        SystemClock.sleep(600)
        on { model.openSong(SongPart.CHORDS) }
        SystemClock.sleep(700)
        press("Crooked progressions")
        SystemClock.sleep(600)
        shot("jazz-list")
        press("Crooked stairs, Walks down in half steps and trips on purpose: …")
        until("its chords") { on { model.groove.state.value.feeling.size } == 6 }
        SystemClock.sleep(600)
        shot("jazz-picked")
        on { model.closeOver() }
        SystemClock.sleep(700)
        press("C six nine")
        press("F seventh, sharp eleven")
        until("his fingers move it on") { on { model.groove.state.value.progressionAt } == 1 }
        // Ideas for all of the tracks are made of these chords, and swing.
        on { for (part in listOf(GroovePart.DRUMS, GroovePart.RHYTHM, GroovePart.LEAD, GroovePart.BASS)) { model.groove.choose(part); model.groove.tryIdea() } }
        until("they all swing") { on { model.groove.state.value.swinging.size } == 4 }
        val made = on { model.groove.state.value.of(GroovePart.BASS).book.now }
        on { model.groove.setFollows(true); model.groove.playOrPause() }
        until("it plays") { tape.playing }
        SystemClock.sleep(5_000)
        shot("jazz-plays")
        on { model.groove.openSteps(GroovePart.BASS) }
        SystemClock.sleep(1_000)
        shot("jazz-idea")
        on { model.jams.save("Stairs") }
        until("saved") { on { model.jams.state.value.open?.name } == "Stairs" }
        on { model.groove.setProgression(emptyList()) }
        on { model.jams.open(model.jams.state.value.saved.first { it.name == "Stairs" }.id) }
        until("it is back") { on { model.groove.state.value.run { feeling.size == 6 && follows } } }
        assertEquals("the bass line is as it was", made, on { model.groove.state.value.of(GroovePart.BASS).book.now })
        on { model.groove.setProgression(emptyList()); model.jams.delete(model.jams.state.value.saved.first { it.name == "Stairs" }.id); model.jams.startNew() }
        until("it is gone") { on { model.jams.state.value.saved.none { it.name == "Stairs" } } }
        SystemClock.sleep(3_000)
    }

    /** Folded, with a finger: a flavor on the chords, a bass line that goes along with them, and a slider that repeats what he did. */
    @Test
    fun flavors_tracks_that_follow_and_a_slider_that_moves() {
        shell("wm size 1247x1971")
        SystemClock.sleep(3_000)
        on { model.jams.startNew(); model.play.letGo(); if (tape.playing) model.groove.playOrPause() }
        free()
        press("Rhythm")
        SystemClock.sleep(600)
        press("Ninth flavor")
        until("a tap leaves it on") { on { model.groove.pads()[1].label } == "C9" }
        press("C ninth")
        shot("ideas-flavor")
        on { model.groove.openSteps(GroovePart.BASS); model.groove.tapSquare(0, 0.0, .25); model.groove.tapSquare(4, 2.0, .25) }
        on { model.groove.setProgression(listOf(1, 2, 5, 0)); model.openSong(SongPart.CHORDS) }
        SystemClock.sleep(700)
        press("Tracks follow the chords")
        until("it goes along") { on { model.groove.state.value.heard(GroovePart.BASS).timing.notes.size } == 8 }
        shot("ideas-follow")
        on { model.closeOver(); model.showMixer(true) }
        SystemClock.sleep(700)
        press("Record slider moves")
        until("the jam starts by itself") { tape.playing && on { model.sound.moves.state.value.recording } }
        until("it is under way") { on { (model.groove.heardBeat() ?: -1.0) > .5 } }
        val slider = where("Bass volume")
        slide(slider.exactCenterX(), slider.top + slider.height() * .3f, slider.top + slider.height() * .85f)
        until("the move is kept") { on { "level.1" in model.sound.moves.state.value.moves } }
        shot("ideas-recording")
        press("Stop recording slider moves")
        until("and comes round again") { on { (model.sound.moves.now("level.1") ?: 1f) < .4f } }
        shot("ideas-moves")
        assertTrue("his slider is back where it was", tape.loops[1].volume > .75f)
        on { model.jams.save("Ideas") }
        until("saved") { on { model.jams.state.value.open?.name } == "Ideas" }
        on { model.jams.startNew() }
        until("a new jam has none") { on { model.sound.moves.state.value.moves.isEmpty() } }
        on { model.jams.open(model.jams.state.value.saved.first { it.name == "Ideas" }.id) }
        until("all of it is back") { on { model.groove.state.value.follows && "level.1" in model.sound.moves.state.value.moves } }
        on { model.groove.setProgression(emptyList()); model.jams.delete(model.jams.state.value.saved.first { it.name == "Ideas" }.id); model.jams.startNew() }
        until("it is gone") { on { model.jams.state.value.saved.none { it.name == "Ideas" } } }
        SystemClock.sleep(3_000)
    }

    /** One track to the right in the mixer, with a finger: the left side gets nothing of it, and the song keeps that. */
    @Test
    fun a_track_goes_to_the_right_and_stays_there_with_its_song() {
        on { model.jams.startNew(); if (tape.playing) model.groove.playOrPause() }
        SystemClock.sleep(2_000) // a new song takes a moment, and would take these notes out again
        on {
            model.groove.openSteps(GroovePart.BASS)
            repeat(8) { model.groove.tapSquare(it % 3, it * .5, .5) }
            model.groove.close()
            model.showMixer(true)
            if (!tape.playing) model.groove.playOrPause()
        }
        until("it plays") { tape.playing }
        SystemClock.sleep(2_500)
        fun place() = on { model.sound.state.value.trackFx(GroovePart.BASS.ordinal, FxKnob.PAN) }
        fun loudest(): Pair<Float, Float> {
            var left = 0f
            var right = 0f
            repeat(200) { model.phone.now.let { left = maxOf(left, it.levelLeft); right = maxOf(right, it.levelRight) }; SystemClock.sleep(10) }
            return left to right
        }
        val before = loudest()
        val at = where("Left or right of Bass")
        draw(at.exactCenterX(), at.exactCenterY(), at.exactCenterX() + 420, at.exactCenterY())
        until("all the way to the right") { place() == 1f }
        SystemClock.sleep(800)
        val after = loudest()
        note("left-and-right.txt", "before: $before\nafter: $after\n")
        assertTrue("both sides play at first: $before", before.first > .03f && before.second > .03f)
        assertTrue("only the right is left: $after", after.first < .002f && after.second > before.second)
        shot("mixer-sides")
        on { model.jams.save("Wide") }
        until("it is saved") { on { model.jams.state.value.open?.name } == "Wide" }
        val id = on { model.jams.state.value.open!!.id }
        press("Left or right of Bass")
        until("a tap puts it back") { place() == .5f }
        on { model.jams.startNew() }
        SystemClock.sleep(1_500)
        on { model.jams.open(id) }
        until("it comes back with its song") { place() == 1f }
        on { model.jams.delete(id); model.closeOver(); model.jams.startNew() }
    }

    /** Letters in a row, played once through, and what he does meanwhile kept as a file. */
    @Test
    fun a_song_and_a_performance() {
        shell("wm size 1247x1971")
        shell("settings put system font_scale 1.15")
        SystemClock.sleep(4_000)
        on { model.jams.startNew(); model.play.letGo(); if (tape.playing) model.groove.playOrPause(); model.setBpm(180); model.tape.setBars(2) }
        SystemClock.sleep(500)
        on {
            model.groove.openSteps(GroovePart.DRUMS); for (beat in 0 until 4) model.groove.tapSquare(0, beat.toDouble(), .25)
            model.groove.chooseLetter(1); model.groove.tapSquare(1, 2.0, .25); model.groove.chooseLetter(0); model.groove.close()
        }
        arrange()
        shot("parts")
        press("Add Part A to the order")
        press("Add Part A to the order")
        press("Part B")
        press("Add Part B to the order")
        until("three places") { on { model.groove.state.value.song } == listOf(0, 0, 1) }
        press("Play in order")
        until("they play in order") { on { model.groove.state.value.songOn } }
        page(Page.SONGS)
        on { model.showSong(THIS_SONG) }
        SystemClock.sleep(700)
        shot("song-share")
        on { model.perform() }
        until("he performs") { on { model.performances.state.value.on } }
        SystemClock.sleep(900)
        press("Play the song")
        until("the last place") { on { model.groove.state.value.songAt } == 2 }
        shot("song-plays")
        until("the song is over") { !tape.playing }
        press("End the recording")
        until("it is kept") { on { model.performances.state.value.fresh } != null }
        SystemClock.sleep(900)
        shot("song-performance")
        val made = on { model.performances.state.value.kept.first() }
        assertTrue("three rounds of 8 beats at 180: ${made.seconds}", made.seconds in 7..9)
        on { model.performances.hear(made.id) }
        until("he hears it") { on { model.performances.state.value.playing } == made.id }
        until("to its end") { on { model.performances.state.value.playing } == null }
        on { model.performances.delete(made.id); model.closeSheet(); model.jams.startNew() }
        until("it is gone") { on { model.performances.state.value.kept.none { it.id == made.id } } }
    }

    /** A tap on Tomo, all of the screen for it while the jam goes on, and Android's own way back. On both screens. */
    @Test
    fun tomo_dances_and_fills_the_screen() {
        shell("wm size 1247x1971")
        SystemClock.sleep(4_000)
        on { model.jams.startNew(); model.play.letGo(); if (tape.playing) model.groove.playOrPause(); model.setBpm(96) }
        SystemClock.sleep(500)
        on {
            model.groove.openSteps(GroovePart.DRUMS); for (beat in 0 until 4) model.groove.tapSquare(beat % 2, beat.toDouble(), .25)
            model.groove.openSteps(GroovePart.RHYTHM); model.groove.tapSquare(1, 0.0, .25); model.groove.tapSquare(5, 2.0, .25); model.groove.close()
        }
        free()
        press("Play the song")
        until("it hears the jam") { on { model.dance.hears } }
        until("it sways to the drums") { on { model.being.drums > .3f && model.being.sway.much > .4f } }
        until("it hears the chords") { on { model.being.chords > .3f } }
        shot("dance-corner")
        for ((name, size) in listOf("cover" to "1247x1971", "open" to "2448x1848")) {
            shell("wm size $size")
            SystemClock.sleep(4_000)
            press("Tomo")
            until("it is big") { on { model.ui.value.tomoBig } }
            SystemClock.sleep(2_500)
            shell("dumpsys gfxinfo ${context.packageName} reset")
            SystemClock.sleep(3_000)
            note("frames-big-tomo-$name.txt", frames())
            assertTrue("the jam goes on", tape.playing)
            for (i in 1..3) shot("dance-$name-$i")
            here.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            until("it is home") { on { !model.ui.value.tomoBig } }
            assertTrue("and still goes on", tape.playing)
        }
        shell("wm size 1247x1971")
        SystemClock.sleep(4_000)
        on { model.groove.playOrPause(); model.jams.startNew() }
    }

    /** Live, with fingers: a tap on Tomo opens it and one on its corner goes back. Mutes that wait for the bar, Solo, a held pad, everyone out and in, Tomo's turn, and a recording of it. */
    @Test
    fun live_with_tomo() {
        shell("wm size 1247x1971")
        shell("settings put system font_scale 1.15")
        SystemClock.sleep(4_000)
        on { model.jams.startNew(); model.play.letGo(); if (tape.playing) model.groove.playOrPause(); model.setBpm(96); model.tape.setBars(4) }
        SystemClock.sleep(500)
        on {
            model.addTrack(GroovePart.DRUMS); model.addTrack(GroovePart.RHYTHM)
            for (part in model.groove.state.value.tracks - GroovePart.SAMPLES) { model.groove.choose(part); model.groove.tryIdea() }
            model.groove.choose(GroovePart.RHYTHM)
        }
        page(Page.PLAY)
        press("Set up the song: C major, 96 beats a minute")
        SystemClock.sleep(900)
        press("More: what Record keeps, where the sound comes out, Kid Lock")
        SystemClock.sleep(900)
        press("Live, your tracks as big pads")
        until("Live is on") { on { model.ui.value.tries.live } }
        shot("tries-setup")
        on { model.closeSheet(); model.closeOver() }
        SystemClock.sleep(900)
        press("Play the song")
        until("it plays") { tape.playing }
        SystemClock.sleep(600)
        press("Tomo")
        until("the pads are up") { on { model.ui.value.live } }
        SystemClock.sleep(1_500)
        press("Bring Tomo back to the corner")
        until("the small pads are back") { on { model.ui.value.over } == null }
        SystemClock.sleep(1_500)
        press("Tomo")
        until("the big pads are up again") { on { model.ui.value.live } }
        SystemClock.sleep(1_500)
        shot("live-cover")
        shell("dumpsys gfxinfo ${context.packageName} reset")
        SystemClock.sleep(4_000)
        note("frames-live.txt", frames())
        press("Bass")
        until("it waits for the bar") { tape.loops[1].waiting != null && !tape.loops[1].muted }
        shot("live-waits")
        until("it is out with the bar") { tape.loops[1].muted }
        press("Bass")
        until("and back") { !tape.loops[1].muted && tape.loops[1].waiting == null }
        press("Solo Drums")
        until("only the drums") { tape.only == 0 }
        press("Solo Drums")
        until("all of them") { tape.only == EVERYTHING }
        for (pad in listOf("Lead", "Drums")) where(pad).let { at -> holdAndSlide(at.exactCenterX(), at.top + at.height() * .6f, at.exactCenterX() - 120, at.top - 40f) { shot("live-held-${pad.lowercase()}") } }
        assertTrue("a held pad is no tap", tape.loops.none { it.muted || it.waiting != null })
        press("All out")
        until("silence") { on { model.groove.state.value.tracks.all { tape.isQuiet(it.ordinal) || it == GroovePart.SAMPLES } } }
        SystemClock.sleep(900)
        shot("live-out")
        press("Lead")
        until("the lead alone") { !tape.isQuiet(GroovePart.LEAD.ordinal) }
        press("All in")
        until("everyone") { on { model.groove.state.value.tracks.none { tape.isQuiet(it.ordinal) } } }
        press("Record your song live")
        until("it is recorded") { on { model.performances.state.value.on } }
        val before = tape.loops.map { it.volume to it.muted }
        press("Tomo")
        until("Tomo's turn") { tape.turnIsOn }
        SystemClock.sleep(500)
        shot("live-turn")
        until("everyone is back") { tape.turn == null }
        assertEquals("nothing of his has changed", before, tape.loops.map { it.volume to it.muted })
        press("End the recording")
        until("it is kept") { on { model.performances.state.value.fresh } != null }
        on { model.performances.delete(model.performances.state.value.fresh!!); model.openPage(Page.PLAY) }
        shell("wm size 2448x1848")
        SystemClock.sleep(4_000)
        shot("open-play")
        on { model.showLive() }
        SystemClock.sleep(1_500)
        shot("live-open")
        shell("wm size 1247x1971")
        SystemClock.sleep(4_000)
        on { model.closeOver(); model.tryLive(false); if (tape.playing) model.groove.playOrPause(); model.jams.startNew() }
    }

    /** Folded, with words as big as on his phone: other squares, a track an octave up, and how much it swings. */
    @Test
    fun step_sizes_an_octave_and_swing() {
        shell("wm size 1247x1971")
        shell("settings put system font_scale 1.15")
        SystemClock.sleep(4_000)
        on { model.jams.startNew(); model.play.letGo(); if (tape.playing) model.groove.playOrPause() }
        free()
        shot("his-play")
        arrange()
        on { model.groove.openSteps(GroovePart.DRUMS) }
        SystemClock.sleep(700)
        press("Step size: 16ths, 4 a beat. Change")
        SystemClock.sleep(600)
        shot("his-step-sizes")
        press("32nds, 8 a beat")
        SystemClock.sleep(600)
        press("Kick, beat 1, square 5")
        press("Kick, beat 1, square 6")
        press("Kick, beat 2, square 3")
        fun beats(part: GroovePart) = on { model.groove.state.value.of(part).timing.notes.map { it.beat }.sorted() }
        until("three kicks") { beats(GroovePart.DRUMS) == listOf(.5, .625, 1.25) }
        shot("his-32nds")
        press("Step size: 32nds, 8 a beat. Change")
        SystemClock.sleep(600)
        press("4ths, 1 a beat")
        SystemClock.sleep(600)
        shot("his-4ths")
        assertEquals("no note moved", listOf(.5, .625, 1.25), beats(GroovePart.DRUMS))
        on { model.closeOver(); model.groove.openSteps(GroovePart.BASS); model.groove.tapSquare(0, .5, .25) }
        free()
        press("One octave up")
        until("an octave up") { on { model.groove.state.value.of(GroovePart.BASS).octave } == 1 }
        shot("his-octave")
        on { model.openSong() }
        SystemClock.sleep(900)
        shot("his-setup")
        on { model.closeOver(); model.openPage(Page.ARRANGE); model.groove.choose(GroovePart.BASS) }
        SystemClock.sleep(900)
        press("Quantize Bass: Off. Change")
        SystemClock.sleep(900)
        press("Quantize Bass: Sixteenth notes")
        press("More: Swing, Step size, Length")
        SystemClock.sleep(900)
        shot("his-timing")
        on { model.groove.letSwing(GroovePart.DRUMS, true) }
        press("Swing Bass")
        val slider = where("How much the song swings")
        draw(slider.left + slider.width() * .4f, slider.exactCenterY(), slider.left + slider.width() * .95f, slider.exactCenterY())
        until("a lot of swing") { on { model.groove.state.value.swing } > .65 }
        shot("his-swing")
        val swing = on { model.groove.state.value.swing }
        assertEquals("the second half of the beat comes late", swing, beats(GroovePart.BASS).single(), 1e-9)
        on { model.closeOver(); model.showMixer(true) }
        SystemClock.sleep(900)
        press("Effects")
        SystemClock.sleep(700)
        shot("his-effects")
        press("Volume")
        SystemClock.sleep(700)
        shot("his-mixer")
        on { model.showMixer(false) }
        press("Play the song")
        until("it plays") { tape.playing }
        SystemClock.sleep(2_000)
        shot("his-play-now")
        // The tracks go and come back, and the music plays on.
        val row = where("Rhythm")
        draw(row.exactCenterX(), row.exactCenterY(), row.exactCenterX(), row.exactCenterY() + 260)
        until("they are away") { on { model.ui.value.tracksHidden } }
        SystemClock.sleep(900)
        shot("his-tracks-hidden")
        assertEquals("the swipe picks nothing", GroovePart.BASS, on { model.groove.part })
        val line = where("Show the tracks. Bass is picked")
        draw(line.left + line.width() * .1f, line.exactCenterY(), line.left + line.width() * .7f, line.exactCenterY())
        until("the lead, and the row stays away") { on { model.groove.part == GroovePart.LEAD && model.ui.value.tracksHidden } }
        assertTrue(tape.playing)
        draw(line.exactCenterX(), line.exactCenterY(), line.exactCenterX(), line.exactCenterY() - 220)
        until("they are back") { on { !model.ui.value.tracksHidden } }
        press("Pause the song")
        press("Songs")
        SystemClock.sleep(900)
        shot("his-songs")
        on { model.jams.save("Swings") }
        until("saved") { on { model.jams.state.value.open?.name } == "Swings" }
        on { model.jams.startNew() }
        until("a new jam has none") { on { model.groove.state.value.let { it.swing == .6 && it.of(GroovePart.BASS).octave == 0 } } }
        on { model.jams.open(model.jams.state.value.saved.first { it.name == "Swings" }.id) }
        until("all of it is back") { on { model.groove.state.value.let { it.swing == swing && it.of(GroovePart.BASS).octave == 1 && it.of(GroovePart.DRUMS).steps.squares == 1 } } }
        on { model.jams.delete(model.jams.state.value.saved.first { it.name == "Swings" }.id); model.jams.startNew() }
        until("it is gone") { on { model.jams.state.value.saved.none { it.name == "Swings" } } }
        shell("settings put system font_scale 1.0")
        SystemClock.sleep(3_000)
    }

    /** Folded, with a finger: his sound cut into pieces, played into the jam on the Samples track, and a second bass. */
    @Test
    fun his_sounds_have_a_track_and_there_can_be_more() {
        shell("wm size 1247x1971")
        SystemClock.sleep(3_000)
        on { model.jams.startNew(); model.play.letGo(); if (tape.playing) model.groove.playOrPause() }
        free()
        press("Samples")
        SystemClock.sleep(600)
        press("Open your sounds")
        until("the sounds' page") { on { model.ui.value.page } == Page.SAMPLE }
        val file = File(context.cacheDir, "beats.wav").apply { writeBytes(wav(48_000, beats = 4)) }
        on { graph.openFile(Uri.fromFile(file)) }
        until("the recording") { on { model.sound.state.value.sound } != null }
        press("Split it over several pads")
        until("the cuts") { on { model.sound.state.value.split?.cuts?.size } == 3 }
        shot("split")
        on { model.sound.sendPieces() }
        until("five sounds") { on { model.sound.state.value.sounds.count { it != null } } == 5 }
        shot("split-done")
        press("Play")
        SystemClock.sleep(700)
        val pad = where("beats B")
        press("Record Samples")
        until("it waits for him") { on { model.groove.state.value.waiting } }
        val stop = where("Stop recording Samples")
        repeat(4) { touch(pad); SystemClock.sleep(420) }
        touch(stop)
        until("it goes round") { tape.playing }
        val taps = on { model.groove.state.value.of(GroovePart.SAMPLES).timing.notes }
        assertTrue("$taps", taps.isNotEmpty() && taps.all { it.note.sound == 2 })
        shot("play-samples")
        press("One sound as a tune")
        SystemClock.sleep(700)
        shot("play-samples-tune")

        press("Add a track")
        SystemClock.sleep(900)
        shot("add-a-track")
        press("Add Bass: another low line")
        until("a second bass") { on { model.groove.state.value.tracks.size } == 6 && on { model.groove.part } == GroovePart.SIXTH }
        on { model.addTrack(GroovePart.LEAD); model.addTrack(GroovePart.SAMPLES) }
        SystemClock.sleep(700)
        shot("eight-tracks")
        arrange()
        shot("arrange-eight")
        on { model.showMixer(true) }
        SystemClock.sleep(700)
        shot("mixer-eight")
        on { model.closeOver() }
        on { model.openSong(SongPart.LENGTH) }
        SystemClock.sleep(900)
        shot("song-length")
        on { model.closeOver(); model.jams.save("Eight") }
        until("saved") { on { model.jams.state.value.open?.name } == "Eight" }
        on { model.jams.startNew() }
        until("five again") { on { model.groove.state.value.tracks.size } == 5 }
        on { model.jams.open(model.jams.state.value.saved.first { it.name == "Eight" }.id) }
        until("all eight are back") { on { model.groove.state.value.tracks.size } == 8 && on { model.groove.state.value.of(GroovePart.SAMPLES).count } == taps.size }
        // The tests after this one begin with nothing left over.
        on { model.jams.delete(model.jams.state.value.saved.first { it.name == "Eight" }.id); model.jams.startNew() }
        until("it is gone") { on { model.jams.state.value.saved.none { it.name == "Eight" } } }
        SystemClock.sleep(3_000)
    }

    @Test
    fun the_groove_is_still_there_the_next_time() {
        until("your last jam") { on { model.jams.state.value.lastJam } != null }
        on { model.jams.takeLastJam() }
        until("the drums are back") { on { model.groove.state.value.of(GroovePart.DRUMS).count } == 6 }
        arrange()
        shot("groove-again")
        press("Play the song")
        shell("dumpsys gfxinfo ${context.packageName} reset")
        SystemClock.sleep(6_000)
        note("frames-groove.txt", frames())
        press("Pause the song")
        on { model.jams.mix(1) }
        until("a mix", 60) { on { model.performances.state.value.fresh } != null }
    }

    private fun beatNow(trim: Int): Double = model.phone.now.let { (System.nanoTime() - it.clock.barOneNanos - trim * 1_000_000L) * it.clock.bpm / 60e9 - it.tape.zeroBeat }

    // ---- 5, with Android's question already answered by the workflow

    @Test
    fun another_app_and_the_mic_can_be_recorded_but_never_tomo_itself() {
        shell("wm size 2449x1848")
        SystemClock.sleep(3_000)
        page(Page.SAMPLE)
        press("Record from another app")
        until("it listens to other apps", 20) { on { model.sound.state.value.catching } != null }
        on { model.phone.post(SetMetronome(true)) } // loud, and from Tomo itself
        SystemClock.sleep(3_000)
        shot("catching-app")
        val heard = on { model.sound.state.value.catching }!!
        val loudest = heard.wave.maxOrNull()
        note("app.txt", "after 3 seconds: ${heard.seconds} s caught, ${heard.silentSeconds} s of silence, loudest $loudest, ticking: ${model.phone.now.metronomeOn}\n")
        assertTrue("Tomo's own click was recorded", heard.wave.all { it < .001f })
        on { model.phone.post(SetMetronome(false)); model.sound.throwAway() }
        SystemClock.sleep(2_000)

        press("Record from the mic")
        until("it listens to the mic") { on { model.sound.state.value.catching } != null }
        shot("waiting-mic")
        on { model.sound.startNow() } // a pretend phone has nothing to hear
        SystemClock.sleep(1_500)
        shot("catching-mic")
        note("mic.txt", on { model.sound.state.value.catching }.toString().take(300) + "\n")
        on { model.sound.throwAway() }
    }

    // ----

    private fun page(page: Page) {
        Log.i("TomoTest", "page: $page")
        on { model.closeSheet(); model.openPage(page) }
        SystemClock.sleep(700)
    }

    private fun arrange() = page(Page.ARRANGE)
    private fun free() = page(Page.PLAY)

    private fun <T> on(what: () -> T): T {
        var result: Result<T>? = null
        here.runOnMainSync { result = runCatching(what) }
        return result!!.getOrThrow()
    }

    private fun until(what: String, seconds: Int = 10, there: () -> Boolean) {
        Log.i("TomoTest", "waiting for: $what")
        val end = SystemClock.elapsedRealtime() + seconds * 1_000L
        while (!there()) {
            if (SystemClock.elapsedRealtime() > end) { shot("waited-in-vain"); throw AssertionError("Waited $seconds seconds for: $what. ${tape.loops.map { it.state }}, ${on { model.ui.value.message to model.sound.state.value.message }}, ${on { model.jams.state.value.message }}") }
            SystemClock.sleep(50)
        }
    }

    private fun shell(command: String) = here.uiAutomation.executeShellCommand(command).close()

    /** How long the app's own part of a picture takes, as Android counts it. */
    private fun frames(): String = ParcelFileDescriptor.AutoCloseInputStream(here.uiAutomation.executeShellCommand("dumpsys gfxinfo ${context.packageName}")).bufferedReader().readLines()
        .filter { line -> listOf("Total frames", "Janky frames:", "50th", "90th", "99th", "Slow UI").any { it in line } }.distinct().joinToString("\n") { it.trim() } + "\n"

    /** How much of the screen is brighter than the night behind it. */
    private fun brightShare(): Double {
        val picture = here.uiAutomation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
        var bright = 0
        for (y in 0 until 60) for (x in 0 until 40) {
            val color = picture.getPixel(x * picture.width / 40, y * picture.height / 60)
            if (maxOf(color shr 16 and 255, color shr 8 and 255, color and 255) > 110) bright++
        }
        return bright / 2_400.0
    }

    /** With a finger, where Android's own reading of the screen says the button is. */
    private fun press(spoken: String) = touch(where(spoken))

    /** The first one on the screen that is so, from the top. */
    private fun find(node: AccessibilityNodeInfo?, so: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (node == null) return null
        if (so(node)) return node
        for (i in 0 until node.childCount) find(node.getChild(i), so)?.let { return it }
        return null
    }

    /** An … at the end stands for whatever else it says. */
    private fun saying(spoken: String): AccessibilityNodeInfo? {
        here.uiAutomation.clearCache()
        return find(here.uiAutomation.rootInActiveWindow) { node ->
            val says = node.contentDescription?.toString()
            says == spoken || spoken.endsWith("…") && says?.startsWith(spoken.dropLast(1)) == true
        }
    }

    /** Scrolls until it is there, as he would when a panel goes on below. */
    private fun reach(spoken: String, back: Boolean = false) {
        val way = if (back) AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        for (i in 1..10) {
            if (saying(spoken) != null) return
            here.uiAutomation.clearCache()
            var top: AccessibilityNodeInfo? = null // the last one lies above the others
            find(here.uiAutomation.rootInActiveWindow) { if (it.isScrollable && it.actionList.any { can -> can.id == way }) top = it; false }
            top?.performAction(way)
            SystemClock.sleep(900)
        }
    }

    private fun where(spoken: String): Rect {
        val at = Rect()
        until("a button that says $spoken", 40) { // the pretend phone draws without a graphics chip, so everything that moves makes it slow
            saying(spoken)?.also { it.getBoundsInScreen(at) } != null
        }
        return at
    }

    /** Long enough to open what is behind it. */
    private fun hold(spoken: String) = touch(where(spoken), 900)

    /** Rests until the hold is there, and only then goes to where it is going. [there] runs while the finger is still down. */
    private fun holdAndSlide(x: Float, y: Float, toX: Float, toY: Float, there: () -> Unit) {
        val began = SystemClock.uptimeMillis()
        fun send(action: Int, atX: Float, atY: Float) {
            val touch = MotionEvent.obtain(began, SystemClock.uptimeMillis(), action, atX, atY, 0)
            touch.source = InputDevice.SOURCE_TOUCHSCREEN
            assertTrue(here.uiAutomation.injectInputEvent(touch, true))
        }
        send(MotionEvent.ACTION_DOWN, x, y)
        SystemClock.sleep(900)
        for (i in 1..10) { send(MotionEvent.ACTION_MOVE, x + (toX - x) * i / 10, y + (toY - y) * i / 10); SystemClock.sleep(50) }
        SystemClock.sleep(600)
        there()
        send(MotionEvent.ACTION_UP, toX, toY)
        SystemClock.sleep(300)
    }

    /** One finger, slowly from here to there. */
    private fun slide(x: Float, from: Float, to: Float, steps: Int = 12) {
        val began = SystemClock.uptimeMillis()
        for (i in 0..steps + 1) {
            val action = when (i) { 0 -> MotionEvent.ACTION_DOWN; steps + 1 -> MotionEvent.ACTION_UP; else -> MotionEvent.ACTION_MOVE }
            val touch = MotionEvent.obtain(began, SystemClock.uptimeMillis(), action, x, from + (to - from) * minOf(i, steps) / steps, 0)
            touch.source = InputDevice.SOURCE_TOUCHSCREEN
            assertTrue(here.uiAutomation.injectInputEvent(touch, true))
            SystemClock.sleep(60)
        }
    }

    /** One finger, from here to there. */
    private fun draw(x: Float, y: Float, toX: Float, toY: Float) {
        val began = SystemClock.uptimeMillis()
        val steps = 14
        for (i in 0..steps + 1) {
            val at = minOf(i, steps) / steps.toFloat()
            val action = if (i == 0) MotionEvent.ACTION_DOWN else if (i > steps) MotionEvent.ACTION_UP else MotionEvent.ACTION_MOVE
            val touch = MotionEvent.obtain(began, SystemClock.uptimeMillis(), action, x + (toX - x) * at, y + (toY - y) * at, 0)
            touch.source = InputDevice.SOURCE_TOUCHSCREEN
            assertTrue(here.uiAutomation.injectInputEvent(touch, true))
            SystemClock.sleep(16)
        }
    }

    private fun touch(at: Rect, ms: Long = 80) {
        val began = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val touch = MotionEvent.obtain(began, SystemClock.uptimeMillis(), action, at.exactCenterX(), at.exactCenterY(), 0)
            touch.source = InputDevice.SOURCE_TOUCHSCREEN
            assertTrue(here.uiAutomation.injectInputEvent(touch, true))
            SystemClock.sleep(if (action == MotionEvent.ACTION_DOWN) ms else 80)
        }
    }

    private val out get() = File(context.getExternalFilesDir(null), "phone").apply { mkdirs() }
    private fun note(name: String, words: String) = File(out, name).writeText(words)
    private fun shot(name: String) {
        Log.i("TomoTest", "picture: $name")
        SystemClock.sleep(400)
        val picture = here.uiAutomation.takeScreenshot() ?: return
        File(out, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    /** One long tone, or so many short ones after each other. */
    private fun wav(rate: Int, beats: Int = 0): ByteArray {
        val frames = rate * 3 / 2
        val bytes = ByteBuffer.allocate(44 + frames * 2).order(ByteOrder.LITTLE_ENDIAN)
        bytes.put("RIFF".toByteArray()).putInt(36 + frames * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        bytes.putInt(rate).putInt(rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(frames * 2)
        for (i in 0 until frames) bytes.putShort((sin(2 * PI * 440 * i / rate) * 12_000 * if (beats == 0) 1.0 else exp(-(i % (frames / beats)) / (rate * .05))).toInt().toShort())
        return bytes.array()
    }
}
