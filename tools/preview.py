"""Software preview of El Cascaron in any clip pose:
python -I tools/preview.py out.png [clip] [time] [yaw] [pitch] ...
With no clip: a sheet of views of the rest pose plus walk/run/roar/attack frames."""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_cascaron as c  # noqa: E402
import rigkit  # noqa: E402

CELL = 0.7


def sample(clip, t):
    anim = {}
    if clip is None:
        return anim
    for bone, chs in clip["bones"].items():
        a = {}
        for name, ks in chs.items():
            if t <= ks[0]["t"]:
                v = ks[0]["v"]
            elif t >= ks[-1]["t"]:
                v = ks[-1]["v"]
            else:
                for i in range(len(ks) - 1):
                    if ks[i]["t"] <= t <= ks[i + 1]["t"]:
                        f = (t - ks[i]["t"]) / max(1e-9, ks[i + 1]["t"] - ks[i]["t"])
                        v = [ks[i]["v"][j] + (ks[i + 1]["v"][j] - ks[i]["v"][j]) * f for j in range(3)]
                        break
            a[{"rotation": "rot", "position": "pos", "scale": "scale"}[name]] = v
        anim[bone] = a
    return anim


def frames(anim):
    pose = c.Pose(anim)
    out = {}
    for b in c.sk.order:
        T, R = pose.frame(b.name)
        s = anim.get(b.name, {}).get("scale", (1, 1, 1))
        out[b.name] = (T, R, np.array(s, dtype=float))
    return out


def faces(anim, skip=()):
    fr = frames(anim)
    polys = []
    for b in c.sk.order:
        if any(b.name.startswith(k) for k in skip):
            continue
        T, R, S = fr[b.name]
        piv_w, rot_w = c.sk.world_frame(b.name)
        rot_w = np.array(rot_w)
        for f, t, mat, ctx in b.cubes:
            for axis in range(3):
                for side in (0, 1):
                    n = [0.0, 0.0, 0.0]
                    n[axis] = 1.0 if side else -1.0
                    u_ax, v_ax = [a for a in range(3) if a != axis]
                    du, dv = t[u_ax] - f[u_ax], t[v_ax] - f[v_ax]
                    nu, nv = max(1, math.ceil(du / CELL - 1e-6)), max(1, math.ceil(dv / CELL - 1e-6))
                    wn = R @ np.array(n)
                    for i in range(nu):
                        for j in range(nv):
                            corners = []
                            for a, bb in ((0, 0), (1, 0), (1, 1), (0, 1)):
                                p = [0.0, 0.0, 0.0]
                                p[axis] = t[axis] if side else f[axis]
                                p[u_ax] = f[u_ax] + du * (i + a) / nu
                                p[v_ax] = f[v_ax] + dv * (j + bb) / nv
                                corners.append(T + R @ (np.array(p) * S))
                            lp = [0.0, 0.0, 0.0]
                            lp[axis] = t[axis] if side else f[axis]
                            lp[u_ax] = f[u_ax] + du * (i + 0.5) / nu
                            lp[v_ax] = f[v_ax] + dv * (j + 0.5) / nv
                            ctx2 = dict(ctx)
                            ctx2["lp"] = tuple(lp)
                            ctx2["ln"] = tuple(n)
                            ctx2["box"] = (tuple(f), tuple(t))
                            pw = tuple(np.array(piv_w) + rot_w @ np.array(lp))
                            nw = tuple(rot_w @ np.array(n))
                            col = mat(pw, nw, ctx2)
                            polys.append((corners, col, wn, b.fullbright))
    return polys


def render(polys, yaw_deg, pitch_deg, size=560, span=70.0, center=(0, 14, 0), bg=(205, 210, 205)):
    img = Image.new("RGB", (size, size), bg)
    d = ImageDraw.Draw(img)
    ya, pa = math.radians(yaw_deg), math.radians(pitch_deg)
    light = np.array([0.35, 0.8, 0.5])
    light /= np.linalg.norm(light)

    def proj(p):
        x0, y0, z0 = p[0] - center[0], p[1] - center[1], p[2] - center[2]
        x = x0 * math.cos(ya) + z0 * math.sin(ya)
        z = -x0 * math.sin(ya) + z0 * math.cos(ya)
        y2 = y0 * math.cos(pa) - z * math.sin(pa)
        z2 = y0 * math.sin(pa) + z * math.cos(pa)
        s = size / span
        return (size / 2 + x * s, size / 2 - y2 * s, z2)

    # ground grid
    for g in range(-40, 41, 8):
        a, b2 = proj((g, 0, -40)), proj((g, 0, 40))
        d.line([(a[0], a[1]), (b2[0], b2[1])], fill=(185, 190, 185))
        a, b2 = proj((-40, 0, g)), proj((40, 0, g))
        d.line([(a[0], a[1]), (b2[0], b2[1])], fill=(185, 190, 185))
    out = []
    for corners, col, wn, fb in polys:
        pts = [proj(p) for p in corners]
        nx = wn[0] * math.cos(ya) + wn[2] * math.sin(ya)
        nz = -wn[0] * math.sin(ya) + wn[2] * math.cos(ya)
        nz2 = wn[1] * math.sin(pa) + nz * math.cos(pa)
        if nz2 <= 0.01:
            continue
        shade = 1.0 if fb else 0.62 + 0.38 * max(0.0, float(wn @ light))
        col2 = tuple(min(255, int(v * shade)) for v in col)
        out.append((sum(p[2] for p in pts) / 4, [(p[0], p[1]) for p in pts], col2))
    out.sort(key=lambda q: q[0])
    for _, pts, col in out:
        d.polygon(pts, fill=col)
    return img


def sheet(path, shots, cols=3, size=480):
    anims = c.build_anims()
    imgs = []
    cache = {}
    for clip, t, yaw, pitch in shots:
        key = (clip, t)
        if key not in cache:
            cache[key] = faces(sample(anims.get(clip) if clip else None, t))
        im = render(cache[key], yaw, pitch, size)
        ImageDraw.Draw(im).text((6, 6), f"{clip or 'rest'} t={t} yaw={yaw}", fill=(20, 20, 20))
        imgs.append(im)
    rows = (len(imgs) + cols - 1) // cols
    out = Image.new("RGB", (cols * size, rows * size), (255, 255, 255))
    for i, im in enumerate(imgs):
        out.paste(im, ((i % cols) * size, (i // cols) * size))
    out.save(path)
    print("wrote", path)


if __name__ == "__main__":
    path = sys.argv[1] if len(sys.argv) > 1 else "preview.png"
    if len(sys.argv) > 2:
        args = sys.argv[2:]
        shots = []
        while args:
            clip, t, yaw, pitch = args[0], float(args[1]), float(args[2]), float(args[3])
            shots.append((None if clip == "rest" else clip, t, yaw, pitch))
            args = args[4:]
        sheet(path, shots)
    else:
        sheet(path, [(None, 0, 200, 12), (None, 0, 150, 8), (None, 0, 90, 5),
                     (None, 0, 20, 15), ("walk", 0.55, 145, 10), ("roar", 1.2, 200, 10)])
