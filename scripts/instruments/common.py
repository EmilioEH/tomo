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
    """pieces: (index line without place, samples). Writes name.ogg and name.txt."""
    peak = max(np.abs(p).max() for _, p in pieces)
    lead = np.zeros((LEAD, channels))
    lead[MARK_AT: MARK_AT + 24] = 0.8
    lead[MARK_AT + 24: MARK_AT + 48] = -0.8
    out, lines, at = [lead], [head], LEAD
    rate = 72 if channels == 1 else 128
    for line, p in pieces:
        out += [p / peak * 0.89, np.zeros((GAP, channels))]
        lines.append(f"{line} {at} {len(p)}")
        at += len(p) + GAP
    pcm = np.concatenate(out).astype(np.float32)
    ogg = Path(folder) / f"{name}.ogg"
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", str(channels), "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", # Opus with the longest packets there are: a phone needs as long for a short one, and then a piano takes ages to open.
                    "-c:a", "libopus", "-b:a", f"{rate}k", "-vbr", "on", "-frame_duration", "120", "-application", "audio", str(ogg)], input=pcm.tobytes(), check=True)
    lines.insert(1, f"whole {channels} {len(pcm)} {MARK_AT}")
    (Path(folder) / f"{name}.txt").write_text("\n".join(lines) + "\n")
    print(f"{name:16} {ogg.stat().st_size / 1e6:5.2f} MB packed, {len(pcm) * channels * 2 / 1e6:5.1f} MB in memory, {len(pieces)} recordings")
