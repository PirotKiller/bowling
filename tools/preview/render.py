"""Tiny software renderer for previewing the mod's block/item models without
launching Minecraft. Supports vanilla-style JSON elements (with element
rotation), parents inside this namespace, forge:separate_transforms (base) and
forge:obj models.

    python tools/preview/render.py bowling:block/pinsetter out.png
"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "src" / "main" / "resources" / "assets"

_tex_cache = {}


def _split(loc, default_ns="minecraft"):
    ns, path = loc.split(":", 1) if ":" in loc else (default_ns, loc)
    return ns, path


def load_texture(loc):
    if loc in _tex_cache:
        return _tex_cache[loc]
    ns, path = _split(loc)
    f = RES / ns / "textures" / (path + ".png")
    if f.exists():
        a = np.asarray(Image.open(f).convert("RGBA"), float) / 255.0
    else:
        a = np.full((16, 16, 4), 1.0)
        a[..., :3] = 0.55
        a[::2, ::2, :3] = 0.65
    _tex_cache[loc] = a
    return a


def load_json(loc):
    ns, path = _split(loc)
    f = RES / ns / "models" / (path + ".json")
    if not f.exists():
        return None
    return json.loads(f.read_text())


def resolve_model(loc_or_obj):
    m = load_json(loc_or_obj) if isinstance(loc_or_obj, str) else loc_or_obj
    if m is None:
        return {"elements": [], "textures": {}}
    if m.get("loader") == "forge:separate_transforms":
        return resolve_model(m["base"])
    textures = {}
    chain = [m]
    while "parent" in chain[-1]:
        p = chain[-1]["parent"]
        if p.startswith("minecraft:") or ":" not in p:
            vanilla = VANILLA.get(p.replace("minecraft:", ""))
            if vanilla:
                chain.append(vanilla)
            break
        pm = load_json(p)
        if pm is None:
            break
        chain.append(pm)
    for c in reversed(chain):
        textures.update(c.get("textures", {}))
    out = {"textures": textures}
    for c in chain:
        if "elements" in c:
            out["elements"] = c["elements"]
            break
        if c.get("loader") == "forge:obj":
            out["obj"] = c["model"]
            break
    out.setdefault("elements", [])
    return out


VANILLA = {
    "block/cube": {"elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": {
        f: {"texture": "#" + f} for f in ("north", "east", "south", "west", "up", "down")}}]},
    "block/cube_all": {"parent": "block/cube", "textures": {
        f: "#all" for f in ("north", "east", "south", "west", "up", "down")}},
}


def resolve_tex(ref, textures, depth=0):
    while ref.startswith("#") and depth < 10:
        ref = textures.get(ref[1:], "missing")
        depth += 1
    return ref


# ------------------------------------------------------------------ geometry

def rot_matrix(axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    if axis == "x":
        return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
    if axis == "y":
        return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def face_quad(face, f, t):
    x1, y1, z1 = f
    x2, y2, z2 = t
    return {
        "north": [(x2, y2, z1), (x1, y2, z1), (x1, y1, z1), (x2, y1, z1)],
        "south": [(x1, y2, z2), (x2, y2, z2), (x2, y1, z2), (x1, y1, z2)],
        "west": [(x1, y2, z1), (x1, y2, z2), (x1, y1, z2), (x1, y1, z1)],
        "east": [(x2, y2, z2), (x2, y2, z1), (x2, y1, z1), (x2, y1, z2)],
        "up": [(x1, y2, z1), (x2, y2, z1), (x2, y2, z2), (x1, y2, z2)],
        "down": [(x1, y1, z2), (x2, y1, z2), (x2, y1, z1), (x1, y1, z1)],
    }[face]


def model_triangles(loc):
    """Return list of (pts[3,3] in pixels, uv[3,2] in 0..1, texture loc)."""
    m = resolve_model(loc)
    tris = []
    if "obj" in m:
        tris += obj_triangles(m["obj"], m["textures"])
    for el in m["elements"]:
        f, t = el["from"], el["to"]
        R = None
        if "rotation" in el:
            r = el["rotation"]
            R = (rot_matrix(r["axis"], r["angle"]), np.array(r["origin"], float))
        for face, fd in el.get("faces", {}).items():
            q = np.array(face_quad(face, f, t), float)
            if R is not None:
                q = (q - R[1]) @ R[0].T + R[1]
            u1, v1, u2, v2 = fd.get("uv", [0, 0, 16, 16])
            uv = np.array([(u1, v1), (u2, v1), (u2, v2), (u1, v2)], float) / 16.0
            rot = fd.get("rotation", 0) // 90
            uv = np.roll(uv, -rot, axis=0)
            tex = resolve_tex(fd["texture"], m["textures"])
            # quads are listed clockwise as seen from outside; emit CCW triangles
            tris.append((q[[0, 2, 1]], uv[[0, 2, 1]], tex))
            tris.append((q[[0, 3, 2]], uv[[0, 3, 2]], tex))
    return tris


def obj_triangles(loc, textures):
    ns, path = _split(loc)
    f = RES / ns / path
    v, vt = [], []
    tris = []
    mtl_tex = {}
    cur = None
    mtl_path = None
    for line in f.read_text().splitlines():
        parts = line.split()
        if not parts:
            continue
        if parts[0] == "mtllib":
            mtl_path = f.parent / parts[1]
            mat = None
            for ml in mtl_path.read_text().splitlines():
                mp = ml.split()
                if mp and mp[0] == "newmtl":
                    mat = mp[1]
                elif mp and mp[0] == "map_Kd":
                    mtl_tex[mat] = mp[1]
        elif parts[0] == "v":
            v.append([float(x) * 16 for x in parts[1:4]])
        elif parts[0] == "vt":
            vt.append([float(parts[1]), 1 - float(parts[2])])  # flip_v
        elif parts[0] == "usemtl":
            cur = parts[1]
        elif parts[0] == "f":
            idx = [p.split("/") for p in parts[1:]]
            pv = [np.array(v[int(i[0]) - 1]) for i in idx]
            puv = [np.array(vt[int(i[1]) - 1]) for i in idx]
            tex = resolve_tex(mtl_tex.get(cur, "missing"), textures)
            for k in range(1, len(pv) - 1):
                tris.append((np.array([pv[0], pv[k], pv[k + 1]]),
                             np.array([puv[0], puv[k], puv[k + 1]]), tex))
    return tris


# ------------------------------------------------------------------ raster

def render(tris, size=512, yaw=-35, pitch=28, bg=(0, 0, 0, 0), light=(-0.4, 0.85, 0.55),
           center=None, extent=None, cull=True):
    if not tris:
        return Image.new("RGBA", (size, size), bg)
    Ry = rot_matrix("y", yaw)
    Rx = rot_matrix("x", pitch)
    M = Rx @ Ry
    allp = np.concatenate([t[0] for t in tris])
    c = np.array(center, float) if center is not None else (allp.min(0) + allp.max(0)) / 2
    view = [((t[0] - c) @ M.T, t[1], t[2], t[0]) for t in tris]
    vp = np.concatenate([p for p, *_ in view])
    ext = extent or (np.abs(vp[:, :2]).max() * 2.15)
    scale = size / ext
    L = np.array(light, float)
    L /= np.linalg.norm(L)
    color = np.zeros((size, size, 3))
    color[:] = np.array(bg[:3]) / 255.0
    alpha = np.zeros((size, size))
    zbuf = np.full((size, size), -np.inf)
    translucent = []
    for pts, uv, tex, world in view:
        n_world = np.cross(world[1] - world[0], world[2] - world[0])
        nl = np.linalg.norm(n_world)
        if nl < 1e-9:
            continue
        n_world /= nl
        n_view = np.cross(pts[1] - pts[0], pts[2] - pts[0])
        if cull and n_view[2] <= 0:
            continue
        shade = 0.45 + 0.55 * max(0.0, float(n_world @ L)) + 0.08 * n_world[1]
        img = load_texture(tex)
        sx = pts[:, 0] * scale + size / 2
        sy = -pts[:, 1] * scale + size / 2
        x0, x1 = int(max(0, np.floor(sx.min()))), int(min(size - 1, np.ceil(sx.max())))
        y0, y1 = int(max(0, np.floor(sy.min()))), int(min(size - 1, np.ceil(sy.max())))
        if x1 < x0 or y1 < y0:
            continue
        X, Y = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
        d = (sy[1] - sy[2]) * (sx[0] - sx[2]) + (sx[2] - sx[1]) * (sy[0] - sy[2])
        if abs(d) < 1e-12:
            continue
        w0 = ((sy[1] - sy[2]) * (X - sx[2]) + (sx[2] - sx[1]) * (Y - sy[2])) / d
        w1 = ((sy[2] - sy[0]) * (X - sx[2]) + (sx[0] - sx[2]) * (Y - sy[2])) / d
        w2 = 1 - w0 - w1
        inside = (w0 >= -1e-6) & (w1 >= -1e-6) & (w2 >= -1e-6)
        if not inside.any():
            continue
        z = w0 * pts[0, 2] + w1 * pts[1, 2] + w2 * pts[2, 2]
        u = w0 * uv[0, 0] + w1 * uv[1, 0] + w2 * uv[2, 0]
        v = w0 * uv[0, 1] + w1 * uv[1, 1] + w2 * uv[2, 1]
        th, tw = img.shape[:2]
        ti = np.clip((v * th).astype(int), 0, th - 1)
        tj = np.clip((u * tw).astype(int), 0, tw - 1)
        texel = img[ti, tj]
        ys, xs = np.nonzero(inside)
        gy, gx = ys + y0, xs + x0
        zz = z[ys, xs]
        tt = texel[ys, xs]
        if (tt[:, 3] < 0.99).any() and (tt[:, 3] > 0.01).any() and (tt[:, 3] < 0.9).mean() > 0.3:
            translucent.append((gy, gx, zz, tt, shade))
            continue
        keep = (tt[:, 3] >= 0.1) & (zz > zbuf[gy, gx])
        gy, gx, zz, tt = gy[keep], gx[keep], zz[keep], tt[keep]
        zbuf[gy, gx] = zz
        color[gy, gx] = np.clip(tt[:, :3] * shade, 0, 1)
        alpha[gy, gx] = 1.0
    for gy, gx, zz, tt, shade in sorted(translucent, key=lambda t: t[2].mean()):
        keep = zz > zbuf[gy, gx]
        gy, gx, tt = gy[keep], gx[keep], tt[keep]
        a = tt[:, 3:4]
        color[gy, gx] = color[gy, gx] * (1 - a) + np.clip(tt[:, :3] * shade, 0, 1) * a
        alpha[gy, gx] = np.maximum(alpha[gy, gx], tt[:, 3])
    out = np.concatenate([color, alpha[..., None]], -1)
    return Image.fromarray((out * 255).astype(np.uint8), "RGBA")


def render_model(loc, **kw):
    return render(model_triangles(loc), **kw)


if __name__ == "__main__":
    render_model(sys.argv[1]).save(sys.argv[2])
