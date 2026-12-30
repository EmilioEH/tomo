package com.emilioeh.tomo.ui.being

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The four colors of one moment. */
class Colors(val left: Color, val right: Color, val both: Color, val sparks: Color)

/**
 * Tomo's colors wander by themselves, slowly and for ever. Nothing he does and nothing the app does changes them.
 * The two stay [NEAREST] to [FARTHEST] degrees apart, so the lens is always the true middle and never turns to mud.
 */
class Hues(private var t: Float = 0f, private val chance: Random = Random.Default) {
    private class Wander(var hue: Float, var wait: Float, val shortest: Float) {
        var to = hue
        var moving = 0f
    }

    private val left = Wander(6f, 6.5f, 6.5f)
    private val right = Wander(162f, 8.2f, 7f)

    fun drift(dt: Float) {
        t += dt
        for (one in listOf(left, right)) {
            one.wait -= dt
            if (one.wait <= 0) {
                one.to = one.hue + (if (chance.nextBoolean()) 1 else -1) * (48 + chance.nextFloat() * 72)
                one.moving = NUDGE
                one.wait = one.shortest + chance.nextFloat() * 5
            }
            if (one.moving > 0) {
                one.moving -= dt
                val much = sin(PI.toFloat() * max(0f, one.moving) / NUDGE)
                one.hue += shortWay(one.hue, one.to) * min(1f, dt * .62f * much)
            }
        }
    }

    /** The hues of the left form, the right form and the lens, in degrees. [still] leaves out the slow waves. */
    fun degrees(still: Boolean = false): Triple<Float, Float, Float> {
        val l = left.hue + if (still) 0f else sin(t * .11f) * 28 + sin(t * .047f + .8f) * 38 - 27 + 27 * exp(-t * .2f)
        val r = right.hue + if (still) 0f else cos(t * .083f) * 32 + sin(t * .061f + 2.1f) * 36
        val apart = NEAREST + (FARTHEST - NEAREST) * (1 - cos((r - l).mod(360f) * RAD)) / 2
        return Triple(l.mod(360f), (l + apart).mod(360f), (l + apart / 2).mod(360f))
    }

    fun colors(still: Boolean = false): Colors {
        val (l, r, o) = degrees(still)
        // Blue is a dark color, so it gets a little more light.
        fun blue(hue: Float) = 8 * max(0f, cos((hue - 245) * RAD)).let { it * it }
        val lightLeft = min(67f, 62 + cos(t * .095f) * 5 + blue(l))
        val lightRight = min(67f, 62 + sin(t * .105f + .9f) * 5 + blue(r))
        val lightBoth = 71 + 11 * max(0f, cos((o - 118) * RAD)).let { it * it }
        return Colors(
            Color.hsl(l, (76 + sin(t * .14f + .4f) * 9) / 100, lightLeft / 100),
            Color.hsl(r, (76 + cos(t * .12f + 1.3f) * 9) / 100, lightRight / 100),
            Color.hsl(o, .88f, lightBoth / 100),
            Color.hsl((o + 150).mod(360f), .78f, .7f),
        )
    }

    companion object {
        const val NEAREST = 72f
        const val FARTHEST = 138f
        private const val NUDGE = 5.5f
        private const val RAD = PI.toFloat() / 180
        private fun shortWay(from: Float, to: Float) = (to - from + 540).mod(360f) - 180
    }
}
