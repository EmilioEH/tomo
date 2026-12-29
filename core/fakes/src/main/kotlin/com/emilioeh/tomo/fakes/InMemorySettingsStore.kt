package com.emilioeh.tomo.fakes

import com.emilioeh.tomo.contracts.SettingsStore
import com.emilioeh.tomo.contracts.TomoSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Forgets everything when the app closes. */
class InMemorySettingsStore(initial: TomoSettings = TomoSettings()) : SettingsStore {
    private val current = MutableStateFlow(initial)
    override val settings: Flow<TomoSettings> = current

    override suspend fun update(change: (TomoSettings) -> TomoSettings) = current.update { old ->
        val new = change(old)
        new.copy(delayTrimMs = new.delayTrimMs.mapValues { (_, ms) -> ms.coerceIn(-80, 80) })
    }
}
