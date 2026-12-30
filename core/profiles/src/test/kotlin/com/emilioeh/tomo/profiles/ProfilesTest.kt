package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProfilesTest {
    @Test
    fun melodee_tips() {
        val tips = Profiles.of(FirmwareId.MELODEE).tips
        assertTrue(tips.containsKey("ROUT") && tips.getValue("ROUT").isNotBlank())
        assertTrue(tips.containsKey("CLK") && tips.getValue("CLK").isNotBlank())
        assertTrue(tips.containsKey("USB VOLUME") && tips.getValue("USB VOLUME").isNotBlank())
    }

    @Test
    fun melodee_part_channels_match_factory_routing() {
        assertEquals(
            mapOf(
                GroovePart.RHYTHM to 1,
                GroovePart.BASS to 2,
                GroovePart.LEAD to 3,
                GroovePart.DRUMS to 4,
            ),
            Profiles.of(FirmwareId.MELODEE).partChannels,
        )
        for (id in FirmwareId.entries) {
            if (id != FirmwareId.MELODEE) {
                assertTrue(Profiles.of(id).partChannels.isEmpty(), "$id should not declare separate Groove part channels yet")
            }
        }
    }

    @Test
    fun every_firmware_is_complete() {
        for (id in FirmwareId.entries) {
            val profile = Profiles.of(id)
            assertEquals(id, profile.id)
            assertTrue(profile.displayName.isNotBlank(), "$id displayName")
            assertEquals(16, profile.whiteKeyLabels.size, "$id whiteKeyLabels")
            assertTrue(profile.whiteKeyLabels.all { it.isNotBlank() }, "$id whiteKeyLabels blank")
            assertEquals(11, profile.blackKeyLabels.size, "$id blackKeyLabels")
            assertTrue(profile.blackKeyLabels.all { it.isNotBlank() }, "$id blackKeyLabels blank")
            assertTrue(profile.pages.isNotEmpty(), "$id pages")
            assertTrue(profile.pages.all { it.isNotBlank() }, "$id page blank")
            for (page in profile.pages) {
                val pageKnobs = profile.knobs.filter { it.page == page }
                assertEquals(4, pageKnobs.size, "$id page $page must have 4 knobs")
                assertEquals(listOf(0, 1, 2, 3), pageKnobs.map { it.slot }.sorted(), "$id page $page slots")
                for (knob in pageKnobs) {
                    assertTrue(knob.id.isNotBlank(), "$id knob id")
                    assertTrue(knob.label.isNotBlank(), "$id knob label")
                }
            }
            assertTrue(profile.buttons.isNotEmpty(), "$id buttons")
            assertTrue(profile.buttons.all { it.printed.isNotBlank() && it.role.isNotBlank() }, "$id button blank")
            assertTrue(profile.tips.isNotEmpty(), "$id tips")
            assertTrue(profile.tips.all { it.key.isNotBlank() && it.value.isNotBlank() }, "$id tip blank")
        }
        assertFalse(Profiles.of(FirmwareId.FOMNI).knobs.any { it.live })
    }
}
