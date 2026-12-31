# Jazz progressions

On 2026-12-31 Emilio asked for more progressions, jazz above all. It builds on [Progressions](2026-12-30-progressions.md) and [Playing ideas](2026-12-31-playing-ideas.md).

## What he gets

- **32 new progressions, 16 for major and 16 for minor.** 24 are jazz, in three groups by how they feel: `Crooked` (half steps, chords that rub), `Sunlit` (bright, quick turns, a bit of Spain) and `Cool` (chords that hang, funk). 8 are `Warm`.
- **They are Tomo's own.** They use what a style is made of, not the changes of any tune. No musician and no tune is named in the app.
- **Three tabs in the Progression sheet:** `Simple` (the eight from before), `Jazz` and `Warm`. Each has a name and one line on how it feels. A tap plays it and puts it on the pads.
- **Its chords lie on the pads in their order,** also those from outside the key. Pads left over get chords of the key that go well with them. The gold ring and dots work as before.
- **Six to eight chords in four bars,** two or four beats each. He can change any of them to another one of the pads.

## Chords

- Sixteen more in `ChordQuality`, all after the old ones.
- **`core/audio/.../groove/Voicing.kt` lays each one under a hand:** the root below, and above it the third and the seventh with one or two colors, never two notes side by side below E3. Each has two shapes, and the one nearer to the middle is played, so that the hand hardly moves from chord to chord. The phone plays five notes, an FM-1 gets four at most, as before, because some of its sounds share their voices.
- The older chords sound exactly as they did.
- **Flavor buttons** settle one thing about a rich chord and keep the rest of what it is: `sus` lets it hang, `6` makes `6/9`, `m6/9` or `13`, `7` leaves only the seventh, `9` the seventh and the ninth. `m7b5` and `dim7` keep their dark fifth.
- **Strings** play the chord's notes. Below E3 only its root, fifth and seventh, so that nothing growls.

## Tracks that follow

- With one of these, following goes by the chord and not by the key: **root stays root, third stays third, fifth stays fifth, seventh stays seventh,** and what lies between them goes along (`play/ChordScales.kt`). There and back is the same note again.
- `GrooveTake.over` keeps the chords a take was played over, so what he played along with them comes back exactly.
- With four plain chords and takes from before, following works exactly as it did.

| The take | The jam now has | He hears |
|---|---|---|
| Played over plain chords | A jazz one | Each note keeps its place in its chord. Going back gives the old notes again |
| Played over a jazz one | Plain chords | The same the other way round |
| Played over a jazz one | None | Exactly what he played |
| Played before there were any | A jazz one | As if it had been played over the key's own chord. Chords become the chord of the moment |

## From major to minor

Each major one has a minor partner of the same mood. A change of scale swaps them, and changing back gives the first one again. One that he changed himself only moves with the key.

## Short jams

Picking one makes a jam of two bars four bars long. If he makes it two again, the chords go by twice as fast, a beat for the shortest, and the sheet says that four bars suit them better.

## Saving

`GrooveDoc.chords`, `GrooveTake.over` and `GrooveTake.overMinor`, all with defaults. A jam that uses one of them, or one of the new chords, is saved as **version 7**. Every other jam keeps its version, and older jams open as before. A progression in a file that makes no sense (too many chords, not four bars, a step outside the octave) is no progression. If a file has both kinds and both make sense, the jazz one counts.

## Not tried

On a real Fold or FM-1, and nobody has judged by ear yet how they sound.
