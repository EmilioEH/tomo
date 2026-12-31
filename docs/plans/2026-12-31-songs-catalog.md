# Songs: his catalog

Emilio, 2026-12-31: "songs tab shows your catalog, allows you to export share, name, meta data. Idk all that type stuff". Before that: "To me a jam is live in the moment. A song is a recorded piece of music."

## What he sees

- **Songs.** The one he is in stands first, with `Save`. Under it every saved song with its cover, length, key and day, and a play button that opens and plays it.
- **One song.** Cover, name, artist, `Save song` or `Keep jamming`, what is in it, its recordings, a way to make another (`Play it live`, or let Tomo mix it), a note only for him, and delete. Unfolded it stands beside the list.
- **Recordings.** All of them, live ones and mixes. A tap opens one: `Small` (M4A) or `Full` (WAV) with the size of each, `Send it`, name, artist, note, delete.
- **Covers** are Tomo's two shapes, drawn from the song: the first two tracks give their colors, each other track is a small pick, the key gives what is behind them, the tempo how they stand. `Cover.kt`; nothing is saved for it.

## Rules

- The artist is `TomoSettings.artist` unless a song or a recording has another. A song that has none of its own saves nothing.
- Inside a file go name, artist and, in an M4A, the cover. The note never leaves Tomo. The page says before he sends it which name other apps will show.
- A recording is called like its song until he names it. Renaming the song renames only those. If the song is gone, the name it had then is used.
- Deleting a song asks about its recordings and keeps them unless he says otherwise. `Save a copy` is another song, and the recordings stay with the first.
- Nothing unsaved is lost. When he opens a song or starts a new one, what he had becomes his last jam. If that place is taken, the older one becomes a song of its own.
- A finished mix is kept with the recordings first. A copy goes to `Music/Tomo` only when he sends it.

## How it is kept

- `SessionDoc.about` (`SongAbout`: artist, note). A song with either is version 11 (10 is for his own drum kits). All others stay what they were.
- `SessionSummary` has tempo, key, length and kinds of track, worked out from the song and never saved. The folders are read once, away from the main thread, and no sound is opened for the list.
- `SessionDoc.draftId` is only in his last song, which was never saved: the id it gets once it is, so recordings made before still find it. No song is ever saved over another: `JamKeeper.freeId` looks first.
- When the phone is full, a last song that waits stays where it is, and nothing takes its place.
- `SessionStore.describe` changes only `session.json`, written whole and then swapped.
- `<id>.json` beside `<id>.wav` (`RecordingDoc`), written after the sound. If it is missing or broken, the recording still shows and plays.
- `AacFile` uses the phone's own AAC encoder. `FileTags` writes the words: for an M4A a new `moov` at the end with name, artist and cover, so no sound moves; for a WAV a `LIST` and an ID3 chunk after the sound.

## Later, if he asks

Each track as its own file. Mutes that land on the next bar.
