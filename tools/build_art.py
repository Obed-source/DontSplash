"""Promo art for the README, the wiki and the SpigotMC page (docs/images):

  banner_<lang>.png     title banner with El Cascaron
  creature.png          El Cascaron in three poses
  how_<lang>.png        how a match plays, in 4 steps
  platforms_<lang>.png  true (glowing) and false platforms over the sewer water
  h_<id>_<lang>.png     section headers

python -I tools/build_art.py
"""
import math
import os
import random
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
OUT = os.path.join(ROOT, "docs", "images")
sys.path.insert(0, HERE)

FONTS = "C:/Windows/Fonts/"
TITLE = FONTS + "impact.ttf"
BODY = FONTS + "bahnschrift.ttf"
BOLD = FONTS + "arialbd.ttf"

BONE = (226, 219, 200)
BLOOD = (150, 18, 24)
BLOOD_LIGHT = (205, 40, 40)
MURK = (14, 19, 11)
OLIVE = (52, 66, 38)

TEXT = {
    "es": {
        "tagline": "PARKOUR SOBRE AGUA  ·  MINIJUEGO DE TERROR",
        "sub": "Cruza cada nivel sin salpicar. Algo ciego escucha bajo el agua.",
        "how": [("SALTA", "Cruza las plataformas\nhasta la meta del nivel."),
                ("NO SALPIQUES", "Caer o nadar en el agua\nhace ruido."),
                ("TE OYE", "El Cascarón es ciego:\ncorre hacia el ruido."),
                ("TE ATRAPA", "En el agua, cerca del ruido:\ntótem o quedas fuera.")],
        "true": "VERDADERAS: brillan juntas unos segundos",
        "false": "FALSAS: se ven igual, caes al agua",
        "creature": ["Quieto", "Acechando", "Rugido"],
        "headers": {"creature": "LA CRIATURA", "how": "CÓMO SE JUEGA", "platforms": "PLATAFORMAS ILUMINADAS",
                    "hazards": "PELIGROS", "matches": "PARTIDAS", "setup": "CREAR ARENAS", "shop": "TIENDA Y COSMÉTICOS",
                    "commands": "COMANDOS", "placeholders": "PLACEHOLDERS", "support": "SOPORTE"},
    },
    "en": {
        "tagline": "WATER PARKOUR  ·  HORROR MINIGAME",
        "sub": "Cross every level without a splash. Something blind is listening below.",
        "how": [("JUMP", "Cross the platforms\nto the level's goal."),
                ("DON'T SPLASH", "Falling or swimming\nin the water makes noise."),
                ("IT HEARS YOU", "El Cascaron is blind:\nit runs to the noise."),
                ("IT GRABS YOU", "In the water near the noise:\na totem or you're out.")],
        "true": "TRUE: they glow together for a few seconds",
        "false": "FALSE: they look the same, you fall in",
        "creature": ["Still", "Stalking", "Roar"],
        "headers": {"creature": "THE CREATURE", "how": "HOW IT PLAYS", "platforms": "LIT PLATFORMS",
                    "hazards": "HAZARDS", "matches": "MATCHES", "setup": "BUILDING ARENAS", "shop": "SHOP & COSMETICS",
                    "commands": "COMMANDS", "placeholders": "PLACEHOLDERS", "support": "SUPPORT"},
    },
}


def font(path, size):
    return ImageFont.truetype(path, size)


# ================================================================== backgrounds

def noise(w, h, scale, seed):
    rng = np.random.default_rng(seed)
    small = rng.random((max(2, h // scale), max(2, w // scale)))
    img = Image.fromarray((small * 255).astype(np.uint8)).resize((w, h), Image.BICUBIC)
    return np.asarray(img, dtype=float) / 255


def murk(w, h, seed=1, red=0.0):
    """Dark sewer water: olive swirls fading to black at the edges, optional red mist."""
    n = 0.55 * noise(w, h, 90, seed) + 0.3 * noise(w, h, 30, seed + 1) + 0.15 * noise(w, h, 9, seed + 2)
    base = np.array(MURK, dtype=float)
    hi = np.array(OLIVE, dtype=float)
    rgb = base + (hi - base) * n[..., None] * 0.9
    if red > 0:
        m = noise(w, h, 140, seed + 7)
        m = np.clip((m - 0.45) * 2.2, 0, 1) ** 1.5 * red
        rgb = rgb * (1 - m[..., None] * 0.6) + np.array([120, 14, 18]) * m[..., None] * 0.6
    yy, xx = np.mgrid[0:h, 0:w]
    d = np.sqrt(((xx - w / 2) / (w / 2)) ** 2 * 0.8 + ((yy - h / 2) / (h / 2)) ** 2)
    vig = np.clip(1.15 - d * 0.75, 0.15, 1)
    rgb *= vig[..., None]
    return Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8)).convert("RGBA")


def grain(img, amount=10, seed=3):
    rng = np.random.default_rng(seed)
    a = np.asarray(img, dtype=float)
    a[..., :3] += rng.normal(0, amount, a[..., :3].shape)
    return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8), img.mode)


# ================================================================== text

def bloody_title(img, text, xy, size, anchor="lm", seed=4):
    """Bone-white title with a red glow and blood drips under the letters."""
    f = font(TITLE, size)
    d0 = ImageDraw.Draw(img)
    box = d0.textbbox(xy, text, font=f, anchor=anchor)
    glow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.text(xy, text, font=f, anchor=anchor, fill=BLOOD + (255,))
    glow = glow.filter(ImageFilter.GaussianBlur(size * 0.12))
    img.alpha_composite(glow)
    shadow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(shadow).text((xy[0] + size * 0.04, xy[1] + size * 0.05), text, font=f, anchor=anchor, fill=(0, 0, 0, 200))
    img.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(3)))
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ld = ImageDraw.Draw(layer)
    ld.text(xy, text, font=f, anchor=anchor, fill=BONE + (255,))
    # drips: from the bottom edge of the letters
    rnd = random.Random(seed)
    mask = np.asarray(layer)[..., 3] > 0
    x0, y0, x1, y1 = box
    for _ in range(int((x1 - x0) / 22)):
        x = rnd.randint(x0 + 4, x1 - 4)
        col = mask[:, x]
        ys = np.nonzero(col)[0]
        if len(ys) == 0:
            continue
        yb = ys.max()
        length = rnd.choice([0, 0, 1, 1, 2]) * size * 0.12 + rnd.random() * size * 0.1
        if length < 4:
            continue
        wdt = rnd.uniform(2.5, 5.5)
        ld.rounded_rectangle([x - wdt / 2, yb - 2, x + wdt / 2, yb + length], radius=wdt / 2, fill=BLOOD_LIGHT + (255,))
        ld.ellipse([x - wdt * 0.9, yb + length - wdt, x + wdt * 0.9, yb + length + wdt * 0.8], fill=BLOOD_LIGHT + (255,))
    # rough the letters a little
    a = np.asarray(layer).copy()
    n = noise(img.size[0], img.size[1], 3, seed + 9)
    dark = (n > 0.82) & (a[..., 3] > 0)
    a[dark, :3] = (a[dark, :3] * 0.55).astype(np.uint8)
    img.alpha_composite(Image.fromarray(a))
    return box


def text(img, xy, s, size, fill=BONE, fnt=BODY, anchor="la", spacing=6, alpha=255, align="left"):
    d = ImageDraw.Draw(img)
    d.multiline_text(xy, s, font=font(fnt, size), fill=fill + (alpha,), anchor=anchor, spacing=spacing, align=align)


# ================================================================== the creature

_ANIMS = None

def creature(clip, t, yaw, pitch, size=900, span=78.0):
    import build_cascaron as c  # noqa: F401  (loads the model)
    import preview as pv

    global _ANIMS
    if _ANIMS is None:
        _ANIMS = c.build_anims()
    anim = pv.sample(_ANIMS.get(clip), t) if clip else {}
    polys = pv.faces(anim)
    ss = 2
    big = size * ss
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    ya, pa = math.radians(yaw), math.radians(pitch)
    light = np.array([0.35, 0.8, 0.5])
    light /= np.linalg.norm(light)
    center = (0, 14, 0)

    def proj(p):
        x0, y0, z0 = p[0] - center[0], p[1] - center[1], p[2] - center[2]
        x = x0 * math.cos(ya) + z0 * math.sin(ya)
        z = -x0 * math.sin(ya) + z0 * math.cos(ya)
        y2 = y0 * math.cos(pa) - z * math.sin(pa)
        z2 = y0 * math.sin(pa) + z * math.cos(pa)
        s = big / span
        return (big / 2 + x * s, big / 2 - y2 * s, z2)

    out = []
    for corners, col, wn, fb in polys:
        pts = [proj(p) for p in corners]
        nx = wn[0] * math.cos(ya) + wn[2] * math.sin(ya)
        nz = -wn[0] * math.sin(ya) + wn[2] * math.cos(ya)
        nz2 = wn[1] * math.sin(pa) + nz * math.cos(pa)
        if nz2 <= 0.01:
            continue
        shade = 1.0 if fb else 0.5 + 0.5 * max(0.0, float(wn @ light))
        col2 = tuple(min(255, int(v * shade)) for v in col) + (255,)
        out.append((sum(p[2] for p in pts) / 4, [(p[0], p[1]) for p in pts], col2))
    out.sort(key=lambda q: q[0])
    for _, pts, col in out:
        d.polygon(pts, fill=col)
    img = img.resize((size, size), Image.LANCZOS)
    return img.crop(img.getbbox())


def anims():
    import build_cascaron as c
    return c


def place(img, sprite, cx, bottom, height, shadow=True, red_rim=True):
    """Pastes a creature sprite scaled to a height, feet at bottom, with a red rim light."""
    k = height / sprite.size[1]
    s = sprite.resize((max(1, int(sprite.size[0] * k)), int(height)), Image.LANCZOS)
    x, y = int(cx - s.size[0] / 2), int(bottom - s.size[1])
    if shadow:
        sh = Image.new("RGBA", img.size, (0, 0, 0, 0))
        ImageDraw.Draw(sh).ellipse([cx - s.size[0] * 0.42, bottom - 14, cx + s.size[0] * 0.42, bottom + 14], fill=(0, 0, 0, 170))
        img.alpha_composite(sh.filter(ImageFilter.GaussianBlur(10)))
    if red_rim:
        rim = Image.new("RGBA", img.size, (0, 0, 0, 0))
        a = s.split()[3]
        solid = Image.new("RGBA", s.size, BLOOD + (255,))
        solid.putalpha(a)
        rim.paste(solid, (x, y), solid)
        img.alpha_composite(rim.filter(ImageFilter.GaussianBlur(18)))
    img.alpha_composite(s, (x, y))


# ================================================================== pieces

def banner(lang, sprite):
    w, h = 1200, 420
    img = murk(w, h, seed=11, red=0.9)
    # water line
    d = ImageDraw.Draw(img)
    for i in range(0, w, 3):
        y = 352 + math.sin(i / 37) * 3 + math.sin(i / 11) * 1.5
        d.line([(i, y), (i + 3, y)], fill=(90, 110, 62, 120), width=2)
    place(img, sprite, 905, 372, 330)
    water = Image.new("RGBA", (w, h - 352), (24, 32, 18, 200))
    img.alpha_composite(water, (0, 352))
    bloody_title(img, "DONTSPLASH", (60, 170), 128, seed=21)
    T = TEXT[lang]
    text(img, (66, 252), T["tagline"], 30, fill=(200, 60, 60), fnt=BOLD)
    text(img, (66, 298), T["sub"], 22, alpha=225)
    return grain(img, 7)


def creature_sheet(lang, shots):
    w, h = 1200, 520
    img = murk(w, h, seed=31, red=0.45)
    labels = TEXT[lang]["creature"]
    for i, (sp, label) in enumerate(zip(shots, labels)):
        cx = 210 + i * 390
        place(img, sp, cx, 440, 250 if i != 2 else 280)
        text(img, (cx, 470), label.upper(), 30, fill=BONE, fnt=TITLE, anchor="ma")
    return grain(img, 6)


def how(lang):
    w, h = 1200, 360
    img = murk(w, h, seed=41, red=0.3)
    d = ImageDraw.Draw(img)
    steps = TEXT[lang]["how"]
    bw, gap = 255, 40
    x = (w - (4 * bw + 3 * gap)) // 2
    for i, (head, body) in enumerate(steps):
        box = [x, 60, x + bw, 300]
        d.rounded_rectangle(box, radius=14, fill=(10, 13, 8, 210), outline=(150, 18, 24, 255) if i == 3 else (90, 110, 62, 255), width=3)
        d.ellipse([x + bw / 2 - 30, 30, x + bw / 2 + 30, 90], fill=(150, 18, 24, 255) if i == 3 else (52, 66, 38, 255),
                  outline=BONE + (255,), width=3)
        text(img, (x + bw / 2, 60), str(i + 1), 40, fnt=TITLE, anchor="mm")
        text(img, (x + bw / 2, 128), head, 30, fnt=TITLE, anchor="ma", fill=(215, 60, 60) if i == 3 else BONE)
        text(img, (x + bw / 2, 180), body, 19, anchor="ma", spacing=8, alpha=230, align="center")
        if i < 3:
            ax = x + bw + 10
            d.polygon([(ax, 170), (ax + gap - 20, 180), (ax, 190)], fill=BONE + (200,))
        x += bw + gap
    return grain(img, 5)


def platforms(lang):
    w, h = 1200, 460
    img = murk(w, h, seed=51, red=0.25)
    d = ImageDraw.Draw(img)
    # perspective grid of the pool
    horizon, base = 80, 440

    def P(u, v):
        # u: -1..1 across, v: 0 (near) .. 1 (far)
        y = base - (base - horizon) * (v ** 0.8)
        scale = 1 - 0.62 * v
        return (w / 2 + u * 560 * scale, y)

    for k in range(0, 21):
        v = k / 20
        d.line([P(-1, v), P(1, v)], fill=(70, 88, 50, 70), width=1)
    rnd = random.Random(5)
    plats = []
    for row in range(5):
        for col in range(4):
            u = -0.78 + col * 0.52 + rnd.uniform(-0.06, 0.06)
            v = 0.06 + row * 0.19
            plats.append((u, v, (row + col) % 3 != 1))
    for u, v, real in sorted(plats, key=lambda p: -p[1]):
        s = 0.09
        quad = [P(u - s, v), P(u + s, v), P(u + s * 0.92, v + 0.07), P(u - s * 0.92, v + 0.07)]
        top = (112, 112, 118, 255)
        front = [quad[0], quad[1], (quad[1][0], quad[1][1] + 16 * (1 - v * 0.6)), (quad[0][0], quad[0][1] + 16 * (1 - v * 0.6))]
        d.polygon(front, fill=(70, 70, 76, 255))
        d.polygon(quad, fill=top)
        if real:
            glow = Image.new("RGBA", img.size, (0, 0, 0, 0))
            gd = ImageDraw.Draw(glow)
            gd.polygon(quad + [quad[0]], outline=(255, 255, 255, 255), width=4)
            img.alpha_composite(glow.filter(ImageFilter.GaussianBlur(5)))
            d.line(quad + [quad[0]], fill=(255, 255, 255, 255), width=2)
        else:
            cx = sum(p[0] for p in quad) / 4
            cy = sum(p[1] for p in quad) / 4
            for i in range(10):
                a = rnd.uniform(0, math.pi * 2)
                r = rnd.uniform(4, 26) * (1 - v * 0.5)
                d.ellipse([cx + math.cos(a) * r - 2, cy + 14 + math.sin(a) * r * 0.4 - 1, cx + math.cos(a) * r + 2,
                           cy + 14 + math.sin(a) * r * 0.4 + 1], fill=(150, 180, 120, 120))
    T = TEXT[lang]
    d.rounded_rectangle([30, 22, 640, 120], radius=10, fill=(8, 10, 6, 200))
    d.rectangle([48, 42, 76, 70], outline=(255, 255, 255, 255), width=3)
    text(img, (92, 40), T["true"], 22, fnt=BOLD)
    d.rectangle([48, 82, 76, 110], fill=(112, 112, 118, 255))
    text(img, (92, 82), T["false"], 22, fnt=BOLD, fill=(220, 120, 120))
    return grain(img, 5)


def header(label, seed):
    w, h = 1200, 96
    img = murk(w, h, seed=seed, red=0.35)
    d = ImageDraw.Draw(img)
    d.rectangle([0, h - 5, w, h], fill=BLOOD + (255,))
    bloody_title(img, label, (40, 46), 58, seed=seed)
    return grain(img, 5)


def main():
    os.makedirs(OUT, exist_ok=True)
    c = anims()
    hero = creature("roar", 1.2, 200, 10)
    still = creature(None, 0, 20, 14)
    walk = creature("walk", 0.55, 150, 10)
    roar = creature("roar", 1.4, 210, 8)
    for lang in ("es", "en"):
        banner(lang, still).convert("RGB").save(os.path.join(OUT, f"banner_{lang}.png"), optimize=True)
        creature_sheet(lang, [still, walk, roar]).convert("RGB").save(os.path.join(OUT, f"creature_{lang}.png"), optimize=True)
        how(lang).convert("RGB").save(os.path.join(OUT, f"how_{lang}.png"), optimize=True)
        platforms(lang).convert("RGB").save(os.path.join(OUT, f"platforms_{lang}.png"), optimize=True)
        for i, (key, label) in enumerate(TEXT[lang]["headers"].items()):
            header(label, 60 + i).convert("RGB").save(os.path.join(OUT, f"h_{key}_{lang}.png"), optimize=True)
    _ = hero, c
    print("art written to", os.path.relpath(OUT, ROOT))


if __name__ == "__main__":
    main()
