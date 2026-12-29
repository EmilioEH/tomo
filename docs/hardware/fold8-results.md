# Fold 8 results

Real measurements, newest run last. What may go in here and how to read it: [`README.md`](README.md).

**Where Stage 1 stands:** the Fold and the FM-1 (Melodee) hear each other through Android's normal APIs, both ways. Whether the FM-1's sound has gaps is not settled: the first count was made by a meter that can be fooled. The next test build has a better one.

| Stage 1 check | State |
|---|---|
| Phone sound, 10 minutes while folding and unfolding | Partly: 49 seconds, no dropouts. Not known yet whether he heard crackle, or folded it during the run |
| FM-1: right name, plays the test notes | Yes: `Melodee FM-1`, `FM-1_91061`. He heard the 20 notes from the FM-1 itself |
| Sound stays on the phone with the FM-1 plugged in | Yes: Tomo's tone came from `SPEAKER` |
| FM-1's sound without gaps | Open, see run 2 |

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

## Run 2: 2026-12-29, with the FM-1

Same build and phone, right after run 1. Melodee on the FM-1.

| What | Result |
|---|---|
| USB name, identity | `Melodee FM-1`, `FM-1_91061`, no full answer asked for. Flash chip not reported, as expected |
| MIDI port | Open in 28 ms |
| Clock send jitter | 10.6 ms. Not a jitter, see below |
| Note to FM-1 sound over USB | 39.0 ms, spread 6.7 ms, heard 19 of 20. Android's estimate for the USB part: 6.3 ms |
| Tone | 1:08 of 10:00, from `SPEAKER`, 0 dropouts, clock -8 ppm |
| FM-1's sound (`USB_FM1`) | 14 dropouts and +2010 ppm. **Do not build on either number** |

## What it says so far

**The 14 gaps and the +2010 ppm: probably one mistake in our meter.**

- The meter judged by when sound arrived. Android passes USB sound on in lumps. When a lump is almost, but not quite, a whole number of our 441-frame blocks, arrivals swing by up to 10 ms every few seconds, and each swing counted as a gap.
- In a simulation with lumps of 440 or 880 frames, a perfect stream from a clock 800 ppm fast gives 11 to 15 "gaps" and +1,700 to +2,060 ppm in 68 seconds. Which lump size this phone uses is not known. The sizes in Android's own USB code (224, 448) would not do this, so it is a likely cause and not a proven one.
- The two numbers are tied: every counted gap was added back to the sound's length, which made the clock look faster.
- Melodee's source sets the FM-1's clock to 44,117.6 Hz, about +400 ppm, and other notes measured up to about +1,000. A true +2010 would be odd.
- What run 2 cannot rule out: some real gaps among the 14.

**So nothing changes in C9 yet.** 1,500 ppm stays the limit until the next run. C9 must follow the times Android gives for the sound, or a buffer level averaged over several seconds. The level of one moment swings the same way as our meter did.

**Changed in the check (C2, C3), for the next build:** gaps and speed now come from the times at which the sound was recorded (`GapMeter`), and a real gap no longer disturbs the speed. After lost sound, `FrameClock` corrects itself within a second instead of about three. Gaps shorter than about 5 ms are not counted.

| Next run says | Then |
|---|---|
| 0 to 1 dropouts in, "Old gap count" high, "steady to" under 3 ms | The 14 were a miscount |
| Dropouts in about as high as the old count | Real gaps. Find out where before the looper (C10): the FM-1, the cable or Android |
| "Steady to" above 3 ms | Android's times are too rough here. Neither count can be trusted, and the test has to look at the sound itself |
| Clock in above +1,500 ppm | Widen C9 and its test first, as the plan says |

**Note to sound, 39.0 ms.** Melodee holds 512 frames (11.6 ms) back on purpose before it sends sound over USB, and works in blocks of 128 frames (2.9 ms). Android's 6.3 ms knows nothing of this. The rest is sending the note, the start of the patch and what the phone hides. For C11 this means that FM-1 recordings have a hidden delay of their own, about 12 ms or more on Melodee and likely different for each firmware.

**The spread, 6.7 ms,** is how unevenly the notes start. It does not matter for recording, because sound is lined up by its own times. It is worth hearing in Stage 2.

**Clock send jitter, 10.6 ms (#13).** The check waits "20 ms" 23 times in a row, and each wait runs a little long. About 0.5 ms each adds up to this number. It says nothing yet about how evenly ticks leave.

**The missed one:** 19 of 20 in both checks. The next build says which one was missed.


**Recording delay (C11): open. One run cannot settle it.**

- Within the run the estimate is steady: 19 clicks agree to 1.1 ms. But it leaves out 23.2 ms, most likely the phone's own sound processing at the speaker, the mic or both. This check cannot tell which.
- So C11 must not start with a trim of 0 on the speaker. Overdubs could land up to about 23 ms late.
- **Compare the missing part between runs, not the 57.8.** "Android's estimate" is read at one moment and moves with how full the buffer is. The missing part does not, and it is what C11 has to correct.

| To settle | Evidence | Then |
|---|---|---|
| Can the estimate be the base? | Three more runs of the clicks, one of them after restarting the app and one folded shut. About 15 seconds each; the tone can be stopped | Missing part within 5 ms every time: estimate plus a fixed correction. More than 5 ms: tap-along joins first-time setup, as the plan says |
| How much of the 23.2 ms is the speaker? | One tap-along on the Fold once C11 exists | That part becomes the starting trim for `SPEAKER`. The mic's part never touches FM-1 recordings |
| What does FM-1 audio add? | "Note to sound" in the FM-1 check. It holds the FM-1's own response time too | A ceiling for the USB input part, not an exact value |

**The missed click in run 1: probably ordinary.** In a simulated room the finder hears 20 of 20 at 20 dB or more above the hiss. One knock in the 300 ms before a click hides that click, and so does a first click that comes out at a tenth of its loudness, as when a speaker wakes up. Both give 19 of 20 and leave the delay unchanged. The report does not say which click was missed. If every run gives 19, look at the first click.

**Layouts (C6).** 600 dp separates Cover Screen (475 wide) from Unfolded (704 or more), so the rule holds upright. Turned on its side, the Cover Screen would be 751 wide and only 475 high, and width alone would call that Unfolded. C6 should ask for 600 dp on both sides.

**Audio engine (C25).** No reason yet to move to C++/Oboe. The rule needs the full 10 minutes with folding.

**Memory (C10).** 512 MB per app leaves room for the 100 MB loop budget.
