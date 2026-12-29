package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.FirmwareId
import kotlin.test.Test
import kotlin.test.assertEquals

class FirmwareFinderTest {
    @Test
    fun usb_name_wins() {
        assertEquals(
            Match.Found(FirmwareId.FOMNI, "0.1.0"),
            findFirmware(usbName = "FoMni FM-1", shortIdentity = "FM-1_800", fullIdentity = "FM-1_8000100", remembered = null),
        )
        assertEquals(
            Match.Found(FirmwareId.FM1_OPEN, "14"),
            findFirmware(usbName = "Unknown Device", shortIdentity = "FM-1_8000014", fullIdentity = null, remembered = null),
        )
    }

    @Test
    fun versions() {
        assertEquals(
            Match.Found(FirmwareId.FOMNI, "0.5.1"),
            findFirmware(usbName = "FoMni FM-1", shortIdentity = "FM-1_800", fullIdentity = "FM-1_8000501", remembered = null),
        )
        assertEquals(
            Match.Found(FirmwareId.MELODEE, "1.6.1"),
            findFirmware(usbName = "Melodee FM-1", shortIdentity = "FM-1_91061", fullIdentity = null, remembered = null),
        )
    }

    @Test
    fun same_looking_firmwares_ask() {
        assertEquals(
            Match.Ask(listOf(FirmwareId.SLOOP, FirmwareId.ORBIT, FirmwareId.FELUCCA)),
            findFirmware(usbName = "Felucca", shortIdentity = "FM-1_900", fullIdentity = null, remembered = null),
        )
        assertEquals(
            Match.Found(FirmwareId.ORBIT, null),
            findFirmware(usbName = "Felucca", shortIdentity = "FM-1_900", fullIdentity = null, remembered = FirmwareId.ORBIT),
        )
    }
}
