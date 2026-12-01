"""El Cascaron: a huge crawling horror. A cracked walnut-like shell is its head, with one pale
radial eye in the middle; behind it a starved charcoal body on four long bony limbs with long
claw fingers. It never stands up: it crawls on all fours.

Design space: 1 unit = 1/16 block at size 1, the creature faces +Z, +Y up, its left is +X.
The plugin shows it at SIZE (so 1 unit = SIZE/16 blocks).

Limb poses in every clip come from a two-bone IK solved here, so hands and feet stay planted
on the ground while the body moves over them (no foot sliding at the reference speeds).

Outputs:
  src/main/resources/models/cascaron.model.json   bones and clips of El Cascaron
  src/main/resources/pack/nukyhorror_assets.zip   item models + texture (+ sounds, see build_sounds.py)
  model/cascaron.bbmodel, model/cascaron.png       Blockbench project and texture
"""
import io
import json
import math
import os
import sys
import zipfile

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import rigkit  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
NS = "nukyhorror"
TEX = "cascaron"
SIZE = 2.4

# ================================================================== procedural texture helpers


def _h(i, j, k, seed):
    h = (i * 73856093) ^ (j * 19349663) ^ (k * 83492791) ^ (seed * 2654435761)
    h &= 0xFFFFFFFF
    h ^= h >> 13
    h = (h * 1274126177) & 0xFFFFFFFF
    h ^= h >> 16
    return h / 4294967295.0


def vnoise(x, y, z, seed=0):
    xi, yi, zi = math.floor(x), math.floor(y), math.floor(z)
    xf, yf, zf = x - xi, y - yi, z - zi
    u, v, w = xf * xf * (3 - 2 * xf), yf * yf * (3 - 2 * yf), zf * zf * (3 - 2 * zf)
    c = [[[_h(xi + a, yi + b, zi + cc, seed) for cc in (0, 1)] for b in (0, 1)] for a in (0, 1)]
    x00 = c[0][0][0] + (c[1][0][0] - c[0][0][0]) * u
    x10 = c[0][1][0] + (c[1][1][0] - c[0][1][0]) * u
    x01 = c[0][0][1] + (c[1][0][1] - c[0][0][1]) * u
    x11 = c[0][1][1] + (c[1][1][1] - c[0][1][1]) * u
    y0 = x00 + (x10 - x00) * v
    y1 = x01 + (x11 - x01) * v
    return y0 + (y1 - y0) * w


def fbm(p, scale, octaves=4, seed=0):
    s, amp, tot, norm = scale, 1.0, 0.0, 0.0
    for o in range(octaves):
        tot += vnoise(p[0] * s, p[1] * s, p[2] * s, seed + o * 31) * amp
        norm += amp
        s *= 2.03
        amp *= 0.5
    return tot / norm


def ridged(p, scale, octaves=3, seed=0):
    s, amp, tot, norm = scale, 1.0, 0.0, 0.0
    for o in range(octaves):
        n = 1.0 - abs(vnoise(p[0] * s, p[1] * s, p[2] * s, seed + o * 17) * 2 - 1)
        tot += n * n * amp
        norm += amp
        s *= 2.1
        amp *= 0.55
    return tot / norm


def mix(a, b, f):
    f = max(0.0, min(1.0, f))
    return tuple(a[k] + (b[k] - a[k]) * f for k in range(3))


def ramp(pal, t):
    t = max(0.0, min(1.0, t)) * (len(pal) - 1)
    i = min(int(t), len(pal) - 2)
    return mix(pal[i], pal[i + 1], t - i)


def out(c):
    return tuple(int(max(0, min(255, round(v)))) for v in c)


def light(n):
    """Baked soft light (key from above-front), on top of the game's own face shading."""
    return 0.80 + 0.20 * max(-0.4, n[1] * 0.75 + n[2] * 0.35 + n[0] * 0.1)


def rim_dist(ctx):
    """Distance (design units) to the nearest edge of the face: darkens crevices between cubes."""
    lp, ln = ctx["lp"], ctx["ln"]
    lo, hi = ctx["box"]
    d = 9.0
    for a in range(3):
        if abs(ln[a]) > 0.5:
            continue
        d = min(d, lp[a] - lo[a], hi[a] - lp[a])
    return d


# ------------------------------------------------------------------ palettes
SKIN = [(16, 14, 13), (32, 28, 25), (50, 43, 38), (70, 61, 53), (96, 85, 73), (126, 114, 100)]
SKIN_WET = (150, 142, 132)
VEIN = (44, 18, 20)
BONE = [(70, 62, 50), (120, 108, 88), (168, 156, 132), (205, 196, 172)]
SHELL = [(46, 22, 8), (86, 42, 14), (128, 66, 22), (168, 96, 36), (199, 128, 58), (222, 162, 92)]
INNER = [(10, 7, 6), (22, 15, 11), (38, 26, 18), (58, 40, 26), (80, 56, 36)]
FLESH = [(26, 4, 6), (58, 10, 12), (96, 20, 22), (140, 38, 36), (178, 72, 64)]
EYE = [(120, 112, 96), (178, 170, 150), (222, 216, 198), (246, 242, 228)]


# ------------------------------------------------------------------ materials
def m_skin(p, n, ctx):
    tone = ctx.get("tone", 0.0)
    base = fbm(p, 0.22, 4, 3)
    mott = fbm(p, 0.9, 3, 11)
    t = 0.30 + (base - 0.5) * 0.55 + (mott - 0.5) * 0.25 + tone
    c = ramp(SKIN, t)
    # veins: thin ridges of a low-frequency noise
    v = ridged(p, 0.35, 3, 41)
    if v > 0.86:
        c = mix(c, VEIN, (v - 0.86) * 5.5)
    # wet sheen on upward / forward faces
    sheen = fbm(p, 1.7, 2, 77)
    if sheen > 0.66 and n[1] > -0.2:
        c = mix(c, SKIN_WET, (sheen - 0.66) * 1.6)
    # tight skin over bone: knuckles, ribs, spine
    if ctx.get("bony"):
        c = mix(c, BONE[1], 0.18 + fbm(p, 1.3, 2, 5) * 0.2)
    d = rim_dist(ctx)
    if d < 0.35:
        c = mix(c, SKIN[0], (0.35 - d) * 1.6)
    return out(tuple(v * light(n) for v in c))


def m_claw(p, n, ctx):
    t = 0.55 + (fbm(p, 1.4, 3, 9) - 0.5) * 0.5
    along = ctx.get("along", 0.5)
    c = ramp(BONE, t * (0.55 + along * 0.6))
    c = mix(c, SKIN[1], max(0.0, 0.6 - along) * 0.9)
    return out(tuple(v * light(n) for v in c))


def shell_color(p, n, ctx, front):
    cx, cy = ctx["cx"], ctx["cy"]
    lp, ln = ctx["lp"], ctx["ln"]
    dx, dy = lp[0] - cx, lp[1] - cy
    r = math.hypot(dx, dy)
    R = ctx["R"]
    ang = math.atan2(dy, dx)
    # deep walnut grooves running around the shell, warped by noise
    warp = fbm(p, 0.25, 3, 21) * 5.0
    groove = abs(math.sin(r * 1.15 + warp + ang * 1.5)) ** 0.6
    knot = ridged(p, 0.5, 3, 25)
    t = 0.35 + groove * 0.35 + (knot - 0.5) * 0.45 + (fbm(p, 1.6, 2, 29) - 0.5) * 0.18
    if ln[2] < -0.5:
        t -= 0.12               # back of the shell is in shadow
    if front:
        # the rim's front lip: brighter, fibrous, chipped
        t += 0.15 + (r / R - 0.8) * 0.4
    c = ramp(SHELL, t)
    pit = fbm(p, 2.6, 2, 33)
    if pit > 0.7:
        c = mix(c, SHELL[0], (pit - 0.7) * 2.5)
    return c


def m_shell(p, n, ctx):
    part = ctx["part"]
    cx, cy, R = ctx["cx"], ctx["cy"], ctx["R"]
    lp, ln = ctx["lp"], ctx["ln"]
    dx, dy = lp[0] - cx, lp[1] - cy
    r = math.hypot(dx, dy)
    if part == "lens" and ln[2] > 0.5:
        # recessed inner face: near black, radial fibres, a jagged crack, smeared near the eye
        ang = math.atan2(dy, dx)
        fib = abs(math.sin(ang * 34 + fbm(p, 0.6, 2, 51) * 7))
        t = 0.32 + fib * 0.18 + (fbm(p, 1.2, 3, 53) - 0.5) * 0.35 - max(0.0, 3.5 - r) * 0.05
        c = ramp(INNER, t)
        # the crack, wandering down from the top
        cxk = 1.4 * math.sin(dy * 0.55 + 1.2) + 0.9 * math.sin(dy * 1.7) * fbm(p, 0.4, 2, 57)
        if abs(dx - cxk) < 0.35 and dy > -R * 0.85:
            c = mix(c, (4, 3, 3), 0.9)
        return out(tuple(v * light(n) for v in c))
    c = shell_color(p, n, ctx, part == "rim" and ln[2] > 0.5)
    if part == "rim" and ln[2] > 0.5 and r < ctx["Ri"] + 0.6:
        c = mix(c, INNER[2], 0.6)     # lip falls into the dark face
    d = rim_dist(ctx)
    if d < 0.25:
        c = mix(c, SHELL[0], (0.25 - d) * 2.5)
    return out(tuple(v * light(n) for v in c))


def m_stem(p, n, ctx):
    t = 0.18 + (fbm(p, 1.1, 3, 61) - 0.5) * 0.4 + ctx.get("tone", 0)
    c = ramp(SHELL, t)
    stripe = abs(math.sin(p[1] * 4.0 + fbm(p, 0.8, 2, 63) * 4))
    c = mix(c, SHELL[0], (1 - stripe) * 0.35)
    return out(tuple(v * light(n) for v in c))


def m_core(p, n, ctx):
    """Flesh behind the shell halves: only seen when it opens. Wet, red, gummy."""
    cx, cy = ctx["cx"], ctx["cy"]
    lp, ln = ctx["lp"], ctx["ln"]
    r = math.hypot(lp[0] - cx, lp[1] - cy)
    t = 0.45 + (fbm(p, 0.8, 3, 71) - 0.5) * 0.6 - r * 0.03
    c = ramp(FLESH, t)
    if fbm(p, 2.2, 2, 73) > 0.68:
        c = mix(c, (210, 140, 130), 0.45)  # wet glints
    if ln[2] < 0.5:
        c = mix(c, SKIN[1], 0.7)
    return out(c)


def m_tooth(p, n, ctx):
    lp = ctx["lp"]
    length = ctx.get("length", 2.0)
    along = max(0.0, min(1.0, -lp[1] / length))           # 0 at the gum, 1 at the tip
    t = 0.45 + along * 0.5 + (fbm(p, 3.0, 2, 81) - 0.5) * 0.22
    c = ramp(BONE, t)
    c = mix(c, (238, 232, 214), max(0.0, along - 0.75) * 3.0)   # glassy sharp tip
    if along < 0.18:
        c = mix(c, FLESH[2], (0.18 - along) / 0.18 * 0.85)      # bleeding gum line
    if abs(lp[0]) > 0.35 and along > 0.2:
        c = mix(c, BONE[0], 0.35)                                # edges darker: reads as a blade
    return out(tuple(v * light(n) for v in c))


def m_gum(p, n, ctx):
    lp = ctx["lp"]
    r = math.hypot(lp[0] - ctx["cx"], lp[1] - ctx["cy"])
    t = 0.38 + (fbm(p, 1.6, 3, 87) - 0.5) * 0.55 - max(0.0, r - 4.6) * 0.18
    c = ramp(FLESH, t)
    if fbm(p, 3.0, 2, 89) > 0.7:
        c = mix(c, (220, 150, 140), 0.4)
    return out(c)


def m_eye(p, n, ctx):
    cx, cy = ctx["cx"], ctx["cy"]
    lp, ln = ctx["lp"], ctx["ln"]
    dx, dy = lp[0] - cx, lp[1] - cy
    r = math.hypot(dx, dy)
    ang = math.atan2(dy, dx)
    if ln[2] < 0.5:
        return out(EYE[0])
    # pale ring of radial ridges like a sphincter / bared teeth
    rays = abs(math.sin(ang * 13 + r * 0.6))
    t = 0.45 + rays * 0.5 + (fbm(p, 2.5, 2, 91) - 0.5) * 0.25
    c = ramp(EYE, t)
    if rays < 0.22:
        c = mix(c, (60, 40, 34), 0.8)       # dark gaps between the ridges
    if r > 2.0:
        c = mix(c, (70, 46, 32), (r - 2.0) * 2.0)
    return out(c)


def m_pupil(p, n, ctx):
    cx, cy = ctx["cx"], ctx["cy"]
    lp = ctx["lp"]
    r = math.hypot(lp[0] - cx, lp[1] - cy)
    c = (6, 4, 4)
    if 0.45 < r < 0.75:
        c = (120, 18, 14)       # thin red ring
    if r < 0.18:
        c = (200, 40, 26)       # a pinprick of light deep inside
    return out(c)


# ================================================================== geometry
sk = rigkit.Skeleton()

R_SHELL = 10.5
RI_SHELL = 8.2
SHELL_GAP = 0.35
ROW = 0.75


def disc_rows(R):
    rows = []
    y = -R
    while y < R - 1e-6:
        y1 = min(R, y + ROW)
        ym = (y + y1) / 2
        w = math.sqrt(max(0.0, R * R - ym * ym))
        rows.append((y, y1, ym, w))
        y = y1
    return rows


root = sk.bone("root", None, (0, 0, 0))

# ---------------------------------------------------------------- body (starved torso, hunched)
BODY_PIVOT = (0, 11.5, -1.0)
BODY_REST = (9, 0, 0)
body = sk.bone("body", "root", BODY_PIVOT, BODY_REST)
body.cube((-4.4, -3.0, -2.0), (4.4, 3.4, 6.2), m_skin, tone=0.04)                  # chest
body.cube((-3.6, -2.6, 6.2), (3.6, 2.8, 7.4), m_skin, tone=0.02)                   # collar
body.cube((-3.0, -2.4, -8.5), (3.0, 2.4, -2.0), m_skin, tone=-0.02)                # waist
body.cube((-4.0, -2.6, -12.4), (4.0, 2.2, -8.5), m_skin, tone=0.02)                # pelvis
for z in range(-12, 7, 2):                                                         # spine knuckles
    top = 3.4 if z >= -2 else (2.4 if z >= -8 else 2.2)
    w = 0.9 if -8 <= z < -2 else 1.2
    body.cube((-w / 2, top, z), (w / 2, top + 0.9, z + 1.2), m_skin, bony=True, tone=0.08)
for y in (-1.6, -0.2, 1.2, 2.5):                                                   # ribs
    for s in (-1, 1):
        x0, x1 = (4.4, 4.9) if s > 0 else (-4.9, -4.4)
        body.cube((x0, y, -1.2), (x1, y + 0.55, 5.4), m_skin, bony=True, tone=0.1)
for s in (-1, 1):                                                                   # hip bones
    x0, x1 = (3.6, 4.6) if s > 0 else (-4.6, -3.6)
    body.cube((x0, -1.4, -12.0), (x1, 1.6, -9.2), m_skin, bony=True, tone=0.06)

# ---------------------------------------------------------------- neck and shell head
neck = sk.bone("neck", "body", (0, 2.4, 6.4), (-34, 0, 0))
neck.cube((-1.7, -1.6, -0.5), (1.7, 1.6, 5.8), m_skin, tone=0.0)
for z in (0.5, 2.3, 4.1):
    neck.cube((-0.5, 1.6, z), (0.5, 2.2, z + 1.0), m_skin, bony=True, tone=0.08)

HEAD_C = (0.0, 3.2, 0.0)      # shell centre in head space
head = sk.bone("head", "neck", (0, 0.4, 5.6), (30, 0, 0))
# dark flesh core behind the halves (seen when the shell opens)
for (y0, y1, ym, w) in disc_rows(8.4):
    head.cube((-w, HEAD_C[1] + y0, -3.4), (w, HEAD_C[1] + y1, 0.2), m_core, cx=0.0, cy=HEAD_C[1])
# gums: a wet red ring around the eye, the teeth grow out of it
for (y0, y1, ym, w) in disc_rows(5.9):
    wi = math.sqrt(2.3 ** 2 - ym ** 2) if abs(ym) < 2.3 else 0.0
    if wi <= 0:
        head.cube((-w, HEAD_C[1] + y0, 0.55), (w, HEAD_C[1] + y1, 0.75), m_gum, cx=0.0, cy=HEAD_C[1])
    else:
        head.cube((wi, HEAD_C[1] + y0, 0.55), (w, HEAD_C[1] + y1, 0.75), m_gum, cx=0.0, cy=HEAD_C[1])
        head.cube((-w, HEAD_C[1] + y0, 0.55), (-wi, HEAD_C[1] + y1, 0.75), m_gum, cx=0.0, cy=HEAD_C[1])

eye = sk.bone("eye", "head", (0, HEAD_C[1], 1.0), fullbright=True)
for (y0, y1, ym, w) in disc_rows(2.6):
    eye.cube((-w, y0, 0.0), (w, y1, 0.55), m_eye, cx=0.0, cy=0.0)
pupil = sk.bone("pupil", "eye", (0, 0, 0.55))
for (y0, y1, ym, w) in disc_rows(0.95):
    pupil.cube((-w, y0, 0.0), (w, y1, 0.3), m_pupil, cx=0.0, cy=0.0)

# a ring of long, needle-sharp teeth pointing in at the eye; each tooth is its own bone so it can
# point along its own radius (and flare toward the prey when it roars)
TEETH = []
N_TEETH = 16
for i in range(N_TEETH):
    a = 2 * math.pi * (i + 0.5) / N_TEETH
    rr = 5.3
    length = (2.5, 2.0, 2.8, 2.2)[i % 4]
    tb = sk.bone(f"tooth{i}", "head", (math.cos(a) * rr, HEAD_C[1] + math.sin(a) * rr, 0.75),
                 (0, 0, math.degrees(a) - 90))
    segs = [(0.0, 0.30, 0.62, 0.55), (0.30, 0.55, 0.46, 0.45), (0.55, 0.75, 0.30, 0.34), (0.75, 0.9, 0.17, 0.22),
            (0.9, 1.0, 0.07, 0.12)]
    for f0, f1, hw, hd in segs:
        tb.cube((-hw, -length * f1, 0.0), (hw, -length * f0, hd * 1.6), m_tooth, along=(f0 + f1) / 2, length=length)
    TEETH.append(tb.name)

# halves hinge at the bottom of the shell
HINGE = (0.0, HEAD_C[1] - R_SHELL, -1.0)
for side, name in ((1, "shell_l"), (-1, "shell_r")):
    sb = sk.bone(name, "head", HINGE)
    cy = R_SHELL            # centre in half space
    cz = 1.0
    ctxb = dict(cx=0.0, cy=cy, R=R_SHELL, Ri=RI_SHELL)
    for (y0, y1, ym, w) in disc_rows(R_SHELL):
        if w <= SHELL_GAP:
            continue
        f = math.sqrt(max(0.0, 1 - (ym / R_SHELL) ** 2))
        zb = 1.8 + 6.2 * f ** 0.8
        xa, xb = (SHELL_GAP, w) if side > 0 else (-w, -SHELL_GAP)
        sb.cube((xa, cy + y0, cz - zb), (xb, cy + y1, cz + 0.6), m_shell, part="lens", **ctxb)
        # rim ring on the front
        wi = math.sqrt(RI_SHELL ** 2 - ym ** 2) if abs(ym) < RI_SHELL else SHELL_GAP
        wi = max(wi, SHELL_GAP)
        if w - wi > 0.2:
            xa, xb = (wi, w) if side > 0 else (-w, -wi)
            sb.cube((xa, cy + y0, cz + 0.6), (xb, cy + y1, cz + 2.1), m_shell, part="rim", **ctxb)

stem = sk.bone("stem", "shell_r", (-2.2, 2 * R_SHELL - 0.6, 0.0), (0, 0, 18))
stem.cube((-1.0, 0.0, -1.0), (1.0, 3.2, 1.0), m_stem, tone=0.05)
stem.cube((-1.9, 3.0, -0.8), (0.1, 5.2, 0.8), m_stem, tone=0.0)
stem.cube((-3.0, 5.0, -0.6), (-1.0, 6.5, 0.6), m_stem, tone=-0.03)
stem.cube((-4.2, 6.2, -0.45), (-2.6, 7.1, 0.45), m_stem, tone=-0.06)
stem.cube((-5.2, 6.6, -0.3), (-4.0, 7.2, 0.3), m_stem, tone=-0.08)

# ---------------------------------------------------------------- limbs
# rest targets (root space, design units): hands/feet on the ground, spread like a crab
LIMBS = [
    dict(key="al", s=1, upper="arm_l", fore="fore_l", hand="hand_l", root_at=(4.3, 0.8, 3.6), a=17.0, b=19.0,
         pole=(0.45, 1.0, 0.2), foot=(24.0, 0.9, 12.0), heading=(0.6, 0, 0.8), fingers=4, front=True),
    dict(key="ar", s=-1, upper="arm_r", fore="fore_r", hand="hand_r", root_at=(-4.3, 0.8, 3.6), a=17.0, b=19.0,
         pole=(-0.45, 1.0, 0.2), foot=(-24.0, 0.9, 12.0), heading=(-0.6, 0, 0.8), fingers=4, front=True),
    dict(key="ll", s=1, upper="thigh_l", fore="shin_l", hand="foot_l", root_at=(3.7, -0.4, -10.6), a=16.0, b=17.0,
         pole=(0.5, 1.0, -0.3), foot=(20.0, 0.9, -20.0), heading=(0.85, 0, 0.1), fingers=3, front=False),
    dict(key="lr", s=-1, upper="thigh_r", fore="shin_r", hand="foot_r", root_at=(-3.7, -0.4, -10.6), a=16.0, b=17.0,
         pole=(-0.5, 1.0, -0.3), foot=(-20.0, 0.9, -20.0), heading=(-0.85, 0, 0.1), fingers=3, front=False),
]


# ------------------------------------------------------------------ rotation helpers (numpy)
def Rx(d):
    a = math.radians(d)
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def Ry(d):
    a = math.radians(d)
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])


def Rz(d):
    a = math.radians(d)
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def euler(r):
    return Ry(r[1]) @ Rx(r[0]) @ Rz(r[2])


def decompose(R):
    a = math.asin(max(-1.0, min(1.0, -R[1][2])))
    b = math.atan2(R[0][2], R[2][2])
    c = math.atan2(R[1][0], R[1][1])
    return [math.degrees(a), math.degrees(b), math.degrees(c)]


def rot_between(u, v):
    u = u / np.linalg.norm(u)
    v = v / np.linalg.norm(v)
    ax = np.cross(u, v)
    s = np.linalg.norm(ax)
    c = float(np.dot(u, v))
    if s < 1e-9:
        if c > 0:
            return np.eye(3)
        perp = np.array([1.0, 0, 0]) if abs(u[0]) < 0.9 else np.array([0, 0, 1.0])
        ax = np.cross(u, perp)
        ax /= np.linalg.norm(ax)
        K = np.array([[0, -ax[2], ax[1]], [ax[2], 0, -ax[0]], [-ax[1], ax[0], 0]])
        return np.eye(3) + 2 * K @ K
    ax = ax / s
    K = np.array([[0, -ax[2], ax[1]], [ax[2], 0, -ax[0]], [-ax[1], ax[0], 0]])
    ang = math.atan2(s, c)
    return np.eye(3) + math.sin(ang) * K + (1 - math.cos(ang)) * K @ K


DOWN = np.array([0.0, -1.0, 0.0])


def two_bone(S, F, a, b, pole):
    """Elbow/knee position for shoulder S, target F, segment lengths a, b, bending toward pole."""
    d_vec = F - S
    d = np.linalg.norm(d_vec)
    d = min(d, (a + b) * 0.999)
    d = max(d, abs(a - b) + 1e-3)
    u = d_vec / np.linalg.norm(d_vec)
    F2 = S + u * d
    along = (a * a - b * b + d * d) / (2 * d)
    h = math.sqrt(max(0.0, a * a - along * along))
    p = np.array(pole, dtype=float)
    p = p - u * np.dot(p, u)
    p /= np.linalg.norm(p)
    E = S + u * along + p * h
    return E, F2


class Pose:
    """World frames of every bone from rest + animation channels, mirroring RigWorker."""

    def __init__(self, anim):
        self.anim = anim  # bone -> dict(rot=[deg], pos=[u], scale=[s])
        self.R = {}
        self.T = {}

    def frame(self, name):
        if name in self.R:
            return self.T[name], self.R[name]
        b = sk.bones[name]
        a = self.anim.get(name, {})
        pos = np.array(b.pivot, dtype=float) + np.array(a.get("pos", (0, 0, 0)), dtype=float)
        Rl = euler(b.rot) @ euler(a.get("rot", (0, 0, 0)))
        if b.parent is None:
            T, R = pos, Rl
        else:
            pT, pR = self.frame(b.parent)
            T, R = pT + pR @ pos, pR @ Rl
        self.R[name], self.T[name] = R, T
        return T, R

    def reset(self, name):
        for k in list(self.R):
            if k == name or self._descends(k, name):
                del self.R[k]
                del self.T[k]

    def _descends(self, k, name):
        b = sk.bones[k]
        while b.parent is not None:
            if b.parent == name:
                return True
            b = sk.bones[b.parent]
        return False


def heading_rot(h, pitch=0.0):
    yaw = math.degrees(math.atan2(h[0], h[2]))
    return Ry(yaw) @ Rx(pitch)


# ------------------------------------------------------------------ build limbs at rest via IK
def build_limbs():
    rest_pose = Pose({})
    for L in LIMBS:
        pT, pR = rest_pose.frame("body")
        S = pT + pR @ np.array(L["root_at"])
        F = np.array(L["foot"], dtype=float)
        E, F2 = two_bone(S, F, L["a"], L["b"], L["pole"])
        # upper
        W_up = rot_between(pR @ DOWN, E - S) @ pR
        up_rot = decompose(pR.T @ W_up)
        ub = sk.bone(L["upper"], "body", L["root_at"], tuple(up_rot))
        W_fore = rot_between(W_up @ DOWN, F2 - E) @ W_up
        fore_rot = decompose(W_up.T @ W_fore)
        fb = sk.bone(L["fore"], L["upper"], (0, -L["a"], 0), tuple(fore_rot))
        W_hand = heading_rot(L["heading"])
        hand_rot = decompose(W_fore.T @ W_hand)
        hb = sk.bone(L["hand"], L["fore"], (0, -L["b"], 0), tuple(hand_rot))
        L["rest"] = dict(up=up_rot, fore=fore_rot, hand=hand_rot)

        a, bl = L["a"], L["b"]
        # upper arm / thigh: knotted, tapering bone
        ub.cube((-1.35, -a * 0.55, -1.35), (1.35, 0.9, 1.35), m_skin, tone=0.03)
        ub.cube((-1.05, -a + 0.6, -1.05), (1.05, -a * 0.55, 1.05), m_skin, tone=0.0)
        ub.cube((-1.5, -a - 0.9, -1.5), (1.5, -a + 0.9, 1.5), m_skin, bony=True, tone=0.07)     # elbow knob
        ub.cube((-0.4, -a * 0.8, 1.05), (0.4, -a * 0.25, 1.55), m_skin, bony=True, tone=0.06)  # tendon ridge
        # forearm / shin: long and thin
        fb.cube((-1.0, -bl * 0.5, -1.0), (1.0, 0.0, 1.0), m_skin, tone=0.0)
        fb.cube((-0.75, -bl + 0.4, -0.75), (0.75, -bl * 0.5, 0.75), m_skin, tone=-0.03)
        fb.cube((-0.35, -bl * 0.9, -1.25), (0.35, -bl * 0.15, -0.75), m_skin, bony=True, tone=0.05)
        fb.cube((-1.0, -bl - 0.6, -1.0), (1.0, -bl + 0.6, 1.0), m_skin, bony=True, tone=0.06)    # wrist
        # palm / sole (flat, +Z = toward the fingers)
        hb.cube((-1.7, -0.9, -1.2), (1.7, 0.2, 2.2), m_skin, tone=0.02)
        hb.cube((-1.2, 0.2, -0.8), (1.2, 0.7, 1.8), m_skin, bony=True, tone=0.06)
        n = L["fingers"]
        spread = 62 if L["front"] else 48
        flen = 8.5 if L["front"] else 6.0
        for i in range(n):
            f = (i / (n - 1) - 0.5) if n > 1 else 0
            x = f * 2.6
            fname = f"{L['hand']}_f{i}"
            fbone = sk.bone(fname, L["hand"], (x, -0.4, 2.0), (10, f * spread, 0))
            fbone.cube((-0.42, -0.42, 0.0), (0.42, 0.42, flen * 0.45), m_skin, bony=True, tone=0.04)
            fbone.cube((-0.33, -0.33, flen * 0.45), (0.33, 0.33, flen * 0.85), m_skin, bony=True, tone=0.07)
            fbone.cube((-0.5, -0.5, flen * 0.43), (0.5, 0.5, flen * 0.5), m_skin, bony=True, tone=0.1)  # knuckle
            fbone.cube((-0.2, -0.32, flen * 0.85), (0.2, 0.18, flen * 1.05), m_claw, along=0.9)
            L.setdefault("finger_names", []).append(fname)


build_limbs()

# ================================================================== animation
FPS = 15


def rk(t, v):
    return {"t": round(t, 4), "v": [round(float(c), 3) for c in v], "i": "linear"}


def solve_frame(t, direct, feet, curls):
    """direct: bone -> {rot,pos,scale} for non-IK bones (body, neck, head, shell...).
    feet: limb key -> target (root space). curls: limb key -> finger curl degrees."""
    anim = {k: dict(v) for k, v in direct.items()}
    pose = Pose(anim)
    for L in LIMBS:
        F = np.array(feet[L["key"]], dtype=float)
        pT, pR = pose.frame("body")
        S = pT + pR @ np.array(L["root_at"])
        E, F2 = two_bone(S, F, L["a"], L["b"], L["pole"])
        rest_up = euler(L["rest"]["up"])
        base = pR @ rest_up
        W_up = rot_between(base @ DOWN, E - S) @ base
        anim[L["upper"]] = {"rot": decompose(rest_up.T @ pR.T @ W_up)}
        rest_fore = euler(L["rest"]["fore"])
        base = W_up @ rest_fore
        W_fore = rot_between(base @ DOWN, F2 - E) @ base
        anim[L["fore"]] = {"rot": decompose(rest_fore.T @ W_up.T @ W_fore)}
        curl = curls.get(L["key"], 0.0)
        lift = max(0.0, F[1] - L["foot"][1])
        W_hand = heading_rot(L["heading"], -min(35.0, lift * 4.0) + curl * 0.3)
        rest_hand = euler(L["rest"]["hand"])
        anim[L["hand"]] = {"rot": decompose(rest_hand.T @ W_fore.T @ W_hand)}
        for fn in L["finger_names"]:
            anim[fn] = {"rot": [curl, 0, 0]}
        pose.reset("body")
    return anim


def make_clip(length, frames, mode, sample):
    """sample(t) -> (direct, feet, curls). Emits dense linear keys for every animated bone."""
    keys = {}
    prev = {}
    for i in range(frames + 1):
        t = length * i / frames
        direct, feet, curls = sample(t if mode != "loop" or i < frames else 0.0)
        anim = solve_frame(t, direct, feet, curls)
        for bone, ch in anim.items():
            kb = keys.setdefault(bone, {})
            for c in ("rot", "pos", "scale"):
                if c not in ch:
                    continue
                v = list(ch[c])
                if c == "rot":
                    pv = prev.get((bone, c))
                    if pv is not None:      # keep euler channels continuous
                        for j in range(3):
                            while v[j] - pv[j] > 180:
                                v[j] -= 360
                            while v[j] - pv[j] < -180:
                                v[j] += 360
                    prev[(bone, c)] = v
                name = {"rot": "rotation", "pos": "position", "scale": "scale"}[c]
                kb.setdefault(name, []).append(rk(t, v))
    # drop channels that never move
    clean = {}
    for bone, chs in keys.items():
        for name, ks in chs.items():
            rest = [1, 1, 1] if name == "scale" else [0, 0, 0]
            if all(max(abs(k["v"][j] - rest[j]) for j in range(3)) < 0.05 for k in ks):
                continue
            clean.setdefault(bone, {})[name] = ks
    return {"length": round(length, 4), "loop": mode, "bones": clean}


def rest_feet():
    return {L["key"]: tuple(L["foot"]) for L in LIMBS}


def smooth(x):
    x = max(0.0, min(1.0, x))
    return x * x * (3 - 2 * x)


def gait_foot(L, phase, stride, duty, lift):
    """stride = how far a planted foot travels back under the body (its stroke). Planted while
    phase < duty, moving back at exactly the ground speed stroke / (duty * T), then a high arc
    forward through the air."""
    fx, fy, fz = L["foot"]
    if phase < duty:
        u = phase / duty
        z = fz + stride * (0.5 - u)
        y = fy
        curl = 0.0
    else:
        u = (phase - duty) / (1 - duty)
        e = smooth(u)
        z = fz + stride * (-0.5 + e)
        y = fy + lift * math.sin(math.pi * u) ** 0.8
        curl = 34 * math.sin(math.pi * u)
    x = fx + L["s"] * 1.5 * math.sin(math.pi * min(1.0, max(0.0, (phase - duty) / (1 - duty)))) if phase >= duty else fx
    return (x, y, z), curl


def frac(x):
    return x - math.floor(x)


# ------------------------------------------------------------------ clip definitions
WALK_T, WALK_STRIDE, WALK_DUTY = 2.2, 13.0, 0.78
# run: a bounding gallop. Short ground contact, long flights: every bound covers ~4 blocks, so the
# limbs reach far forward and sweep far back instead of fluttering.
RUN_T, RUN_STRIDE, RUN_DUTY = 0.6, 24.0, 0.3
WALK_PHASE = {"ll": 0.0, "al": 0.25, "lr": 0.5, "ar": 0.75}
RUN_PHASE = {"al": 0.0, "ar": 0.07, "ll": 0.5, "lr": 0.57}


def teeth(rot_x, wobble=0.0, t=0.0):
    return {name: {"rot": (rot_x + wobble * math.sin(t * 9.0 + i * 1.7), 0, 0)} for i, name in enumerate(TEETH)}


def walk_sample(t):
    w = 2 * math.pi * t / WALK_T
    direct = {
        "body": {"pos": (0, 0.55 * math.sin(2 * w), 0), "rot": (1.5 * math.sin(2 * w + 0.6), 3.0 * math.sin(w), 3.5 * math.sin(w + 0.4))},
        "neck": {"rot": (-2.0 * math.sin(2 * w + 1.4), -4.0 * math.sin(w + 0.8), 0)},
        "head": {"rot": (1.5 * math.sin(2 * w + 2.2), -2.5 * math.sin(w + 1.6), 5.0 * math.sin(w + 1.1))},
        "shell_l": {"rot": (0, 0, -1.2 - 1.2 * math.sin(2 * w))},
        "shell_r": {"rot": (0, 0, 1.2 + 1.2 * math.sin(2 * w))},
    }
    feet, curls = {}, {}
    for L in LIMBS:
        f, c = gait_foot(L, frac(t / WALK_T + WALK_PHASE[L["key"]]), WALK_STRIDE, WALK_DUTY, 4.5 if L["front"] else 3.5)
        feet[L["key"]], curls[L["key"]] = f, c
    return direct, feet, curls


def run_sample(t):
    w = 2 * math.pi * t / RUN_T
    # spine: front end dips when the arms land (phase 0), rises as the legs push off (phase 0.5)
    direct = {
        "body": {"pos": (0, -0.6 + 2.4 * math.sin(w - 0.6), 1.6 * math.sin(w + 0.8)),
                 "rot": (7 + 10.0 * math.sin(w + 0.3), 2.0 * math.sin(w), 3.0 * math.sin(w + 1.2))},
        "neck": {"rot": (6 - 9.0 * math.sin(w + 0.9), 0, 0)},
        "head": {"rot": (-6 + 6.0 * math.sin(w + 1.6), 0, 4.0 * math.sin(w + 2.0))},
        "shell_l": {"rot": (0, -3, -6 - 4 * math.sin(w))},
        "shell_r": {"rot": (0, 3, 6 + 4 * math.sin(w))},
        **teeth(-14, 5.0, t),
    }
    feet, curls = {}, {}
    for L in LIMBS:
        f, c = gait_foot(L, frac(t / RUN_T + RUN_PHASE[L["key"]]), RUN_STRIDE, RUN_DUTY, 10.0 if L["front"] else 8.0)
        feet[L["key"]], curls[L["key"]] = f, c
    return direct, feet, curls


IDLE_T = 4.8


def idle_sample(t):
    w = 2 * math.pi * t / IDLE_T
    # creepy: slow breathing and a sudden head tilt that snaps back
    tilt = 0.0
    ph = t / IDLE_T
    if 0.55 < ph < 0.75:
        tilt = 22 * smooth((ph - 0.55) / 0.04) * (1 - smooth((ph - 0.68) / 0.07))
    direct = {
        "body": {"pos": (0, 0.35 * math.sin(w * 2), 0), "rot": (1.2 * math.sin(w * 2 + 0.5), 0, 0)},
        "neck": {"rot": (-1.5 * math.sin(w * 2 + 1.0), 3 * math.sin(w), 0)},
        "head": {"rot": (0, 2 * math.sin(w + 0.4), tilt)},
        "shell_l": {"rot": (0, 0, -0.8 - 0.8 * math.sin(w * 2 + 0.3))},
        "shell_r": {"rot": (0, 0, 0.8 + 0.8 * math.sin(w * 2 + 0.3))},
        **teeth(-6 * (0.5 + 0.5 * math.sin(w * 2)), 2.0, t),
    }
    feet = rest_feet()
    curls = {}
    for L in LIMBS:
        # fingers drum on the ground one after another
        k = {"al": 0.0, "ar": 0.33, "ll": 0.6, "lr": 0.85}[L["key"]]
        x = frac(ph * 2 + k)
        curls[L["key"]] = 14 * math.sin(math.pi * min(1.0, x / 0.12)) if x < 0.12 else 0.0
    return direct, feet, curls


ROAR_T = 2.6


def roar_sample(t):
    up = smooth(t / 0.45) * (1 - smooth((t - 2.1) / 0.5))
    shake = math.sin(t * 2 * math.pi * 7.5) * smooth((t - 0.5) / 0.15) * (1 - smooth((t - 1.9) / 0.3))
    direct = {
        "body": {"pos": (0, 2.6 * up, -2.0 * up), "rot": (-14 * up, 0, 1.5 * shake)},
        "neck": {"rot": (-22 * up, 0, 0)},
        "head": {"rot": (-6 * up + 2.5 * shake, 4 * shake, 3.5 * shake)},
        "shell_l": {"rot": (0, -12 * up, -38 * up)},
        "shell_r": {"rot": (0, 12 * up, 38 * up)},
        "eye": {"scale": (1 + 0.35 * up, 1 + 0.35 * up, 1)},
        "pupil": {"scale": (1 - 0.55 * up, 1 - 0.55 * up, 1)},
        **teeth(-38 * up, 6 * up, t),
    }
    feet = rest_feet()
    # front claws rake the ground outward while it rears
    for key, s in (("al", 1), ("ar", -1)):
        fx, fy, fz = feet[key]
        feet[key] = (fx + s * 3.0 * up, fy, fz - 2.5 * up)
    curls = {"al": 25 * up, "ar": 25 * up, "ll": 10 * up, "lr": 10 * up}
    return direct, feet, curls


ATTACK_T = 0.9


def attack_sample(t):
    wind = smooth(t / 0.3) * (1 - smooth((t - 0.3) / 0.12))
    hit = smooth((t - 0.3) / 0.1) * (1 - smooth((t - 0.55) / 0.35))
    direct = {
        "body": {"pos": (0, 1.5 * wind - 1.5 * hit, -2 * wind + 4.5 * hit), "rot": (-8 * wind + 12 * hit, -10 * wind + 8 * hit, -4 * wind)},
        "neck": {"rot": (-10 * wind + 8 * hit, 0, 0)},
        "head": {"rot": (6 * hit, 0, -8 * wind)},
        "shell_l": {"rot": (0, -6 * hit, -16 * hit)},
        "shell_r": {"rot": (0, 6 * hit, 16 * hit)},
        **teeth(-30 * hit + 8 * wind),
    }
    feet = rest_feet()
    # right claw rises high then slams forward
    fx, fy, fz = feet["ar"]
    raised = (-14.0, 21.0, 16.0)
    slam = (-7.0, 0.9, 25.0)
    if t < 0.3:
        u = smooth(t / 0.3)
        target = tuple(feet["ar"][i] + (raised[i] - feet["ar"][i]) * u for i in range(3))
    elif t < 0.42:
        u = smooth((t - 0.3) / 0.12)
        target = tuple(raised[i] + (slam[i] - raised[i]) * u for i in range(3))
    else:
        u = smooth((t - 0.5) / 0.4)
        target = tuple(slam[i] + (feet["ar"][i] - slam[i]) * u for i in range(3))
    feet["ar"] = target
    curls = {"ar": -30 * wind + 45 * hit, "al": 12 * hit}
    return direct, feet, curls


HURT_T = 0.45


def hurt_sample(t):
    j = math.sin(min(1.0, t / HURT_T) * math.pi) * (1 - t / HURT_T)
    direct = {
        "body": {"pos": (0, -0.8 * j, -1.2 * j), "rot": (-6 * j, 0, 5 * j)},
        "head": {"rot": (-10 * j, 6 * j, -12 * j)},
        "shell_l": {"rot": (0, 0, -9 * j)},
        "shell_r": {"rot": (0, 0, 9 * j)},
    }
    return direct, rest_feet(), {k: 20 * j for k in ("al", "ar", "ll", "lr")}


DEATH_T = 3.0


def death_sample(t):
    rear = smooth(t / 0.5) * (1 - smooth((t - 0.5) / 0.4))
    fall = smooth((t - 0.7) / 0.9)
    twitch = math.sin(t * 2 * math.pi * 9) * smooth((t - 1.6) / 0.2) * (1 - smooth((t - 2.6) / 0.3))
    direct = {
        "body": {"pos": (0, 2.0 * rear - 8.3 * fall, -1.5 * rear), "rot": (-12 * rear + 4 * fall, 0, 16 * fall)},
        "neck": {"rot": (-18 * rear + 30 * fall, 0, 0)},
        "head": {"rot": (-8 * rear + 20 * fall, 0, 30 * fall + 4 * twitch)},
        "shell_l": {"rot": (0, -10 * fall, -34 * rear - 52 * fall)},
        "shell_r": {"rot": (0, 10 * fall, 34 * rear + 14 * fall)},
        "eye": {"scale": (1, 1 - 0.85 * fall, 1)},
        "pupil": {"scale": (1 - 0.9 * fall, 1 - 0.9 * fall, 1)},
    }
    feet = {}
    for L in LIMBS:
        fx, fy, fz = L["foot"]
        out_ = 1 + 0.28 * fall
        feet[L["key"]] = (fx * out_, fy, fz * (1 + 0.1 * fall))
    curls = {k: 40 * fall + 12 * twitch for k in ("al", "ar", "ll", "lr")}
    return direct, feet, curls


SPAWN_T = 2.4


def spawn_sample(t):
    # crawls up out of the ground: starts folded flat, unfolds, shell creaks open and shut
    u = smooth(t / 2.0)
    open_ = math.sin(min(1.0, max(0.0, (t - 1.2) / 1.0)) * math.pi)
    direct = {
        "body": {"pos": (0, -8.5 * (1 - u), 0), "rot": (14 * (1 - u), 0, 0)},
        "neck": {"rot": (25 * (1 - u), 0, 0)},
        "head": {"rot": (-10 * (1 - u), 0, 0)},
        "shell_l": {"rot": (0, 0, -20 * open_)},
        "shell_r": {"rot": (0, 0, 20 * open_)},
    }
    feet = {}
    for L in LIMBS:
        fx, fy, fz = L["foot"]
        k = smooth((t - (0.2 if L["front"] else 0.7)) / 1.1)
        feet[L["key"]] = (fx * (0.55 + 0.45 * k), fy + 4 * math.sin(math.pi * k), fz * (0.6 + 0.4 * k))
    curls = {k: 30 * (1 - u) for k in ("al", "ar", "ll", "lr")}
    return direct, feet, curls


GRAB_T = 2.6
# where the victim is held (design units, root space): about 2 blocks in front of the eye
GRAB_HOLD_R = (-2.4, 14.6, 22.0)
GRAB_HOLD_L = (2.4, 13.2, 21.0)


def grab_sample(t):
    """The screamer. 0-0.25 s: both claws snap the victim up in front of the face. 0.25-0.9 s:
    it stares, head tilting, pupil shrinking. 0.9-1.1 s: the shell bursts open in the victim's
    face and the head lunges in. 1.1-2.4 s: it screams, shaking. Held at the end (death)."""
    up = smooth(t / 0.25)
    stare = smooth((t - 0.25) / 0.5) * (1 - smooth((t - 0.85) / 0.1))
    burst = smooth((t - 0.9) / 0.18)
    shake = math.sin(t * 2 * math.pi * 9.0) * smooth((t - 1.0) / 0.1) * (1 - smooth((t - 2.35) / 0.2))
    tremble = math.sin(t * 2 * math.pi * 23.0) * 0.6 * (1 - burst)
    direct = {
        "body": {"pos": (0, 2.2 * up, -1.0 * up + 2.4 * burst), "rot": (-10 * up + 6 * burst, 0, 1.5 * shake)},
        "neck": {"rot": (-14 * up + 12 * burst, 0, 0)},
        "head": {"rot": (-4 * up + 4 * burst + 2.5 * shake, 3 * shake + tremble, 18 * stare + 5 * shake)},
        "shell_l": {"rot": (0, -14 * burst, -46 * burst + 1.5 * tremble)},
        "shell_r": {"rot": (0, 14 * burst, 46 * burst - 1.5 * tremble)},
        "eye": {"scale": (1 + 0.4 * burst, 1 + 0.4 * burst, 1)},
        "pupil": {"scale": (1 - 0.6 * stare - 0.35 * burst, 1 - 0.6 * stare - 0.35 * burst, 1)},
        **teeth(-48 * burst, 8 * burst, t),
    }
    feet = rest_feet()
    for key, hold in (("ar", GRAB_HOLD_R), ("al", GRAB_HOLD_L)):
        rest = feet[key]
        feet[key] = tuple(rest[i] + (hold[i] - rest[i]) * up for i in range(3))
    curls = {"ar": 55 * up, "al": 55 * up, "ll": 18 * up, "lr": 18 * up}
    return direct, feet, curls


def build_anims():
    return {
        "idle": make_clip(IDLE_T, int(IDLE_T * FPS), "loop", idle_sample),
        "walk": make_clip(WALK_T, int(WALK_T * FPS), "loop", walk_sample),
        "run": make_clip(RUN_T, int(RUN_T * 30), "loop", run_sample),
        "roar": make_clip(ROAR_T, int(ROAR_T * FPS), "once", roar_sample),
        "attack": make_clip(ATTACK_T, int(ATTACK_T * 20), "once", attack_sample),
        "hurt": make_clip(HURT_T, 9, "once", hurt_sample),
        "death": make_clip(DEATH_T, int(DEATH_T * FPS), "hold", death_sample),
        "spawn": make_clip(SPAWN_T, int(SPAWN_T * FPS), "once", spawn_sample),
        "grab": make_clip(GRAB_T, int(GRAB_T * 20), "hold", grab_sample),
    }


def speeds():
    """Ground speed (blocks/tick) at which walk and run clips play at 1x."""
    u = SIZE / 16.0
    return WALK_STRIDE * u / (WALK_DUTY * WALK_T * 20), RUN_STRIDE * u / (RUN_DUTY * RUN_T * 20)


# ================================================================== build
def build():
    anims = build_anims()
    r = rigkit.compile_model(sk, NS, TEX, TEX + "_", "El Cascaron", texel=0.25, world_paint=True, tint=True)
    bones = [{"name": b["name"], "parent": b["parent"], "pivot": b["pivot"], "rot": [round(v, 4) for v in b["rot"]],
              "model": b["model"], "fullbright": b["fullbright"]} for b in r["rig"]["bones"]]
    walk_ref, run_ref = speeds()
    model = {"id": "cascaron", "namespace": NS, "shadow_bone": "body", "bones": bones, "animations": anims,
             "meta": {"size": SIZE, "walk_ref": round(walk_ref, 4), "run_ref": round(run_ref, 4)}}

    res = os.path.join(ROOT, "src", "main", "resources")
    os.makedirs(os.path.join(res, "models"), exist_ok=True)
    os.makedirs(os.path.join(res, "pack"), exist_ok=True)
    with open(os.path.join(res, "models", "cascaron.model.json"), "w") as fh:
        json.dump(model, fh, separators=(",", ":"))

    sounds_dir = os.path.join(ROOT, "build", "sounds")
    pack = io.BytesIO()
    with zipfile.ZipFile(pack, "w", zipfile.ZIP_DEFLATED) as z:
        def put(path, data):
            info = zipfile.ZipInfo(path, (2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, data)
        put(f"assets/{NS}/textures/item/{TEX}.png", r["png"])
        for name, m in r["models"].items():
            put(f"assets/{NS}/models/item/{name}.json", json.dumps(m, separators=(",", ":")))
            item = {"type": "minecraft:model", "model": f"{NS}:item/{name}",
                    "tints": [{"type": "minecraft:custom_model_data", "index": 0, "default": -1}]}
            put(f"assets/{NS}/items/{name}.json", json.dumps({"model": item}))
        sj = os.path.join(sounds_dir, "sounds.json")
        if os.path.exists(sj):
            with open(sj, "rb") as fh:
                put(f"assets/{NS}/sounds.json", fh.read())
            for fn in sorted(os.listdir(sounds_dir)):
                if fn.endswith(".ogg"):
                    with open(os.path.join(sounds_dir, fn), "rb") as fh:
                        put(f"assets/{NS}/sounds/cascaron/{fn}", fh.read())
        else:
            print("WARNING: no sounds built (run tools/build_sounds.py first)")
        scr = os.path.join(ROOT, "build", "screamer.png")
        if os.path.exists(scr):
            with open(scr, "rb") as fh:
                # a camera overlay (like the carved pumpkin blur): always stretched over the whole screen
                put(f"assets/{NS}/textures/misc/screamer.png", fh.read())
            # the item that carries the overlay is worn on the head for a second: it must look like nothing
            put(f"assets/{NS}/models/item/empty.json", json.dumps({"textures": {}, "elements": []}))
            put(f"assets/{NS}/items/empty.json", json.dumps({"model": {"type": "minecraft:model", "model": f"{NS}:item/empty"}}))
        else:
            print("WARNING: no screamer image (run tools/build_screamer.py first)")
        subs = {"roar": ("Cascaron roars", "El Cascarón ruge"), "screech": ("Cascaron shrieks", "El Cascarón chilla"),
                "growl": ("Cascaron growls", "El Cascarón gruñe"), "hurt": ("Cascaron hurts", "El Cascarón se retuerce"),
                "death": ("Cascaron dies", "El Cascarón muere"), "step": ("Bony steps", "Pasos huesudos"),
                "click": ("Shell clicks", "El caparazón cruje"), "breath": ("Wet breathing", "Respiración húmeda"),
                "swipe": ("Claws swipe", "Zarpazo")}
        for lang, i in (("en_us", 0), ("es_es", 1), ("es_mx", 1), ("es_ar", 1), ("es_cl", 1)):
            data = {f"subtitles.{NS}.cascaron.{k}": v[i] for k, v in subs.items()}
            put(f"assets/{NS}/lang/{lang}.json", json.dumps(data, ensure_ascii=False).encode("utf-8"))
    with open(os.path.join(res, "pack", "nukyhorror_assets.zip"), "wb") as fh:
        fh.write(pack.getvalue())
    import build_ambience  # fog clouds, gloom overlay, sewer water (see that file)
    build_ambience.patch()

    outd = os.path.join(ROOT, "model")
    os.makedirs(outd, exist_ok=True)
    with open(os.path.join(outd, f"{TEX}.png"), "wb") as fh:
        fh.write(r["png"])
    with open(os.path.join(outd, "cascaron.bbmodel"), "w") as fh:
        json.dump(r["bbmodel"], fh)
    n_keys = sum(len(ks) for a in anims.values() for ch in a["bones"].values() for ks in ch.values())
    print(f"{len(sk.order)} bones, {len(anims)} clips, {n_keys} keys; walk ref {walk_ref:.3f} run ref {run_ref:.3f} b/t")
    print(f"assets zip {len(pack.getvalue()) // 1024} KB")


if __name__ == "__main__":
    build()
