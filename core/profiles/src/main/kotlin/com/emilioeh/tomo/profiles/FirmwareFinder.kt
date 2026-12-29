package com.emilioeh.tomo.profiles

import com.emilioeh.tomo.contracts.FirmwareId

sealed interface Match {
    data class Found(val id: FirmwareId, val version: String?) : Match
    data class Ask(val choices: List<FirmwareId>) : Match
}

private val FELUCCA_FAMILY = listOf(FirmwareId.SLOOP, FirmwareId.ORBIT, FirmwareId.FELUCCA)
private val ALL_KNOWN_FIRMWARES = listOf(
    FirmwareId.FOMNI,
    FirmwareId.MELODEE,
    FirmwareId.SLOOP,
    FirmwareId.ORBIT,
    FirmwareId.FELUCCA,
    FirmwareId.LOOM8,
    FirmwareId.JAN3000,
    FirmwareId.STOCK_V15,
    FirmwareId.STOCK_V16,
    FirmwareId.FM1_OPEN,
)

private val FM1_OPEN_80000 = Regex("""^FM-1_80000(\d{2})$""")
private val FM1_OPEN_COMMUNITY = Regex("""^FM1_COMMUNITY_(\d+)$""")
private val FOMNI_FULL = Regex("""^FM-1_8(\d{2})(\d{2})(\d{2})$""")
private val MELODEE_ID = Regex("""^FM-1_9(\d)(\d{2})(\d)$""")
private val LOOM_FULL = Regex("""^FM-1_(?:10|16)(\d{2})(\d{2})(\d{2})$""")
private val FELUCCA_NEWER = Regex("""^FM-1_91\d$""")

/**
 * Matches a connected FM-1 firmware by USB product name first, then identity string (brief Section 2).
 * Tests `FM-1_80000xx` (FM1 Open) before FoMni-1's `FM-1_8XXYYZZ`.
 */
fun findFirmware(
    usbName: String,
    shortIdentity: String?,
    fullIdentity: String?,
    remembered: FirmwareId?,
): Match {
    val name = usbName.trim()
    val effective = fullIdentity?.takeIf { it.isNotBlank() } ?: shortIdentity?.takeIf { it.isNotBlank() }

    // 1. Check USB product name first.
    when {
        name.equals("FoMni FM-1", ignoreCase = true) -> {
            return Match.Found(FirmwareId.FOMNI, parseFomniVersion(effective))
        }
        name.equals("Melodee FM-1", ignoreCase = true) -> {
            return Match.Found(FirmwareId.MELODEE, parseMelodeeVersion(effective))
        }
        name.equals("LOOM-8 FM-1", ignoreCase = true) || name.equals("LOOM-8 SD FM-1", ignoreCase = true) -> {
            return Match.Found(FirmwareId.LOOM8, parseLoomVersion(effective))
        }
        name.equals("Felucca", ignoreCase = true) -> {
            return when {
                effective == "FM-1_953" -> Match.Found(FirmwareId.JAN3000, null)
                effective != null && FELUCCA_NEWER.matches(effective) -> Match.Found(FirmwareId.FELUCCA, null)
                remembered in FELUCCA_FAMILY -> Match.Found(checkNotNull(remembered), null)
                else -> Match.Ask(FELUCCA_FAMILY)
            }
        }
    }

    // 2. Fall back to identity string (checking FM1 Open before FoMni-1).
    if (effective != null) {
        if (effective == "FM1_OFFICIAL_OPEN") {
            return Match.Found(FirmwareId.FM1_OPEN, null)
        }
        FM1_OPEN_COMMUNITY.matchEntire(effective)?.let {
            return Match.Found(FirmwareId.FM1_OPEN, it.groupValues[1])
        }
        FM1_OPEN_80000.matchEntire(effective)?.let {
            return Match.Found(FirmwareId.FM1_OPEN, it.groupValues[1].toInt().toString())
        }
        if (effective == "FM-1_800") {
            return Match.Found(FirmwareId.FOMNI, null)
        }
        parseFomniVersion(effective)?.let { version ->
            return Match.Found(FirmwareId.FOMNI, version)
        }
        parseMelodeeVersion(effective)?.let { version ->
            return Match.Found(FirmwareId.MELODEE, version)
        }
        if (effective == "FM-1_1000") {
            return Match.Found(FirmwareId.LOOM8, null)
        }
        parseLoomVersion(effective)?.let { version ->
            return Match.Found(FirmwareId.LOOM8, version)
        }
        when (effective) {
            "FM-1_953" -> return Match.Found(FirmwareId.JAN3000, null)
            "FM-1_900" -> {
                return if (remembered in FELUCCA_FAMILY) {
                    Match.Found(checkNotNull(remembered), null)
                } else {
                    Match.Ask(FELUCCA_FAMILY)
                }
            }
            "FM-1_015" -> return Match.Found(FirmwareId.STOCK_V15, "15")
            "FM-1_016" -> return Match.Found(FirmwareId.STOCK_V16, "16")
        }
        if (FELUCCA_NEWER.matches(effective)) {
            return Match.Found(FirmwareId.FELUCCA, null)
        }
    }

    // 3. Unknown name & identity: honor remembered choice, otherwise ask.
    return if (remembered != null && remembered != FirmwareId.UNKNOWN) {
        Match.Found(remembered, null)
    } else {
        Match.Ask(ALL_KNOWN_FIRMWARES)
    }
}

private fun parseFomniVersion(identity: String?): String? {
    val match = identity?.let { FOMNI_FULL.matchEntire(it) } ?: return null
    val major = match.groupValues[1].toInt()
    val minor = match.groupValues[2].toInt()
    val patch = match.groupValues[3].toInt()
    if (major == 0 && minor == 0) return null // FM-1_80000xx belongs to FM1 Open
    return "$major.$minor.$patch"
}

private fun parseMelodeeVersion(identity: String?): String? {
    val match = identity?.let { MELODEE_ID.matchEntire(it) } ?: return null
    val major = match.groupValues[1].toInt()
    val minor = match.groupValues[2].toInt()
    val patch = match.groupValues[3].toInt()
    return "$major.$minor.$patch"
}

private fun parseLoomVersion(identity: String?): String? {
    val match = identity?.let { LOOM_FULL.matchEntire(it) } ?: return null
    val major = match.groupValues[1].toInt()
    val minor = match.groupValues[2].toInt()
    val patch = match.groupValues[3].toInt()
    return "$major.$minor.$patch"
}
