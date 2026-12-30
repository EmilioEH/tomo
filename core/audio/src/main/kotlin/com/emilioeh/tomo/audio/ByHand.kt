package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.tape.Helper

/**
 * The real engine for tests of the screens: it goes by the clock it is given and does its helper's work at once, so that
 * a test comes out the same every time. Nothing in the app uses it.
 */
fun engineByHand(nanos: () -> Long): TomoAudioEngine = KotlinDspEngine(
    SoundCharacter.SOFT_PIANO,
    NanoClock(nanos),
    helper = { work ->
        object : Helper {
            override fun prepare() = Unit
            override fun wake() = work()
        }
    },
)
