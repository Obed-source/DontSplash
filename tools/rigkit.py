"""Shared model compiler: bones of textured cuboids -> texture atlas, item models, rig json, Blockbench project.

Design space: 1 unit = 1/16 block at scale 1, the creature faces +Z, +Y up, its left is +X.
Item models face north and the item display renderer turns them 180 degrees, so points are
written as (8 - x, 8 + y, 8 - z) relative to each bone pivot.
"""
import base64
import io
import math
import uuid

from PIL import Image


def euler_m(r):
    """Design rotation R = Ry * Rx * Rz (degrees)."""
    rx, ry, rz = (math.radians(v) for v in r)
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    Rx = [[1, 0, 0], [0, cx, -sx], [0, sx, cx]]
    Ry = [[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]
    Rz = [[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]
    return mat_mul(mat_mul(Ry, Rx), Rz)


def mat_mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def mat_vec(a, v):
    return [sum(a[i][k] * v[k] for k in range(3)) for i in range(3)]


def transpose(a):
    return [[a[j][i] for j in range(3)] for i in range(3)]


class Bone:
    def __init__(self, name, parent, pivot, rot=(0, 0, 0), fullbright=False):
        self.name, self.parent, self.pivot, self.rot, self.fullbright = name, parent, pivot, rot, fullbright
        self.cubes = []   # (from, to, material, ctx) in bone-local design units

    def cube(self, f, t, mat, **ctx):
        f2 = tuple(min(f[i], t[i]) for i in range(3))
        t2 = tuple(max(f[i], t[i]) for i in range(3))
        self.cubes.append((f2, t2, mat, ctx))


class Skeleton:
    def __init__(self):
        self.bones = {}
        self.order = []

    def bone(self, *a, **k):
        b = Bone(*a, **k)
        assert b.name not in self.bones, b.name
        self.bones[b.name] = b
        self.order.append(b)
        return b

    def abs_pivot(self, name):
        """Rest-pose pivot ignoring rotations (Blockbench keeps cube coordinates unrotated)."""
        b = self.bones[name]
        if b.parent is None:
            return tuple(b.pivot)
        pp = self.abs_pivot(b.parent)
        return tuple(pp[i] + b.pivot[i] for i in range(3))

    def world_frame(self, name):
        """Rest-pose world pivot and rotation with parent rotations applied (for painting)."""
        b = self.bones[name]
        r = euler_m(b.rot)
        if b.parent is None:
            return list(b.pivot), r
        pp, pr = self.world_frame(b.parent)
        p = [pp[i] + v for i, v in enumerate(mat_vec(pr, b.pivot))]
        return p, mat_mul(pr, r)


def _to_model(p):
    return (8 - p[0], 8 + p[1], 8 - p[2])


def _face_list(fm, tm):
    dx, dy, dz = tm[0] - fm[0], tm[1] - fm[1], tm[2] - fm[2]
    return [
        ("north", dx, dy, lambda u, v: (tm[0] - u * dx, tm[1] - v * dy, fm[2]), (0, 0, -1)),
        ("south", dx, dy, lambda u, v: (fm[0] + u * dx, tm[1] - v * dy, tm[2]), (0, 0, 1)),
        ("west", dz, dy, lambda u, v: (fm[0], tm[1] - v * dy, fm[2] + u * dz), (-1, 0, 0)),
        ("east", dz, dy, lambda u, v: (tm[0], tm[1] - v * dy, tm[2] - u * dz), (1, 0, 0)),
        ("up", dx, dz, lambda u, v: (fm[0] + u * dx, tm[1], fm[2] + v * dz), (0, 1, 0)),
        ("down", dx, dz, lambda u, v: (fm[0] + u * dx, fm[1], tm[2] - v * dz), (0, -1, 0)),
    ]


def compile_model(sk, ns, tex_name, prefix, title, texel=1.0, world_paint=False, tint=False):
    """texel: design units per texture pixel. world_paint: give painters rest-pose world
    coordinates with parent rotations applied (else rotation-free absolute pivots, as in v1).
    tint: faces get tintindex 0 so the plugin can colour the model (hurt flash)."""
    faces_out = []
    for b in sk.order:
        if world_paint:
            piv, rot_m = sk.world_frame(b.name)
        else:
            piv = sk.abs_pivot(b.name)
            rot_m = euler_m(b.rot) if tuple(b.rot) != (0, 0, 0) else None
        for ci, (f, t, mat, ctx) in enumerate(b.cubes):
            fm, tm = _to_model(f), _to_model(t)
            fm, tm = tuple(min(fm[i], tm[i]) for i in range(3)), tuple(max(fm[i], tm[i]) for i in range(3))
            for name, w, h, pt, nrm in _face_list(fm, tm):
                tw, th = max(1, math.ceil(w / texel - 1e-6)), max(1, math.ceil(h / texel - 1e-6))

                def painter(i, j, pt=pt, nrm=nrm, tw=tw, th=th, mat=mat, ctx=ctx, piv=piv, rot_m=rot_m,
                            fm=fm, tm=tm):
                    m = pt((i + 0.5) / tw, (j + 0.5) / th)
                    local = (8 - m[0], m[1] - 8, 8 - m[2])
                    n = (-nrm[0], nrm[1], -nrm[2])
                    ctx2 = dict(ctx)
                    ctx2["lp"] = local
                    ctx2["ln"] = n
                    ctx2["box"] = ((8 - tm[0], fm[1] - 8, 8 - tm[2]), (8 - fm[0], tm[1] - 8, 8 - fm[2]))
                    if rot_m is not None:
                        local = mat_vec(rot_m, local)
                        n = mat_vec(rot_m, n)
                    p = tuple(piv[k] + local[k] for k in range(3))
                    return mat(p, n, ctx2)
                faces_out.append([b.name, ci, name, tw, th, painter])

    order_idx = sorted(range(len(faces_out)), key=lambda k: -faces_out[k][4])
    A = 64
    while True:
        x = y = shelf = 0
        pos, ok = {}, True
        for k in order_idx:
            w, h = faces_out[k][3], faces_out[k][4]
            if x + w > A:
                x, y, shelf = 0, y + shelf, 0
            if y + h > A:
                ok = False
                break
            pos[k] = (x, y)
            x += w
            shelf = max(shelf, h)
        if ok:
            break
        A *= 2

    img = Image.new("RGBA", (A, A), (0, 0, 0, 0))
    px = img.load()
    uv = {}
    for k, f in enumerate(faces_out):
        x0, y0 = pos[k]
        for j in range(f[4]):
            for i in range(f[3]):
                c = f[5](i, j)
                px[x0 + i, y0 + j] = (c[0], c[1], c[2], 255)
        uv[(f[0], f[1], f[2])] = (x0, y0, x0 + f[3], y0 + f[4])
    buf = io.BytesIO()
    img.save(buf, "PNG")
    png = buf.getvalue()

    s = 16.0 / A
    models = {}
    for b in sk.order:
        if not b.cubes:
            continue
        elements = []
        for ci, (f, t, mat, ctx) in enumerate(b.cubes):
            fm, tm = _to_model(f), _to_model(t)
            fm, tm = [min(fm[i], tm[i]) for i in range(3)], [max(fm[i], tm[i]) for i in range(3)]
            for v in fm + tm:
                assert -16 <= v <= 32, (b.name, ci, v)
            faces = {}
            for face in ("north", "south", "west", "east", "up", "down"):
                x0, y0, x1, y1 = uv[(b.name, ci, face)]
                faces[face] = {"uv": [round(x0 * s, 4), round(y0 * s, 4), round(x1 * s, 4), round(y1 * s, 4)],
                               "texture": "#0"}
                if tint:
                    faces[face]["tintindex"] = 0
            el = {"from": [round(v, 4) for v in fm], "to": [round(v, 4) for v in tm], "faces": faces}
            if b.fullbright:
                el["light_emission"] = 15
            elements.append(el)
        models[prefix + b.name] = {"textures": {"0": f"{ns}:item/{tex_name}", "particle": f"{ns}:item/{tex_name}"},
                                   "elements": elements}

    rig = {"bones": [{"name": b.name, "parent": b.parent, "pivot": list(b.pivot), "rot": list(b.rot),
                      "model": prefix + b.name if b.cubes else None, "fullbright": b.fullbright} for b in sk.order]}

    # Blockbench project
    P = [[-1, 0, 0], [0, 1, 0], [0, 0, -1]]

    def bb_euler(r):
        m = mat_mul(mat_mul(P, euler_m(r)), P)
        b_ = math.asin(max(-1, min(1, -m[2][0])))
        return [round(math.degrees(v), 3) for v in (math.atan2(m[2][1], m[2][2]), b_, math.atan2(m[1][0], m[0][0]))]

    def bb_point(p):
        return [round(8 - p[0], 4), round(p[1], 4), round(8 - p[2], 4)]

    elements, groups = [], {}
    for b in sk.order:
        piv = sk.abs_pivot(b.name)
        g = {"name": b.name, "origin": bb_point(piv), "rotation": bb_euler(b.rot), "color": 0,
             "uuid": str(uuid.uuid4()), "export": True, "isOpen": True, "visibility": True, "children": []}
        groups[b.name] = g
        if b.parent:
            groups[b.parent]["children"].append(g)
        for ci, (f, t, mat, ctx) in enumerate(b.cubes):
            a = bb_point(tuple(piv[i] + f[i] for i in range(3)))
            c = bb_point(tuple(piv[i] + t[i] for i in range(3)))
            faces = {face: {"uv": list(uv[(b.name, ci, face)]), "texture": 0}
                     for face in ("north", "south", "west", "east", "up", "down")}
            el = {"name": f"{b.name}_{ci}", "type": "cube", "box_uv": False, "rescale": False,
                  "from": [min(a[i], c[i]) for i in range(3)], "to": [max(a[i], c[i]) for i in range(3)],
                  "origin": bb_point(piv), "rotation": [0, 0, 0], "uuid": str(uuid.uuid4()), "faces": faces}
            if b.fullbright:
                el["light_emission"] = 15
            elements.append(el)
            g["children"].append(el["uuid"])
    bb = {"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False}, "name": title,
          "resolution": {"width": A, "height": A}, "elements": elements, "outliner": [groups[sk.order[0].name]],
          "textures": [{"name": tex_name + ".png", "id": "0", "folder": "", "namespace": ns, "particle": False,
                        "render_mode": "default", "visible": True, "mode": "bitmap", "saved": True,
                        "uuid": str(uuid.uuid4()), "width": A, "height": A, "uv_width": A, "uv_height": A,
                        "source": "data:image/png;base64," + base64.b64encode(png).decode()}]}
    n_cubes = sum(len(b.cubes) for b in sk.order)
    print(f"{title}: {len(models)} bones with geometry, {n_cubes} cubes, atlas {A}x{A}")
    return {"models": models, "png": png, "rig": rig, "bbmodel": bb, "tint": tint}
