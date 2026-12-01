"""Synthesises every sound of El Cascaron from scratch (no third-party recordings): source-filter
voices (glottal pulses with period doubling, vocal fry and jitter, through formant filters),
distortion, a body-sized room reverb, bone clicks and wet breathing. Writes mono .ogg files
(Minecraft only attenuates mono sounds) and sounds.json into build/sounds/.

python -I tools/build_sounds.py      (needs numpy, scipy and ffmpeg with libvorbis)
"""
import json
import os
import subprocess
import tempfile

import numpy as np
from scipy import signal
from scipy.io import wavfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "build", "sounds")
SR = 44100


def env(n, points):
    """Piecewise-linear envelope from (time_fraction, value) points."""
    t = np.linspace(0, 1, n)
    xs, ys = zip(*points)
    return np.interp(t, xs, ys)


def curve(n, points):
    return env(n, points)


def smooth_noise(n, rate, rng):
    """Low-frequency random wobble (rate Hz), unit variance."""
    k = max(2, int(n / SR * rate) + 2)
    pts = rng.standard_normal(k)
    return np.interp(np.linspace(0, k - 1, n), np.arange(k), pts)


def bandpass(x, lo, hi, order=2):
    sos = signal.butter(order, [lo / (SR / 2), min(0.99, hi / (SR / 2))], btype="band", output="sos")
    return signal.sosfilt(sos, x)


def lowpass(x, f, order=2):
    sos = signal.butter(order, min(0.99, f / (SR / 2)), btype="low", output="sos")
    return signal.sosfilt(sos, x)


def highpass(x, f, order=2):
    sos = signal.butter(order, f / (SR / 2), btype="high", output="sos")
    return signal.sosfilt(sos, x)


def resonator(x, f, q):
    b, a = signal.iirpeak(f / (SR / 2), q)
    return signal.lfilter(b, a, x)


def glottal(f0, rng, jitter=0.02, fry=0.0, fry_rate=28.0, doubling=0.0):
    """Pulse train following the f0 curve (Hz per sample). Period doubling and vocal fry make the
    big-throat roughness; returns a raw source rich in harmonics."""
    n = len(f0)
    f = f0 * (1 + jitter * smooth_noise(n, 30, rng))
    phase = np.cumsum(f / SR)
    frac = phase - np.floor(phase)
    # Rosenberg-like pulse: rising open phase, quick closure
    op = 0.6
    pulse = np.where(frac < op, 0.5 * (1 - np.cos(np.pi * frac / op)), np.cos(np.pi * (frac - op) / (2 * (1 - op))))
    src = np.diff(pulse, prepend=0) * SR / np.maximum(f, 1) * 0.05
    if doubling > 0:
        # every other cycle weaker -> subharmonic at f0/2
        cyc = np.floor(phase).astype(np.int64)
        src *= 1 - doubling * (cyc % 2)
    if fry > 0:
        am = 0.5 + 0.5 * np.sign(np.sin(2 * np.pi * np.cumsum(np.full(n, fry_rate) * (1 + 0.3 * smooth_noise(n, 3, rng))) / SR))
        src *= 1 - fry * (1 - am)
    return src


def formants(src, fs, qs, gains):
    out = np.zeros_like(src)
    for f, q, g in zip(fs, qs, gains):
        out += resonator(src, f, q) * g
    return out


def reverb(x, seconds=1.4, mix=0.28, rng=None, tone=2500):
    n = int(seconds * SR)
    t = np.arange(n) / SR
    ir = rng.standard_normal(n) * np.exp(-t * 6.5 / seconds)
    ir = lowpass(ir, tone)
    ir[: int(0.012 * SR)] *= np.linspace(0, 1, int(0.012 * SR))
    ir /= np.sqrt(np.sum(ir ** 2))
    dry = np.concatenate([x, np.zeros(n)])
    wet = np.zeros_like(dry)
    full = signal.fftconvolve(x, ir)
    m = min(len(full), len(dry))
    wet[:m] = full[:m]
    return dry * (1 - mix) + wet * mix * 1.4


def finish(x, peak=0.93, fade=0.03):
    x = x - np.mean(x)
    x = highpass(x, 28)
    m = np.max(np.abs(x)) or 1.0
    x = x / m * peak
    k = int(fade * SR)
    x[-k:] *= np.linspace(1, 0, k)
    x[: int(0.004 * SR)] *= np.linspace(0, 1, int(0.004 * SR))
    return x


def voice(seconds, f0_pts, amp_pts, rng, *, formant_set, jitter=0.03, fry=0.0, fry_rate=28, doubling=0.0,
          drive=3.0, breath=0.25, octave_layer=0.6):
    n = int(seconds * SR)
    f0 = curve(n, f0_pts) * (1 + 0.04 * smooth_noise(n, 5, rng))
    a = env(n, amp_pts)
    src = glottal(f0, rng, jitter, fry, fry_rate, doubling)
    if octave_layer > 0:   # an octave below for chest weight
        src = src + glottal(f0 * 0.5, rng, jitter * 1.5, min(1, fry + 0.2), fry_rate * 0.7, 0.3) * octave_layer
    fs, qs, gs = formant_set
    v = formants(src, fs, qs, gs)
    # the throat moves: a second, slightly higher formant set fades in and out
    v2 = formants(src, [f * 1.14 for f in fs], qs, gs)
    w = 0.5 + 0.5 * np.clip(smooth_noise(n, 1.2, rng), -1, 1)
    v = v * (1 - 0.45 * w) + v2 * 0.45 * w
    v = v / (np.max(np.abs(v)) + 1e-9)
    v = np.tanh(v * drive) / np.tanh(drive)          # distort the voice, keep the harmonics
    noise = bandpass(rng.standard_normal(n), 250, 4200)
    noise = noise / (np.max(np.abs(noise)) + 1e-9)
    gate = np.clip(np.abs(src) / (np.max(np.abs(src)) + 1e-9) * 6, 0, 1)   # aspiration rides the pulses
    x = (v + noise * breath * (0.35 + 0.65 * gate)) * a
    return x


# formant sets (big throat: everything low and wide)
AH_BIG = ([310, 640, 1180, 2350], [3.0, 4.0, 5.0, 6.0], [1.0, 0.8, 0.45, 0.2])
OH_BIG = ([250, 520, 900, 2100], [3.0, 4.0, 5.0, 6.0], [1.0, 0.7, 0.35, 0.15])
EE_SHRIEK = ([420, 1900, 2900, 3800], [4.0, 6.0, 7.0, 8.0], [0.6, 1.0, 0.7, 0.4])
UH_GROWL = ([200, 430, 760, 1600], [2.5, 3.5, 4.0, 5.0], [1.0, 0.7, 0.3, 0.1])


def roar(rng, length, f0_peak):
    x = voice(length, [(0, f0_peak * 0.55), (0.12, f0_peak), (0.55, f0_peak * 0.9), (0.85, f0_peak * 0.7), (1, f0_peak * 0.45)],
              [(0, 0), (0.06, 0.7), (0.2, 1.0), (0.7, 0.95), (0.92, 0.4), (1, 0)], rng,
              formant_set=AH_BIG, jitter=0.022, fry=0.3, fry_rate=32, doubling=0.45, drive=3.5, breath=0.22)
    rumble = lowpass(rng.standard_normal(len(x)), 90) * env(len(x), [(0, 0), (0.15, 1), (0.8, 0.8), (1, 0)]) * 0.6
    return finish(reverb(x + rumble, 1.8, 0.3, rng, 1800))


def screech(rng, length):
    x = voice(length, [(0, 260), (0.18, 980), (0.5, 1150), (0.8, 760), (1, 420)],
              [(0, 0), (0.05, 1), (0.6, 0.9), (1, 0)], rng,
              formant_set=EE_SHRIEK, jitter=0.025, fry=0.15, fry_rate=45, doubling=0.25, drive=4.5, breath=0.25,
              octave_layer=0.35)
    n = len(x)
    ring = np.sin(2 * np.pi * np.cumsum(np.full(n, 157.0) * (1 + 0.1 * smooth_noise(n, 2, rng))) / SR)
    x = x * (0.7 + 0.3 * ring)
    hiss = highpass(rng.standard_normal(n), 3500) * env(n, [(0, 0), (0.1, 0.35), (0.7, 0.25), (1, 0)])
    return finish(reverb(x + hiss, 1.3, 0.25, rng, 4500))


def growl(rng, length):
    x = voice(length, [(0, 48), (0.4, 62), (0.7, 55), (1, 42)],
              [(0, 0), (0.15, 0.8), (0.5, 1.0), (0.85, 0.7), (1, 0)], rng,
              formant_set=UH_GROWL, jitter=0.03, fry=0.7, fry_rate=19, doubling=0.5, drive=2.5, breath=0.18,
              octave_layer=0.4)
    return finish(reverb(x, 1.0, 0.22, rng, 1500), peak=0.75)


def hurt(rng, length):
    x = voice(length, [(0, 160), (0.15, 440), (0.4, 380), (1, 140)],
              [(0, 0), (0.05, 1), (0.45, 0.8), (1, 0)], rng,
              formant_set=([380, 900, 1700, 2900], [4, 5, 6, 7], [1, 0.8, 0.5, 0.3]),
              jitter=0.03, fry=0.2, doubling=0.4, drive=4.0, breath=0.25, octave_layer=0.5)
    return finish(reverb(x, 0.9, 0.2, rng, 3000))


def death(rng):
    length = 4.6
    x = voice(length, [(0, 95), (0.1, 120), (0.4, 80), (0.75, 45), (1, 28)],
              [(0, 0), (0.04, 1), (0.35, 0.9), (0.7, 0.55), (0.9, 0.25), (1, 0)], rng,
              formant_set=OH_BIG, jitter=0.035, fry=0.55, fry_rate=14, doubling=0.55, drive=3.2, breath=0.25)
    n = len(x)
    # wet gurgle near the end
    g = bandpass(rng.standard_normal(n), 120, 900) * (np.maximum(0, smooth_noise(n, 9, rng)) ** 2)
    g *= env(n, [(0, 0), (0.55, 0), (0.75, 1.2), (1, 0)])
    return finish(reverb(x + g * 0.8, 2.2, 0.32, rng, 1600))


def clicks(rng, length, rate, res, count_jitter=0.4, tail=0.25):
    n = int(length * SR)
    x = np.zeros(n)
    t = 0.0
    while t < length - 0.02:
        i = int(t * SR)
        k = int(0.0025 * SR)
        burst = rng.standard_normal(k) * np.exp(-np.arange(k) / (k / 4))
        x[i:i + k] += burst * (0.6 + 0.4 * rng.random())
        t += 1.0 / rate * (1 + count_jitter * (rng.random() - 0.5) * 2)
    x = resonator(x, res, 6) * 2 + highpass(x, 2500) * 0.6 + resonator(x, res * 2.3, 9)
    x *= env(n, [(0, 0.6), (0.2, 1), (0.8, 0.9), (1, 0.2)])
    return finish(reverb(x, 0.7, tail, rng, 5000), peak=0.8)


def step(rng):
    n = int(0.42 * SR)
    t = np.arange(n) / SR
    thud = lowpass(rng.standard_normal(n), 140, 4) * np.exp(-t * 22) * 6
    thud += np.sin(2 * np.pi * (55 + 25 * np.exp(-t * 30)) * t) * np.exp(-t * 18) * 0.8
    x = thud
    for _ in range(int(rng.integers(3, 7))):    # finger bones tapping down one after another
        i = int(rng.uniform(0.0, 0.12) * SR)
        k = int(0.003 * SR)
        x[i:i + k] += highpass(rng.standard_normal(k), 1800) * (0.4 + rng.random() * 0.5)
    return finish(reverb(x, 0.5, 0.15, rng, 3000), peak=0.85)


def breath(rng, seconds=3.0):
    n = int(seconds * SR)
    a = env(n, [(0, 0), (0.35, 1), (0.45, 0.25), (0.55, 0.0), (0.62, 0.3), (0.85, 1.0), (1, 0)])
    nz = bandpass(rng.standard_normal(n), 180, 1800, 2)
    nz = nz * (1 + 0.6 * smooth_noise(n, 12, rng))
    wet = bandpass(rng.standard_normal(n), 600, 2600) * np.maximum(0, smooth_noise(n, 18, rng)) ** 3 * 0.6
    rumble = glottal(np.full(n, 38.0), rng, 0.08, 0.8, 11, 0.5)
    rumble = lowpass(rumble, 300) * 4
    x = (nz + wet + rumble * 0.4) * a
    return finish(reverb(x, 0.8, 0.18, rng, 2000), peak=0.6)


def swipe(rng):
    n = int(0.55 * SR)
    t = np.arange(n) / SR
    nz = rng.standard_normal(n)
    out = np.zeros(n)
    # whoosh: band sweeping up
    blocks = 22
    for b in range(blocks):
        lo = 300 + 1800 * b / blocks
        seg = slice(b * n // blocks, (b + 1) * n // blocks)
        out[seg] = bandpass(nz, lo, lo * 2.2)[seg]
    out *= env(n, [(0, 0), (0.45, 1), (0.55, 0.6), (1, 0)])
    i = int(0.26 * SR)
    k = int(0.03 * SR)
    out[i:i + k] += highpass(rng.standard_normal(k), 900) * np.exp(-np.arange(k) / (k / 5)) * 3   # crack
    return finish(reverb(out, 0.6, 0.15, rng, 4000), peak=0.85)


def write(name, x):
    os.makedirs(OUT, exist_ok=True)
    with tempfile.TemporaryDirectory() as td:
        wav = os.path.join(td, name + ".wav")
        wavfile.write(wav, SR, (x * 32767).astype(np.int16))
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-ac", "1", "-c:a", "libvorbis", "-q:a", "5",
                        os.path.join(OUT, name + ".ogg")], check=True)


def main():
    rng = np.random.default_rng(20261129)
    events = {}

    def add(event, names, subtitle, distance=None, volume=1.0):
        sounds = []
        for n_ in names:
            s = {"name": f"nukyhorror:cascaron/{n_}", "volume": volume}
            if distance:
                s["attenuation_distance"] = distance
            sounds.append(s)
        events[f"cascaron.{event}"] = {"sounds": sounds, "subtitle": subtitle}

    names = []
    for i, (ln, pk) in enumerate(((2.8, 150), (3.3, 125), (2.4, 175))):
        write(f"roar{i}", roar(rng, ln, pk))
        names.append(f"roar{i}")
    add("roar", names, "subtitles.nukyhorror.cascaron.roar", 72)

    names = []
    for i, ln in enumerate((1.6, 2.0)):
        write(f"screech{i}", screech(rng, ln))
        names.append(f"screech{i}")
    add("screech", names, "subtitles.nukyhorror.cascaron.screech", 56)

    names = []
    for i, ln in enumerate((2.6, 3.2, 2.2)):
        write(f"growl{i}", growl(rng, ln))
        names.append(f"growl{i}")
    add("growl", names, "subtitles.nukyhorror.cascaron.growl", 28)

    names = []
    for i, ln in enumerate((0.55, 0.7, 0.62)):
        write(f"hurt{i}", hurt(rng, ln))
        names.append(f"hurt{i}")
    add("hurt", names, "subtitles.nukyhorror.cascaron.hurt", 32)

    write("death0", death(rng))
    add("death", ["death0"], "subtitles.nukyhorror.cascaron.death", 64)

    names = []
    for i in range(4):
        write(f"step{i}", step(rng))
        names.append(f"step{i}")
    add("step", names, "subtitles.nukyhorror.cascaron.step", 24)

    names = []
    for i, (ln, rate, res) in enumerate(((0.8, 30, 1700), (1.1, 22, 1450), (0.6, 38, 2000))):
        write(f"click{i}", clicks(rng, ln, rate, res))
        names.append(f"click{i}")
    add("click", names, "subtitles.nukyhorror.cascaron.click", 20)

    names = []
    for i, ln in enumerate((3.0, 3.6)):
        write(f"breath{i}", breath(rng, ln))
        names.append(f"breath{i}")
    add("breath", names, "subtitles.nukyhorror.cascaron.breath", 14)

    names = []
    for i in range(2):
        write(f"swipe{i}", swipe(rng))
        names.append(f"swipe{i}")
    add("swipe", names, "subtitles.nukyhorror.cascaron.swipe", 20)

    with open(os.path.join(OUT, "sounds.json"), "w") as fh:
        json.dump(events, fh, indent=1)
    total = sum(os.path.getsize(os.path.join(OUT, f)) for f in os.listdir(OUT))
    print(f"{len(events)} sound events, {len([f for f in os.listdir(OUT) if f.endswith('.ogg')])} files, {total // 1024} KB")


if __name__ == "__main__":
    main()
