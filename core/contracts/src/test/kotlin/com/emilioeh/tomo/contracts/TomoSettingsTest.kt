package com.emilioeh.tomo.contracts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json

class TomoSettingsTest {
    @Test
    fun the_chosen_sound_is_saved() {
        val settings = TomoSettings(previewSound = "MUSIC_BOX")
        val text = Json.encodeToString(TomoSettings.serializer(), settings)
        assertEquals(settings, Json.decodeFromString(TomoSettings.serializer(), text))
    }

    @Test
    fun settings_saved_before_there_was_a_choice_still_open() {
        val old = """{"flashChip":"UC25HQ80","firmwareByUsbName":{"Melodee FM-1":"MELODEE"},"delayTrimMs":{},"xyPresets":{},"sampleKeysChannel":3}"""
        val settings = Json.decodeFromString(TomoSettings.serializer(), old)
        assertEquals("SOFT_PIANO", settings.previewSound)
        assertEquals(3, settings.sampleKeysChannel)
    }
}
