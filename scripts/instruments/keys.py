"""The recorded instruments that play notes. Run: keys.py <folder with the cloned sources> <folder to write to> [which ones]"""
import re
import struct
import sys
from pathlib import Path

import numpy as np
from scipy import signal

from common import RATE, bell, db, ending, from_onset, heard, pitch, read, save

SRC, OUT = Path(sys.argv[1]), Path(sys.argv[2])
NAMES = {"c": 0, "d": 2, "e": 4, "f": 5, "g": 7, "a": 9, "b": 11}


def midi(text, octave_of_c4=4):
    m = re.fullmatch(r"([a-gA-G])(s|#|b)?(-?\d)", text)
    return 12 * (int(m[3]) + 5 - octave_of_c4) + NAMES[m[1].lower()] + {"s": 1, "#": 1, "b": -1, None: 0}[m[2]]


def seconds(note, low, high):
    """Low notes ring longer. From E2 to E6 it goes from [low] to [high]."""
    return float(np.interp(note, [40, 88], [low, high]))


def instrument(name, layers, channels, times, quality=6, span=(0, 127)):
    """layers: (loudest velocity, {note: samples}) from soft to hard."""
    pieces = []
    before = 0
    report = []
    for most, notes in layers:
        roots = sorted(notes)
        cut = {n: from_onset(notes[n]) for n in roots}
        # A straight line through how loud the notes are keeps the instrument's own balance and evens out the bumps.
        loud = np.array([heard(cut[n]) for n in roots])
        line = np.poly1d(np.polyfit(roots, loud, 1)) if len(roots) > 2 else np.poly1d([loud.mean()])
        middle = line(np.clip(60, roots[0], roots[-1]))
        for i, n in enumerate(roots):
            gain = 10 ** ((-20 + (line(n) - middle) * 0.6 - loud[i]) / 20)
            real = pitch(cut[n], n)
            report.append(f"{n}{(real - n) * 100:+.0f}")
            low = span[0] if i == 0 else (roots[i - 1] + n) // 2 + 1
            high = span[1] if i == len(roots) - 1 else (n + roots[i + 1]) // 2
            pieces.append((f"zone {low} {high} {before + 1} {most} {real:.3f}", ending(cut[n] * gain, seconds(n, *times))))
        before = most
    save(OUT, name, "keys", pieces, channels, quality)
    print("   cents off:", " ".join(report))


def meta(folder, pattern):
    """All files that match, by note. The first string that has a note keeps it."""
    found = {}
    for f in sorted((SRC / "Meta-open-sound/systems/instruments" / folder / "ogg").glob("*.ogg")):
        m = re.fullmatch(pattern, f.name)
        if m:
            found.setdefault(midi(m[1]), f)
    return found


def every(files, low, high, step, channels=1):
    return {n: read(files[n], channels) for n in range(low, high + 1, step) if n in files}


def guitar(folder, stem, layer, strings=("LowE", "A", "D", "G", "B", "HighE"), starts=(40, 45, 50, 55, 59, 64)):
    """Each note from the string on which a player would find it first."""
    found = {}
    for string, start in zip(strings, starts):
        for n, f in meta(folder, rf"{stem}_String{string}_{layer}_([A-G]s?\d)_01\.ogg").items():
            if n >= start:
                found[n] = f
    return found


def piano():
    layer = lambda v: every(meta("meta-piano", rf"INSPiano_Vel0{v}_([A-G]s?\d)_01\.ogg"), 34, 97, 3)
    instrument("upright-piano", [(78, layer(2)), (108, layer(3)), (127, layer(4))], 1, (5.0, 2.2))


def guitars():
    nylon = lambda l: every(guitar("meta-nylon-guitar", "INSGuitarNylon", l), 40, 83, 3)
    instrument("nylon-guitar", [(96, nylon("Vel01Finger")), (127, nylon("Vel02Pick"))], 1, (4.2, 2.2))
    steel = lambda l: every(guitar("meta-steel-guitar", "INSGuitarSteel", l), 40, 84, 3)
    instrument("steel-guitar", [(78, steel("Vel01")), (108, steel("Vel02")), (127, steel("Vel03"))], 1, (4.5, 2.2))


def fuller(x):
    """A phone plays little of a bass but its overtones, so those come forward a bit."""
    return bell(x, 800, 7, 1.8)


def basses():
    each = lambda notes: {n: fuller(x) for n, x in notes.items()}
    finger = meta("meta-electric-bass", r"INSBassElectric_String[EADG]_Finger_([A-G]s?\d)_01\.ogg")
    pick = meta("meta-electric-bass", r"INSBassElectric_String[EADG]_Pick_([A-G]s?\d)_01\.ogg")
    instrument("jazz-bass", [(112, each(every(finger, 28, 55, 3))), (127, each(every(pick, 28, 55, 3)))], 1, (3.4, 2.6))
    pizz = lambda v, r: {midi(f.name.split("_")[0]): fuller(read(f)) for f in (SRC / "karoryfer.meatbass/Samples/pizz").glob(f"[a-g]*_vl{v}_rr{r}.wav") if midi(f.name.split("_")[0]) <= 62}
    instrument("double-bass", [(78, pizz(2, 1)), (108, pizz(3, 1)), (127, pizz(4, 1))], 1, (3.0, 2.0))


def vcsl():
    vibes = lambda kind, v: {midi(f.name.split("_")[2], 3): read(f, 2) for f in (SRC / "VCSL/Idiophones/Struck Idiophones/Vibraphone").glob(f"{kind} Mallets/*_v{v}_rr*_Main.wav")}
    instrument("vibraphone", [(108, vibes("Soft", 2)), (127, vibes("Hard", 2))], 2, (4.5, 3.0))
    harp = lambda v: {n: read(f, 2) for f in (SRC / "VCSL/Chordophones/Composite Chordophones/Concert Harp").glob(f"*_{v}[0-9].wav") if 36 <= (n := midi(f.name.split("_")[1])) <= 100}
    instrument("harp", [(100, harp("mf")), (127, harp("f"))], 2, (4.5, 2.0))


def wurlitzer():
    folder = SRC / "GregSullivan.E-Pianos/Wurlitzer EP200/Samples"

    def loop_of(f):
        data = f.read_bytes()
        at = data.index(b"riffsmpl") + 12
        start, end = struct.unpack("<2I", data[at + 36 + 8: at + 36 + 16])
        return start, end

    def whole(f, note):
        """The recordings are short and end in a loop. It goes round here, getting softer at the speed of the recording."""
        x = read(f, rate=44_100)
        start, end = loop_of(f)
        end = min(end + 1, len(x))
        size = end - start
        half = len(x) // 2
        level = lambda a: db(np.sqrt(np.mean(x[a: a + 8_820] ** 2)))
        falls = min(-5.0, (level(max(0, end - 8_820)) - level(half // 2)) / ((end - 8_820 - half // 2) / 44_100))
        out = [x[:end]]
        times = int(5.0 * 44_100 / size) + 1
        loop = x[start:end]
        tail = np.tile(loop, (times, 1))
        t = np.arange(len(tail)) / 44_100
        tail = tail * (10 ** (falls * t / 20))[:, None]
        return signal.resample_poly(np.concatenate(out + [tail]), 160, 147, axis=0)

    def layer(v):
        files = {midi(f.stem[: -len(v)]): f for f in folder.glob(f"*{v}.flac") if re.fullmatch(rf"[a-g]b?\d{v}", f.stem)}
        return {n: whole(f, n) for n, f in files.items()}

    instrument("wurlitzer", [(70, layer("pp")), (100, layer("mp")), (118, layer("f")), (127, layer("ff"))], 1, (4.5, 2.0))


JOBS = {j.__name__: j for j in (piano, guitars, basses, vcsl, wurlitzer)}
for job in sys.argv[3:] or JOBS:
    JOBS[job]()
