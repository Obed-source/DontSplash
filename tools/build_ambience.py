"""Arena mood assets, added to the resource pack zip (run after build_cascaron.py, which calls it):

  fog       4 soft mist sprites; the campfire signal smoke particle is pointed at them
            (particles/campfire_signal_smoke.json) and the plugin spawns it around each runner
  toxic     the same mist in blood red on the cosy campfire smoke particle, plus the flat red
            stain item (nukyhorror:toxic_stain) laid where a toxic cloud appears
  gloom     dark vignette camera overlay (nukyhorror:misc/gloom) worn while inside an arena
  water     minecraft water_still / water_flow retextured as murky olive sewer water with a faint film.
            Water is tinted by the biome: the colours below are made for warm_ocean (#43D5EE), which
            the plugin paints over the arena (game.yml ambience.water-biome)
  music     dark sewer ambience (build/music, made by tools/build_music.py) as dontsplash:music.<track>
            events the plugin plays back to back; every vanilla music event is silenced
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
PREFIXES = (f"assets/{NS}/font/", f"assets/{NS}/textures/font/fog", f"assets/{NS}/textures/particle/fog", f"assets/{NS}/textures/particle/toxic",
            f"assets/{NS}/textures/item/toxic_stain", f"assets/{NS}/models/item/toxic_stain", f"assets/{NS}/items/toxic_stain",
            f"assets/{NS}/textures/misc/gloom", "assets/minecraft/particles/", "assets/minecraft/sounds.json",
            f"assets/{NS}/sounds/music/", "assets/dontsplash/sounds.json", "assets/minecraft/textures/block/water_", f"assets/{NS}/items/empty",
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


def cloud(seed, size=64, cast=(0.95, 1.0, 0.9), strength=0.42):
    """A soft mist puff filling the particle quad: wispy noisy rim, alpha 0 at the border.
    cast: colour of the mist (grey with a damp green cast by default)."""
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
    alpha = np.clip(alpha, 0, 1) * strength
    light = 0.72 + 0.16 * n2 - 0.08 * (yy + 1) / 2                 # a touch darker underneath
    rgba = np.dstack([light * cast[0], light * cast[1], light * cast[2], alpha])
    return png(rgba)


# blood-red mist of the toxic clouds (same puffs as the fog, red, a little thicker)
TOXIC_CAST = (1.15, 0.2, 0.2)


def toxic_stain(size=64, seed=55):
    """Flat red slime stain drawn where a toxic cloud appears. Alpha is only 0 or 1 (cutout), so
    it never cuts holes in the water under it."""
    rng = np.random.default_rng(seed)
    yy, xx = np.mgrid[0:size, 0:size] / (size - 1) * 2 - 1
    n = periodic_noise(rng, (size, size), 7, 0.7)
    fine = periodic_noise(rng, (size, size), 20, 0.3)
    d = np.sqrt(xx * xx + yy * yy)
    edge = 0.78 + 0.28 * (n - 0.5)                    # lumpy outline
    inside = d < edge
    # a few loose drops around the rim
    drops = (d < 0.97) & (d > edge) & (fine > 0.78)
    mask = inside | drops
    dark = np.array([0.30, 0.04, 0.06])
    wet = np.array([0.55, 0.09, 0.11])
    t = np.clip(0.35 + 0.9 * (fine - 0.5) + 0.25 * (1 - d), 0, 1)[..., None]
    rgb = dark * (1 - t) + wet * t
    return png(np.dstack([rgb, mask.astype(float)]))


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


# Water is multiplied by the biome tint, warm_ocean (67, 213, 238), painted over the arena. Each
# colour below is the one wanted on screen divided by that tint, so the pool reads as dirty olive
# sewer water, not neon green. Red can never pass 67 on screen with this tint.
TINT = np.array([67, 213, 238]) / 255
SLUDGE = np.array([52, 66, 38]) / 255 / TINT     # deep murk
MURK = np.array([62, 77, 44]) / 255 / TINT       # lighter swirls
SCUM = np.array([66, 80, 50]) / 255 / TINT       # faint yellowish film on top


def sewer_frames(noise, scum_noise):
    """noise arrays (frames, h, w) 0..1 -> RGBA frames. Low contrast on purpose: the same tile
    repeats on every block, and any strong spot shows the block grid."""
    n = noise[..., None]
    n = n * n * (3 - 2 * n)                                    # soft swirls, no hard edges
    rgb = SLUDGE * (1 - n) + MURK * n
    scum = np.clip((scum_noise - 0.55) / 0.35, 0, 1)[..., None]
    scum = scum * scum * 0.6
    rgb = rgb * (1 - scum) + SCUM * scum
    alpha = 0.88 + 0.06 * scum[..., 0] + 0.03 * noise
    return np.concatenate([np.clip(rgb, 0, 1), alpha[..., None]], axis=-1)


def water_still(frames=32, s=16):
    rng = np.random.default_rng(31)
    n = periodic_noise(rng, (frames, s, s), 3.0, 0.8)
    sc = periodic_noise(rng, (frames, s, s), 3.5, 0.6)
    return png(sewer_frames(n, sc).reshape(frames * s, s, 4))


def water_flow(frames=32, s=32):
    rng = np.random.default_rng(32)
    # streaks along the flow (y), scrolled one pixel a frame so the loop is seamless
    base = periodic_noise(rng, (s, s), 5.0, 0.6)
    streak = periodic_noise(np.random.default_rng(33), (s, s // 4), 3.0, 0.8)
    streak = np.repeat(streak, 4, axis=1)
    sc = periodic_noise(rng, (s, s), 5.0, 0.6)
    out = []
    for f in range(frames):
        k = f * s // frames
        n = 0.7 * np.roll(base, k, axis=0) + 0.3 * np.roll(streak, k, axis=0)
        out.append(sewer_frames(n[None], np.roll(sc, k, axis=0)[None])[0])
    return png(np.concatenate(out, axis=0))


def files():
    out = {}
    for i in range(4):
        out[f"assets/{NS}/textures/particle/fog{i}.png"] = cloud(100 + i)
    out["assets/minecraft/particles/campfire_signal_smoke.json"] = json.dumps(
        {"textures": [f"{NS}:fog{i}" for i in range(4)]}).encode()
    # toxic clouds: the cosy campfire smoke becomes red mist
    for i in range(4):
        out[f"assets/{NS}/textures/particle/toxic{i}.png"] = cloud(200 + i, cast=TOXIC_CAST, strength=0.62)
    out["assets/minecraft/particles/campfire_cosy_smoke.json"] = json.dumps(
        {"textures": [f"{NS}:toxic{i}" for i in range(4)]}).encode()
    # the stain on the ground: a flat quad in the middle of the item box (the display sits on it)
    out[f"assets/{NS}/textures/item/toxic_stain.png"] = toxic_stain()
    out[f"assets/{NS}/models/item/toxic_stain.json"] = json.dumps({
        "textures": {"stain": f"{NS}:item/toxic_stain", "particle": f"{NS}:item/toxic_stain"},
        "elements": [{"from": [0, 8, 0], "to": [16, 8, 16], "shade": False,
                      "faces": {"up": {"uv": [0, 0, 16, 16], "texture": "#stain"},
                                "down": {"uv": [0, 0, 16, 16], "texture": "#stain"}}}]}).encode()
    out[f"assets/{NS}/items/toxic_stain.json"] = json.dumps(
        {"model": {"type": "minecraft:model", "model": f"{NS}:item/toxic_stain"}}).encode()
    tracks = sorted(f[:-4] for f in os.listdir(MUSIC) if f.endswith(".ogg")) if os.path.isdir(MUSIC) else []
    if tracks:
        for t in tracks:
            with open(os.path.join(MUSIC, t + ".ogg"), "rb") as fh:
                out[f"assets/{NS}/sounds/music/{t}.ogg"] = fh.read()
        # vanilla music waits 10-20 minutes between songs: silence it, the plugin plays the tracks
        # itself back to back (dontsplash:music.<track>, category music)
        out["assets/minecraft/sounds.json"] = json.dumps(
            {e: {"replace": True, "sounds": []} for e in MUSIC_EVENTS}, indent=1).encode()
        out["assets/dontsplash/sounds.json"] = json.dumps(
            {f"music.{t}": {"sounds": [{"name": f"{NS}:music/{t}", "stream": True}]} for t in tracks}, indent=1).encode()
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
