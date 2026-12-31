package com.emilioeh.tomo.ui

import com.emilioeh.tomo.contracts.LinkState

/** The FM-1 link in a name and a second line. */
fun LinkState.inWords(narrow: Boolean): Pair<String, String> = when (this) {
    LinkState.Unplugged -> "No FM-1" to if (narrow) "On your phone" else "Playing on your phone"
    is LinkState.Connecting -> "Plugging in" to if (narrow) "One moment" else "Asking who it is"
    is LinkState.AskWhichFirmware -> "Which FM-1?" to "Tap to choose"
    is LinkState.Ready -> profile.displayName to "Plugged in"
    is LinkState.Failed -> "FM-1 trouble" to "Tap to see why"
}
