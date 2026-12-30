"""The drum kits: recorded ones, recorded ones that are bent into a style, and calculated ones.
Run: kits.py <folder with the cloned sources> <folder to write to> [which ones]"""
import math
import sys
from pathlib import Path

import numpy as np
from scipy import signal

from common import RATE, bell, db, ending, from_onset, read, save

SRC, OUT = Path(sys.argv[1]), Path(sys.argv[2])
JAZZ, ROCK = SRC / "virtuosity_drums/Samples", SRC / "karoryfer.big-rusty-drums/Samples"
KICK, SNARE, HAT, FOURTH = range(4)

# How loud each pad of a kit comes across, next to the others.
LOUD = {KICK: -17.0, SNARE: -17.0, HAT: -27.0, FOURTH: -20.0}


# ---- bending

def tones(x, low=None, high=None, order=2):
    if low:
        x = signal.sosfilt(signal.butter(order, low / (RATE / 2), "high", output="sos"), x, axis=0)
    if high:
        x = signal.sosfilt(signal.butter(order, high / (RATE / 2), "low", output="sos"), x, axis=0)
    return x


def moved(x, semitones):
    """Faster and higher, or slower and lower, like a record."""
    n = int(len(x) / 2 ** (semitones / 12))
    at = np.arange(n) * 2 ** (semitones / 12)
    return np.stack([np.interp(at, np.arange(len(x)), x[:, c]) for c in range(x.shape[1])], axis=1)


def pushed(x, drive):
    x = x / np.abs(x).max()
    return np.tanh(x * drive) / math.tanh(drive)


def clearer(x, much, drive=5.0):
    """A phone cannot play the low tone of a kick. Pushed hard beside itself it gets overtones that a phone can."""
    x = from_onset(x)
    return mix((top(x), 1.0), (top(tones(pushed(tones(x, high=1_200), drive), 260, 4_500)), much))


def old_sampler(x, rate=26_000, bits=12):
    """What the hip hop samplers of around 1990 did to a sound."""
    hold = np.floor(np.arange(len(x)) * rate / RATE) * RATE / rate
    x = tones(x, high=rate * 0.42, order=4)[hold.astype(int).clip(0, len(x) - 1)]
    x = np.round(x * 2 ** (bits - 1)) / 2 ** (bits - 1)
    return tones(x, high=rate * 0.5, order=3)


def roomy(x, seconds, much, seed, high=6_000):
    n = int(seconds * RATE)
    noise = np.random.default_rng(seed).normal(size=(n, 2)) * np.exp(-6.9 * np.arange(n) / n)[:, None]
    noise = tones(noise, 300, high)
    noise /= np.sqrt((noise ** 2).sum(axis=0))
    x = wide(x)
    x = np.concatenate([x, np.zeros((n, 2))])
    wet = np.stack([signal.fftconvolve(x.mean(axis=1), noise[:, c])[: len(x)] for c in (0, 1)], axis=1)
    return x + wet * much


def wide(x):
    return np.repeat(x, 2, axis=1) if x.shape[1] == 1 else x


def mix(*parts):
    n = max(len(p) for p, _ in parts)
    out = np.zeros((n, 2))
    for p, gain in parts:
        p = wide(p)
        out[: len(p)] += p * gain
    return out


def top(x):
    return x / np.abs(x).max()


# ---- calculating

def t(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def hiss(seconds, seed):
    return np.random.default_rng(seed).uniform(-1, 1, (int(seconds * RATE), 1))


def thump(low, falls, fall_time, decay, seconds, drive=1.5, click=0.0, seed=1):
    """A kick: a tone that falls onto its note. falls is how many Hz above it starts."""
    at = t(seconds)
    turns = np.cumsum(low + falls * np.exp(-at / fall_time) + 6 * falls * np.exp(-at / (fall_time / 7))) / RATE
    x = np.sin(2 * np.pi * turns) * np.exp(-at / decay)
    x = np.tanh(x * drive) / math.tanh(drive)
    snap = tones(hiss(seconds, seed), 1_500, 7_000)[:, 0] * np.exp(-at / 0.004) * click
    return (x + snap)[:, None]


def metal(seconds, decay, seed, low=7_000):
    """Six odd square waves, as in the drum machines."""
    at = t(seconds)
    rng = np.random.default_rng(seed)
    x = sum(np.sign(np.sin(2 * np.pi * (f * 1.52 * at + rng.random()))) for f in (205.3, 304.4, 369.6, 522.7, 540.0, 800.0))
    x = x / 6 + 0.35 * rng.uniform(-1, 1, len(at))
    return tones(x[:, None], low, 15_000, 3) * np.exp(-at / decay)[:, None]


def hands(seed, seconds=0.5, low=900, high=3_600, tail=0.085):
    """A clap: a few hands a moment apart, then the room."""
    at = t(seconds)
    env = np.zeros(len(at))
    for i, start in enumerate((0.0, 0.0105, 0.021)):
        late = at - start
        env += np.where(late >= 0, np.exp(-late.clip(0) / 0.0042), 0)
    env += np.where(at > 0.030, 0.85 * np.exp(-(at - 0.030).clip(0) / tail), 0)
    return tones(hiss(seconds, seed), low, high) * env[:, None]


def wires(seed, seconds=0.4, body=185, decay=0.10, high=9_000, tone=0.7):
    """A snare drum of a drum machine."""
    at = t(seconds)
    skin = np.sin(2 * np.pi * (body * at + 0.9 * (1 - np.exp(-at / 0.010)))) * np.exp(-at / 0.055) + 0.6 * np.sin(2 * np.pi * body * 1.78 * at) * np.exp(-at / 0.035)
    return tone * skin[:, None] + tones(hiss(seconds, seed), 1_400, high) * np.exp(-at / decay)[:, None]


# ---- recordings

def rock(what, parts, vel, rr):
    """parts: (folder of the microphone, how much)."""
    folder, stem = what
    return mix(*[(read(ROCK / folder / mic / f"{stem}_vl{vel}_rr{rr}.flac", 2), gain) for mic, gain in parts])


def jazz(drum, stem, parts, tail):
    return mix(*[(read(JAZZ / mic / drum / f"{mic}_{stem}_{tail}.flac", 2), gain) for mic, gain in parts])


def hand(folder, stem, rr):
    return read(JAZZ / "perc/close" / folder / f"{stem}_rr{rr}_Close.wav", 2)


# ---- putting a kit together

def kit(name, pads, chokes=False):
    """pads: for each pad, a list of (loudest velocity, [versions], seconds, correction in dB)."""
    pieces = []
    for pad, layers in enumerate(pads):
        for most, versions, seconds, extra in layers:
            for x in versions:
                x = ending(from_onset(wide(x)), seconds)
                pieces.append((f"hit {pad} {most}", x * 10 ** ((LOUD[pad] + extra - loud(x)) / 20)))
    # Peaks far above the rest would make everything else quiet.
    limit = 0.95
    pieces = [(line, limit * np.tanh(x / limit * 1.0)) for line, x in pieces]
    save(OUT, name, "kit chokes" if chokes else "kit", pieces, 2, 6)


def loud(x):
    """As the ear weighs it, in its strongest 100 ms or so."""
    y = signal.sosfilt(signal.butter(2, 60 / (RATE / 2), "high", output="sos"), x, axis=0)
    y = y + 0.6 * signal.sosfilt(signal.butter(1, 1_500 / (RATE / 2), "high", output="sos"), y, axis=0)
    n = min(len(y), int(0.15 * RATE))
    return db(math.sqrt((y[:n] ** 2).sum() / (0.15 * RATE) / 2))


def acoustic():
    kick = lambda v, r: clearer(bell(bell(rock(("kick_24/kick", "k"), (("kick", 1.0), ("oh", 0.35)), v, r), 380, -4), 3_000, 6), 0.30)
    snare = lambda v, r: rock(("snare_14/center", "sn_center"), (("top", 1.0), ("btm", 0.45), ("oh", 0.7)), v, r)
    stick = lambda v, r: rock(("hihat_14/tc", "ht_tc"), (("cl", 1.0), ("oh", 0.5)), v, r)
    open_ = lambda v, r: rock(("hihat_14/open", "ht_open"), (("cl", 1.0), ("oh", 0.6)), v, r)
    two = lambda f, v: [f(v, 1), f(v, 2)]
    kit("acoustic-kit", [
        [(80, two(kick, 7), 0.7, 0), (127, two(kick, 11), 0.7, 0)],
        [(70, two(snare, 4), 0.8, 0), (100, two(snare, 7), 0.8, 0), (127, two(snare, 9), 0.8, 0)],
        [(75, two(stick, 3), 0.4, 0), (127, two(stick, 6), 0.4, 0)],
        [(80, [open_(3, 1)], 1.6, -2), (127, two(open_, 5), 1.8, -2)],
    ], chokes=True)


def jazz_kit():
    kick = lambda v, r: clearer(jazz("kick", "kick_snon", (("kickmic", 0.8), ("mid", 0.8)), f"vl{v}_rr{r}"), 0.25)
    snare = lambda v: jazz("snare", "snare_center", (("snaremic", 0.6), ("mid", 1.0)), f"vl{v}")
    ride = lambda v, r: jazz("ride", "ride_ride", (("mid", 0.8), ("oh", 0.7)), f"vl{v}_rr{r}")
    side = lambda v: jazz("snare", "snare_crossstick", (("snaremic", 0.7), ("mid", 0.9)), f"vl{v}")
    kit("jazz-kit", [
        [(80, [kick(2, 1), kick(2, 2)], 0.8, 0), (127, [kick(4, 1), kick(4, 2)], 0.8, 0)],
        [(70, [snare(10), snare(11)], 0.8, 0), (100, [snare(20), snare(21)], 0.8, 0), (127, [snare(31), snare(32)], 0.8, 0)],
        [(75, [ride(2, 1), ride(2, 2)], 2.2, 5), (127, [ride(3, 1), ride(3, 2)], 2.4, 5)],
        [(80, [side(5)], 0.5, 0), (127, [side(11), side(12)], 0.5, 0)],
    ])


def percussion():
    low = lambda v, r: clearer(bell(hand("tumba", f"Tumba_24_HitN_{v}", r), 420, 5), 0.2, 3.0)
    high = lambda v, r: hand("conga", f"Conga_17_HitHM1_{v}", r)
    shake = lambda d, r: hand("shaker", f"LShaker_Shake1{d}", r)
    bell_ = lambda v, r: hand("cowbell", f"Cowbell1_Normal_{v}", r)
    kit("percussion", [
        [(75, [low("41_70", 1), low("41_70", 2)], 0.9, 0), (127, [low("101_127", 1), low("101_127", 2)], 1.0, 0)],
        [(75, [high("1_70", 1), high("1_70", 2)], 0.8, 0), (127, [high("71_127", 1), high("71_127", 2)], 0.8, 0)],
        [(127, [shake("D", 1), shake("U", 1), shake("D", 2), shake("U", 2)], 0.35, 1)],
        [(80, [bell_("v2", 1)], 0.6, -2), (127, [bell_("v3", 1), bell_("v3", 2)], 0.6, -2)],
    ])


def hip_hop():
    def kick(r):
        real = moved(tones(jazz("kick", "kick_snoff", (("kickmic", 1.0), ("mid", 0.4)), f"vl4_rr{r}"), high=5_000), -1)
        return old_sampler(pushed(mix((top(from_onset(real)), 0.8), (thump(54, 60, 0.03, 0.13, 0.5), 0.75)), 2.2))

    def snare(v, r):
        real = rock(("snare_14/center", "sn_center"), (("top", 1.0), ("btm", 0.8), ("oh", 0.8)), v, r)
        return old_sampler(pushed(mix((top(from_onset(bell(moved(real, -1), 190, 4))), 1.0), (top(hands(r, tail=0.05)), 0.22)), 2.0))

    hat = lambda r: old_sampler(top(tones(rock(("hihat_14/tc", "ht_tc"), (("cl", 1.0),), 6, r), 350)), 30_000)
    clap = lambda s: old_sampler(top(roomy(hands(s), 0.25, 0.35, s)))
    kit("hip-hop-kit", [
        [(127, [kick(1), kick(2)], 0.45, 1)],
        [(75, [snare(5, 1)], 0.40, 0), (127, [snare(9, 1), snare(9, 2)], 0.45, 0)],
        [(127, [hat(1), hat(2), hat(3)], 0.16, 0)],
        [(127, [clap(11), clap(12)], 0.5, 0)],
    ])


def drum_and_bass():
    def kick(r):
        real = moved(rock(("kick_24/kick", "k"), (("kick", 1.0), ("oh", 0.3)), 12, r), 3)
        return pushed(mix((top(from_onset(tones(real, 45))), 0.9), (thump(58, 90, 0.02, 0.07, 0.3, click=0.5), 0.7)), 2.4)

    def snare(v, r, hard):
        real = moved(rock(("snare_14/rimshot" if hard else "snare_14/center", "sn_rims" if hard else "sn_center"), (("top", 1.0), ("btm", 0.7), ("oh", 1.0)), v, r), 3)
        body = np.sin(2 * np.pi * (215 * t(0.3) + 0.5 * (1 - np.exp(-t(0.3) / 0.008)))) * np.exp(-t(0.3) / 0.045)
        return pushed(mix((top(from_onset(bell(tones(real, 140), 4_500, 3))), 1.0), (body[:, None], 0.45 if hard else 0.15)), 2.3 if hard else 1.3)

    hat = lambda v, r: moved(tones(jazz("hh", "hh_closed", (("mid", 1.0),), f"vl{v}_rr{r}"), 500), 2)
    kit("drum-and-bass-kit", [
        [(127, [kick(1), kick(2)], 0.24, 0)],
        [(127, [snare(6, 1, True), snare(6, 2, True)], 0.32, 1)],
        [(80, [hat(2, 1), hat(2, 2)], 0.13, 0), (127, [hat(4, 1), hat(4, 2)], 0.15, 0)],
        [(127, [snare(3, 1, False), snare(3, 2, False), snare(4, 1, False)], 0.20, -5)],
    ])


def trap():
    snare = lambda s: pushed(roomy(mix((top(wires(s, body=205, decay=0.085, high=12_000)), 0.8), (top(hands(s + 5, high=7_000, tail=0.06)), 0.7)), 0.30, 0.22, s, 9_000), 1.8)
    kit("trap-kit", [
        [(127, [thump(46, 95, 0.028, 0.42, 1.5, drive=3.0, click=0.35)], 1.5, 1)],
        [(127, [snare(21), snare(22)], 0.5, 0)],
        [(127, [metal(0.12, 0.018, 23, 8_000), metal(0.12, 0.018, 24, 8_000)], 0.10, 0)],
        [(127, [metal(0.7, 0.16, 25, 7_500)], 0.6, -4)],
    ], chokes=True)


def house():
    clap = lambda s: pushed(roomy(top(hands(s, high=5_500, tail=0.075)), 0.35, 0.30, s), 1.4)
    shimmer = tones(rock(("hihat_14/open", "ht_open"), (("cl", 1.0),), 5, 1), 5_000)
    kit("house-kit", [
        [(127, [thump(49, 150, 0.035, 0.17, 0.6, drive=2.4, click=0.6)], 0.5, 2)],
        [(127, [clap(31), clap(32)], 0.6, 0)],
        [(127, [metal(0.15, 0.026, 33), metal(0.15, 0.026, 34)], 0.12, 0)],
        [(127, [mix((top(metal(0.6, 0.15, 35, 6_500)), 0.8), (top(shimmer), 0.4))], 0.42, -3)],
    ], chokes=True)


def lo_fi():
    worn = lambda x, high, rate=20_000: old_sampler(tones(top(x), 70, high), rate, 11)
    kick = lambda r: worn(clearer(mix((top(from_onset(moved(jazz("kick", "kick_snoff", (("kickmic", 1.0), ("mid", 0.7)), f"vl3_rr{r}"), -2))), 1.0), (thump(56, 40, 0.03, 0.10, 0.4), 0.4)), 0.30), 2_600)
    snare = lambda v: worn(pushed(moved(jazz("snare", "snare_center", (("snaremic", 0.5), ("mid", 1.0)), f"vl{v}"), -2), 1.6), 4_800)
    hat = lambda r: worn(moved(jazz("hh", "hh_closed", (("mid", 1.0),), f"vl3_rr{r}"), -2), 6_500, 24_000)
    rim = lambda v: worn(moved(jazz("snare", "snare_crossstick", (("snaremic", 0.6), ("mid", 1.0)), f"vl{v}"), -1), 5_000)
    kit("lo-fi-kit", [
        [(127, [kick(1), kick(2)], 0.45, 0)],
        [(75, [snare(14)], 0.45, 0), (127, [snare(26), snare(27)], 0.5, 0)],
        [(127, [hat(1), hat(2), hat(3)], 0.18, -1)],
        [(127, [rim(9), rim(10)], 0.3, -1)],
    ])


JOBS = {j.__name__: j for j in (hip_hop, drum_and_bass, percussion, acoustic, jazz_kit, trap, house, lo_fi)}
for job in sys.argv[3:] or JOBS:
    JOBS[job]()
