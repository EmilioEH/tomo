package com.emilioeh.tomo.contracts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json

class SessionDocTest {
    @Test
    fun session_doc_json_round_trip() {
        val doc = SessionDoc(
            id = "jam-1",
            name = "Rainy \"day\" 🎹",
            savedAtEpochMs = 1_800_000_000_123,
            bpm = 92.5,
            loopBars = 4,
            tracks = listOf(
                TrackDoc(index = 0, pcm = "track-0", bars = 4, recordedBpm = 92.5, volume = 0.8f, muted = false),
                TrackDoc(index = 1, pcm = null, bars = 8, recordedBpm = 120.0, volume = 1f, muted = true),
            ),
            samples = listOf(
                SampleDoc(2, "Voice", "sample-2", 480, 48_000, SampleMode.GATE, reversed = true, normalized = false),
            ),
            fx = mapOf("warmth" to 0.25f, "reverb" to 0f),
        )

        val text = Json.encodeToString(SessionDoc.serializer(), doc)

        assertEquals(doc, Json.decodeFromString(SessionDoc.serializer(), text))
    }

    @Test
    fun settings_json_round_trip() {
        val settings = TomoSettings(
            firmwareByUsbName = mapOf("Felucca" to FirmwareId.SLOOP.name),
            delayTrimMs = mapOf(OutputRoute.SPEAKER to -12, OutputRoute.BLUETOOTH to 80),
            xyPresets = mapOf(FirmwareId.MELODEE.name to listOf(XyPreset("Wobble", "cutoff", "resonance"))),
            sampleKeysChannel = 3,
        )

        val text = Json.encodeToString(TomoSettings.serializer(), settings)

        assertEquals(settings, Json.decodeFromString(TomoSettings.serializer(), text))
        assertEquals(TomoSettings(), Json.decodeFromString(TomoSettings.serializer(), "{}"))
    }
}
