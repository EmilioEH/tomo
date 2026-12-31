# Three playing ideas

> Where the controls stand has changed since: see [every control in its step](2026-12-31-every-control-in-its-step.md).

On 2026-12-30 Emilio asked which ideas of the FM-1 2026 Firmware Awards fit Tomo, and said yes to these. Only the ideas come from there: those projects are GPL-3.0, so Tomo's code is its own. It builds on [Progressions](2026-12-30-progressions.md).

## Chord flavors

- **Four buttons between the pads and the strings:** `sus`, `6`, `7` and `9`, with `Hold` beside them. They took the place of `+7th`.
- **Held, it is for that chord only.** Tapped, it stays on until the next tap. A chord that sounds is struck again with it, so he can play chord, flavor, chord with one finger resting.
- Minor chords stay minor: `Am6`, `Am9`. `sus` is the same for both. A 9 lies on top, so that it does not rub.
- A new `ChordQuality` for each, whose notes now stand in one place, `core/contracts/Play.kt`.

## Tracks follow

- **A switch in the Progression sheet,** off at first. On, everything with notes moves along with the four chords: Bass, Rhythm, Lead and those he adds. Drums, Samples and recordings stay.
- **What he played stays as it is,** and is what the squares show. Tomo works out what to play from it, so switching it off or picking other chords loses nothing.
- **A short loop goes round over all four chords.** A bass line of one bar over C comes back over G a few steps lower or higher, whichever is nearer, and always in the key.
- **What he played along with the chords sounds exactly as he played it,** because each take remembers which chord it was played over (`GrooveTake.on`). Chords played before there was a progression keep their rhythm and flavor and become the chord of the moment. A line played before goes by the chords on Rhythm, or else by the key.
- **Without a progression nothing follows,** and a new jam keeps the chords but starts with `Tracks follow` off.
- **Recording while it follows:** what he hears is what comes back over that very chord, whichever round he played it in.

## Moves

- **`Record moves`** stands under the sliders in a track's options and in the mixer. While it is on, any slider he touches keeps what his finger does, where in the loop he does it. The jam starts if it stands still.
- **Only the bit he touches moves.** Everywhere else the slider stands where it was. A second pass changes only what it touches.
- **A finger always wins.** He can take a moving slider at any time, and it goes on by itself when he lets go. `Forget` makes the sliders on that page stand still again.
- **What can move:** each track's loudness, warmth, echo and space, and the whole jam's Bright, Warmth, Punch, Echo, Space and whatever the X/Y pad moves. Not the whole jam's loudness, the echo's time, or the knobs of the FM-1. When the FM-1 plays a track, its loudness moves too.
- **In the engine** `fx/Moves.kt` turns the knobs once for each piece of sound, eight points a beat with a straight line between them, and makes no objects. A shared mix has the moves too.

## Saving

`SessionDoc.moves` (new, empty by default), `GrooveTake.on` (new, empty by default) and `chords.follow` in `SessionDoc.fx`. A jam with a new flavor, tracks that follow, or moves is saved as version 4, so an older Tomo says that it is newer instead of losing them. Every other jam keeps its version, and older jams open as before.
