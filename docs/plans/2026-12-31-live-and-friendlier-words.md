# Live and friendlier words: two switches to try

> Since 2027-01-02 there are no switches: Live is part of Tomo, and the friendlier words are gone. See [the newer plan](2027-01-02-made-for-a-phone.md).

On 2026-12-31, on build 30, Emilio wrote: "in the pursuit of making this a more robust music app we started introducing alot of technical jargon and may have lost some of the child like play". He wanted to begin with "the words and the ui", without "massive changes". The moment that felt most like play to him was "Live arrangement". To the sketches: "I'm curious to try it. Is there a non destructive way we can set that up".

**So both are switches that start off.** They stand at the end of `Set up the song` (the button at the end of the timeline), under `Try it`. With both off, Tomo looks and works as in `stage-25-build-30`. **This branch is not merged until he says that he wants to keep it.**

`Tries` holds both, in a small file of its own on the phone (`TriesOnPhone`). They are no part of a song, of `TomoSettings` or of anything that is saved with a song, so no saving version changes and nothing has to be cleaned up when an idea goes again.

## Live

His tracks as big shapes around Tomo (`live/`, `Over.LIVE`).

- **In and out:** a tap on Tomo opens it, and a second tap there is his turn. Pulling down beside the shapes, a tap on the handle, on the empty corner Tomo came from, Back or any tab goes back. With the switch on, this takes the place of the Tomo that fills the screen. In build 31 he pulled the row of tracks up instead, and after making a video with it he wrote: "It wasnt natural to swipe up on tracks to trigger it. Maybe we change tapping on tomo to live". So that swipe is gone: it was easy to do by accident, too. For half a second after Live opens or closes, another tap on Tomo or its corner counts for nothing, so a double tap is one tap.
- **One Tomo:** "it feels redundant to have tomo in the top right and in the middle. I love the idea of jamming with tomo though". So the one in the corner goes along to the middle and grows with every track that is in. The tabs stay where they are.
- **A shape:** a tap brings it in or takes it out. A slide up or down is its loudness, and so is its size. One that is out fades in from nothing. For as long as he holds one, there is only that one. Holding a track in the row still mutes it: there is no loudness and no Only down there.
- **An empty track** leads to its pads. The plus is `Add`.
- **The foot:** Part A to D, play, `Record it live` (the same recording as from the mixer), `All out` and `All in`.
- **It is the mixer:** `LiveModel` only sends the mixer's own Mute, Only and loudness. Whoever comes from the mixer with Only on goes on with what he hears: the others are simply out.
- **Tomo's turn:** "Give him a turn". A tap on Tomo leaves one of the tracks that are in for the next bar, and with the bar after it all are back. Which one stays is a surprise and never the same twice. The engine does it (`SetTurn`, `TakeTurn`), exactly on the bar line, for the FM-1's tracks too, and without touching a mute or a loudness, so it leaves nothing behind and is in the recording as he hears it. His finger wins: a track that he takes hold of joins in at once. With one track in, Tomo spins, and with none it jumps.

## Friendlier words

Only what is drawn changes (`ui/words/Say.kt`). A screen reader always hears the real names too. Holding a pad or a button for a moment shows its real name, and letting go is no tap then.

| Today | Friendlier |
|---|---|
| The eight chord pads, in major | Lift, Home, Reach, Bold over Drift, Sigh, Hush, Almost |
| The same in minor | Lift, Bright, Reach, Bold over Drift, Home, Hush, Lean |
| sus, 6, 7, 9 | Floaty, Sweet, Bluesy, Sparkly |
| Octave − + | Lower notes, Higher notes |
| G major, G minor | Sunny in G, Moody in G |
| Progression | Path, with no chords yet under it while there are none. The one called Sunny is Sunbeam, because the key says Sunny already |
| 96 | Stroll, with 96 under it. Sleepy, Stroll, Walk, Dance, Run |
| 4 bars | Loop, with 4 bars under it |
| 4ths, 8ths, 16ths, 32nds, Triplets | Big, Medium, Small, Tiny, Threes, with 4 a beat and so on under it |
| Swing | Bounce, with off or how much under it |
| copies A | same as A |
| Kick, Snare, Hat, Open hat | Boom, Crack, Tss, Tsss. Clap stays |

- **Jazz and Warm paths keep their chord names**, on the pads and everywhere else: their chords come from outside the key and these words don't fit them.
- **Distortion stays Distortion.** Its kinds are Crunch, Fuzz and Crushed already.
- **No word stands alone where it doesn't say what it changes.** On build 31 he could not find how to change the step size, because that button only said `Small`. So such a word has a second line with what it means right now.
- Single notes keep their letters, and so do the FM-1's own pads.

## Not in here

"Grows with you" and "Toy first" from the sketches wait. Open: whether a tap in Live should land on the next bar, and which words feel wrong.
