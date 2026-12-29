# Fold 8 results

Real measurements, newest run last. What may go in here and how to read it: [`README.md`](README.md).

**Where Stage 1 stands:** the phone part has one short run. Nothing is known about the FM-1 yet.

| Stage 1 check | State |
|---|---|
| Phone sound, 10 minutes while folding and unfolding | Partly: 49 seconds, no dropouts. Not known yet whether he heard crackle, or folded it during the run |
| FM-1: right name, plays the test notes | Not run |
| Sound stays on the phone with the FM-1 plugged in | Not run (without the FM-1 it came from the phone's speaker) |

## Run 1: 2026-12-29, phone only

Build `stage-1-build-4`, Android 17.

| What | Result |
|---|---|
| Windows (dp) | Cover Screen 475 x 751. Unfolded 933 x 704 and 704 x 933 |
| App memory | 512 MB, large 512 MB |
| Speaker to mic | 57.8 ms, spread 1.1 ms, heard 19 of 20 clicks |
| The same by Android's estimate | 34.6 ms |
| **Missing from the estimate** | **23.2 ms** (57.8 - 34.6) |
| Tone | 0:49 of 10:00, from `SPEAKER` |
| Dropouts | 0 out, 0 in |
| Clock | -14 ppm out, +1 ppm in (`FOLD_MIC`) |
| FM-1 | Not checked |

## What it says so far

**Recording delay (C11): open. One run cannot settle it.**

- Within the run the estimate is steady: 19 clicks agree to 1.1 ms. But it leaves out 23.2 ms, most likely the phone's own sound processing at the speaker, the mic or both. This check cannot tell which.
- So C11 must not start with a trim of 0 on the speaker. Overdubs could land up to about 23 ms late.
- **Compare the missing part between runs, not the 57.8.** "Android's estimate" is read at one moment and moves with how full the buffer is. The missing part does not, and it is what C11 has to correct.

| To settle | Evidence | Then |
|---|---|---|
| Can the estimate be the base? | Three more runs of the clicks, one of them after restarting the app and one folded shut. About 15 seconds each; the tone can be stopped | Missing part within 5 ms every time: estimate plus a fixed correction. More than 5 ms: tap-along joins first-time setup, as the plan says |
| How much of the 23.2 ms is the speaker? | One tap-along on the Fold once C11 exists | That part becomes the starting trim for `SPEAKER`. The mic's part never touches FM-1 recordings |
| What does FM-1 audio add? | "Note to sound" in the FM-1 check. It holds the FM-1's own response time too | A ceiling for the USB input part, not an exact value |

**The missed click: probably ordinary.** In a simulated room the finder hears 20 of 20 at 20 dB or more above the hiss. One knock in the 300 ms before a click hides that click, and so does a first click that comes out at a tenth of its loudness, as when a speaker wakes up. Both give 19 of 20 and leave the delay unchanged. The report does not say which click was missed. If every run gives 19, look at the first click.

**Layouts (C6).** 600 dp separates Cover Screen (475 wide) from Unfolded (704 or more), so the rule holds upright. Turned on its side, the Cover Screen would be 751 wide and only 475 high, and width alone would call that Unfolded. C6 should ask for 600 dp on both sides.

**Audio engine (C25).** No reason yet to move to C++/Oboe. The rule needs the full 10 minutes with folding.

**Memory (C10).** 512 MB per app leaves room for the 100 MB loop budget.
