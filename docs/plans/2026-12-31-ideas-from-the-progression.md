# Ideas from the progression

On 2026-12-31 Emilio asked how ideas for tracks come about: "Is it at all based on the progression type?" It was not. To the proposal of bass lines around his chords, rhythm that plays them, leads that land on their notes, and a feel to match, he said "Build that". It builds on [Jazz progressions](2026-12-31-jazz-progressions.md) and [Playing ideas](2026-12-31-playing-ideas.md).

## What he gets

`Try an idea` and `Try a beat` stay where they are. When a progression is picked, each tap gives the next of four ideas that are made of its chords:

- **Bass** starts every chord on its own note and leads into the next one.
- **Rhythm** plays those very chords, each in another rhythm.
- **Lead** takes a short phrase along from chord to chord. Its long notes are always notes of the chord, for jazz chords their colors rather than the root.
- **Drums** have no chords, so they only take the feel.
- **Samples** keep their three patterns and take the swing.

## The feel

| Progressions | Feel |
|---|---|
| Simple | Straight. Drums as before |
| Crooked | Swing: a walking bass, chords that answer after the beat |
| Sunlit | Straight and light, with a Latin sway |
| Cool | Straight funk in sixteenths, or floating |
| Warm | Slow, with a soft swing |

- Swing is the song's own (`Feel.SWUNG`), so his swing amount and the switch for each track work as ever.
- A progression that he changed himself goes by the one it still shares the most chords with.
- If all the other tracks swing already, what he adds swings too. A track that he let swing keeps swinging.

## How

- `groove/ChordShapes.kt` has the shapes: when something sounds, and what it is to the chord (root, fifth, the way into the next). There is one for a chord of a whole bar, one for half a bar and one for a beat. For a lead it is a line that goes up or down and lands.
- `groove/ChordIdeas.kt` puts them on the chords as they go round in a song of this length. No AI and no randomness: the same chords give the same ideas.
- **An idea keeps the chords it was made of,** as a take that he plays does. So it sounds as made with `Tracks follow` on or off. When he picks other chords with it on, each note keeps its place in its chord. A step that leads into the next chord may then lead a little less well. Another tap makes a new one that fits.
- A chord may come a sixteenth early, never an eighth: `Follow` counts only the last .3 of a beat as the next chord.
- An idea is as long as the progression goes round: four bars, or two in a song of two.
- Nothing in `core/contracts` or in saving changed.

All shapes are Tomo's own. None is the line of a tune.

## Not tried

On a real Fold or FM-1. Nobody has judged by ear yet how they sound.
