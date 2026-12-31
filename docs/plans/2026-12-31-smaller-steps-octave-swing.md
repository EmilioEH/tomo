# Smaller when closed, step size, octave and swing

> Where the controls stand has changed since: see [every control in its step](2026-12-31-every-control-in-its-step.md).

On 2026-12-31 Emilio asked: "Can we add the ability to change sequencer 4 notes, 8th, 16th, etc? Is there swing? Octave change?", then "Yes, add swing amount", and on the closed screen: "Every thing is too big".

## Smaller when closed

- **One set of sizes** for the whole closed screen, `ui/theme/Sizes.kt`, and one for the open one. No page has its own.
- **Buttons look 40 dp tall and can be hit on 48.** The 4 dp above and below are also the gap between two rows of buttons.
- **Words are a seventh smaller,** never under 12 sp, and his phone's text size counts on top. Two lines in one button shrink together when Android's biggest words do not fit.
- **Two rows beside Tomo hold all that is not the page itself:** the way to the FM-1, the setup button, `Free` or `Arrange`, `Notes`, then the notes in the loop, the letters, or the mixer's tabs with `Record moves`. `Keeps notes` moved into the setup sheet.
- **The room goes to what he plays and moves:** pads, strings, sliders, the X/Y pad and the squares.
- `Tape Stop` stands beside what the pad moves, on both screens. On the open screen `Record moves` stands at the top of the mixer, so its effects have real sliders there too.
- **Kid Lock and the page that records a sound stay big.**

## Step size

- **A button beside the squares,** `16ths` at first: 4ths, 8ths, 16ths, 32nds or triplets, for the whole track, under every letter.
- **Only the squares follow it.** No note moves, gets shorter or goes away, tapped or played. One that lies between two bigger squares is drawn where it is, and a tap takes it out.
- One beat can still have three squares, whatever the size.

## Octave

- **In a track's own options,** from 1 down to 2 up for Bass and Rhythm, 2 down to 2 up for Lead, and the same for tracks like them.
- **Everything on the track moves:** its notes, the pads, the strings and what the FM-1 plays for it. The notes themselves are not changed, so the way back is exact, and tracks that follow the chords follow as before.
- A note that would be too low or too high to hear stays an octave nearer.
- **Not for Drums, Samples and recordings.** They sound as they were recorded, and the strings already play a sound of his as a tune.

## Swing

- **One amount for the jam,** from straight (50 percent) to a lot (75). It starts at 60, which is what `Swung` always was, so older jams sound the same. Two tracks that swing by different amounts would rub against each other.
- **He picks which tracks swing,** in the same sheet, from the setup or tempo sheet or by holding the timing button. A track swings under every letter, and what he taps into it swings too.
- **Only what is heard moves.** Each beat is stretched in its first half and pressed together in its second, so 8ths, 16ths and 32nds go along evenly. Thirds of a beat stay. On the squares a note stays where he put it.

## Saving

`PartDoc.squares` (4), `PartDoc.octave` (0) and `GrooveDoc.swing` (0.6) are new. A jam where one of them is something else is saved as version 5, so an older Tomo says that it is newer instead of playing it wrong. Every other jam keeps its version.
