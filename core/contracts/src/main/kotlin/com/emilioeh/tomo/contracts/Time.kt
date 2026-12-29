package com.emilioeh.tomo.contracts

/** [barOneNanos] is a moment when a Bar 1 Beat 1 is HEARD, so output delay is already in it. */
data class BeatClock(val running: Boolean, val bpm: Double, val barOneNanos: Long)
