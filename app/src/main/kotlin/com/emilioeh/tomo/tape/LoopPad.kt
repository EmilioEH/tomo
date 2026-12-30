package com.emilioeh.tomo.tape

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.audio.tape.LoopSnapshot
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.LocalLessMotion
import com.emilioeh.tomo.ui.theme.Side
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.glyph
import com.emilioeh.tomo.ui.theme.iconOutline
import com.emilioeh.tomo.ui.theme.iconPair
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.pebble
import com.emilioeh.tomo.ui.theme.print
import com.emilioeh.tomo.ui.theme.toPath
import com.emilioeh.tomo.ui.theme.toPaths
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

fun loopWord(state: LoopState): String = when (state) {
    LoopState.EMPTY -> "Tap to record"
    LoopState.WAITING -> "Get ready"
    LoopState.RECORDING -> "Recording"
    LoopState.PLAYING -> "Playing"
    LoopState.MUTED -> "Muted"
    LoopState.SAVING -> "Saving"
    LoopState.NO_ROOM -> "No room"
}

/** One big loop pad with shape + word for every [LoopState] (`docs/design/source/parts.js`). */
@Composable
fun LoopPad(
    index: Int,
    loop: LoopSnapshot,
    selected: Boolean,
    fm1Ready: Boolean,
    beat: State<Float>,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val word = loopWord(loop.state)
    val grain = LocalGrain.current
    val less = LocalLessMotion.current
    val moment = remember(index) { index * 5.3f + 1f }
    val spoken = buildString {
        append("Loop ${index + 1}, $word")
        if (loop.bars > 0) append(", ${loop.bars} bars")
        if (selected) append(", selected")
    }
    val shapeSize: Dp = if (compact) 48.dp else 112.dp

    val gap = when (loop.state) {
        LoopState.WAITING -> 0.85f
        LoopState.RECORDING -> 0.25f
        else -> 0f
    }
    val pairPaths = remember(moment, gap) { iconPair(moment, gap).toPaths() }
    val soloSide = if (loop.hasFm1 && !loop.hasPhone) Side.RIGHT else Side.LEFT
    val soloPath = remember(moment, soloSide) { iconOutline(soloSide, moment).toPath() }

    val leftColor = when {
        loop.hasFm1 && !loop.hasPhone -> null
        else -> Tomo.Coral
    }
    val rightColor = when {
        loop.hasPhone && !loop.hasFm1 -> null
        !loop.hasPhone && !loop.hasFm1 && !fm1Ready -> null
        else -> Tomo.Mint
    }
    val soloColor = leftColor ?: rightColor ?: Tomo.Coral

    Pressable(
        onClick = onTap,
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .padding(if (compact) 2.dp else 4.dp),
        spoken = spoken,
        state = word,
    ) {
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val ring = pebble(if (index % 2 == 0) Side.LEFT else Side.RIGHT, moment, size.width / 2f, size.height / 2f, size.width * 0.96f, size.height * 0.96f)
                    if (selected && !compact) {
                        drawPath(ring, Tomo.Panel)
                        drawPath(ring, Tomo.hot(fm1Ready), style = Stroke(2.5.dp.toPx()))
                    } else if (!compact) {
                        drawPath(ring, Tomo.Panel.copy(alpha = 0.65f))
                    }
                },
        )
        Column(
            modifier = Modifier.padding(horizontal = if (compact) 4.dp else 10.dp, vertical = if (compact) 4.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp),
        ) {
            Box(
                Modifier
                    .size(shapeSize)
                    .drawBehind {
                        val s = minOf(size.width, size.height)
                        val k = s / 256f * 1.15f
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val isSolo = leftColor == null || rightColor == null
                        val pulse = if (!less && loop.state == LoopState.RECORDING && beat.value >= 0f) {
                            1f + 0.04f * sin(beat.value * Math.PI).toFloat()
                        } else {
                            1f
                        }

                        when (loop.state) {
                            LoopState.EMPTY, LoopState.NO_ROOM -> {
                                val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                                val strokeColor = if (loop.state == LoopState.NO_ROOM) Tomo.Coral else mix(Tomo.QuietText, Tomo.Night, 0.45f)
                                translate(cx, cy) {
                                    androidx.compose.ui.graphics.drawscope.scale(k, Offset.Zero) {
                                        translate(-128f, -128f) {
                                            if (isSolo) {
                                                drawPath(soloPath, strokeColor, style = Stroke(6f / k * 0.45f, pathEffect = dash))
                                            } else {
                                                drawPath(pairPaths.left, strokeColor, style = Stroke(6f / k * 0.45f, pathEffect = dash))
                                                drawPath(pairPaths.right, strokeColor, style = Stroke(6f / k * 0.45f, pathEffect = dash))
                                            }
                                        }
                                    }
                                }
                                if (loop.state == LoopState.EMPTY) {
                                    glyph(Glyph.PLUS, cx, cy, s * 0.28f, Tomo.Text, Tomo.Night)
                                }
                            }
                            LoopState.WAITING -> {
                                val dimL = mix(Tomo.Coral, Tomo.Night, 0.65f)
                                val dimR = mix(Tomo.Mint, Tomo.Night, 0.65f)
                                translate(cx, cy) {
                                    androidx.compose.ui.graphics.drawscope.scale(k * 0.85f, Offset.Zero) {
                                        translate(-128f, -128f) {
                                            if (isSolo) {
                                                print(soloPath, mix(soloColor, Tomo.Night, 0.65f))
                                            } else {
                                                print(pairPaths, dimL, dimR, mix(Tomo.Gold, Tomo.Night, 0.65f))
                                            }
                                        }
                                    }
                                }
                            }
                            LoopState.MUTED -> {
                                val dimL = mix(Tomo.Coral, Tomo.Night, 0.58f)
                                val dimR = mix(Tomo.Mint, Tomo.Night, 0.58f)
                                translate(cx, cy + s * 0.14f) {
                                    androidx.compose.ui.graphics.drawscope.scale(k * 1.06f, k * 0.56f, Offset.Zero) {
                                        translate(-128f, -128f) {
                                            if (isSolo) {
                                                print(soloPath, mix(soloColor, Tomo.Night, 0.58f))
                                            } else {
                                                print(pairPaths, dimL, dimR, mix(Tomo.Gold, Tomo.Night, 0.58f))
                                            }
                                        }
                                    }
                                }
                                drawLoopWave(loop.peaks, cx, cy + s * 0.14f, s * 0.56f, s, flat = true)
                            }
                            LoopState.SAVING -> {
                                translate(cx, cy) {
                                    androidx.compose.ui.graphics.drawscope.scale(k * 0.92f, Offset.Zero) {
                                        translate(-128f, -128f) {
                                            if (isSolo) {
                                                print(soloPath, mix(soloColor, Tomo.Night, 0.45f))
                                            } else {
                                                print(pairPaths, mix(Tomo.Coral, Tomo.Night, 0.45f), mix(Tomo.Mint, Tomo.Night, 0.45f), mix(Tomo.Gold, Tomo.Night, 0.45f))
                                            }
                                        }
                                    }
                                }
                            }
                            LoopState.RECORDING, LoopState.PLAYING -> {
                                translate(cx, cy) {
                                    androidx.compose.ui.graphics.drawscope.scale(k * pulse, Offset.Zero) {
                                        translate(-128f, -128f) {
                                            if (isSolo) {
                                                print(soloPath, soloColor, grain)
                                            } else {
                                                print(pairPaths, Tomo.Coral, Tomo.Mint, Tomo.Gold, grain)
                                            }
                                        }
                                    }
                                }
                                drawLoopWave(loop.peaks, cx, cy, s * 0.58f, s, flat = false)
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (loop.state == LoopState.WAITING) {
                    val countdown = if (beat.value >= 0f) (4 - (beat.value.toInt() % 4)).coerceIn(1, 4) else 4
                    Line("$countdown", if (compact) 18.sp else 34.sp, 900, color = Tomo.Text)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when (loop.state) {
                    LoopState.PLAYING -> GlyphIcon(Glyph.PLAY, if (compact) 11.dp else 14.dp, Tomo.Text)
                    LoopState.MUTED -> GlyphIcon(Glyph.MUTE, if (compact) 11.dp else 14.dp, Tomo.QuietText)
                    LoopState.RECORDING -> Spacer(
                        Modifier
                            .size(if (compact) 8.dp else 10.dp)
                            .drawBehind { drawCircle(Tomo.Coral) },
                    )
                    else -> Unit
                }
                Line(
                    if (compact) "${index + 1}" else word,
                    if (compact) 12.sp else 16.sp,
                    700,
                    color = if (loop.state == LoopState.MUTED || loop.state == LoopState.EMPTY) Tomo.QuietText else Tomo.Text,
                )
            }
            if (!compact) {
                val sub = if (loop.bars > 0) "Track ${index + 1} · ${loop.bars} bars" else "Track ${index + 1}"
                Line(sub, 13.sp, 500, color = Tomo.QuietText)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLoopWave(
    peaks: FloatArray?,
    cx: Float,
    cy: Float,
    waveW: Float,
    boxSize: Float,
    flat: Boolean,
) {
    val count = 13
    val x0 = cx - waveW / 2f
    val barW = waveW / count * 0.56f
    for (i in 0 until count) {
        val sample = if (peaks != null && peaks.isNotEmpty()) {
            peaks[(i * peaks.size / count).coerceIn(0, peaks.lastIndex)]
        } else {
            0.25f + 0.5f * abs(sin(i * 1.7f) * cos(i * 0.6f))
        }
        val h = if (flat) boxSize * 0.03f else boxSize * (0.06f + 0.24f * sample.coerceIn(0f, 1f))
        val bx = x0 + i.toFloat() / (count - 1) * waveW - barW / 2f
        drawRoundRect(
            color = Tomo.Ink,
            topLeft = Offset(bx, cy - h / 2f),
            size = Size(barW, maxOf(h, barW)),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            alpha = if (flat) 0.55f else 0.9f,
        )
    }
}
