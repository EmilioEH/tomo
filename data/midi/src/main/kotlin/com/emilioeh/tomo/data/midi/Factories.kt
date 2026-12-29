package com.emilioeh.tomo.data.midi

import android.content.Context
import com.emilioeh.tomo.contracts.MidiCheck

/** Single entry point for `app/` to construct the real USB-C MIDI check probe. */
fun createMidiCheck(context: Context): MidiCheck {
    val transport = UsbMidiTransport(context.applicationContext)
    return RealMidiCheck(
        transport = transport,
        ensureStarted = { transport.start() },
        ensureStartedAsync = { transport.startAndAwaitInitialConnection() },
        portOpenMsProvider = { transport.portOpenMs },
    )
}
