"""Renders the jumpscare frame: El Cascaron's face a hand's width from the camera, shell burst
open, teeth flared, the pupil a pinprick. Graded dark and red with grain and a vignette, wide
enough to cover the screen. Shown in game as a one-glyph font title.

python -I tools/build_screamer.py     ->  build/screamer.png
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageFilter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_cascaron as c  # noqa: E402
import preview as pv  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
W, H = 768, 384


def main():
    anims = c.build_anims()
    anim = pv.sample(anims["grab"], 1.6)
    polys = pv.faces(anim, skip=("arm_", "fore_", "hand_", "thigh_", "shin_", "foot_"))
    T, _ = c.Pose(anim).frame("eye")
    # a tight orthographic close-up straight at the eye, slightly from below (it looms)
    sq = pv.render(polys, 0, -8, size=H * 2, span=13.5, center=(float(T[0]), float(T[1]) - 0.3, float(T[2])), bg=(0, 0, 0))
    sq = sq.resize((H, H), Image.LANCZOS)
    img = Image.new("RGB", (W, H), (0, 0, 0))
    img.paste(sq, ((W - H) // 2, 0))
    a = np.asarray(img).astype(np.float32) / 255.0

    # grade: crush to near black, push the reds, keep the eye and teeth pale
    lum = a.mean(axis=2, keepdims=True)
    dark = 1 - np.clip(lum * 1.6, 0, 1)          # grade the shadows, leave the pale eye and teeth bone-white
    a = a * 0.8 + lum * 0.2
    a[..., 0] *= 1 + 0.25 * dark[..., 0]
    a[..., 1] *= 1 - 0.25 * dark[..., 0]
    a[..., 2] *= 1 - 0.3 * dark[..., 0]
    a = np.clip(a, 0, 1)
    a = np.clip((a - 0.04) * 1.35, 0, 1) ** 1.15   # contrast
    # vignette and side fade into black
    yy, xx = np.mgrid[0:H, 0:W]
    dx = (xx - W / 2) / (H * 0.62)
    dy = (yy - H / 2) / (H * 0.55)
    v = np.clip(1.25 - np.sqrt(dx * dx + dy * dy), 0, 1) ** 1.4
    a *= v[..., None]
    # blood-red bloom around the edges of the face
    rim = np.clip(np.sqrt(dx * dx + dy * dy) - 0.55, 0, 0.6) * (1 - np.clip(np.sqrt(dx * dx + dy * dy) - 1.1, 0, 1))
    a[..., 0] += rim * 0.22
    # film grain
    rng = np.random.default_rng(13)
    a += rng.normal(0, 0.035, a.shape[:2])[..., None]
    a = np.clip(a, 0, 1)
    out = Image.fromarray((a * 255).astype(np.uint8)).filter(ImageFilter.UnsharpMask(radius=2, percent=60))
    # alpha: opaque face, soft transparent edges so the screen behind fades through at the sides
    alpha = np.clip(0.6 + v * 1.2, 0, 1)
    rgba = np.dstack([np.asarray(out), (alpha * 255).astype(np.uint8)])
    os.makedirs(os.path.join(ROOT, "build"), exist_ok=True)
    path = os.path.join(ROOT, "build", "screamer.png")
    Image.fromarray(rgba, "RGBA").save(path)
    print("wrote", path)


if __name__ == "__main__":
    main()
