package com.emilioeh.tomo.data.midi

import android.content.Context
import com.emilioeh.tomo.contracts.Fm1Link
import com.emilioeh.tomo.contracts.SettingsStore
import com.emilioeh.tomo.midi.Fm1LinkCore
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Android [Fm1Link] backed by [UsbMidiTransport] and [Fm1LinkCore]. */
class RealFm1Link private constructor(
    private val core: Fm1LinkCore,
) : Fm1Link by core {
    companion object {
        internal fun create(context: Context, settings: SettingsStore): Fm1Link {
            val transport = UsbMidiTransport(context.applicationContext)
            val scheduler = Executors.newSingleThreadScheduledExecutor { runnable ->
                Thread(runnable, "TomoMidiNoteOff").apply { isDaemon = true }
            }
            val core = Fm1LinkCore(
                transport = transport,
                settings = settings,
                startTransport = { transport.start() },
                stopTransport = { transport.stop() },
                scheduleAfter = { delayMs, action ->
                    scheduler.schedule(action, delayMs, TimeUnit.MILLISECONDS)
                },
            )
            return RealFm1Link(core)
        }
    }
}
