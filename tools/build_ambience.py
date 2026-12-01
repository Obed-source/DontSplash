"""Arena mood assets, added to the resource pack zip (run after build_cascaron.py, which calls it):

  fog       4 soft mist sprites; the campfire signal smoke particle is pointed at them
            (particles/campfire_signal_smoke.json) and the plugin spawns it around each runner
  gloom     dark vignette camera overlay (nukyhorror:misc/gloom) worn while inside an arena
  water     minecraft water_still / water_flow retextured as toxic green sewer sludge with scum.
            Water is tinted by the biome: the colours below are made for warm_ocean (#43D5EE), which
            the plugin paints over the arena (game.yml ambience.water-biome)
  music     every overworld music event replaced by dark sewer ambience (build/music, made by
            tools/build_music.py): vanilla music never plays on the server
  empty     the invisible item model that carries the overlays

python -I tools/build_ambience.py      (patches src/main/resources/pack/nukyhorror_assets.zip)
"""
import io
import json
import os
import zipfile

import numpy as np
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ZIP = os.path.join(ROOT, "src", "main", "resources", "pack", "nukyhorror_assets.zip")
NS = "nukyhorror"
PREFIXES = (f"assets/{NS}/font/", f"assets/{NS}/textures/font/fog", f"assets/{NS}/textures/particle/fog",
            f"assets/{NS}/textures/misc/gloom", "assets/minecraft/particles/", "assets/minecraft/sounds.json",
            f"assets/{NS}/sounds/music/", "assets/minecraft/textures/block/water_", f"assets/{NS}/items/empty",
            f"assets/{NS}/models/item/empty")
MUSIC = os.path.join(ROOT, "build", "music")
# every music event that can play outside the nether and the end (unknown ones are ignored by older clients)
MUSIC_EVENTS = ["music.game", "music.creative", "music.under_water"] + [f"music.overworld.{b}" for b in (
    "deep_dark", "dripstone_caves", "grove", "jagged_peaks", "lush_caves", "swamp", "forest", "old_growth_taiga",
    "meadow", "cherry_grove", "frozen_peaks", "snowy_slopes", "stony_peaks", "flower_forest", "desert", "badlands",
    "jungle", "sparse_jungle", "bamboo_jungle")]


def periodic_noise(rng, shape, cutoff, power=1.0):
    """Smooth noise that tiles on every axis (low-passed white noise through the FFT), 0..1."""
    white = rng.normal(size=shape)
    f = np.fft.fftn(white)
    freqs = np.meshgrid(*[np.fft.fftfreq(n) * n for n in shape], indexing="ij")
    r = np.sqrt(sum(k.astype(np.float64) ** 2 for k in freqs))
    f *= np.exp(-(r / cutoff) ** 2) / np.maximum(r, 1) ** power
    n = np.real(np.fft.ifftn(f))
    n -= n.min()
    return n / max(n.max(), 1e-9)


def png(a):
    buf = io.BytesIO()
    Image.fromarray(np.clip(a * 255 + 0.5, 0, 255).astype(np.uint8), "RGBA").save(buf, "PNG", optimize=True)
    return buf.getvalue()


def cloud(seed, size=64):
    """A soft mist puff filling the particle quad: wispy noisy rim, alpha 0 at the border."""
    rng = np.random.default_rng(seed)
    n = periodic_noise(rng, (size, size), 9, 0.6)
    n2 = periodic_noise(rng, (size, size), 22, 0.3)
    yy, xx = np.mgrid[0:size, 0:size] / (size - 1) * 2 - 1
    # lumpy outline: a few offset blobs
    shape = np.zeros((size, size))
    for _ in range(5):
        cx, cy = rng.uniform(-0.25, 0.25, 2)
        rad = rng.uniform(0.6, 0.85)
        d = np.sqrt((xx - cx) ** 2 + ((yy - cy) * 1.25) ** 2) / rad
        shape = np.maximum(shape, np.clip(1 - d * d, 0, 1) ** 1.6)
    edge = np.clip(1 - np.sqrt(xx * xx + yy * yy), 0, 1) ** 0.5   # hard zero at the image border
    alpha = shape * edge * (0.45 + 0.75 * n) * (0.8 + 0.3 * n2)
    alpha = np.clip(alpha, 0, 1) * 0.42
    light = 0.72 + 0.16 * n2 - 0.08 * (yy + 1) / 2                 # a touch darker underneath
    rgba = np.dstack([light * 0.95, light, light * 0.9, alpha])    # grey with a damp green cast
    return png(rgba)


def gloom(w=512, h=256):
    rng = np.random.default_rng(7)
    yy, xx = np.mgrid[0:h, 0:w]
    dx = (xx - w / 2) / (w / 2)
    dy = (yy - h / 2) / (h / 2)
    d = np.sqrt(dx * dx * 0.9 + dy * dy * 1.1)
    v = np.clip((d - 0.25) / 1.0, 0, 1)
    v = v * v * (3 - 2 * v)                                        # smoothstep
    grime = periodic_noise(rng, (h, w), 18, 0.8)
    alpha = 0.30 + 0.62 * v + 0.06 * (grime - 0.5)
    alpha = np.clip(alpha, 0, 0.94)
    base = np.array([0.025, 0.035, 0.028])                          # black with a damp green cast
    rgb = np.ones((h, w, 3)) * base + 0.02 * grime[..., None]
    return png(np.dstack([rgb, alpha]))


# texture colour = wanted colour / warm_ocean tint (67,213,238); that tint turns these into toxic green
SLUDGE = np.array([38, 175, 22]) / 255
MURK = np.array([80, 245, 34]) / 255
SCUM = np.array([255, 255, 70]) / 255
GRIT = np.array([40, 95, 12]) / 255


def sewer_frames(noise, scum_noise, grit_noise):
    """noise arrays (frames, h, w) 0..1 -> RGBA frames."""
    n = noise[..., None]
    n = np.clip((n - 0.25) / 0.5, 0, 1)
    rgb = SLUDGE * (1 - n) + MURK * n
    scum = np.clip((scum_noise - 0.58) / 0.22, 0, 1)[..., None] ** 1.5
    rgb = rgb * (1 - scum * 0.7) + SCUM * scum * 0.7
    grit = (grit_noise > 0.8)[..., None] * 0.55
    rgb = rgb * (1 - grit) + GRIT * grit
    alpha = 0.9 + 0.07 * scum[..., 0] + 0.03 * noise
    return np.concatenate([rgb, alpha[..., None]], axis=-1)


def water_still(frames=32, s=16):
    rng = np.random.default_rng(31)
    n = periodic_noise(rng, (frames, s, s), 6.0, 0.6)
    sc = periodic_noise(rng, (frames, s, s), 7.0, 0.5)
    gr = periodic_noise(rng, (frames, s, s), 12.0, 0.0)
    a = sewer_frames(n, sc, gr)
    return png(a.reshape(frames * s, s, 4))


def water_flow(frames=32, s=32):
    rng = np.random.default_rng(32)
    # streaks along the flow (y), scrolled one pixel a frame so the loop is seamless
    base = periodic_noise(rng, (s, s), 5.0, 0.6)
    streak = periodic_noise(np.random.default_rng(33), (s, s // 4), 3.0, 0.8)
    streak = np.repeat(streak, 4, axis=1)
    sc = periodic_noise(rng, (s, s), 9.0, 0.5)
    gr = periodic_noise(rng, (s, s), 16.0, 0.0)
    out = []
    for f in range(frames):
        k = f * s // frames
        n = 0.6 * np.roll(base, k, axis=0) + 0.4 * np.roll(streak, k, axis=0)
        out.append(sewer_frames(n[None], np.roll(sc, k, axis=0)[None], np.roll(gr, k, axis=0)[None])[0])
    return png(np.concatenate(out, axis=0))


def files():
    out = {}
    for i in range(4):
        out[f"assets/{NS}/textures/particle/fog{i}.png"] = cloud(100 + i)
    out["assets/minecraft/particles/campfire_signal_smoke.json"] = json.dumps(
        {"textures": [f"{NS}:fog{i}" for i in range(4)]}).encode()
    tracks = sorted(f[:-4] for f in os.listdir(MUSIC) if f.endswith(".ogg")) if os.path.isdir(MUSIC) else []
    if tracks:
        for t in tracks:
            with open(os.path.join(MUSIC, t + ".ogg"), "rb") as fh:
                out[f"assets/{NS}/sounds/music/{t}.ogg"] = fh.read()
        sounds = [{"name": f"{NS}:music/{t}", "stream": True} for t in tracks]
        out["assets/minecraft/sounds.json"] = json.dumps(
            {e: {"replace": True, "sounds": sounds} for e in MUSIC_EVENTS}, indent=1).encode()
    else:
        print("WARNING: no music built (run tools/build_music.py first): vanilla music stays")
    out[f"assets/{NS}/textures/misc/gloom.png"] = gloom()
    out["assets/minecraft/textures/block/water_still.png"] = water_still()
    out["assets/minecraft/textures/block/water_still.png.mcmeta"] = json.dumps({"animation": {"frametime": 3}}).encode()
    out["assets/minecraft/textures/block/water_flow.png"] = water_flow()
    out["assets/minecraft/textures/block/water_flow.png.mcmeta"] = json.dumps({"animation": {"frametime": 2}}).encode()
    out[f"assets/{NS}/models/item/empty.json"] = json.dumps({"textures": {}, "elements": []}).encode()
    out[f"assets/{NS}/items/empty.json"] = json.dumps({"model": {"type": "minecraft:model", "model": f"{NS}:item/empty"}}).encode()
    return out


def patch(path=ZIP):
    with zipfile.ZipFile(path) as z:
        keep = [(i, z.read(i.filename)) for i in z.infolist() if not i.filename.startswith(PREFIXES)]
    new = files()
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as z:
        for info, data in keep:
            z.writestr(info, data)
        for name, data in sorted(new.items()):
            info = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, data)
    with open(path, "wb") as fh:
        fh.write(buf.getvalue())
    print(f"ambience: {len(new)} files into {os.path.relpath(path, ROOT)} ({len(buf.getvalue()) // 1024} KB)")
    prev = os.path.join(ROOT, "build", "ambience")
    os.makedirs(prev, exist_ok=True)
    for name, data in new.items():
        if name.endswith(".png"):
            with open(os.path.join(prev, name.replace("/", "_")), "wb") as fh:
                fh.write(data)


if __name__ == "__main__":
    patch()
