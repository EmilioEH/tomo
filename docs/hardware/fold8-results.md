# Fold 8 results

Real measurements, newest run last. What may go in here and how to read it: [`README.md`](README.md).

**Stage 1 is done.** Emilio said yes on 2026-12-29, after three runs. The Fold and the FM-1 (Melodee) hear each other through Android's normal APIs, both ways, and the FM-1's sound has no gaps. He chose not to run the remaining tests, so those points are **not measured**. They are not passed.

| Stage 1 check | State |
|---|---|
| FM-1: right name, plays the test notes | Yes: `Melodee FM-1`, `FM-1_91061`. He heard all 20 notes from the FM-1 itself |
| Sound stays on the phone with the FM-1 plugged in | Yes: Tomo's tone came from `SPEAKER` |
| FM-1's sound without gaps | Yes, for 1 minute (run 3) |
| Phone sound without gaps | Yes, for 49 seconds and for 2 minutes |
| 10 minutes while folding and unfolding, any crackle | **Not measured** |
| Same delay in every run | Two runs agree. After a restart and folded shut: **not measured** |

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
| Clock send jitter | 10.6 ms. Not a jitter (#13) |
| Note to FM-1 sound over USB | 39.0 ms, spread 6.7 ms, heard 19 of 20. Android's estimate for the USB part: 6.3 ms |
| Tone | 1:08 of 10:00, from `SPEAKER`, 0 dropouts, clock -8 ppm |
| FM-1's sound (`USB_FM1`) | 14 dropouts and +2010 ppm. **Both wrong**, see run 3 |

## Run 3: 2026-12-29, build `stage-1-build-5`, with the better gap counter

| What | Phone (`FOLD_MIC`) | FM-1 (`USB_FM1`) |
|---|---|---|
| Delay | Speaker to mic 58.5 ms, spread 8.6 | Note to sound 38.5 ms, spread 7.3 |
| Android's estimate | 37.1 ms | 6.6 ms |
| Heard | 17 of 20 (missed 3, 6, 15) | 15 of 20 (missed 11, 14, 15, 19, 20) |
| Tone | 2:02 of 10:00, `SPEAKER`, 0 dropouts, -4 ppm | 1:00 of 10:00, `SPEAKER`, 0 dropouts, -9 ppm |
| **Dropouts in** | 0, lost 0.0 ms, steady to 0.3 ms | **0, lost 0.0 ms, steady to 2.2 ms** |
| Old gap count | 0 | 12 |
| **Clock in** | 0 ppm | **+445 ppm** |
| Wait before Tomo has it | -0.3 to 13.8 ms | -6.7 to 28.5 ms |

Windows also listed 751 x 475: the Cover Screen on its side. Clock send jitter 4.7 ms (#13: adds up small waits, not a jitter). MIDI port open in 23 ms.

## What Stage 1 decides

| Question in the plan | Answer |
|---|---|
| Does FM-1 MIDI and audio show up through Android's normal APIs? | Yes. Go on |
| More than 1 dropout in 10 minutes while folding? | Not measured. No dropouts in about 5 minutes over three runs, folding not noted. **Tomo counts during normal play instead**, see below. C25 stays where it is |
| Does the delay differ by more than 5 ms between runs? | Not in the two runs we have: Android's estimate was 23.2 and 21.4 ms short. **Android's estimate stays the base** |
| Is the FM-1's clock more than 1,500 ppm off? | No, +445 ppm. C9 keeps its range |
| Does the identity match the brief? | Yes, Melodee 1.6.1 |

## What this changes in later tasks

- **C6, layouts:** Unfolded means 600 dp or more on **both** sides. Turned on its side, the Cover Screen is 751 wide and only 475 high.
- **C6, gaps while playing:** keep `HostStatus.outputDropouts` and the minutes played, and show both on "Check my setup" and in **Share results**. Nothing pops up. More than 1 gap in 10 minutes means C25 before the looper (C10).
- **C9, gaps from the FM-1:** run `GapMeter` on the FM-1's sound and show it in the same place. USB sound reaches Tomo in lumps: its wait swung by 35 ms in run 3. So the buffer has to hide late blocks of up to **40 ms**, not 20, and has to follow the times of the sound or a level averaged over several seconds.
- **C11, delay:** the `SPEAKER` trim starts at **+22 ms**, the middle of 23.2 and 21.4. That is the speaker's and the mic's hidden part together, so it may be a few ms too much for the speaker alone. Tap-along is **optional**, offered if loops feel late, and not part of first-time setup.
- **C11, FM-1 input:** Melodee holds its USB sound back by 512 frames (11.6 ms) on purpose, and Android's estimate knows nothing of this. Add it for Melodee. Other firmwares: not known.
- **C11, finding notes:** `findOnsets` misses notes that ring into each other, see below. Tap-along needs a finder that looks for a rise near the time a note is expected.

## How we got there

**The 14 gaps and +2010 ppm of run 2 were a miscount.** The old meter judged by when sound arrived. Android passes USB sound on in lumps, and lumps that do not fit our 441-frame blocks make arrivals swing by up to 10 ms every few seconds. Each swing counted as a gap, and each gap was added to the sound's length, which made the clock look faster. A simulation with lumps of 440 or 880 frames gave the same picture. In run 3 the old meter still counted 12 in a minute in which nothing was lost.

**The five missed notes: our finder, most likely.** He heard all 20 from the FM-1, and Melodee copies the USB sound from the same mix, before `MASTER`. No sound was lost in the minute after the notes. The finder wants each note to start at least three times louder than what still rings from the one before, half a second earlier. In a simulation, notes that take 0.2 to 0.4 seconds to fade give 11 to 20 of 20, with spreads up to 10 ms: the same picture as here. The notes themselves were not recorded, so this is not proven.

**The three missed clicks and the wider spread:** a sound in the room just before a click hides it or shifts it by a few ms. One such knock did the same in a simulation. The middle value barely moves, so the delay above still holds.

**Note to sound, about 39 ms:** sending the note, Melodee's blocks of 128 frames (2.9 ms), the start of the patch, the 11.6 ms above and Android's 6.6 ms. It is only an upper limit for the USB input.

**Memory (C10).** 512 MB per app leaves room for the 100 MB loop budget.

## The full build: not on a real Fold or FM-1 yet

What only a machine has seen so far (2026-12-30):

| What | Where | Result |
|---|---|---|
| 4 loops, 6 of his sounds and every effect, 60 s, folding every 8 s | Android 16 emulator without a graphics chip | 1 and 2 gaps in two runs, the loops went on |
| The same sound without a screen | A computer, plain Java | Takes 2% of the time it has |
| WAV, MP3, M4A and OGG at 44.1 and 48 kHz | The same emulator | All open, at the right length |
| Save a jam, end Tomo, open it again; and the same without saving | The same emulator | Both came back |
| Recording from another app and from the mic, with Tomo's own click running | The same emulator | Android goes along with it, and Tomo does not hear itself. The emulator has no sound to record |
| A mix of one time round | The same emulator | A 15-second file in `Music/Tomo` for 10 seconds of loops and the last echo |

Nobody has measured yet, and only a real Fold and FM-1 can tell:

- Gaps while everything plays on the Fold (C25), and whether its battery or heat minds.
- Whether loops land where he heard them. Tomo starts from the 22 ms measured on his Fold for the speaker, and 0 for everything else.
- Melodee's drum pads on Channel 4. The channel comes from Melodee's source; no FM-1 has played it.
- The FM-1 starting, stopping and keeping time with the loops, and the loops following the FM-1.
- FM-1 keys playing his sounds, live knobs, and sound sent back to the FM-1.
- Recording from another app on the Fold, and whether closing the Fold ends it.
- Headphones, Bluetooth, and pulling either out while the loops play.
