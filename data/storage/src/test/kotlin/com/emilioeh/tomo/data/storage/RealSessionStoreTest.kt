package com.emilioeh.tomo.data.storage

import com.emilioeh.tomo.contracts.SessionSummary
import com.emilioeh.tomo.contracts.SongAbout
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.ChordStep
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.Feel
import com.emilioeh.tomo.contracts.GrooveDoc
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.QuantizeTo
import com.emilioeh.tomo.contracts.Quantize
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.KeyPlace
import com.emilioeh.tomo.contracts.MoveDoc
import com.emilioeh.tomo.contracts.OwnKind
import com.emilioeh.tomo.contracts.OwnPad
import com.emilioeh.tomo.contracts.OwnSound
import com.emilioeh.tomo.contracts.PartDoc
import com.emilioeh.tomo.contracts.PartPlayer
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SampleDoc
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.contracts.SessionDoc
import com.emilioeh.tomo.contracts.TrackDoc
import com.emilioeh.tomo.fakes.TonePcmSource
import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.nio.ShortBuffer
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class RealSessionStoreTest {
    private class SimulatedKillError : Error("Simulated process kill")

    private lateinit var rootDir: File
    private lateinit var sessionsDir: File

    @BeforeTest
    fun setUp() {
        rootDir = Files.createTempDirectory("tomo-session-test").toFile()
        sessionsDir = File(rootDir, "sessions")
    }

    @AfterTest
    fun tearDown() {
        rootDir.deleteRecursively()
    }

    @Test
    fun save_then_load_is_identical() = runBlocking {
        val tracks = (0 until 4).map { idx ->
            TrackDoc(
                index = idx,
                pcm = "t$idx",
                bars = 4,
                recordedBpm = 120.0,
                volume = 0.75f + idx * 0.05f,
                muted = idx == 2,
            )
        }
        val samples = (0 until 8).map { slot ->
            SampleDoc(
                slot = slot,
                name = "Sample $slot",
                pcm = "s$slot",
                startFrame = 10,
                endFrame = 900,
                mode = SampleMode.entries[slot % SampleMode.entries.size],
                reversed = slot % 2 == 1,
                normalized = slot % 3 == 0,
            )
        }
        val doc = SessionDoc(
            id = "full-jam",
            name = "Full Jam",
            savedAtEpochMs = 1_700_000_000_000L,
            bpm = 124.5,
            loopBars = 8,
            tracks = tracks,
            samples = samples,
            fx = mapOf("warmth" to 0.4f, "reverb" to 0.3f),
        )

        val pcm = buildMap<String, PcmSource> {
            for (idx in 0 until 4) {
                put("t$idx", TonePcmSource(hz = 220.0 + idx * 55.0, channels = 2, frames = 2_000 + idx * 100))
            }
            for (slot in 0 until 8) {
                val ch = if (slot % 2 == 0) 1 else 2
                put("s$slot", TonePcmSource(hz = 330.0 + slot * 40.0, channels = ch, frames = 1_000 + slot * 50))
            }
        }

        val store = RealSessionStore(sessionsDir)
        assertTrue(store.save(doc, pcm).isSuccess)

        val restarted = RealSessionStore(sessionsDir)
        val loaded = restarted.load("full-jam").getOrThrow()
        assertEquals(doc, loaded.doc)
        assertEquals(pcm.keys, loaded.pcm.keys)

        for ((key, original) in pcm) {
            val loadedSource = loaded.pcm.getValue(key)
            assertTrue(assertIs<DirectPcmSource>(loadedSource).isDirect, "$key must use a direct buffer")
            assertEquals(original.channels, loadedSource.channels)
            assertEquals(original.frames, loadedSource.frames)
            assertContentEquals(readAll(original), readAll(loadedSource))
        }
    }

    @Test
    fun killed_at_any_step_keeps_old_or_new() = runBlocking {
        val oldDoc = simpleDoc(id = "jam", name = "Old", savedAt = 100L, bpm = 110.0)
        val oldPcm = mapOf(
            "t0" to TonePcmSource(hz = 440.0, channels = 2, frames = 1_200),
            "t1" to TonePcmSource(hz = 440.0, channels = 2, frames = 1_200),
        )
        val newDoc = simpleDoc(id = "jam", name = "New", savedAt = 200L, bpm = 130.0)
        val newPcm = mapOf(
            "t0" to TonePcmSource(hz = 880.0, channels = 2, frames = 1_500),
            "t1" to TonePcmSource(hz = 880.0, channels = 2, frames = 1_500),
        )

        // First record every SaveStep emitted during a normal save of NEW.
        val probeDir = File(rootDir, "probe-sessions")
        val recordedSteps = mutableListOf<SaveStep>()
        val probeStore = RealSessionStore(probeDir, onSaveStep = { recordedSteps += it })
        assertTrue(probeStore.save(oldDoc, oldPcm).isSuccess)
        recordedSteps.clear()
        assertTrue(probeStore.save(newDoc, newPcm).isSuccess)
        assertTrue(recordedSteps.isNotEmpty())

        for (stepToKill in recordedSteps) {
            val caseDir = Files.createTempDirectory(rootDir.toPath(), "kill-case-").toFile()
            val setupStore = RealSessionStore(caseDir)
            assertTrue(setupStore.save(oldDoc, oldPcm).isSuccess)

            val crashingStore = RealSessionStore(
                sessionsDir = caseDir,
                onSaveStep = { step -> if (step == stepToKill) throw SimulatedKillError() },
            )
            assertFailsWith<SimulatedKillError> {
                runBlocking { crashingStore.save(newDoc, newPcm) }
            }

            // Restart recovers cleanly to EITHER 100% OLD or 100% NEW, never a mix.
            val recoveredStore = RealSessionStore(caseDir)
            recoveredStore.sessions.first()
            val leftovers = caseDir.listFiles()?.filter {
                it.name.endsWith(".tmp") || it.name.endsWith(".bak") || it.name.endsWith(".del")
            }.orEmpty()
            assertTrue(leftovers.isEmpty(), "Leftover temp/backup folders after $stepToKill: $leftovers")

            val loaded = recoveredStore.load("jam").getOrThrow()
            when (loaded.doc) {
                oldDoc -> {
                    assertContentEquals(readAll(oldPcm.getValue("t0")), readAll(loaded.pcm.getValue("t0")), "Mismatch at $stepToKill")
                    assertContentEquals(readAll(oldPcm.getValue("t1")), readAll(loaded.pcm.getValue("t1")), "Mismatch at $stepToKill")
                }
                newDoc -> {
                    assertContentEquals(readAll(newPcm.getValue("t0")), readAll(loaded.pcm.getValue("t0")), "Mismatch at $stepToKill")
                    assertContentEquals(readAll(newPcm.getValue("t1")), readAll(loaded.pcm.getValue("t1")), "Mismatch at $stepToKill")
                }
                else -> error("Mixed/corrupted doc after killing at $stepToKill: ${loaded.doc}")
            }
        }
    }

    @Test
    fun disk_full_keeps_old_jam() = runBlocking {
        val oldDoc = simpleDoc(id = "jam", name = "Old", savedAt = 100L, bpm = 110.0)
        val oldPcm = mapOf(
            "t0" to TonePcmSource(hz = 440.0, channels = 2, frames = 1_000),
            "t1" to TonePcmSource(hz = 550.0, channels = 2, frames = 1_000),
        )
        val newDoc = simpleDoc(id = "jam", name = "New", savedAt = 200L, bpm = 135.0)
        val newPcm = mapOf(
            "t0" to TonePcmSource(hz = 880.0, channels = 2, frames = 2_000),
            "t1" to TonePcmSource(hz = 990.0, channels = 2, frames = 2_000),
        )

        val setup = RealSessionStore(sessionsDir)
        assertTrue(setup.save(oldDoc, oldPcm).isSuccess)

        var wavsOpened = 0
        val fullStore = RealSessionStore(
            sessionsDir = sessionsDir,
            openOutputStream = { file ->
                if (file.extension == "wav" && ++wavsOpened == 2) {
                    var written = 0
                    object : FilterOutputStream(FileOutputStream(file)) {
                        override fun write(b: ByteArray, off: Int, len: Int) {
                            if (written + len > 1024) {
                                throw IOException("No space left on device")
                            }
                            written += len
                            out.write(b, off, len)
                        }
                    }
                } else {
                    FileOutputStream(file)
                }
            },
        )

        val result = fullStore.save(newDoc, newPcm)
        assertTrue(result.isFailure)
        val msg = result.exceptionOrNull()?.message.orEmpty()
        assertTrue(msg.contains("full", ignoreCase = true), "Expected plain storage-full message, got: $msg")
        assertTrue(msg.contains("safe", ignoreCase = true), "Expected reassurance old jam is safe, got: $msg")

        val leftovers = sessionsDir.listFiles()?.filter { it.name.endsWith(".tmp") || it.name.endsWith(".bak") }.orEmpty()
        assertTrue(leftovers.isEmpty())

        val loaded = fullStore.load("jam").getOrThrow()
        assertEquals(oldDoc, loaded.doc)
        assertContentEquals(readAll(oldPcm.getValue("t0")), readAll(loaded.pcm.getValue("t0")))
        assertContentEquals(readAll(oldPcm.getValue("t1")), readAll(loaded.pcm.getValue("t1")))
    }

    @Test
    fun newer_schema_is_refused_not_damaged() = runBlocking {
        val dir = File(sessionsDir, "future")
        dir.mkdirs()
        val futureJson = """
            {
              "schemaVersion": ${RealSessionStore.CURRENT_SCHEMA_VERSION + 1},
              "id": "future",
              "name": "From Tomorrow",
              "savedAtEpochMs": 999,
              "bpm": 120.0,
              "loopBars": 4,
              "tracks": [],
              "samples": [],
              "fx": {},
              "futureFlag": true
            }
        """.trimIndent()
        val jsonFile = File(dir, "session.json")
        jsonFile.writeText(futureJson, Charsets.UTF_8)
        val originalBytes = jsonFile.readBytes()

        val store = RealSessionStore(sessionsDir)
        assertTrue(store.sessions.first().isEmpty())

        val result = store.load("future")
        assertTrue(result.isFailure)
        val error = assertIs<UnsupportedSchemaException>(result.exceptionOrNull())
        assertTrue(error.message!!.contains("newer version", ignoreCase = true))
        assertContentEquals(originalBytes, jsonFile.readBytes())
    }

    @Test
    fun missing_or_short_wav_loads_the_rest() = runBlocking {
        val doc = SessionDoc(
            id = "partial",
            name = "Partial",
            savedAtEpochMs = 500L,
            bpm = 120.0,
            loopBars = 4,
            tracks = listOf(
                TrackDoc(0, "t0", 4, 120.0, 1f, false),
                TrackDoc(1, "t1", 4, 120.0, 1f, false),
                TrackDoc(2, "t2", 4, 120.0, 1f, false),
            ),
            samples = listOf(
                SampleDoc(0, "Voice", "s0", 0, 500, SampleMode.ONE_SHOT, false, false),
            ),
            fx = emptyMap(),
        )
        val t0 = TonePcmSource(hz = 220.0, channels = 2, frames = 800)
        val t1 = TonePcmSource(hz = 330.0, channels = 2, frames = 800)
        val t2 = TonePcmSource(hz = 440.0, channels = 2, frames = 800)
        val s0 = TonePcmSource(hz = 660.0, channels = 1, frames = 500)

        val store = RealSessionStore(sessionsDir)
        assertTrue(store.save(doc, mapOf("t0" to t0, "t1" to t1, "t2" to t2, "s0" to s0)).isSuccess)

        val dir = File(sessionsDir, "partial")
        assertTrue(File(dir, "t1.wav").delete())
        val t2File = File(dir, "t2.wav")
        val t2Bytes = t2File.readBytes()
        t2File.writeBytes(t2Bytes.copyOf(t2Bytes.size / 2))

        val loaded = store.load("partial").getOrThrow()
        assertEquals(setOf("t0", "s0"), loaded.pcm.keys)
        assertContentEquals(readAll(t0), readAll(loaded.pcm.getValue("t0")))
        assertContentEquals(readAll(s0), readAll(loaded.pcm.getValue("s0")))

        val warning = assertNotNull(store.lastLoadWarning.value)
        assertEquals(listOf("t1", "t2"), warning.missingKeys)
        assertTrue("t1" in warning.message)
        assertTrue("t2" in warning.message)
    }

    @Test
    fun ids_cannot_leave_the_folder() = runBlocking {
        sessionsDir.mkdirs()
        val canary = File(rootDir, "x")
        canary.writeText("untouched", Charsets.UTF_8)

        val store = RealSessionStore(sessionsDir)
        val badIds = listOf("../x", "..", ".", "a/b", "/tmp/evil", "")
        for (badId in badIds) {
            val doc = simpleDoc(id = badId, name = "Bad", savedAt = 1L, bpm = 120.0).copy(tracks = emptyList())
            assertTrue(store.save(doc, emptyMap()).isFailure, "save should refuse id '$badId'")
            assertTrue(store.load(badId).isFailure, "load should refuse id '$badId'")
            assertTrue(store.delete(badId).isFailure, "delete should refuse id '$badId'")
        }

        val badKeyDoc = SessionDoc(
            id = "good",
            name = "Bad Key",
            savedAtEpochMs = 1L,
            bpm = 120.0,
            loopBars = 4,
            tracks = listOf(TrackDoc(0, "../evil", 4, 120.0, 1f, false)),
            samples = emptyList(),
            fx = emptyMap(),
        )
        assertTrue(store.save(badKeyDoc, mapOf("../evil" to TonePcmSource(440.0, 2, 100))).isFailure)
        assertEquals("untouched", canary.readText(Charsets.UTF_8))
    }

    @Test
    fun last_jam_is_hidden_from_the_list() = runBlocking {
        val store = RealSessionStore(sessionsDir)
        val tone = TonePcmSource(hz = 440.0, channels = 2, frames = 256)

        assertTrue(store.save(simpleDoc("old", "Old", 1L, 120.0), mapOf("t0" to tone, "t1" to tone)).isSuccess)
        assertTrue(store.save(simpleDoc("new", "New", 3L, 120.0), mapOf("t0" to tone, "t1" to tone)).isSuccess)
        val lastJamDoc = simpleDoc("last-jam", "Last Jam", 9L, 120.0)
        assertTrue(store.save(lastJamDoc, mapOf("t0" to tone, "t1" to tone)).isSuccess)

        assertEquals(listOf("new", "old"), store.sessions.first().map { it.id })

        val loadedLastJam = store.load("last-jam").getOrThrow()
        assertEquals(lastJamDoc, loadedLastJam.doc)
        assertContentEquals(readAll(tone), readAll(loadedLastJam.pcm.getValue("t0")))
    }

    @Test
    fun four_64_second_tracks_save_under_32_MB_of_heap() = runBlocking {
        val frames = 64 * WavFile.SAMPLE_RATE // 3,072,000 stereo frames (~12.29 MB WAV each)
        val doc = SessionDoc(
            id = "long-jam",
            name = "Long Jam",
            savedAtEpochMs = 1L,
            bpm = 60.0,
            loopBars = 16,
            tracks = (0 until 4).map { TrackDoc(it, "t$it", 16, 60.0, 1f, false) },
            samples = emptyList(),
            fx = emptyMap(),
        )

        val runtime = Runtime.getRuntime()
        System.gc()
        Thread.sleep(50L)
        val usedBefore = runtime.totalMemory() - runtime.freeMemory()
        var peakUsed = usedBefore

        fun sampleHeap() {
            val used = runtime.totalMemory() - runtime.freeMemory()
            if (used > peakUsed) peakUsed = used
        }

        val pcm = (0 until 4).associate { idx ->
            val backing = TonePcmSource(hz = 220.0 + idx * 55.0, channels = 2, frames = frames)
            "t$idx" to object : PcmSource {
                override val channels = backing.channels
                override val frames = backing.frames
                private var reads = 0
                override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
                    if (++reads % 64 == 0) sampleHeap()
                    return backing.read(startFrame, dest, frameCount)
                }
            }
        }

        val store = RealSessionStore(sessionsDir)
        assertTrue(store.save(doc, pcm).isSuccess)
        sampleHeap()

        val heapDeltaBytes = peakUsed - usedBefore
        val limitBytes = 32L * 1024 * 1024
        assertTrue(
            heapDeltaBytes < limitBytes,
            "Expected heap delta < 32 MiB, got ${heapDeltaBytes / (1024 * 1024)} MiB",
        )

        val expectedWavBytes = 44L + frames.toLong() * 2 * 2
        for (idx in 0 until 4) {
            val wavFile = File(sessionsDir, "long-jam/t$idx.wav")
            assertEquals(expectedWavBytes, wavFile.length())
        }
    }

    @Test
    fun groove_jam_saves_as_schema_2_and_round_trips_with_null_pcm_tracks() = runBlocking {
        val exactBeat = 2.6666666666666665 + 0.0137
        val groove = GrooveDoc(
            key = JamKey(root = 9, minor = true),
            letter = 1,
            parts = listOf(
                PartDoc(
                    part = GroovePart.DRUMS,
                    patterns = listOf(
                        GroovePattern(
                            bars = 2,
                            takes = listOf(
                                GrooveTake(
                                    notes = listOf(GrooveNote(beat = 0.0, beats = 0.25, velocity = 112, drum = DrumVoice.KICK)),
                                    feel = Feel.AS_PLAYED,
                                    tapped = true,
                                ),
                            ),
                            beatsInThrees = listOf(3),
                        ),
                    ),
                ),
                PartDoc(
                    part = GroovePart.BASS,
                    player = PartPlayer.FM1,
                    patterns = listOf(
                        GroovePattern(),
                        GroovePattern(
                            bars = 4,
                            takes = listOf(
                                GrooveTake(
                                    notes = listOf(GrooveNote(beat = exactBeat, beats = 0.5, velocity = 98, place = KeyPlace(0, -1))),
                                    feel = Feel.SWUNG,
                                ),
                            ),
                        ),
                    ),
                ),
                PartDoc(
                    part = GroovePart.RHYTHM,
                    patterns = listOf(
                        GroovePattern(
                            bars = 2,
                            takes = listOf(
                                GrooveTake(
                                    notes = listOf(
                                        GrooveNote(beat = 0.0, beats = 2.0, velocity = 86, place = KeyPlace(3), chord = ChordQuality.SEVENTH),
                                    ),
                                    feel = Feel.A_LITTLE_TIGHTER,
                                ),
                            ),
                        ),
                    ),
                ),
                PartDoc(
                    part = GroovePart.LEAD,
                    sound = "BRIGHT_WHISTLE",
                    patterns = listOf(
                        GroovePattern(),
                        GroovePattern(),
                        GroovePattern(),
                        GroovePattern(
                            bars = 1,
                            takes = listOf(
                                GrooveTake(
                                    notes = listOf(GrooveNote(beat = 1.3333333333333333, beats = 0.25, velocity = 100, place = KeyPlace(6, 1, halfUp = true))),
                                    feel = Feel.TIGHT,
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val doc = SessionDoc(
            schemaVersion = 1, // deliberately pass default 1; store must bump to 2 when groove != null
            id = "groove-jam",
            name = "Groove Jam",
            savedAtEpochMs = 1_800_000_000_000L,
            bpm = 112.0,
            loopBars = 4,
            tracks = listOf(
                TrackDoc(0, pcm = null, bars = 0, recordedBpm = 112.0, volume = 0.9f, muted = false),
                TrackDoc(1, pcm = null, bars = 0, recordedBpm = 112.0, volume = 0.8f, muted = true),
                TrackDoc(2, pcm = null, bars = 0, recordedBpm = 112.0, volume = 0.7f, muted = false),
                TrackDoc(3, pcm = "track-4", bars = 2, recordedBpm = 112.0, volume = 0.85f, muted = false),
            ),
            samples = emptyList(),
            fx = mapOf("warmth" to 0.3f),
            groove = groove,
        )
        val wav = TonePcmSource(hz = 440.0, channels = 2, frames = 1_600)

        val store = RealSessionStore(sessionsDir)
        assertTrue(store.save(doc, mapOf("track-4" to wav)).isSuccess)

        val rawJson = File(sessionsDir, "groove-jam/session.json").readText(Charsets.UTF_8)
        assertTrue(Regex("\"schemaVersion\"\\s*:\\s*2").containsMatchIn(rawJson), "Expected schemaVersion 2 in:\n$rawJson")
        assertEquals(listOf("groove-jam"), store.sessions.first().map { it.id })

        val restarted = RealSessionStore(sessionsDir)
        val loaded = restarted.load("groove-jam").getOrThrow()
        assertEquals(doc.copy(schemaVersion = 2), loaded.doc)
        assertEquals(setOf("track-4"), loaded.pcm.keys)
        assertContentEquals(readAll(wav), readAll(loaded.pcm.getValue("track-4")))
        assertNull(restarted.lastLoadWarning.value)
    }

    /** Builds up to 17 know 3 at most, and would drop these or fail to read them. */
    @Test
    fun flavors_tracks_that_follow_and_moves_save_as_schema_4() = runBlocking {
        val plain = simpleDoc(id = "jam", name = "Jam", savedAt = 100L, bpm = 96.0)
        val pcm = mapOf("t0" to TonePcmSource(hz = 220.0, channels = 2, frames = 512), "t1" to TonePcmSource(hz = 220.0, channels = 2, frames = 512))
        fun rhythm(chord: ChordQuality) = GrooveDoc(
            parts = listOf(PartDoc(GroovePart.RHYTHM, patterns = listOf(GroovePattern(takes = listOf(GrooveTake(listOf(GrooveNote(0.0, 1.0, place = KeyPlace(0, 0), chord = chord)), on = listOf(0, 0, 4, 4, 5, 5, 16, 16))))))),
        )
        val jams = listOf(
            4 to plain.copy(groove = rhythm(ChordQuality.SUS)),
            4 to plain.copy(groove = rhythm(ChordQuality.MINOR_SIXTH)),
            4 to plain.copy(fx = plain.fx + ("chords.follow" to 1f)),
            4 to plain.copy(moves = listOf(MoveDoc("level.1", 4, listOf(-1f, .25f, .5f, 1f)))),
            2 to plain.copy(groove = rhythm(ChordQuality.MINOR_SEVENTH)),
        )
        for ((version, doc) in jams) {
            assertTrue(RealSessionStore(sessionsDir).save(doc, pcm).isSuccess)
            assertEquals(doc.copy(schemaVersion = version), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc)
        }
    }

    /** Builds up to 21 know 4 at most, and would play such a jam wrong. One that uses none of it stays what it was. */
    @Test
    fun step_sizes_octaves_and_swing_save_as_schema_5() = runBlocking {
        val plain = simpleDoc(id = "jam", name = "Jam", savedAt = 100L, bpm = 96.0)
        val pcm = mapOf("t0" to TonePcmSource(hz = 220.0, channels = 2, frames = 512), "t1" to TonePcmSource(hz = 220.0, channels = 2, frames = 512))
        val swung = GroovePattern(takes = listOf(GrooveTake(listOf(GrooveNote(0.5, 0.25, place = KeyPlace(0, -2))), feel = Feel.SWUNG)))
        fun groove(swing: Double = .6, squares: Int = 4, octave: Int = 0) = GrooveDoc(parts = listOf(PartDoc(GroovePart.BASS, patterns = listOf(swung), squares = squares, octave = octave)), swing = swing)
        val jams = listOf(2 to groove(), 5 to groove(squares = 3), 5 to groove(octave = -1), 5 to groove(swing = .66), 5 to groove(swing = .5))
        for ((version, groove) in jams) {
            val doc = plain.copy(groove = groove)
            assertTrue(RealSessionStore(sessionsDir).save(doc, pcm).isSuccess)
            assertEquals(doc.copy(schemaVersion = version), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc)
        }
        // A jam from before says nothing of them, and is what it was.
        val file = sessionsDir.walkTopDown().first { it.name == "session.json" }
        file.writeText(file.readText().replace(Regex(",\\s*\"squares\"\\s*:\\s*4,\\s*\"octave\"\\s*:\\s*0"), "").replace(Regex(",\\s*\"swing\"\\s*:\\s*[.0-9]+"), "").replace(Regex("(\"schemaVersion\"\\s*:\\s*)5"), "$12"))
        assertTrue(listOf("swing", "squares").none { it in file.readText() })
        assertEquals(groove(), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc.groove)
    }

    /** Builds up to 24 know 5 at most, and would lose the song without a word. Taking it out gives the jam back to them. */
    @Test
    fun a_song_saves_as_schema_6_and_jams_from_before_open_as_they_were() = runBlocking {
        val plain = simpleDoc(id = "jam", name = "Jam", savedAt = 100L, bpm = 96.0)
        val tone = TonePcmSource(hz = 220.0, channels = 2, frames = 512)
        val pcm = mapOf("t0" to tone, "t1" to tone)
        fun bass(like: GroovePart? = null, squares: Int = 4) = GrooveDoc(
            parts = listOf(PartDoc(if (like == null) GroovePart.BASS else GroovePart.SIXTH, patterns = List(4) { GroovePattern(takes = listOf(GrooveTake(listOf(GrooveNote(it.toDouble(), .5, place = KeyPlace(it)))))) }, like = like, squares = squares)),
        )
        val before = mapOf(
            1 to plain,
            2 to plain.copy(groove = bass()),
            3 to plain.copy(groove = bass(like = GroovePart.BASS)),
            4 to plain.copy(groove = bass(), moves = listOf(MoveDoc("level.1", 4, listOf(-1f, .25f, .5f, 1f)))),
            5 to plain.copy(groove = bass(squares = 3)),
        )
        val store = RealSessionStore(sessionsDir)
        fun file() = sessionsDir.walkTopDown().first { it.name == "session.json" }
        for ((version, doc) in before) {
            if (version > 1) {
                val song = doc.copy(groove = doc.groove!!.copy(song = listOf(0, 0, 1, 0, 3)))
                assertTrue(store.save(song, pcm).isSuccess)
                assertEquals(song.copy(schemaVersion = 6), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc)
            }
            assertTrue(store.save(doc, pcm).isSuccess)
            assertEquals(doc.copy(schemaVersion = version), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc, "without the song it is what it was")
            // The file as an older build wrote it says nothing of songs.
            file().writeText(file().readText().replace(Regex(",\\s*\"song\"\\s*:\\s*\\[\\s*]"), ""))
            assertTrue("song" !in file().readText())
            assertEquals(doc.copy(schemaVersion = version), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc)
        }
    }

    /** Older builds know less. Each of the three new things says so, and without them a jam is what it was. */
    @Test
    fun chords_that_leave_the_key_save_as_schema_9() = runBlocking {
        val plain = simpleDoc(id = "jam", name = "Jam", savedAt = 100L, bpm = 96.0)
        val tone = TonePcmSource(hz = 220.0, channels = 2, frames = 512)
        val pcm = mapOf("t0" to tone, "t1" to tone)
        val steps = listOf(ChordStep(0, ChordQuality.SIXTH_NINTH, 8), ChordStep(1, ChordQuality.SEVENTH_SHARP_ELEVENTH), ChordStep(7, ChordQuality.ALTERED, 2), ChordStep(7, ChordQuality.SEVENTH_FLAT_NINTH, 2))
        fun rhythm(chord: ChordQuality = ChordQuality.MINOR, over: List<ChordStep> = emptyList(), chords: List<ChordStep> = emptyList(), song: List<Int> = emptyList()) = plain.copy(
            groove = GrooveDoc(parts = listOf(PartDoc(GroovePart.RHYTHM, patterns = listOf(GroovePattern(takes = listOf(GrooveTake(listOf(GrooveNote(.0, .5, place = KeyPlace(1), chord = chord)), over = over, overMinor = over.isNotEmpty())))))), chords = chords, song = song),
        )
        val store = RealSessionStore(sessionsDir)
        fun file() = sessionsDir.walkTopDown().first { it.name == "session.json" }
        for ((version, doc) in listOf(
            2 to rhythm(), 4 to rhythm(ChordQuality.MINOR_SUS), 6 to rhythm(song = listOf(0, 1)),
            9 to rhythm(chords = steps), 9 to rhythm(over = steps), 9 to rhythm(ChordQuality.MINOR_SEVENTH_NINTH), 9 to rhythm(chords = steps, song = listOf(0, 1)),
            // Together with what 8 brought it is still 9.
            9 to rhythm(chords = steps).let { doc -> doc.copy(groove = doc.groove!!.copy(parts = doc.groove!!.parts.map { it.copy(name = "Whale song") })) },
            9 to rhythm(over = steps).copy(samples = listOf(SampleDoc(1, "Bell", "t1", 0, 512, SampleMode.ONE_SHOT, reversed = false, normalized = false, pitchCents = -350))),
        )) {
            assertTrue(store.save(doc, pcm).isSuccess)
            assertEquals(doc.copy(schemaVersion = version), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc)
            if (version == 9) continue
            // The file as an older build wrote it says nothing of them.
            file().writeText(file().readText().replace(Regex(",\\s*\"over\"\\s*:\\s*\\[\\s*]"), "").replace(Regex(",\\s*\"overMinor\"\\s*:\\s*false"), "").replace(Regex(",\\s*\"chords\"\\s*:\\s*\\[\\s*]"), ""))
            assertTrue("over" !in file().readText() && "chords" !in file().readText())
            assertEquals(doc.copy(schemaVersion = version), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc)
        }
    }

    /** Builds up to 31 know 11 at most, and would put every track back into the middle. */
    @Test
    fun a_track_to_the_left_saves_as_schema_12_and_the_middle_as_before() = runBlocking {
        val plain = simpleDoc(id = "jam", name = "Jam", savedAt = 100L, bpm = 96.0)
        val tone = TonePcmSource(hz = 220.0, channels = 2, frames = 512)
        val pcm = mapOf("t0" to tone, "t1" to tone)
        for ((version, doc) in listOf(
            12 to plain.copy(fx = mapOf("track.5.pan" to 0f)), 12 to plain.copy(fx = mapOf("track.0.pan" to .8f), about = SongAbout("Me")),
            12 to plain.copy(moves = listOf(MoveDoc("track.1.pan", 4, listOf(0f, 1f)))),
            1 to plain.copy(fx = mapOf("track.5.pan" to .5f)), 1 to plain,
        )) {
            assertTrue(RealSessionStore(sessionsDir).save(doc, pcm).isSuccess)
            assertEquals(doc.copy(schemaVersion = version), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc)
        }
    }

    /** Builds up to 32 know 12 at most, and would play such a track as he played it. Without Quantize a song is what it was. */
    @Test
    fun a_quantized_track_saves_as_schema_13_and_songs_from_before_open_as_they_were() = runBlocking {
        val plain = simpleDoc(id = "jam", name = "Jam", savedAt = 100L, bpm = 96.0)
        val tone = TonePcmSource(hz = 220.0, channels = 2, frames = 512)
        val pcm = mapOf("t0" to tone, "t1" to tone)
        fun file() = sessionsDir.walkTopDown().first { it.name == "session.json" }
        val bass = PartDoc(GroovePart.BASS, patterns = listOf(GroovePattern(takes = listOf(GrooveTake(listOf(GrooveNote(.53, .25, place = KeyPlace(0))), feel = Feel.TIGHT)))))
        val left = mapOf("track.1.pan" to .2f)
        for (quantize in listOf(Quantize(QuantizeTo.OFF), Quantize(QuantizeTo.AUTO, strength = 50), Quantize(QuantizeTo.EIGHTH, triplets = true, strength = 80))) {
            val doc = plain.copy(fx = left, groove = GrooveDoc(parts = listOf(bass.copy(quantize = quantize))))
            assertTrue(RealSessionStore(sessionsDir).save(doc, pcm).isSuccess)
            assertEquals(doc.copy(schemaVersion = 13), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc)
        }
        for ((version, doc) in listOf(2 to plain.copy(groove = GrooveDoc(parts = listOf(bass))), 12 to plain.copy(fx = left, groove = GrooveDoc(parts = listOf(bass))))) {
            assertTrue(RealSessionStore(sessionsDir).save(doc, pcm).isSuccess)
            // As an older build wrote it: it says nothing of it.
            file().writeText(file().readText().replace(Regex(",\\s*\"quantize\"\\s*:\\s*null"), ""))
            assertTrue("quantize" !in file().readText())
            assertEquals(doc.copy(schemaVersion = version), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc)
        }
    }

    /** Builds from before know 7 at most, and would lose a name, or play a sound as high as it was recorded. */
    @Test
    fun names_and_moved_sounds_save_as_schema_8_and_only_those() = runBlocking {
        val plain = simpleDoc(id = "jam", name = "Jam", savedAt = 100L, bpm = 96.0)
        val tone = TonePcmSource(hz = 220.0, channels = 2, frames = 512)
        val pcm = mapOf("t0" to tone, "t1" to tone)
        val sound = SampleDoc(1, "Bell", "t1", 0, 512, SampleMode.ONE_SHOT, reversed = false, normalized = false)
        val bass = PartDoc(GroovePart.BASS, patterns = List(4) { GroovePattern(takes = listOf(GrooveTake(listOf(GrooveNote(it.toDouble(), .5, place = KeyPlace(it)))))) })
        val before = plain.copy(samples = listOf(sound), groove = GrooveDoc(parts = listOf(bass)))
        val store = RealSessionStore(sessionsDir)
        fun file() = sessionsDir.walkTopDown().first { it.name == "session.json" }
        for (new in listOf(before.copy(groove = GrooveDoc(parts = listOf(bass.copy(name = "Whale song")))), before.copy(samples = listOf(sound.copy(pitchCents = -350))), before.copy(samples = listOf(sound.copy(pitchCents = 1_200, keepsLength = true))))) {
            assertTrue(store.save(new, pcm).isSuccess)
            assertEquals(new.copy(schemaVersion = 8), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc)
            assertTrue(store.save(before, pcm).isSuccess)
            assertEquals(before.copy(schemaVersion = 2), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc, "without them it is what it was")
        }
        // The file as an older build wrote it knows neither.
        file().writeText(file().readText().replace(Regex(",\\s*\"name\"\\s*:\\s*null"), "").replace(Regex(",\\s*\"(pitchCents|keepsLength)\"\\s*:\\s*(0|false)"), ""))
        file().readText().let { assertTrue("pitchCents" !in it && "keepsLength" !in it) }
        assertEquals(before.copy(schemaVersion = 2), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc)
    }

    /** Builds up to 25 know 6 at most, and would play the plain sound. A jam keeps all of what he made, also what this build cannot play. */
    @Test
    fun distortion_and_sounds_he_made_save_as_schema_7_and_his_kits_as_10() = runBlocking {
        val plain = simpleDoc(id = "jam", name = "Jam", savedAt = 100L, bpm = 96.0)
        val tone = TonePcmSource(hz = 220.0, channels = 2, frames = 512)
        val pcm = mapOf("t0" to tone, "t1" to tone, "own-1" to tone)
        val shaped = OwnSound(like = GroovePart.BASS, sound = "ACID", shape = mapOf("bright" to .2f, "from tomorrow" to 1f))
        val kit = OwnSound("own-5", OwnKind.KIT, "Mine", GroovePart.DRUMS, "JAZZ_KIT", pads = listOf(OwnPad(DrumVoice.KICK, sample = SampleDoc(0, "Door", "own-1", 0, 512, SampleMode.ONE_SHOT, false, false))))
        fun groove(part: GroovePart, own: OwnSound?) = GrooveDoc(parts = listOf(PartDoc(part, sound = "ACID", own = own)))
        val jams = listOf(
            7 to plain.copy(groove = groove(GroovePart.BASS, shaped)),
            // Builds that know 9 keep a kit but play only the one it began from, so they say that the song is newer.
            10 to plain.copy(groove = groove(GroovePart.DRUMS, kit)),
            // With a word about it as well, the newer of the two counts.
            11 to plain.copy(groove = groove(GroovePart.DRUMS, kit), about = SongAbout(note = "His own door")),
            7 to plain.copy(fx = mapOf("track.5.dirt" to .1f)),
            7 to plain.copy(fx = mapOf("dirt" to 1f)),
            7 to plain.copy(moves = listOf(MoveDoc("track.1.dirt", 4, listOf(0f, 1f)))),
            1 to plain.copy(fx = mapOf("dirt" to 0f, "track.5.dirt" to 0f, "track.5.dirtKind" to .2f)),
            2 to plain.copy(groove = groove(GroovePart.BASS, null)),
        )
        for ((version, doc) in jams) {
            assertTrue(RealSessionStore(sessionsDir).save(doc, pcm).isSuccess)
            val back = RealSessionStore(sessionsDir).load("jam").getOrThrow()
            assertEquals(doc.copy(schemaVersion = version), back.doc)
            assertTrue("own-1" in back.pcm)
        }
        // Words about a song with his kit leave the kit and its recording as they were.
        val withKit = jams.first { it.first == 10 }.second
        RealSessionStore(sessionsDir).apply { save(withKit, pcm).getOrThrow(); describe("jam", "Other", SongAbout("Me")).getOrThrow() }
        RealSessionStore(sessionsDir).load("jam").getOrThrow().let { back ->
            assertEquals(withKit.copy(name = "Other", about = SongAbout("Me"), schemaVersion = 11), back.doc)
            assertTrue("own-1" in back.pcm)
        }
        val file = sessionsDir.walkTopDown().first { it.name == "session.json" }
        // Whoever wrote it, no number is where it cannot be.
        assertTrue(RealSessionStore(sessionsDir).save(plain.copy(groove = groove(GroovePart.BASS, shaped.copy(shape = mapOf("bright" to 9f, "start" to Float.NaN)))), pcm).isSuccess)
        assertEquals(mapOf("bright" to 1f), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc.groove!!.parts.single().own!!.shape)
        file.writeText(file.readText().replace(Regex("\"bright\"\\s*:\\s*1.0"), "\"bright\": -4"))
        assertEquals(mapOf("bright" to 0f), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc.groove!!.parts.single().own!!.shape)
        // A jam from before says nothing of it.
        assertTrue(RealSessionStore(sessionsDir).save(jams.last().second, pcm).isSuccess)
        file.writeText(file.readText().replace(Regex(",\\s*\"own\"\\s*:\\s*null"), ""))
        assertTrue("\"own\"" !in file.readText())
        assertEquals(groove(GroovePart.BASS, null), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc.groove)
    }

    /** Builds 13 and 14 know 2 at most. They have to say that a jam is newer, and not lose a track without a word. */
    @Test
    fun whatever_older_builds_do_not_know_saves_as_schema_3() = runBlocking {
        val plain = simpleDoc(id = "jam", name = "Jam", savedAt = 100L, bpm = 96.0)
        val tone = TonePcmSource(hz = 220.0, channels = 2, frames = 512)
        val pcm = mapOf("t0" to tone, "t1" to tone)
        val fifthLoop = TrackDoc(4, pcm = "t0", bars = 2, recordedBpm = 96.0, volume = 0.8f, muted = false)
        val ninthSound = SampleDoc(8, "Nine", "t1", 0, 512, SampleMode.ONE_SHOT, reversed = false, normalized = false)
        fun groove(vararg parts: PartDoc) = GrooveDoc(parts = parts.toList())
        val hisNote = GroovePattern(takes = listOf(GrooveTake(listOf(GrooveNote(0.0, 0.25, sound = 2)))))
        val jams = mapOf(
            "a recording on a fifth track" to plain.copy(tracks = plain.tracks + fifthLoop),
            "a ninth sound" to plain.copy(samples = listOf(ninthSound)),
            "a Samples track" to plain.copy(groove = groove(PartDoc(GroovePart.SAMPLES, patterns = listOf(hisNote)))),
            "a track he added" to plain.copy(groove = groove(PartDoc(GroovePart.SIXTH, like = GroovePart.BASS))),
        )
        for ((what, doc) in jams) {
            val store = RealSessionStore(sessionsDir)
            assertTrue(store.save(doc, pcm).isSuccess, what)
            assertEquals(doc.copy(schemaVersion = 3), RealSessionStore(sessionsDir).load("jam").getOrThrow().doc, what)
        }
    }

    @Test
    fun recordings_only_jam_saves_as_schema_1() = runBlocking {
        val doc = simpleDoc(id = "tape-only", name = "Tape Only", savedAt = 100L, bpm = 96.0)
        val tone = TonePcmSource(hz = 220.0, channels = 2, frames = 512)
        val store = RealSessionStore(sessionsDir)
        assertTrue(store.save(doc, mapOf("t0" to tone, "t1" to tone)).isSuccess)

        val rawJson = File(sessionsDir, "tape-only/session.json").readText(Charsets.UTF_8)
        assertTrue(Regex("\"schemaVersion\"\\s*:\\s*1").containsMatchIn(rawJson), "Expected schemaVersion 1 in:\n$rawJson")
        val loaded = RealSessionStore(sessionsDir).load("tape-only").getOrThrow()
        assertEquals(1, loaded.doc.schemaVersion)
        assertNull(loaded.doc.groove)
    }

    @Test
    fun pre_groove_schema_1_json_still_opens_with_null_groove() = runBlocking {
        val dir = File(sessionsDir, "legacy")
        dir.mkdirs()
        File(dir, "session.json").writeText(
            """
            {
              "schemaVersion": 1,
              "id": "legacy",
              "name": "Legacy Jam",
              "savedAtEpochMs": 42,
              "bpm": 92.0,
              "loopBars": 4,
              "tracks": [],
              "samples": [],
              "fx": {"warmth": 0.5}
            }
            """.trimIndent(),
            Charsets.UTF_8,
        )

        val store = RealSessionStore(sessionsDir)
        assertEquals(listOf("legacy"), store.sessions.first().map { it.id })
        val loaded = store.load("legacy").getOrThrow()
        assertEquals(1, loaded.doc.schemaVersion)
        assertEquals("Legacy Jam", loaded.doc.name)
        assertNull(loaded.doc.groove)
    }

    @Test
    fun crash_during_groove_save_keeps_old_or_new() = runBlocking {
        val oldDoc = simpleDoc(id = "jam", name = "Old Tape", savedAt = 100L, bpm = 110.0)
        val oldPcm = mapOf(
            "t0" to TonePcmSource(hz = 440.0, channels = 2, frames = 800),
            "t1" to TonePcmSource(hz = 550.0, channels = 2, frames = 800),
        )
        val newGroove = GrooveDoc(
            key = JamKey(root = 5, minor = false),
            letter = 0,
            parts = listOf(
                PartDoc(
                    GroovePart.DRUMS,
                    patterns = listOf(
                        GroovePattern(
                            bars = 1,
                            takes = listOf(GrooveTake(listOf(GrooveNote(0.0, 0.25, 100, drum = DrumVoice.KICK)), tapped = true)),
                        ),
                    ),
                ),
            ),
        )
        val newDoc = SessionDoc(
            schemaVersion = 2,
            id = "jam",
            name = "New Groove",
            savedAtEpochMs = 200L,
            bpm = 124.0,
            loopBars = 4,
            tracks = listOf(TrackDoc(0, pcm = null, bars = 0, recordedBpm = 124.0, volume = 0.8f, muted = false)),
            samples = emptyList(),
            fx = emptyMap(),
            groove = newGroove,
        )

        val probeDir = File(rootDir, "groove-probe")
        val steps = mutableListOf<SaveStep>()
        val probe = RealSessionStore(probeDir, onSaveStep = { steps += it })
        assertTrue(probe.save(oldDoc, oldPcm).isSuccess)
        steps.clear()
        assertTrue(probe.save(newDoc, emptyMap()).isSuccess)
        assertTrue(steps.isNotEmpty())

        for (stepToKill in steps) {
            val caseDir = Files.createTempDirectory(rootDir.toPath(), "groove-kill-").toFile()
            assertTrue(RealSessionStore(caseDir).save(oldDoc, oldPcm).isSuccess)

            val crashing = RealSessionStore(
                sessionsDir = caseDir,
                onSaveStep = { step -> if (step == stepToKill) throw SimulatedKillError() },
            )
            assertFailsWith<SimulatedKillError> {
                runBlocking { crashing.save(newDoc, emptyMap()) }
            }

            val loaded = RealSessionStore(caseDir).load("jam").getOrThrow()
            when (loaded.doc) {
                oldDoc -> {
                    assertContentEquals(readAll(oldPcm.getValue("t0")), readAll(loaded.pcm.getValue("t0")), "Mismatch at $stepToKill")
                    assertContentEquals(readAll(oldPcm.getValue("t1")), readAll(loaded.pcm.getValue("t1")), "Mismatch at $stepToKill")
                }
                newDoc -> assertTrue(loaded.pcm.isEmpty(), "Leftover WAVs at $stepToKill")
                else -> error("Mixed/corrupted doc after killing at $stepToKill: ${loaded.doc}")
            }
        }
    }

    private fun simpleDoc(id: String, name: String, savedAt: Long, bpm: Double) = SessionDoc(
        id = id,
        name = name,
        savedAtEpochMs = savedAt,
        bpm = bpm,
        loopBars = 4,
        tracks = listOf(
            TrackDoc(0, "t0", 4, bpm, 1f, false),
            TrackDoc(1, "t1", 4, bpm, 0.8f, false),
        ),
        samples = emptyList(),
        fx = emptyMap(),
    )

    @Test
    fun name_artist_and_note_change_without_the_music() = runBlocking<Unit> {
        val doc = SessionDoc(
            id = "jam", name = "Old", savedAtEpochMs = 5, bpm = 120.0, loopBars = 4,
            tracks = listOf(TrackDoc(1, "track-2", 4, 120.0, .8f, false)), samples = emptyList(), fx = emptyMap(),
            groove = GrooveDoc(key = JamKey(7), song = listOf(0, 1, 0)),
        )
        val steps = ArrayList<SaveStep>()
        val store = RealSessionStore(sessionsDir, onSaveStep = { steps += it })
        assertTrue(store.save(doc, mapOf("track-2" to TonePcmSource(440.0, 2, 1_600))).isSuccess)
        assertEquals(6, store.load("jam").getOrThrow().doc.schemaVersion)
        val sound = File(sessionsDir, "jam/track-2.wav").lastModified()
        steps.clear()

        val about = SongAbout("Mo", "Two\nlines")
        assertTrue(store.describe("jam", "New", about).isSuccess)
        assertEquals(emptyList(), steps, "it is no whole save")
        assertEquals(sound, File(sessionsDir, "jam/track-2.wav").lastModified())
        for (one in listOf(store, RealSessionStore(sessionsDir))) {
            val back = one.load("jam").getOrThrow()
            assertEquals(doc.copy(name = "New", about = about, schemaVersion = 11), back.doc)
            assertEquals(setOf("track-2"), back.pcm.keys)
            val shown = one.sessions.first().single()
            assertEquals(SessionSummary("jam", "New", 5, 120.0, JamKey(7), 24, listOf(GroovePart.BASS), "Mo", "Two\nlines"), shown)
        }
        assertEquals(setOf("session.json", "track-2.wav"), File(sessionsDir, "jam").list()!!.toSet())

        // A full phone keeps the old words.
        val full = RealSessionStore(sessionsDir, openOutputStream = { throw IOException("ENOSPC (No space left on device)") })
        assertTrue(full.describe("jam", "Newer", null).isFailure)
        assertEquals("New", RealSessionStore(sessionsDir).load("jam").getOrThrow().doc.name)
        assertTrue(store.describe("gone", "x", null).isFailure)
        assertTrue(store.describe("../jam", "x", null).isFailure)
    }

    private fun readAll(source: PcmSource, blockFrames: Int = 256): ShortArray {
        val dest = ShortBuffer.allocate(source.frames * source.channels)
        var at = 0
        while (at < source.frames) {
            val got = source.read(at, dest, minOf(blockFrames, source.frames - at))
            check(got > 0) { "stopped early at $at of ${source.frames}" }
            at += got
        }
        return dest.array()
    }
}
