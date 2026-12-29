package com.emilioeh.tomo.data.storage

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
              "schemaVersion": 2,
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
