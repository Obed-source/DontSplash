"""Dark sewer ambience that replaces Minecraft's music (see build_ambience.py, MUSIC_EVENTS).

Three slow tracks: a sub drone that breathes, rumble, dissonant swells (minor second + tritone),
pipes groaning, drips and far metal knocks, all in a long wet reverb. No melody: it should sit
under the game like the air of the place, never be noticed as music.

python -I tools/build_music.py      ->  build/music/sewer0..2.ogg   (needs ffmpeg)
"""
import os
import subprocess
import tempfile

import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, fftconvolve, sosfilt

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "build", "music")
SR = 32000


def lp(x, f, order=2):
    return sosfilt(butter(order, f, "low", fs=SR, output="sos"), x)


def bp(x, lo, hi, order=2):
    return sosfilt(butter(order, [lo, hi], "band", fs=SR, output="sos"), x)


def env(n, a, r):
    e = np.ones(n)
    a, r = int(a * SR), int(r * SR)
    e[:a] = np.linspace(0, 1, a) ** 2
    e[n - r:] *= np.linspace(1, 0, r) ** 2
    return e


def reverb(x, rng, seconds=4.5, decay=1.4):
    n = int(seconds * SR)
    t = np.arange(n) / SR
    ir = rng.normal(size=n) * np.exp(-t / decay)
    ir = lp(ir, 2500)
    ir[: int(0.03 * SR)] *= np.linspace(0, 1, int(0.03 * SR))
    ir /= np.sqrt(np.sum(ir ** 2))
    return fftconvolve(x, ir)[: len(x)]


def place(buf, sound, at):
    i = int(at * SR)
    j = min(len(buf), i + len(sound))
    if j > i:
        buf[i:j] += sound[: j - i]


def track(seed, length, root):
    rng = np.random.default_rng(seed)
    n = int(length * SR)
    t = np.arange(n) / SR
    dry = np.zeros(n)
    wet = np.zeros(n)

    # sub drone, slowly beating against itself
    lfo = 0.6 + 0.4 * np.sin(2 * np.pi * t * rng.uniform(0.02, 0.05) + rng.uniform(0, 6))
    drone = (np.sin(2 * np.pi * root * t) + 0.6 * np.sin(2 * np.pi * root * 1.004 * t + 1.3)
             + 0.35 * np.sin(2 * np.pi * root * 2.01 * t) + 0.25 * np.sin(2 * np.pi * root * 1.498 * t + 0.4))
    dry += 0.32 * drone * lfo

    # rumble: brown noise, low
    brown = np.cumsum(rng.normal(size=n))
    brown -= lp(brown, 8)
    rumble = lp(brown, 110, 4)
    rumble /= np.max(np.abs(rumble)) + 1e-9
    dry += 0.22 * rumble * (0.5 + 0.5 * np.sin(2 * np.pi * t * 0.013 + 2))

    # dissonant swells
    for _ in range(rng.integers(4, 7)):
        start = rng.uniform(0, length - 18)
        ln = rng.uniform(10, 18)
        m = int(ln * SR)
        tt = np.arange(m) / SR
        base = root * 4 * rng.choice([1, 1.5, 2])
        tone = np.zeros(m)
        for ratio in (1, 2 ** (1 / 12), 2 ** (6 / 12)):
            f = base * ratio * (1 + 0.003 * np.sin(2 * np.pi * 0.2 * tt))
            for h in range(1, 6):
                tone += np.sin(2 * np.pi * f * h * tt + rng.uniform(0, 6)) / h ** 1.6
        tone = lp(tone, 900)
        e = np.sin(np.pi * np.linspace(0, 1, m)) ** 2
        place(wet, 0.05 * tone * e, start)

    # pipes groaning: a gliding sawtooth through a low filter, trembling
    for _ in range(rng.integers(4, 8)):
        ln = rng.uniform(2.5, 5.5)
        m = int(ln * SR)
        tt = np.arange(m) / SR
        f0 = rng.uniform(70, 160)
        f = f0 * (1 - rng.uniform(0.1, 0.3) * tt / ln) * (1 + 0.02 * np.sin(2 * np.pi * rng.uniform(5, 9) * tt))
        ph = np.cumsum(f) / SR
        saw = 2 * (ph % 1) - 1
        g = bp(saw, f0 * 0.6, f0 * 4)
        g *= env(m, ln * 0.35, ln * 0.45) * (0.7 + 0.3 * np.sin(2 * np.pi * rng.uniform(3, 6) * tt))
        place(wet, 0.16 * g, rng.uniform(3, length - 8))

    # drips
    for _ in range(rng.integers(18, 34)):
        m = int(0.18 * SR)
        tt = np.arange(m) / SR
        f = rng.uniform(1300, 2600) * (1 - 0.35 * np.minimum(tt / 0.03, 1))
        d = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-tt / rng.uniform(0.02, 0.05))
        place(wet, rng.uniform(0.04, 0.1) * d, rng.uniform(1, length - 1))

    # far metal knocks: an inharmonic ring
    for _ in range(rng.integers(2, 5)):
        m = int(3 * SR)
        tt = np.arange(m) / SR
        k = rng.uniform(0.8, 1.2)
        ring = sum(np.sin(2 * np.pi * f * k * tt) * np.exp(-tt / dcy) / (i + 1)
                   for i, (f, dcy) in enumerate(((212, 1.6), (347, 1.1), (583, 0.8), (911, 0.5), (1377, 0.3))))
        ring *= np.minimum(tt / 0.004, 1)
        hits = rng.integers(1, 4)
        at = rng.uniform(4, length - 6)
        for h in range(hits):
            place(wet, 0.05 * ring * (0.7 ** h), at + h * rng.uniform(0.25, 0.6))

    mix = dry + reverb(wet, rng) * 1.1 + wet * 0.25
    mix *= env(n, 5, 7)
    mix /= np.max(np.abs(mix)) + 1e-9
    return mix * 0.7


def write(name, x):
    os.makedirs(OUT, exist_ok=True)
    with tempfile.TemporaryDirectory() as td:
        wav = os.path.join(td, name + ".wav")
        wavfile.write(wav, SR, (x * 32767).astype(np.int16))
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-ac", "1", "-c:a", "libvorbis", "-q:a", "2",
                        os.path.join(OUT, name + ".ogg")], check=True)


def main():
    for i, (seed, length, root) in enumerate(((501, 110, 41.2), (502, 125, 36.7), (503, 100, 43.65))):
        write(f"sewer{i}", track(seed, length, root))
        print("wrote", f"sewer{i}.ogg", f"{os.path.getsize(os.path.join(OUT, f'sewer{i}.ogg')) // 1024} KB")


if __name__ == "__main__":
    main()
