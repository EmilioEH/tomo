package com.emilioeh.tomo.data.midi

import android.content.Context
import com.emilioeh.tomo.contracts.Fm1Link
import com.emilioeh.tomo.contracts.SettingsStore

/** Single entry point for `app/` to construct the real USB-C MIDI check probe. Close it after each check. */
fun createMidiCheck(context: Context): RealMidiCheck {
    val transport = UsbMidiTransport(context.applicationContext)
    return RealMidiCheck(
        transport = transport,
        ensureStarted = { transport.start() },
        ensureStartedAsync = { transport.startAndAwaitInitialConnection() },
        stopTransport = transport::stop,
        portOpenMsProvider = { transport.portOpenMs },
    )
}

/** Single entry point for `app/` to construct the real USB-C [Fm1Link]. */
fun createFm1Link(context: Context, settings: SettingsStore): Fm1Link =
    RealFm1Link.create(context, settings)
