"""Bowling pin: lathe-turned OBJ from the USBC pin profile, texture, icon, model.

Real dimensions: 15" tall, 4.766" max diameter at 4.5", neck 1.797" at 10".
The mesh is in block units (1 = 1 m) and is centred vertically on the block
(base at y = PIN_BASE_Y) so held/framed item transforms rotate around the pin's
middle. Entity renderers should translate by -PIN_BASE_Y to stand it on y=0.
"""
import math

import numpy as np

from balls import _obj_text, orient
from util import INCH, Noise3, hexc, rl, write_json, write_png, write_text

PIN_HEIGHT_IN = 15.0
PIN_BASE_Y = 0.5 - PIN_HEIGHT_IN * INCH / 2
TEX = 128

# (height in inches, diameter in inches) - USBC spec stations, smoothed
PROFILE = [
    (0.0, 2.031), (0.375, 2.43), (0.75, 2.828), (1.5, 3.42), (2.25, 3.906),
    (3.375, 4.510), (4.5, 4.766), (5.25, 4.70), (5.875, 4.563), (6.5, 4.22),
    (7.25, 3.703), (7.94, 3.06), (8.625, 2.472), (9.375, 1.965), (10.0, 1.797),
    (10.875, 1.870), (11.75, 2.094), (12.625, 2.406), (13.5, 2.547),
]


def _catmull(points, samples=6):
    pts = np.array(points, float)
    out = []
    for i in range(len(pts) - 1):
        p0 = pts[max(i - 1, 0)]
        p1, p2 = pts[i], pts[i + 1]
        p3 = pts[min(i + 2, len(pts) - 1)]
        for s in range(samples):
            t = s / samples
            t2, t3 = t * t, t * t * t
            out.append(0.5 * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2
                              + (-p0 + 3 * p1 - 3 * p2 + p3) * t3))
    out.append(pts[-1])
    return out


def profile_rings():
    """List of (height_in, radius_in) from base to the top of the crown."""
    rings = [(h, d / 2) for h, d in _catmull(PROFILE, 4)]
    # rounded crown: superellipse from the head (13.5") to the tip (15")
    r_head = PROFILE[-1][1] / 2
    for k in range(1, 9):
        a = k / 8 * (math.pi / 2)
        h = 13.5 + 1.5 * math.sin(a) ** 0.85
        r = r_head * math.cos(a) ** 0.8
        rings.append((h, max(r, 0.0)))
    return rings


def radius_at(h):
    rings = profile_rings()
    hs = [r[0] for r in rings]
    rs = [r[1] for r in rings]
    return float(np.interp(h, hs, rs))


def pin_obj(seg=24):
    rings = profile_rings()
    cx, cz = 0.5, 0.5
    verts, uvs, norms, faces = [], [], [], []
    for j, (h, r) in enumerate(rings):
        # normal from the profile slope
        h0, r0 = rings[max(j - 1, 0)]
        h1, r1 = rings[min(j + 1, len(rings) - 1)]
        slope = np.array([-(h1 - h0), r1 - r0])  # (radial, vertical) outward normal
        slope = slope / (np.linalg.norm(slope) + 1e-9)
        if j == len(rings) - 1:
            slope = np.array([0.0, 1.0])
        for i in range(seg + 1):
            u = i / seg
            phi = 2 * math.pi * u
            dx, dz = math.cos(phi), -math.sin(phi)
            verts.append(np.array([cx + dx * r * INCH, PIN_BASE_Y + h * INCH, cz + dz * r * INCH]))
            uvs.append((u, h / PIN_HEIGHT_IN))
            norms.append(np.array([dx * slope[0], slope[1], dz * slope[0]]))
    row = seg + 1
    axis_c = lambda k: np.array([cx, verts[k][1], cz])
    for j in range(len(rings) - 1):
        for i in range(seg):
            a, b = j * row + i, j * row + i + 1
            c, d = (j + 1) * row + i + 1, (j + 1) * row + i
            mid = (verts[a] + verts[c]) / 2
            faces.append(orient([a, b, c, d], verts, np.array([cx, mid[1], cz])))
    # flat base disc
    base_c = len(verts)
    verts.append(np.array([cx, PIN_BASE_Y, cz]))
    uvs.append((0.5, 0.002))
    norms.append(np.array([0.0, -1.0, 0.0]))
    for i in range(seg):
        tri = [base_c, i, i + 1]
        p0, p1, p2 = verts[tri[0]], verts[tri[1]], verts[tri[2]]
        if np.cross(p1 - p0, p2 - p0)[1] > 0:  # must face down
            tri = tri[::-1]
        faces.append(tri)
    # base vertices need a downward normal on the disc; the shared ring normals are
    # fine for lighting at this size, so the disc reuses ring 0.
    return _obj_text(verts, uvs, norms, faces, "bowling_pin", "pin")


# ---------------------------------------------------------------------- texture

def pin_texture(seed=77):
    H = W = TEX
    ys, xs = np.mgrid[0:H, 0:W]
    h = PIN_HEIGHT_IN * (1 - (ys + 0.5) / H)       # row 0 = top of the pin
    u = (xs + 0.5) / W
    phi = 2 * np.pi * u
    n3 = Noise3(seed)
    p = np.stack([np.cos(phi) * 1.2, h / 4.0, np.sin(phi) * 1.2], -1)
    base = hexc("#f4f3ee")
    col = np.broadcast_to(base, (H, W, 3)).copy()
    col *= (0.97 + 0.04 * n3.fbm(p * 4, 3))[..., None]           # plastic coating
    col *= (1 - 0.05 * np.clip((1.0 - h) / 1.0, 0, 1))[..., None]  # worn base edge

    red = hexc("#c8102e")
    stripes = ((h > 9.45) & (h < 9.85)) | ((h > 10.15) & (h < 10.55))
    col[stripes] = red * (0.95 + 0.06 * n3.fbm(p[stripes] * 6, 2))[..., None]

    # generic crown emblem front and back (u=0.75 faces +Z, u=0.25 faces -Z)
    for uc in (0.25, 0.75):
        du = (u - uc) * np.pi * 2 * radius_at(12.0)   # inches around the surface
        dh = h - 12.05
        body = (np.abs(du) < 0.55) & (dh > -0.42) & (dh < 0.05)
        pts = (dh >= 0.05) & (dh < 0.48) & (
            (np.abs(du) < 0.09 + (0.48 - dh) * 0.25)
            | (np.abs(np.abs(du) - 0.44) < 0.05 + (0.48 - dh) * 0.22))
        band = (np.abs(du) < 0.62) & (dh > -0.62) & (dh < -0.5)
        text = (np.abs(du) < 0.5) & (dh > -0.92) & (dh < -0.78) & (np.sin(du * 26) > -0.1)
        col[body | pts | band] = red
        col[text] = hexc("#2a2a2a")

    # scuffs / ball marks around the belly where pins get hit
    rng = np.random.default_rng(seed)
    for _ in range(46):
        cu, ch = rng.random(), rng.uniform(1.0, 8.5)
        length, ang = rng.uniform(0.2, 0.9), rng.uniform(-0.6, 0.6)
        du = ((u - cu + 0.5) % 1 - 0.5) * 15.0
        dh = h - ch
        along = du * math.cos(ang) + dh * math.sin(ang)
        across = -du * math.sin(ang) + dh * math.cos(ang)
        m = (np.abs(along) < length) & (np.abs(across) < rng.uniform(0.03, 0.07))
        dark = rng.random() < 0.3
        tint = hexc("#3b3b3b") if dark else hexc("#b9b7b0")
        a = 0.45 if dark else 0.6
        col[m] = col[m] * (1 - a) + tint * a
    return np.clip(col, 0, 1)


def pin_icon(tex):
    """16x16 pixel-art pin rendered from the profile (slightly widened to read well)."""
    S, ss = 16, 8
    n = S * ss
    ys, xs = np.mgrid[0:n, 0:n]
    h = PIN_HEIGHT_IN * (1 - (ys + 0.5) / n * 16 / 15.4) + 0.2
    rings = profile_rings()
    r = np.interp(h, [a for a, _ in rings], [b for _, b in rings], left=0, right=0)
    half = r * (n / 15.4) * 1.3
    cx = (n - 1) / 2
    x = (xs - cx) / np.maximum(half, 1e-6)
    inside = (np.abs(xs - cx) <= half) & (h >= 0) & (h <= PIN_HEIGHT_IN)
    nx = np.clip(x, -1, 1)
    u = (0.75 + np.arcsin(nx) / (2 * np.pi)) % 1.0
    ty = np.clip(((1 - h / PIN_HEIGHT_IN) * TEX).astype(int), 0, TEX - 1)
    tx = np.clip((u * TEX).astype(int), 0, TEX - 1)
    col = tex[ty, tx]
    light = 0.78 + 0.32 * np.clip(-nx * 0.6 + np.sqrt(np.clip(1 - nx ** 2, 0, 1)) * 0.8, 0, 1)
    col = np.clip(col * light[..., None], 0, 1)
    rgb = (col * inside[..., None]).reshape(S, ss, S, ss, 3).sum((1, 3))
    a = inside.reshape(S, ss, S, ss).sum((1, 3))
    out = np.zeros((S, S, 4))
    m = a > 0
    out[..., :3][m] = rgb[m] / a[m][:, None]
    out[..., 3] = (a / ss ** 2) >= 0.4
    al = out[..., 3] > 0
    edge = al & ~(np.roll(al, 1, 0) & np.roll(al, -1, 0) & np.roll(al, 1, 1) & np.roll(al, -1, 1))
    out[..., :3][edge] *= 0.72
    return out


PIN_DISPLAY = {
    "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 2, 1], "scale": [1.1, 1.1, 1.1]},
    "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 2, 1], "scale": [1.1, 1.1, 1.1]},
    "firstperson_righthand": {"rotation": [0, -90, 20], "translation": [1, 3, 1], "scale": [1.3, 1.3, 1.3]},
    "firstperson_lefthand": {"rotation": [0, -90, 20], "translation": [1, 3, 1], "scale": [1.3, 1.3, 1.3]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [2.2, 2.2, 2.2]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 11, 0], "scale": [2.2, 2.2, 2.2]},
    "gui": {"rotation": [20, 30, 0], "translation": [0, 0, 0], "scale": [2.4, 2.4, 2.4]},
}


def generate():
    write_text("models/item/bowling_pin.obj", pin_obj())
    write_text("models/item/bowling_pin.mtl", "newmtl pin\nmap_Kd #pin\n")
    tex = pin_texture()
    write_png("textures/item/model/bowling_pin.png", tex)
    write_png("textures/item/bowling_pin.png", pin_icon(tex))
    t = rl("item/model/bowling_pin")
    write_json("models/item/bowling_pin.json", {
        "loader": "forge:separate_transforms",
        "gui_light": "front",
        "base": {
            "loader": "forge:obj",
            "model": rl("models/item/bowling_pin.obj"),
            "flip_v": True,
            "automatic_culling": False,
            "shade_quads": True,
            "textures": {"pin": t, "particle": t},
            "display": PIN_DISPLAY,
        },
        "perspectives": {
            "gui": {"parent": "minecraft:item/generated", "textures": {"layer0": rl("item/bowling_pin")}},
        },
    })


if __name__ == "__main__":
    generate()
