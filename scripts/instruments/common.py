"""Reading, measuring and packing recordings for Tomo. Needs numpy, scipy and ffmpeg."""
import math
import subprocess
from pathlib import Path

import numpy as np
from scipy import signal

RATE = 48_000
MARK_AT = 480  # a click near the start, so that the app can tell where the sound really begins after decoding
LEAD = 4_800
GAP = 960
TAIL = 2_400  # at the end of a file that has another behind it, if a decoder is late
PART_SECONDS = 30  # a phone opens the files of one instrument side by side
MOST_PARTS = 6


def read(path, channels=1, rate=RATE):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le", "-ac", str(channels), "-ar", str(rate), "-"], capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.float32).astype(np.float64).reshape(-1, channels)


def db(x):
    return 20 * math.log10(max(x, 1e-9))


def from_onset(x, before=0.002, floor=-20):
    """Cuts what comes before the sound, so that a tap is heard at once."""
    env = np.abs(x).max(axis=1)
    first = int(np.argmax(env > env.max() * 10 ** (floor / 20)))
    start = max(0, first - int(before * RATE))
    x = x[start:].copy()
    rise = min(int(0.0008 * RATE), len(x))
    x[:rise] *= np.linspace(0, 1, rise)[:, None]
    return x


def ending(x, seconds, tail=0.45):
    """Shortened, with the last part fading out like a sound that rings off by itself."""
    n = min(len(x), int(seconds * RATE))
    x = x[:n].copy()
    fade = int(n * tail)
    x[n - fade:] *= (0.5 + 0.5 * np.cos(np.linspace(0, math.pi, fade)))[:, None] ** 1.5
    return x


def bell(x, hz, gain, width=1.0):
    """Louder or softer around one tone."""
    a = 10 ** (gain / 40)
    w = 2 * math.pi * hz / RATE
    alpha = math.sin(w) * width / 2
    b = [1 + alpha * a, -2 * math.cos(w), 1 - alpha * a]
    c = [1 + alpha / a, -2 * math.cos(w), 1 - alpha / a]
    return signal.lfilter(np.array(b) / c[0], np.array(c) / c[0], x, axis=0)


def heard(x, seconds=0.35):
    """How loud it comes across at its start: weighted like the ear, roughly, and both sides on their own."""
    y = x[: int(seconds * RATE)]
    y = signal.sosfilt(signal.butter(2, 60 / (RATE / 2), "high", output="sos"), y, axis=0)
    y = y + 0.6 * signal.sosfilt(signal.butter(1, 1_500 / (RATE / 2), "high", output="sos"), y, axis=0)
    return db(math.sqrt(np.mean(y ** 2)))


def pitch(x, midi):
    """The real pitch as a MIDI note with cents, looking around the one it should be."""
    y = x.mean(axis=1)[int(0.08 * RATE): int(0.08 * RATE) + int(1.2 * RATE)]
    size = 1 << 19
    spec = np.abs(np.fft.rfft(y * np.hanning(len(y)), size))
    found = []
    for k in (1, 2, 3, 4):
        f = 440 * 2 ** ((midi - 69) / 12) * k
        if f > 6_000:
            break
        lo, hi = int(f * 2 ** (-0.7 / 12) * size / RATE), int(f * 2 ** (0.7 / 12) * size / RATE) + 1
        i = lo + int(np.argmax(spec[lo:hi]))
        found.append((1200 * math.log2(i * RATE / size / f), spec[i]))
    best = max(m for _, m in found)
    strong = [(c, m) for c, m in found if m > best * 0.15]
    # Overtones of stiff strings are sharp, so the lowest strong tone counts.
    return midi + strong[0][0] / 100


def save(folder, name, head, pieces, channels):
    """pieces: (index line without place, samples). Writes name.txt and name.ogg, and name-2.ogg and so on for long ones."""
    peak = max(np.abs(p).max() for _, p in pieces)
    seconds = sum(len(p) + GAP for _, p in pieces) / RATE
    parts = min(MOST_PARTS, math.ceil(seconds / PART_SECONDS))
    lead = np.zeros((LEAD, channels))
    lead[MARK_AT: MARK_AT + 24] = 0.8
    lead[MARK_AT + 24: MARK_AT + 48] = -0.8
    files, lines, starts, at = [[lead]], [head], [0], LEAD
    rate = 72 if channels == 1 else 128
    for line, p in pieces:
        if at - starts[-1] > seconds * RATE / parts and len(files) < parts:
            files[-1].append(np.zeros((TAIL, channels)))
            starts.append(at + TAIL)
            files.append([lead])
            at = starts[-1] + LEAD
        files[-1] += [p / peak * 0.89, np.zeros((GAP, channels))]
        lines.append(f"{line} {at} {len(p)}")
        at += len(p) + GAP
    for old in Path(folder).glob(f"{name}*.ogg"):
        if old.stem == name or old.stem[len(name) + 1:].isdigit():
            old.unlink()
    size = frames = 0
    for i, pcm in enumerate(files):
        ogg = Path(folder) / (f"{name}.ogg" if i == 0 else f"{name}-{i + 1}.ogg")
        pcm = np.concatenate(pcm).astype(np.float32)
        # Opus with the longest packets there are: a phone needs as long for a short one, and then a piano takes ages to open.
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", str(channels), "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact",
                        "-c:a", "libopus", "-b:a", f"{rate}k", "-vbr", "on", "-frame_duration", "120", "-application", "audio", str(ogg)], input=pcm.tobytes(), check=True)
        size += ogg.stat().st_size
        frames += len(pcm)
    lines[1:1] = [f"whole {channels} {frames} {MARK_AT}"] + ([f"part {at}" for at in starts] if len(starts) > 1 else [])
    (Path(folder) / f"{name}.txt").write_text("\n".join(lines) + "\n")
    print(f"{name:16} {size / 1e6:5.2f} MB packed in {len(files)}, {frames * channels * 2 / 1e6:5.1f} MB in memory, {len(pieces)} recordings")
