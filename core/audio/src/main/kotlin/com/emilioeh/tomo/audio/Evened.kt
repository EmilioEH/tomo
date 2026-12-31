package com.emilioeh.tomo.audio

import com.emilioeh.tomo.audio.groove.PartSound
import kotlin.math.pow

/**
 * What keeps a sound about as loud as it was while he shapes it. Measured for each sound with its sliders at a quarter, at
 * three quarters and at both ends, in tenths of a dB, and in between it is a straight line. Shorter notes and softer starts may
 * be softer, as they are on an instrument.
 */
internal object Evened {
    /** For one with notes. The numbers go with [ENDS] for bright, start and length, then thick at a half and all the way. */
    fun notes(sound: PartSound, bright: Double, start: Double, length: Double, thick: Double): Double {
        val by = LEVELS[sound.name] ?: return 1.0
        return gain(at(by, 0, bright), at(by, 4, start), at(by, 8, length), if (thick < .5) by[12] * thick * 2 else by[12] + (by[13] - by[12]) * (thick - .5) * 2)
    }

    /** For one drum of a kit. */
    fun drum(sound: PartSound, drum: Int, tone: Double, length: Double, pitch: Double): Double {
        val by = LEVELS["${sound.name}.$drum"] ?: return 1.0
        return gain(at(by, 0, tone), at(by, 4, length), at(by, 8, pitch), 0.0)
    }

    /** What makes it louder adds up only in part: several of them together would leave no room for its loudest moment. */
    private fun gain(a: Double, b: Double, c: Double, d: Double): Double {
        val most = maxOf(0.0, a, maxOf(b, c, d))
        val up = maxOf(0.0, a) + maxOf(0.0, b) + maxOf(0.0, c) + maxOf(0.0, d)
        val tenths = a + b + c + d - (up - most) / 2
        return 10.0.pow(tenths.coerceIn(-200.0, 200.0) / 200)
    }

    private fun at(by: IntArray, from: Int, value: Double): Double = when {
        value <= -.5 -> by[from + 1] + (by[from] - by[from + 1]) * (-value - .5) * 2
        value < 0 -> by[from + 1] * -value * 2
        value <= .5 -> by[from + 2] * value * 2
        else -> by[from + 2] + (by[from + 3] - by[from + 2]) * (value - .5) * 2
    }

    val ENDS = listOf(-1.0, -.5, .5, 1.0)

    private val LEVELS: Map<String, IntArray> by lazy {
        TABLE.trim().lines().associate { line -> line.trim().split(' ').let { words -> words[0] to IntArray(words.size - 1) { words[it + 1].toInt() } } }
    }

    // Do not write these by hand: measure.
    private const val TABLE = """
DRUM_KIT.0 12 1 -1 -24 32 24 -14 -34 -1 -2 5 12
DRUM_KIT.1 25 12 -18 -36 31 14 -6 -14 -19 -10 11 23
DRUM_KIT.2 122 59 -45 -75 24 9 -3 -6 -22 -10 15 28
DRUM_KIT.3 48 14 -33 -59 36 17 -6 -12 -12 -6 7 17
ACOUSTIC_KIT.0 6 1 -1 -2 35 10 -4 -8 8 2 2 7
ACOUSTIC_KIT.1 27 12 -18 -36 38 19 -11 -25 -17 -9 10 21
ACOUSTIC_KIT.2 73 41 -42 -71 26 11 -6 -13 -20 -9 15 26
ACOUSTIC_KIT.3 48 26 -34 -61 48 27 -28 -86 -11 -6 7 14
JAZZ_KIT.0 9 0 -1 -2 59 25 -13 -29 -1 -3 6 15
JAZZ_KIT.1 13 3 -6 -15 54 16 -6 -14 -20 -10 11 22
JAZZ_KIT.2 79 49 -43 -72 35 16 -23 -60 -10 -2 13 23
JAZZ_KIT.3 30 10 -28 -52 44 16 -7 -16 -12 -6 7 13
PERCUSSION.0 15 1 -1 -2 47 17 -9 -22 -12 -8 10 21
PERCUSSION.1 7 1 -3 -7 29 11 -6 -14 -18 -10 10 20
PERCUSSION.2 73 29 -43 -72 118 59 -29 -60 -19 -10 13 25
PERCUSSION.3 11 4 -14 -38 31 10 -4 -9 -22 -11 9 15
HIP_HOP_KIT.0 7 0 0 -1 46 29 -20 -46 10 3 3 9
HIP_HOP_KIT.1 20 7 -12 -26 43 20 -10 -22 -18 -10 11 22
HIP_HOP_KIT.2 54 31 -40 -68 16 7 -3 -7 -21 -10 13 23
HIP_HOP_KIT.3 59 19 -36 -62 62 33 -15 -33 -12 -7 9 19
LO_FI_KIT.0 7 0 0 -1 54 24 -13 -32 4 -1 5 13
LO_FI_KIT.1 12 2 -5 -12 59 19 -8 -18 -18 -10 11 22
LO_FI_KIT.2 24 11 -30 -54 40 16 -7 -16 -19 -10 11 21
LO_FI_KIT.3 28 7 -25 -48 48 16 -7 -17 -12 -6 6 14
DRUM_AND_BASS_KIT.0 10 1 -1 -2 39 18 -8 -19 0 -2 5 13
DRUM_AND_BASS_KIT.1 21 7 -20 -52 38 16 -8 -17 -19 -10 11 22
DRUM_AND_BASS_KIT.2 74 40 -42 -71 51 23 -9 -18 -19 -9 14 26
DRUM_AND_BASS_KIT.3 30 15 -27 -51 56 21 -8 -17 -20 -10 11 22
TRAP_KIT.0 6 0 -1 -4 57 34 -49 -169 10 5 -8 -11
TRAP_KIT.1 70 45 -38 -66 49 24 -11 -25 -18 -9 12 24
TRAP_KIT.2 154 78 -46 -76 21 7 -2 -4 -20 -8 17 31
TRAP_KIT.3 180 104 -46 -76 53 27 -17 -42 -15 -6 17 20
HOUSE_KIT.0 11 1 -1 -18 42 28 -19 -46 4 1 3 9
HOUSE_KIT.1 161 54 -39 -66 60 32 -14 -32 -15 -8 10 21
HOUSE_KIT.2 146 73 -46 -76 25 9 -3 -6 -20 -8 17 30
HOUSE_KIT.3 180 93 -45 -75 52 26 -17 -40 -16 -7 16 29
DEEP_KIT.0 3 0 0 0 51 29 -22 -55 24 9 -2 2
DEEP_KIT.1 125 56 -39 -67 41 18 -9 -19 -16 -9 12 23
DEEP_KIT.2 67 28 -42 -71 21 7 -2 -5 -19 -10 13 26
DEEP_KIT.3 110 37 -42 -71 42 22 -13 -31 -15 -9 13 25
HARD_KIT.0 7 0 0 -1 40 16 -8 -18 1 -1 5 12
HARD_KIT.1 102 64 -40 -68 31 19 -10 -24 -20 -10 12 24
HARD_KIT.2 90 37 -44 -73 21 7 -2 -4 -22 -11 13 26
HARD_KIT.3 151 53 -44 -73 43 20 -9 -20 -22 -11 13 26
ROUND_BASS 44 30 -23 -50 40 9 -6 -27 62 34 -5 -12 -30 -61
BUZZY_BASS -30 -6 -19 -67 44 11 -7 -40 61 32 -5 -11 -34 -69
WARM_BASS 49 31 -22 -48 23 0 -2 -15 36 34 0 -6 -24 -52
JAZZ_BASS 16 0 -19 -41 28 3 -4 -9 64 38 -6 -23 -17 -36
DOUBLE_BASS 7 0 -43 -76 52 10 -11 -23 46 19 -4 -10 -25 -49
EIGHT_O_EIGHT -35 -24 22 31 21 0 -4 -28 23 4 -1 -2 -15 -32
DEEP_SUB 6 2 2 12 31 -1 -3 -26 32 21 -2 -4 -21 -43
FAT_ANALOG 31 11 -5 -9 28 -5 -5 -13 57 24 -10 -14 -19 -40
REESE 12 3 -2 -3 37 -1 -3 -25 32 24 -2 -4 -22 -49
ACID 31 -3 0 -2 29 -4 -5 -21 46 20 -10 -14 -21 -46
FM_BASS -8 -3 -19 -58 41 4 -6 -28 26 9 -9 -13 -23 -47
RUBBER_BASS 65 10 -56 -93 58 25 -17 -32 28 16 -3 -7 -3 -13
SOFT_PIANO 2 2 -6 -18 23 5 -5 -11 62 36 -4 -7 -24 -51
MUSIC_BOX 38 23 -18 -37 26 7 -5 -11 58 35 -6 -11 -17 -40
SOFT_ORGAN 0 1 -5 -15 9 0 -1 -8 46 33 0 0 -19 -43
UPRIGHT_PIANO 64 5 -24 -49 27 2 -2 -5 80 41 -6 -14 -3 -13
WURLITZER 46 2 -13 -30 13 2 -4 -9 63 38 -7 -23 -8 -20
NYLON_GUITAR 33 3 -15 -34 27 9 -8 -16 55 28 -5 -11 -10 -25
FM_PIANO -5 -5 6 -11 45 8 -7 -14 19 6 -9 -14 -21 -38
WARM_PAD 45 7 -2 -4 0 -2 1 1 40 27 -4 -7 -17 -35
SYNTH_STRINGS 23 8 -20 -38 0 -2 0 0 40 24 -3 -5 -14 -31
SYNTH_BRASS 50 7 -4 -6 -5 0 0 0 57 33 -5 -9 -16 -33
ZITHER 130 28 -53 -88 17 9 -11 -21 40 24 -6 -26 4 1
GLASS 100 20 -50 -85 25 7 -7 -13 55 32 -7 -16 0 -5
WHISTLE 0 0 -1 -2 0 0 -1 -29 38 31 -2 -9 -1 -22
BRIGHT_SYNTH 0 0 -6 -25 3 0 0 -13 54 35 0 -5 -9 -23
THUMB_PIANO 0 0 -1 -26 59 17 -9 -29 35 26 -8 -16 -10 -29
VIBRAPHONE 142 14 -25 -50 20 5 -2 -5 84 47 -15 -38 2 0
HARP 116 15 -27 -53 43 12 -5 -11 66 34 -5 -11 7 8
STEEL_GUITAR 85 12 -39 -71 28 9 -6 -22 55 32 -4 -14 -3 -11
GLIDING_LEAD 24 5 0 0 2 1 -2 -18 48 27 -3 -5 -4 -9
SUPERSAW 30 10 -23 -49 -1 1 -3 -16 64 28 -7 -15 -1 -11
PLUCK 51 33 -8 -11 -55 -42 -9 -27 40 29 -38 -62 -3 -17
BELL 18 5 -26 -66 55 18 -8 -21 14 4 -14 -24 -5 -21
EIGHT_BIT 60 23 -32 -53 -7 -1 -6 -13 60 28 -13 -22 -2 -6
SITAR 179 37 -55 -90 15 9 -10 -28 41 25 -12 -32 3 1
MARIMBA 142 32 -46 -79 72 20 -9 -31 35 26 -3 -7 4 2
STEEL_BARS 180 47 -51 -86 21 5 -3 -8 67 41 -16 -39 4 3
"""
}
