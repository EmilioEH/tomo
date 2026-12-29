package com.emilioeh.tomo.data.storage

import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.contracts.TomoSettings
import com.emilioeh.tomo.contracts.XyPreset
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class RealSettingsStoreTest {
    private lateinit var tempDir: File

    @BeforeTest
    fun setUp() {
        tempDir = Files.createTempDirectory("tomo-settings-test").toFile()
    }

    @AfterTest
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun defaults_when_empty() = runBlocking {
        val store = RealSettingsStore(tempDir)
        assertEquals(TomoSettings(), store.settings.first())
    }

    @Test
    fun survives_restart() = runBlocking {
        val expected = TomoSettings(
            flashChip = "P25Q80",
            firmwareByUsbName = mapOf("Felucca" to "SLOOP", "FoMni FM-1" to "FOMNI"),
            delayTrimMs = mapOf(OutputRoute.SPEAKER to -12, OutputRoute.BLUETOOTH to 45),
            xyPresets = mapOf("MELODEE" to listOf(XyPreset("Warm", "cutoff", "res"))),
            sampleKeysChannel = 3,
        )

        val first = RealSettingsStore(tempDir)
        first.update { expected }

        val second = RealSettingsStore(tempDir)
        assertEquals(expected, second.settings.first())
    }

    @Test
    fun damaged_file_gives_defaults_and_keeps_a_copy() = runBlocking {
        val badContent = "{not valid json"
        File(tempDir, "settings.json").writeText(badContent, Charsets.UTF_8)

        val store = RealSettingsStore(tempDir, clockEpochMs = { 1700000000000L })
        assertEquals(TomoSettings(), store.settings.first())

        val backups = tempDir.listFiles()?.filter { it.name.startsWith("settings.damaged-") }.orEmpty()
        assertEquals(1, backups.size)
        assertEquals(badContent, backups.single().readText(Charsets.UTF_8))

        // Restarting without changes should not pile up extra damaged copies.
        val restarted = RealSettingsStore(tempDir, clockEpochMs = { 1700000000001L })
        assertEquals(TomoSettings(), restarted.settings.first())
        val backupsAfterRestart = tempDir.listFiles()?.filter { it.name.startsWith("settings.damaged-") }.orEmpty()
        assertEquals(1, backupsAfterRestart.size)
    }

    @Test
    fun two_updates_at_once_both_land() = runBlocking {
        val store = RealSettingsStore(tempDir)

        coroutineScope {
            val jobs = (0 until 20).map { idx ->
                async(Dispatchers.Default) {
                    store.update { old ->
                        old.copy(firmwareByUsbName = old.firmwareByUsbName + ("dev-$idx" to "MELODEE"))
                    }
                }
            }
            jobs.awaitAll()
        }

        val expectedMap = (0 until 20).associate { "dev-$it" to "MELODEE" }
        assertEquals(expectedMap, store.settings.first().firmwareByUsbName)

        val restarted = RealSettingsStore(tempDir)
        assertEquals(expectedMap, restarted.settings.first().firmwareByUsbName)
    }

    @Test
    fun trim_is_clamped() = runBlocking {
        val store = RealSettingsStore(tempDir)
        store.update {
            it.copy(
                delayTrimMs = mapOf(
                    OutputRoute.SPEAKER to 200,
                    OutputRoute.OTHER to -81,
                    OutputRoute.FM1_RETURN to 80,
                    OutputRoute.BLUETOOTH to -80,
                ),
            )
        }

        val expected = mapOf(
            OutputRoute.SPEAKER to 80,
            OutputRoute.OTHER to -80,
            OutputRoute.FM1_RETURN to 80,
            OutputRoute.BLUETOOTH to -80,
        )
        assertEquals(expected, store.settings.first().delayTrimMs)

        // Values outside -80..80 edited directly on disk are also clamped on load.
        File(tempDir, "settings.json").writeText(
            """{"delayTrimMs":{"SPEAKER":150,"BLUETOOTH":-120}}""",
            Charsets.UTF_8,
        )
        val reloaded = RealSettingsStore(tempDir)
        assertEquals(
            mapOf(OutputRoute.SPEAKER to 80, OutputRoute.BLUETOOTH to -80),
            reloaded.settings.first().delayTrimMs,
        )
        assertTrue(File(tempDir, "settings.json").exists())
    }
}
