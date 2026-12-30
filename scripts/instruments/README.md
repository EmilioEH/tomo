# Tomo's recorded instruments

These scripts make `data/audio/src/main/assets/instruments/`: the recordings of an instrument one after the other in OGG files of about 30 seconds, so that a phone can open them side by side, and one index beside them.

1. Clone the sources that `data/audio/src/main/assets/instruments-credits.txt` names into one folder, under their own names (`Meta-open-sound`, `VCSL`, `GregSullivan.E-Pianos`, `karoryfer.meatbass`, `virtuosity_drums`, `karoryfer.big-rusty-drums`). Read each license file. The versions used on 2026-12-30: a35af6c, 7f9e4b5, 8c3e581, ac9e859, 9f04cf9, f07ce00.
2. `python3 scripts/instruments/keys.py <sources> data/audio/src/main/assets/instruments`
3. `python3 scripts/instruments/kits.py <sources> data/audio/src/main/assets/instruments`

They need numpy, scipy and ffmpeg.

An index: `keys` or `kit` (with `chokes` if closing the hi-hat ends the open one), then `whole <channels> <frames> <where the click is>`, then `part <from>` for each file if there are several, then for each recording
`zone <lowest note> <highest note> <softest> <hardest> <its real pitch> <from> <frames>` or `hit <pad> <hardest> <from> <frames>`.
The click at the start of each file is there because decoders may shift everything by a few milliseconds.

How loud each one is played stands in `PartSound.kt` and `Patches.kt`. It was worked out against the sounds Tomo had before, half through a phone's speaker and half as headphones would play it.
