package com.emilioeh.tomo.ui.parts

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.play.StringTouch
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.string
import com.emilioeh.tomo.ui.theme.words
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How wide the strings are, as parts of the room each one has, and how short the last one is. */
data class HarpLook(val thin: Float, val fat: Float, val shortest: Float, val swing: Float)

val PLAY_HARP = HarpLook(thin = .13f, fat = .62f, shortest = .62f, swing = .5f)
/** The strings under the pads leave a corner free above the short ones. */
val PART_HARP = HarpLook(thin = .13f, fat = .62f, shortest = .52f, swing = .5f)
val KID_HARP = HarpLook(thin = .2f, fat = .76f, shortest = .66f, swing = .34f)

/** Strings to slide over. Low notes are left and long. A plucked one swings out and settles. */
@Composable
fun Harp(
    colors: List<Color>,
    /** The color of a string that was just plucked. Null keeps its own. */
    hot: Color?,
    onPluck: (finger: Long, string: Int) -> Unit,
    onUp: (finger: Long) -> Unit,
    modifier: Modifier = Modifier,
    look: HarpLook = PLAY_HARP,
    /** A letter at the foot of each string, where the strings are notes and not a chord. */
    letters: List<String>? = null,
) {
    val measurer = rememberTextMeasurer()
    val count = colors.size
    val touch = remember(count) { StringTouch(count) }
    val pluckedAt = remember(count) { LongArray(count) { NEVER } }
    val way = remember(count) { FloatArray(count) { 1f } }
    val lastOf = remember(count) { mutableMapOf<Long, Int>() }
    var plucks by remember { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(0L) }
    val less = LocalLessMotion.current
    val grain = LocalGrain.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(plucks) {
        if (plucks == 0) return@LaunchedEffect
        // Runs only while something still swings.
        val end = withFrameNanos { it }.also { frame ->
            for (i in pluckedAt.indices) if (pluckedAt[i] == JUST_NOW) pluckedAt[i] = frame
            now = frame
        } + SWING_NANOS
        while (now < end) withFrameNanos { now = it }
    }

    fun pluck(finger: Long, string: Int) {
        val from = lastOf.put(finger, string)
        way[string] = if (from != null && from > string) -1f else 1f
        pluckedAt[string] = JUST_NOW
        plucks++
        onPluck(finger, string)
    }

    Box(
        modifier
            .fingers(
                onTouch = { finger, at, size -> touch.at(finger, at.x / size.width * count).forEach { pluck(finger, it) } },
                onUp = { finger ->
                    touch.up(finger)
                    lastOf -= finger
                    onUp(finger)
                },
            )
            .drawWithCache {
                val room = size.width / count
                fun shape(i: Int, bend: Float, into: Path) = string(
                    x = room * (i + .5f),
                    top = size.height * (1 - look.shortest) * i / (count - 1),
                    foot = size.height,
                    thin = room * look.thin,
                    fat = room * look.fat,
                    bend = bend,
                    into = into,
                )
                val still = List(count) { shape(it, 0f, Path()) }
                val moving = Path()
                val names = letters?.map { measurer.oneLine(it, words((room * .4f / density / fontScale).sp, 800, Tomo.Ink), room * .5f) }
                onDrawBehind {
                    val time = now
                    fun age(i: Int) = when (pluckedAt[i]) {
                        NEVER -> Float.MAX_VALUE
                        JUST_NOW -> 0f
                        else -> (time - pluckedAt[i]) / 1e9f
                    }
                    for (i in 0 until count) if (age(i) >= SWING) print(still[i], colors[i], grain)
                    for (i in 0 until count) {
                        val age = age(i)
                        if (age >= SWING) continue
                        val warm = (1 - age / SWING).let { it * it }
                        val color = if (hot == null) mix(colors[i], Color.White, .25f * warm) else mix(colors[i], hot, warm * 1.6f)
                        if (less) {
                            print(still[i], color, grain)
                            continue
                        }
                        val bend = room * look.swing * way[i] * exp(-age / .2f) * cos(2 * PI.toFloat() * 5.5f * age)
                        // Where it swings back to, as a shadow.
                        if (age > .03f && warm > .25f) drawPath(shape(i, -bend * .8f, moving), mix(color, Tomo.Night, .72f))
                        print(shape(i, bend, moving), color, grain)
                    }
                    names?.forEachIndexed { i, name -> drawWord(name, room * (i + .5f), size.height - room * look.fat * .52f) }
                }
            },
    ) {
        Row(Modifier.fillMaxSize()) {
            for (i in 0 until count) Box(
                Modifier.weight(1f).fillMaxHeight().semantics {
                    role = Role.Button
                    contentDescription = letters?.get(i)?.let { "String ${i + 1}, $it" } ?: "String ${i + 1}"
                    onClick {
                        pluck(pretendFinger(i), i)
                        scope.launch {
                            delay(PRETEND_TAP_MS)
                            onUp(pretendFinger(i))
                        }
                        true
                    }
                },
            )
        }
    }
}

private const val SWING = .75f
private const val SWING_NANOS = 750_000_000L
private const val NEVER = Long.MIN_VALUE
private const val JUST_NOW = Long.MAX_VALUE
