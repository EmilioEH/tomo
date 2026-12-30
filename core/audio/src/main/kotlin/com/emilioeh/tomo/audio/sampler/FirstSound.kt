package com.emilioeh.tomo.audio.sampler

/**
 * Notices when something begins. It knows how loud it already was, so neither a noisy room nor a note that still rings
 * counts, only something clearly louder. Makes no objects, so any thread may use it, one at a time.
 */
class FirstSound private constructor(private val least: Float, private val louder: Float, private val settle: Int, private val follow: Float) {
    private var usual = 1f
    private var looks = 0

    /** [loud] is the loudest moment since the last look, from 0 to 1. True once it has begun. */
    fun hears(loud: Float): Boolean {
        if (looks == 0 && loud == 0f && settle > 0) return false // a mic that is still waking up
        val began = looks >= settle && loud > maxOf(least, minOf(usual * louder, ALWAYS))
        usual = if (looks == 0 || (follow == 0f && loud < usual)) loud else usual + (loud - usual) * follow
        looks++
        return began
    }

    fun restart() {
        usual = 1f
        looks = 0
    }

    companion object {
        /** This loud, it counts whatever was there before. */
        private const val ALWAYS = .12f

        /** Through the mic, looking every 5 ms. In the first quarter of a second nothing counts: tapping the button makes a noise too. */
        fun throughTheMic() = FirstSound(least = .012f, louder = 3f, settle = 50, follow = .03f)

        /** From another app. There silence is really silent, so anything counts. */
        fun fromAnApp() = FirstSound(least = 8 / 32_768f, louder = 0f, settle = 0, follow = 0f)

        /** What he plays in Tomo or on the FM-1. A note that rings out only gets softer, so the softest it was is the mark. */
        internal fun played() = FirstSound(least = .01f, louder = 2f, settle = 0, follow = 0f)
    }
}
