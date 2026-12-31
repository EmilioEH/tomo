package com.emilioeh.tomo.groove

import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GrooveNote

// What the ideas over a progression are made of, see `Hit` for how it is written. All of them are Tomo's own.
// A note that belongs to a chord never lies on the half beat before it: it would go along with the chord it lies on
// when he picks other ones. A quarter of a beat before is fine, there it is the next one already.

internal val BASS: Map<Style, List<Shape>> = mapOf(
    Style.POP to listOf(
        // Root and fifth, bouncing
        Shape("0:1:.75! 1.5:5:.45 2:1:.75 3.5:5:.45", "0:1:.75! 1.5:5:.45", "0:1:.75!"),
        // A steady pulse
        Shape("0:1:.4! .5:1:.4, 1:1:.4 1.5:1:.4, 2:1:.4 2.5:1:.4, 3:1:.4 3.5:1:.4,", "0:1:.4! .5:1:.4, 1:1:.4 1.5:1:.4,", "0:1:.4! .5:1:.4,"),
        // Walks to the next chord
        Shape("0:1:.85! 1:3:.85 2:5:.85 3:>:.85", "0:1:.85! 1:>:.85", "0:1:.85!"),
        // Off the beat, with the octave
        Shape("0:1:.7! .75:1:.4, 1.5:8:.4 2.5:5:.45 3:8:.4 3.5:5:.4", "0:1:.7! .75:1:.4, 1.5:8:.4", "0:1:.6!"),
    ),
    Style.SWING to listOf(
        // Walks up
        Shape(listOf("0:1:.9! 1:3:.9 2:5:.9 3:>:.9", "0:1:.9! 1:2:.9 2:3:.9 3:>:.9"), listOf("0:1:.9! 1:>:.9"), "0:1:.45! .5:5:.4,"),
        // Two to the bar, with a step into the next
        Shape(listOf("0:1:1.8! 2:5:1.4 3.5:>:.4,", "0:1:1.8! 2:3:1.4 3.5:>:.4,"), listOf("0:1:1.4! 1.5:>:.4,", "0:1:1.8!"), "0:1:.9"),
        // Walks down from the top
        Shape(listOf("0:8:.9! 1:7:.9 2:5:.9 3:>:.9", "0:8:.9! 1:5:.9 2:3:.9 3:>:.9"), listOf("0:8:.9! 1:>:.9", "0:1:.9! 1:>:.9"), "0:8:.9"),
        // Trips and catches itself
        Shape(listOf("0:1:.7! .5:1:.3, 2:3:.8 3:5:.4 3.5:>:.4", "0:1:.7! 1.5:5:.4 2.5:8:.4 3:>:.8"), listOf("0:1:.5! .5:1:.3, 1.5:>:.4", "0:1:.8! 1:5:.4 1.5:>:.4,"), "0:1:.6!"),
    ),
    Style.LATIN to listOf(
        // A light sway on root and fifth
        Shape(listOf("0:1:1.4! 1.5:5:.4 2:5:1.4 3.5:>:.4,"), listOf("0:1:1.4! 1.5:5:.4", "0:1:1.4! 1.5:>:.4,"), "0:1:.8!"),
        // Three and three and two
        Shape("0:1:1.4! 1.5:5:1.4 3:8:.8", "0:1:.7! .75:5:.7 1.5:8:.4", "0:1:.45! .5:8:.4"),
        // Runs through the chord
        Shape("0:1:.45! .5:5:.45 1:8:.45 1.5:5:.45, 2:3:.45 2.5:5:.45 3:8:.45 3.5:>:.45", "0:1:.45! .5:5:.45 1:8:.45 1.5:>:.45", "0:1:.45! .5:5:.45"),
        // Stands wide, then hurries over
        Shape("0:1:2.8! 3:5:.4 3.5:8:.4", "0:1:1.4! 1.5:8:.4", "0:1:.9!"),
    ),
    Style.FUNK to listOf(
        // Low, then the octave
        Shape("0:1:.6! .75:1:.2, 1.5:8:.3 2.5:7:.4 3:5:.4 3.5:>:.4,", "0:1:.6! .75:1:.2, 1.5:8:.3", "0:1:.5!"),
        // Floats
        Shape("0:1:3.3! 3.5:5:.4,", "0:1:1.9!", "0:1:.9"),
        // Waits, and comes in early
        Shape("0:1:.4! 1.75:5:.2, 2:7:.4 2.75:8:.3 3.75:1:.2,", "0:1:.4! 1:8:.2 1.75:1:.2,", "0:1:.4!"),
        // Climbs to the seventh
        Shape("0:1:.9! 1.25:5:.2, 1.5:7:.8 2.75:8:.2, 3:7:.4 3.5:5:.4", "0:1:.9! 1.25:5:.2, 1.5:7:.4", "0:1:.6!"),
    ),
    Style.SOUL to listOf(
        // Long, with a soft step into the next
        Shape(listOf("0:1:1.9! 2:5:1.4 3.5:>:.4,"), listOf("0:1:1.4! 1.5:>:.4,", "0:1:1.9!"), "0:1:.9"),
        // Reaches up to the tenth
        Shape("0:1:1.4! 1.5:10:1.3 3:8:.8", "0:1:.9! 1:10:.9", "0:1:.45! .5:10:.45"),
        // Leans back
        Shape("0:1:1.2! 1.5:1:.4, 2.5:5:.4 3:7:.4 3.5:>:.4", "0:1:.9! 1:5:.4 1.5:>:.4", "0:1:.8!"),
        // Walks slowly home
        Shape("0:1:.95! 1:5:.95 2:3:.95 3:>:.95", "0:1:.95! 1:>:.95", "0:1:.45! .5:5:.4,"),
    ),
)

internal val CHORDS: Map<Style, List<Shape>> = mapOf(
    Style.POP to listOf(
        // One long chord
        Shape("0:.:3.9", "0:.:1.95", "0:.:.95"),
        // Twice
        Shape("0:.:1.9 2:.:1.4 3.5:.:.4,", "0:.:.9 1:.:.9,", "0:.:.9"),
        // Stabs
        Shape("0:.:.7! 1.5:.:.45 2.5:.:.9", "0:.:.7! 1.5:.:.4", "0:.:.5!"),
        // Off the beat
        Shape("0:.:.4 .5:.:.4, 1.5:.:.4 2.5:.:.4 3.5:.:.4", "0:.:.4 .5:.:.4, 1.5:.:.4", "0:.:.4 .5:.:.4,"),
    ),
    Style.SWING to listOf(
        // On the one, and once more late
        Shape(listOf("0:.:.9 1.5:.:.5!", "0:.:.9 2.5:.:.5!"), listOf("0:.:.9 1.5:.:.4!", "0:.:1.4"), "0:.:.7"),
        // Answers after the beat
        Shape(listOf(".5:.:.4! 2:.:1.4", "1:.:.4 1.5:.:.4 3:.:.8"), listOf(".5:.:1.2", "0:.:.4 1.5:.:.4!"), "0:.:.7"),
        // Long, with a light last word
        Shape("0:.:2.8 3.5:.:.4,", "0:.:1.9", "0:.:.9"),
        // Pokes
        Shape(listOf("0:.:.3! .5:.:.3 2.5:.:.9", "1:.:.3 1.5:.:.3! 3:.:.3"), listOf("0:.:.3! 1:.:.3", ".5:.:.3 1.5:.:.3!"), "0:.:.3!"),
    ),
    Style.LATIN to listOf(
        // Three and three and two
        Shape(listOf("0:.:1.3! 1.5:.:1.3 3:.:.8", ".5:.:.9 2:.:.9 3:.:.8"), listOf("0:.:.6! .75:.:.6 1.5:.:.4"), "0:.:.6!"),
        // Dances around the beat
        Shape(listOf("0:.:.4! 1:.:.2, 1.5:.:.4 2.5:.:.4 3.5:.:.4", ".5:.:.4 1:.:.2, 2:.:.4! 3:.:.4 3.5:.:.4,"), listOf("0:.:.4! 1:.:.2, 1.5:.:.4", ".5:.:.4 1.5:.:.4"), "0:.:.4"),
        // Shines and stays
        Shape("0:.:3.9", "0:.:1.95", "0:.:.95"),
        // Skips, and comes in early
        Shape("0:.:.3! .75:.:.3 1.5:.:.3 2.5:.:.8 3.75:.:.8!", "0:.:.3! .75:.:.3 1.5:.:.3", "0:.:.3"),
    ),
    Style.FUNK to listOf(
        // Tight, with air around it
        Shape(listOf("0:.:.3! 1.5:.:.2, 2.75:.:.2 3.25:.:.3", ".75:.:.3 2:.:.3! 3.75:.:.6"), listOf("0:.:.3! .75:.:.2, 1.5:.:.3", "0:.:.9 1.25:.:.2,"), "0:.:.3!"),
        // Floats
        Shape("0:.:3.9", "0:.:1.95", "0:.:.95"),
        // Opens wide, then two short ones
        Shape("0:.:2.2 2.5:.:.3 3.25:.:.3", "0:.:1.2 1.5:.:.3", "0:.:.8"),
        // Between the beats
        Shape(".5:.:.3 1.5:.:.3! 2.5:.:.3 3.5:.:.3!", ".5:.:.3 1.5:.:.3!", ".5:.:.3"),
    ),
    Style.SOUL to listOf(
        // Twice, softly
        Shape("0:.:1.9 2:.:1.9,", "0:.:.95 1:.:.95,", "0:.:.45 .5:.:.45,"),
        // Leans back
        Shape("0:.:1.3 1.5:.:.4, 2.5:.:1.4", "0:.:1.3 1.5:.:.4,", "0:.:.9"),
        // Stays
        Shape("0:.:3.9", "0:.:1.95", "0:.:.95"),
        // Claps along
        Shape("0:.:.9 1:.:.4! 1.5:.:.4, 2:.:.9 3:.:.8!", "0:.:.9 1:.:.8!", "0:.:.8"),
    ),
)

/** Four bars each. In a song of two bars the first half is whole by itself. */
internal val LEADS: Map<Style, List<List<Hit>>> = mapOf(
    Style.POP to listOf(
        // A hook that comes back over each chord
        "0:=0:.45 .5:+1*:.45 1:+1*:.9! 2.5:-1:.45 3:-1:.8 4:=0:.45 4.5:+1*:.45 5:+1*:.9! 6.5:-1:.45 7:-1:.8 8:=0:.45 8.5:+1*:.45 9:+1*:.9! 10.5:-1:.45 11:-1:.8 12:=5:.45 12.5:-1:.45 13:-1*:1.8",
        // Call and answer
        "0:=3:.45 .5:+1:.45 1:=8:1.4! 4:=5:.45 4.5:-1:.45 5:-1:.45 5.5:-1*:1.4 8:=3:.45 8.5:+1:.45 9:=10:1.4! 12:=5:.45 12.5:-1:.45 13:-1:.45 13.5:-1*:1.8",
        // Up and down the chord
        "0:=-4:.45 .5:+1*:.45 1:+1*:.45 1.5:+1*:.45! 2:-1*:.45 2.5:-1*:.45 3:-1*:.9 4:=-4:.45 4.5:+1*:.45 5:+1*:.45 5.5:+1*:.45! 6:-1*:.45 6.5:-1*:.45 7:-1*:.9 8:=-4:.45 8.5:+1*:.45 9:+1*:.45 9.5:+1*:.45! 10:-1*:.45 10.5:-1*:.45 11:-1*:.9 12:=-4:.45 12.5:+1*:.45 13:+1*:.45 13.5:+1*:.45! 14:=3:1.6",
        // Sings
        "0:=2:1.4 1.5:+1:.45 2:=6:1.4! 3.5:-1:.45 4:=3:1.8 6.5:-1:.45 7:+1:.8 8:=4:1.4 9.5:+1:.45 10:=9:1.4! 11.5:-1:.45 12:=2:2.8",
    ),
    Style.SWING to listOf(
        // A riff that says it three times, and then something else
        ".5:=-2:.4 1:+2:.4 1.5:+1*:1.1! 4.5:=-2:.4 5:+2:.4 5.5:+1*:1.1! 8.5:=-2:.4 9:+2:.4 9.5:+1*:1.1! 12:=8:.4 12.5:-1:.4 13:-1:.4 13.5:-1:.4 14:-1*:1.4",
        // Runs up, turns around and rests
        "0:=-5:.45 .5:+1:.45 1:+1:.45 1.5:+1:.45 2:+1*:.9! 3:-1:.45 3.5:-1:.45 4:=0:1.4 6.5:+1:.4 7:+1:.4 7.5:+1:.4 8:=9:.9! 9:-1:.45 9.5:-1:.45 10:-1*:.45 10.5:-1:.45 11:-1:.45 11.5:-1:.45 12:=-2:1.9",
        // Long notes that show the way from chord to chord
        "0:=3:1.9 2:=2:1.4 3.5:+1:.4, 4:=4:1.9! 6:=3:1.9 8:=6:1.9 10:=5:1.4 11.5:-1:.4, 12:=3:1.9 14:=2:1.8",
        // Leaps, stops, and leaps again
        "0:=-6:.3! .5:=-6:.3 1.5:=8:.5! 3:=1:.3 3.5:+1:.4 5.5:=-6:.3 6:=8:.8! 8:=-6:.3! 8.5:=-6:.3 9.5:=9:.5! 11:=2:.3 11.5:+1:.4 13:=10:.3 13.5:=3:.3 14:=-4:1.2!",
    ),
    Style.LATIN to listOf(
        // Runs up into a long one
        "0:=-7:.25 .25:+1:.25 .5:+1:.25 .75:+1:.25 1:=4:1.4! 3:-1:.4 3.5:-1:.4 4:=0:1.8 8:=-3:.25 8.25:+1:.25 8.5:+1:.25 8.75:+1:.25 9:=8:1.4! 11:-1:.4 11.5:-1:.4 12:=3:2.4",
        // Three and three and two
        "0:=3:.7! .75:=7:.7 1.5:=3:.45 2:=0:1.2 4:=3:.7! 4.75:=7:.7 5.5:=3:.45 6:=0:1.2 8:=5:.7! 8.75:=9:.7 9.5:=5:.45 10:=2:1.2 12:=7:.7! 12.75:=4:.7 13.5:=1:.45 14:=-2:1.6",
        // Turns on the spot, like a dancer
        "0:=5:.7! .75:+1:.2 1:-1:.4 1.5:-1:.4 2:-1*:1.4 4:=4:.7! 4.75:+1:.2 5:-1:.4 5.5:-1:.4 6:-1*:1.4 8:=8:.7! 8.75:+1:.2 9:-1:.4 9.5:-1:.4 10:-1*:.9 11:-1:.4 11.5:-1:.4 12:=0:2.4",
        // Looks out over the water
        "0:=4:2.8 3:+1:.45 3.5:+1:.45 4:=9:2.8! 7:-1:.45 7.5:-1:.45 8:=4:1.8 10:=2:1.8 12:=6:1.4 13.5:-1:.45 14:=1:1.8",
    ),
    Style.FUNK to listOf(
        // Short words with a lot of room
        "0:=0:.2! .25:+1*:.2 .75:+1*:.6 2.5:-1:.2, 2.75:-1*:.8 4.75:=2:.2 5:+1*:.6! 8:=0:.2! 8.25:+1*:.2 8.75:+1*:.6 10.5:-1:.2, 10.75:-1*:.8 12.75:=6:.2 13:-1*:.4! 13.5:-1*:1",
        // Hangs in the air
        "0:=5:3.4 4:=7:2.4! 6.5:-1:.45 7:-1:.8 8:=3:3.4 12:=5:1.8 14:=2:1.8",
        // Goes round and round
        "0:=-5:.45 .5:+1*:.2 .75:+1*:.7! 2:-1*:.45 2.5:-1*:.45 4:=-5:.45 4.5:+1*:.2 4.75:+1*:.7! 6:-1*:.45 6.5:-1*:.45 8:=-5:.45 8.5:+1*:.2 8.75:+1*:.7! 10:-1*:.45 10.5:-1*:.45 12:=-1:.45 12.5:+1*:.2 12.75:+1*:.7! 14:=1:1.4",
        // Climbs, and slides back
        "0:=-7:.9 1.5:+1*:.4 2:+1*:.9! 3.5:+1:.4 4:=6:1.4 6:-1:.45 6.5:-1:.45 7:-1*:.8 8:=0:.9 9.5:+1*:.4 10:+1*:.9! 11.5:+1:.4 12:=9:1.4! 14:=4:1.4",
    ),
    Style.SOUL to listOf(
        // Sings slowly
        "0:=2:1.8 2:+1:.45 2.5:+1:.45 3:=6:.9 4:=4:2.4! 7:-1:.45 7.5:-1:.45 8:=1:1.8 10:+1:.45 10.5:+1:.45 11:=8:.9! 12:=4:2.8",
        // Asks, and answers itself
        "0:=5:.45! .5:-1:.45 1:-1*:1.4 4.5:=-3:.45 5:+1:.45 5.5:+1*:1.4 8:=7:.45! 8.5:-1:.45 9:-1*:1.4 12.5:=-1:.45 13:+1:.45 13.5:-1*:1.8",
        // Two notes at a time, falling
        "0:=7:.9! 1:-1*:1.8 4:=5:.9 5:-1*:1.8 8:=8:.9! 9:-1*:1.8 11.5:-1:.4, 12:=3:.9 13:-1*:2",
        // Winds around the chord
        ".5:=0:.45 1:+1:.45 1.5:+1*:.9! 2.5:-1:.45 3:-1*:.9 4.5:=2:.45 5:+1:.45 5.5:-1*:1.4 8.5:=3:.45 9:+1:.45 9.5:+1*:.9! 10.5:-1:.45 11:-1*:.9 12:=4:2.4",
    ),
).mapValues { (_, lines) -> lines.map(::hits) }

// ---- drums

/** Two bars, one line for each drum, by when it sounds. As with the notes, `!` is louder and `,` softer. */
private fun beat(kick: String, snare: String = "", hat: String = "", clap: String = ""): List<GrooveNote> =
    listOf(DrumVoice.KICK to kick, DrumVoice.SNARE to snare, DrumVoice.CLOSED_HAT to hat, DrumVoice.CLAP to clap).flatMap { (drum, line) ->
        line.split(" ").filter { it.isNotEmpty() }.map { one ->
            val beat = one.trimEnd('!', ',').toDouble()
            val usual = when (drum) {
                DrumVoice.KICK -> 104
                DrumVoice.CLOSED_HAT -> if (beat % 1 == 0.0) 80 else 66
                else -> 98
            }
            GrooveNote(beat, .25, usual + if (one.endsWith('!')) 10 else if (one.endsWith(',')) -46 else 0, drum = drum)
        }
    }

private fun every(step: Double) = generateSequence(0.0) { it + step }.takeWhile { it < 8 }.joinToString(" ")

/** The simple progressions keep the beats that are there without any. */
internal val BEATS: Map<Style, List<List<GrooveNote>>> = mapOf(
    Style.SWING to listOf(
        // Ding, ding-a-ding
        beat(kick = "0, 2, 4, 5.5 6,", snare = "2.5, 3.5, 6.5, 7.5,", hat = "0! 1! 1.5 2! 3! 3.5 4! 5! 5.5 6! 7! 7.5"),
        // A shuffle
        beat(kick = "0! 2 2.5 4! 5.5 6", snare = "1 3 5 7", hat = every(.5)),
        // Soft sweeps
        beat(kick = "0, 4,", snare = "0, 1, 1.5, 2, 3, 3.5, 4, 5, 5.5, 6, 7, 7.5,", hat = "1 3 5 7"),
        // Trips and catches itself
        beat(kick = "0! 1.5 3.5 6.5", snare = "2.5 4.5, 5.5 7,", hat = "0! 1! 1.5 2! 3! 3.5 4! 5! 5.5 6! 7! 7.5"),
    ),
    Style.LATIN to listOf(
        // A light sway
        beat(kick = "0 1.5, 2 3.5, 4 5.5, 6 7.5,", snare = "0, 1.5, 3, 5, 6.5,", hat = every(.5)),
        // Three and three and two
        beat(kick = "0! .75 1.5 2 2.75 3.5 4! 4.75 5.5 6 6.75 7.5", hat = every(.5), clap = "1 3 5 7"),
        // Quick little steps
        beat(kick = "0 1.75, 2 3.75, 4 5.75, 6 7.75,", snare = "1, 2.5, 3.25, 4.5, 5.25, 7,", hat = every(.25)),
        // Wide open
        beat(kick = "0! 2.5 4! 6.5", snare = "3 7", hat = "0 1 1.5 2 3 3.5 4 5 5.5 6 7 7.5"),
    ),
    Style.FUNK to listOf(
        // Low and late
        beat(kick = "0! 1.75 2.5 4! 5.75 6.5 7.25,", snare = "1 2.25, 3 3.75, 5 6.25, 7", hat = every(.5)),
        // Half as fast
        beat(kick = "0! 1.5 4! 5.5 7.5,", snare = "2 6", hat = every(.5)),
        // Busy hands
        beat(kick = "0! .75 2.5 4! 4.75 6.5", snare = "1 1.75, 3 5 5.75, 7", hat = every(.25)),
        // Four to the floor
        beat(kick = "0 1 2 3 4 5 6 7", hat = ".5! 1.5! 2.5! 3.25, 3.5! 4.5! 5.5! 6.5! 7.25, 7.5!", clap = "1 3 5 7"),
    ),
    Style.SOUL to listOf(
        // Leans back
        beat(kick = "0! 1.5 2.5 4! 5.5 6.5 6.75,", snare = "1 3 5 7 7.75,", hat = every(.5)),
        // Slow, with a clap
        beat(kick = "0! 2.5 4! 5.75, 6.5", hat = every(.5), clap = "1 3 5 7"),
        // Half as fast
        beat(kick = "0! 1.5 4! 5.5 6.75,", snare = "2 6", hat = every(.5)),
        // Hardly there
        beat(kick = "0, 2.5, 4, 6.5,", snare = "1, 3, 5, 7,", hat = "0 1 2 3 4 5 6 7"),
    ),
)
