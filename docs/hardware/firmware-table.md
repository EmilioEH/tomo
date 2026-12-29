# What was tried on a real FM-1

Last changed on 2026-12-29. **Tried** means someone did it on a real FM-1. **Source** means we read it in that firmware's own code or manual and tested Tomo against a pretend FM-1. **Second hand** means we only have it from another project. None of the last two is the first.

| Firmware | Found by name | Plays from Tomo | Knobs | Screen text | Its clock | Its keys play samples |
|---|---|---|---|---|---|---|
| **Melodee 1.6.1** | **Tried** | **Tried**: test notes only | Source | It has none | Source | Source |
| FoMni-1 0.5.1 | Source | Source | It takes none | Source | Source | Source |
| LOOM-8 | Source | Source | Source | Source | Source | Source |
| SLOOP 2.8.5+ | Source, asks once | Source | Source | It has none | Source, off until he turns it on | Source |
| ORBIT 1.0 | Source, asks once | Source | Source | It has none | Source, off until he turns it on | Source |
| JAN3000 v0.3-alpha | Source | Source | Source | It has none | Source | Source |
| Felucca | Source, asks once | Source | Source | It has none | Found none in its source | Source |
| Stock V15, V16 | Second hand | Second hand | Second hand | It has none | Not known | Not known |
| FM1 Open | Second hand | Source | Second hand | It has none | Source, a setting | Source, a setting |

What "Tried" on Melodee covers is in [`fold8-results.md`](fold8-results.md): it was found by its right name, 20 test notes sounded, its sound reached the Fold without gaps, and Tomo's own sound stayed on the phone. Emilio also plays it with the Stage 2 test apps; nothing has been written down from that yet.

## Only a real FM-1 can settle

- Whether 0.2 seconds is the right time to ignore echoes, and 0.03 seconds the right length for a string (`EchoFilter`, `FomniKeys`).
- Whether knobs feel smooth at 100 messages a second, and whether that is too much for a busy song.
- Whether the FM-1 stays on the beat with Tomo for 5 minutes, and Tomo with the FM-1.
- How long a key takes from the FM-1 to a sample on the Fold's speaker.
- Whether a chord that was held when the cable came out ends when it goes back in.
- The USB name and the full identity of Stock V15, V16 and FM1 Open.
- LOOM-8 with `USB AUDIO` on Stereo: whether Android then records it.

Emilio chose not to run long test lists. So these are for whoever plays that firmware next: change a cell to **Tried** only with a line in `fold8-results.md` or a new results file that says what was done.

## Long runs on a computer

| Test | Result on 2026-12-29 |
|---|---|
| One hour in test time, cable in and out every 30 seconds, five firmwares in turn, both sides playing at full speed (`OneHourSoakTest`) | 850,000 messages out, 200,000 keys in. No stuck note, no stuck pedal, memory grew by less than 10 KB |
| 10,000,000 random and bent messages against the outgoing gate (`TOMO_GATE_ROUNDS=10000000`) | Nothing outside the allowlist got through |

Run the second one again before a 1.0 build: `TOMO_GATE_ROUNDS=10000000 ./gradlew -Ptomo.coreOnly=true :core:midi:test`.
