package com.emilioeh.tomo.check

import com.emilioeh.tomo.contracts.MidiCheck
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.data.audio.CaptureOwner
import com.emilioeh.tomo.audio.check.GapResult
import com.emilioeh.tomo.data.audio.DelayCheck
import com.emilioeh.tomo.data.audio.LongRunCheck
import com.emilioeh.tomo.data.audio.PhoneCheckReport
import com.emilioeh.tomo.data.audio.SoundCheck
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class FakeSoundCheck : SoundCheck {
    override val report = MutableStateFlow(PhoneCheckReport())
    val listenedTo = mutableListOf<CaptureOwner>()

    override suspend fun speakerToMic() {
        delay(12_000)
        report.update { it.copy(speakerToMic = DelayCheck(41.26, 0.8, 35.0, 20, 20)) }
    }

    override suspend fun notesToFm1(midi: MidiCheck) {
        delay(12_000)
        report.update { it.copy(noteToFm1Sound = DelayCheck(17.5, 2.1, 10.0, 19, 20, missed = listOf(1))) }
    }

    override suspend fun longRun(listenTo: CaptureOwner, seconds: Int) {
        listenedTo += listenTo
        for (second in 1..seconds) {
            delay(1_000)
            report.update { it.copy(longRun = LongRunCheck(second, seconds, 0, 3.2, OutputRoute.SPEAKER, null, listenTo, 1, 402.4, GapResult(1, 10.2, 402.4, 0.8, 3.1, 14.9, 0.2), 6)) }
        }
    }

    override fun forget() {
        report.value = PhoneCheckReport()
    }
}
