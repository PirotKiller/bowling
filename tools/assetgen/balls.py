"""Bowling balls: coverstock skins, smooth OBJ sphere, inventory icons, item models.

Ball skins are equirectangular maps (256x128) wrapped on a UV sphere. Noise is
sampled in 3D on the sphere surface so there is no seam or pole pinching.
Colourways are based on the real balls (cover colours only - no logos).
"""
import math

import numpy as np
from PIL import Image

from util import (INCH, Noise3, gradient_map, hexc, rl, write_json, write_png,
                  write_text)

TEX_W, TEX_H = 256, 128
RADIUS = 8.5 * INCH / 2      # 8.5" ball -> 0.108 blocks
CENTER = (0.5, 0.5, 0.5)

# kind: poly  = polyester/plastic house & spare balls (glossy marble, light veins)
#       pearl = reactive pearl (swirl + metallic flake)
#       solid = reactive solid (swirl, matte, no flake)
#       mono  = single colour solid
SKINS = [
    # --- house balls (colour-coded by weight in most centres) ---
    dict(id="house_red", kind="poly", stops=["#4f080c", "#9c1218", "#d7262b", "#ff7d6c"], logo="#ffffff"),
    dict(id="house_orange", kind="poly", stops=["#5c2304", "#bb4f0f", "#f07f1e", "#ffc681"], logo="#ffffff"),
    dict(id="house_yellow", kind="poly", stops=["#6e5200", "#c49405", "#f2c91f", "#fff2a6"], logo="#3a2a00"),
    dict(id="house_green", kind="poly", stops=["#0a3614", "#177a2d", "#33b04a", "#a3eba9"], logo="#ffffff"),
    dict(id="house_blue", kind="poly", stops=["#081a52", "#1443a8", "#2f78e0", "#a3cbff"], logo="#ffffff"),
    dict(id="house_purple", kind="poly", stops=["#270845", "#561894", "#8a3fd0", "#d6b0ff"], logo="#ffffff"),
    dict(id="house_pink", kind="poly", stops=["#560b35", "#a9226a", "#e6559c", "#ffc6e2"], logo="#ffffff"),
    dict(id="house_black", kind="poly", stops=["#050507", "#141419", "#2a2a33", "#71717f"], logo="#d8d8d8"),

    # --- Motiv Jackal line ---
    # Original Jackal (2014): Red Pearl / Black Pearl, Turmoil HFP pearl cover
    dict(id="motiv_jackal", kind="pearl", logo="#d9d9d9", pin="#ffffff",
         stops=[(0.0, "#070708"), (0.40, "#151113"), (0.47, "#3d070b"),
                (0.55, "#a8101a"), (0.80, "#dc1f27"), (1.0, "#ff5a48")]),
    # Jackal Ghost: Black / Purple solid
    dict(id="motiv_jackal_ghost", kind="solid", logo="#c9b8ff", pin="#ffffff",
         stops=[(0.0, "#060509"), (0.42, "#16101f"), (0.52, "#36165e"),
                (0.78, "#6a2fb5"), (1.0, "#9a62e6")]),
    # Jackal Onyx: Solid Black / Gray / Red
    dict(id="motiv_jackal_onyx", kind="solid", logo="#e0e0e0", pin="#ff3030",
         stops=[(0.0, "#080809"), (0.38, "#19191c"), (0.47, "#4a4c51"),
                (0.62, "#8c8f95"), (0.70, "#6a0c12"), (0.86, "#c21a22"), (1.0, "#e0302c")]),
    # Apex Jackal: 3-tone teal pearl
    dict(id="motiv_apex_jackal", kind="pearl", logo="#ffffff", pin="#ffcc00",
         stops=[(0.0, "#04302f"), (0.33, "#0a6a6d"), (0.62, "#15a5a1"),
                (0.84, "#40d8c9"), (1.0, "#b5fff4")]),

    # --- Storm Ice Storm (polyester spare ball) ---
    dict(id="storm_ice_black_white_gold", kind="ice", logo="#f2d26b", pin="#ffffff",
         stops=[(0.0, "#070707"), (0.36, "#181818"), (0.44, "#d9d6cd"),
                (0.60, "#ffffff"), (0.70, "#b88f1c"), (0.88, "#e3bf55"), (1.0, "#f7e09a")]),
    dict(id="storm_ice_ocean_blue_white", kind="ice", logo="#ffffff", pin="#ffffff",
         stops=[(0.0, "#052a63"), (0.38, "#0a5cbc"), (0.60, "#3a9bef"),
                (0.74, "#e3f0ff"), (1.0, "#ffffff")]),
    dict(id="storm_ice_teal_silver_graphite", kind="ice", logo="#ffffff", pin="#ffffff",
         stops=[(0.0, "#1c1f22"), (0.32, "#363b41"), (0.43, "#0d837f"),
                (0.64, "#1fbab0"), (0.74, "#aeb3ba"), (1.0, "#eceff3")]),

    # --- Storm Pitch Black: solid jet-black urethane, 1000 grit, neon green logos ---
    dict(id="storm_pitch_black", kind="mono", stops=["#070709", "#0d0d10"], logo="#39ff14", pin="#39ff14"),
]


# --------------------------------------------------------------------- geometry

def sphere_point(u, theta):
    """Shared by texture + mesh so they line up. u in 0..1 around, theta from +Y."""
    phi = 2 * math.pi * np.asarray(u)
    s = np.sin(theta)
    return np.stack([s * np.cos(phi), np.cos(theta), -s * np.sin(phi)], -1)


def dir_to_uv(d):
    d = np.asarray(d, float)
    d = d / np.linalg.norm(d)
    theta = math.acos(np.clip(d[1], -1, 1))
    u = (math.atan2(-d[2], d[0]) / (2 * math.pi)) % 1.0
    return u, theta


def texel_dirs(w=TEX_W, h=TEX_H):
    u = (np.arange(w) + 0.5) / w
    th = (np.arange(h) + 0.5) / h * math.pi
    U, TH = np.meshgrid(u, th)
    return sphere_point(U, TH)


def ang_dist(dirs, d):
    d = np.asarray(d, float) / np.linalg.norm(d)
    return np.degrees(np.arccos(np.clip(dirs @ d, -1, 1)))


def rotate_dir(d, yaw_deg, pitch_deg):
    y, p = math.radians(yaw_deg), math.radians(pitch_deg)
    x, yy, z = d
    # pitch about X then yaw about Y
    yy, z = yy * math.cos(p) - z * math.sin(p), yy * math.sin(p) + z * math.cos(p)
    x, z = x * math.cos(y) + z * math.sin(y), -x * math.sin(y) + z * math.cos(y)
    return np.array([x, yy, z])


# The grip faces +Z (toward the viewer in GUI/first person). Angles in degrees
# of arc on an 8.5" ball: 1" of surface ~ 13.5 degrees.
GRIP_CENTER = np.array([0.0, 0.0, 1.0])
DEG_PER_INCH = 360 / (math.pi * 8.5)
HOLES = [  # (direction, radius in degrees)
    (rotate_dir(GRIP_CENTER, -0.55 * DEG_PER_INCH, -2.1 * DEG_PER_INCH), 0.45 * DEG_PER_INCH),  # middle finger
    (rotate_dir(GRIP_CENTER, 0.55 * DEG_PER_INCH, -2.1 * DEG_PER_INCH), 0.44 * DEG_PER_INCH),   # ring finger
    (rotate_dir(GRIP_CENTER, 0.0, 2.0 * DEG_PER_INCH), 0.53 * DEG_PER_INCH),                     # thumb
]
PIN_DIR = rotate_dir(GRIP_CENTER, 1.4 * DEG_PER_INCH, -4.2 * DEG_PER_INCH)
LOGO_DIR = np.array([0.0, 0.05, -1.0])  # opposite the grip


# --------------------------------------------------------------------- textures

def _rank(x):
    flat = x.ravel()
    r = np.empty_like(flat)
    r[np.argsort(flat)] = np.linspace(0, 1, flat.size)
    return r.reshape(x.shape)


def _stops(skin):
    s = skin["stops"]
    if isinstance(s[0], str):
        return [(i / (len(s) - 1), c) for i, c in enumerate(s)]
    return s


def coverstock(skin, seed):
    dirs = texel_dirs()
    n3 = Noise3(seed)
    kind = skin["kind"]
    p = dirs * 2.3
    if kind == "mono":
        base = gradient_map(n3.fbm(dirs * 14, 3) * 0.6, _stops(skin))
        return base
    # domain-warped fbm gives the marbled 'swirl' look of resin coverstocks
    warp_amt = {"poly": 1.6, "ice": 1.9, "pearl": 2.2, "solid": 2.0}[kind]
    q = p + warp_amt * np.stack([n3.fbm(p + 3.1, 4), n3.fbm(p + 7.7, 4), n3.fbm(p + 12.9, 4)], -1)
    q = q + 0.9 * np.stack([n3.fbm(q * 1.7 + 1.3, 3), n3.fbm(q * 1.7 + 5.2, 3), n3.fbm(q * 1.7 + 9.4, 3)], -1)
    t = _rank(n3.fbm(q, 5))
    col = gradient_map(t, _stops(skin))

    if kind in ("poly", "ice"):
        # thin pale veins like polyester marbling, and depth variation
        v = np.abs(n3.fbm(q * 2.4 + 21.0, 4) - 0.5)
        vein = np.clip(1 - v / 0.035, 0, 1) ** 2
        col = col + (1 - col) * vein[..., None] * (0.55 if kind == "poly" else 0.35)
        depth = n3.fbm(dirs * 5 + 40, 3)
        col = col * (0.85 + 0.3 * depth[..., None])
    if kind in ("pearl", "ice"):
        # mica/metallic flake: bright pin-point sparkles + pearlescent sheen
        sheen = n3.fbm(q * 3.0 + 33.0, 3)
        col = col * (0.85 + 0.35 * sheen[..., None])
        rng = np.random.default_rng(seed + 5)
        spark = rng.random(col.shape[:2])
        flake = (spark > (0.978 if kind == "pearl" else 0.988)).astype(float)
        col = col + (1 - col) * flake[..., None] * 0.35
    if kind == "solid":
        mott = n3.fbm(dirs * 22 + 50, 3)
        col = col * (0.9 + 0.18 * mott[..., None])
    return np.clip(col, 0, 1)


def _engrave_glyph(dirs, center, size_deg, color, col):
    """Generic engraved emblem: ring + 4 point star (not a real brand logo)."""
    c = np.asarray(center, float) / np.linalg.norm(center)
    up = np.array([0.0, 1.0, 0.0])
    right = np.cross(up, c)
    right /= np.linalg.norm(right)
    up2 = np.cross(c, right)
    x = np.degrees(np.arcsin(np.clip(dirs @ right, -1, 1))) / size_deg
    y = np.degrees(np.arcsin(np.clip(dirs @ up2, -1, 1))) / size_deg
    front = (dirs @ c) > 0.5
    r = np.hypot(x, y)
    ring = (np.abs(r - 1.0) < 0.11)
    star = (np.abs(x) ** 0.6 + np.abs(y) ** 0.6) < 0.62 ** 0.6 * 1.25
    # three rows of 'engraved text' under the emblem
    text = (np.abs(y + 1.55) < 0.12) & (np.abs(x) < 1.6) & (np.sin(x * 17) > -0.2)
    text |= (np.abs(y + 1.95) < 0.09) & (np.abs(x) < 1.1) & (np.sin(x * 23 + 1) > 0)
    m = (ring | star | text) & front
    out = col.copy()
    out[m] = hexc(color)
    return out


def ball_texture(skin, seed):
    dirs = texel_dirs()
    col = coverstock(skin, seed)
    col = _engrave_glyph(dirs, LOGO_DIR, 0.75 * DEG_PER_INCH, skin.get("logo", "#ffffff"), col)
    # pin: small coloured dot near the grip (marks the core position)
    pin = ang_dist(dirs, PIN_DIR) < 0.16 * DEG_PER_INCH
    col[pin] = hexc(skin.get("pin", "#ffffff"))
    # drilled grip: dark bore with a soft bevelled lip
    for d, r in HOLES:
        a = ang_dist(dirs, d)
        lip = (a < r + 0.10 * DEG_PER_INCH) & (a >= r)
        col[lip] = col[lip] * 0.55 + 0.45 * np.array([0.92, 0.92, 0.92]) * 0.5
        inside = a < r
        depth = np.clip(a / r, 0, 1)[..., None]
        bore = np.array([0.03, 0.03, 0.035]) + depth * np.array([0.10, 0.10, 0.11])
        col = np.where(inside[..., None], bore, col)
    return col


# ------------------------------------------------------------------------ icons

# hand-tuned 14px pixel-art circle (row: first..last x), avoids 1px nubs
_ROWS = {1: (5, 10), 2: (3, 12), 3: (2, 13), 4: (2, 13), 11: (2, 13), 12: (2, 13), 13: (3, 12), 14: (5, 10)}
ICON_CIRCLE = np.zeros((16, 16))
for _y in range(1, 15):
    _a, _b = _ROWS.get(_y, (1, 14))
    ICON_CIRCLE[_y, _a:_b + 1] = 1.0

def render_ball(tex, size=16, ss=8, view_yaw=-28, view_pitch=-22, outline=True):
    """Shade the texture onto a sphere (orthographic) to make a pixel-art icon."""
    n = size * ss
    c = (n - 1) / 2
    ys, xs = np.mgrid[0:n, 0:n]
    nx = (xs - c) / (c * 0.97)
    ny = -(ys - c) / (c * 0.97)
    r2 = nx ** 2 + ny ** 2
    inside = r2 <= 1
    nz = np.sqrt(np.clip(1 - r2, 0, 1))
    view = np.stack([nx, ny, nz], -1)
    # rotate view-space normals into ball space so the grip sits upper-right
    y, p = math.radians(view_yaw), math.radians(view_pitch)
    vx, vy, vz = view[..., 0], view[..., 1], view[..., 2]
    vy, vz = vy * math.cos(p) - vz * math.sin(p), vy * math.sin(p) + vz * math.cos(p)
    vx, vz = vx * math.cos(y) + vz * math.sin(y), -vx * math.sin(y) + vz * math.cos(y)
    d = np.stack([vx, vy, vz], -1)
    th = np.arccos(np.clip(d[..., 1], -1, 1))
    u = (np.arctan2(-d[..., 2], d[..., 0]) / (2 * math.pi)) % 1.0
    th_i = np.clip((th / math.pi * tex.shape[0]).astype(int), 0, tex.shape[0] - 1)
    u_i = np.clip((u * tex.shape[1]).astype(int), 0, tex.shape[1] - 1)
    col = tex[th_i, u_i]
    L = np.array([-0.55, 0.65, 0.52])
    L /= np.linalg.norm(L)
    lam = np.clip(view @ L, 0, 1)
    spec = np.clip(view @ ((L + np.array([0, 0, 1])) / np.linalg.norm(L + np.array([0, 0, 1]))), 0, 1) ** 40
    shaded = col * (0.38 + 0.72 * lam[..., None]) + spec[..., None] * 0.65
    shaded = np.clip(shaded, 0, 1)
    img = np.zeros((n, n, 4))
    img[..., :3] = shaded
    img[..., 3] = inside
    # downsample
    rgb = (img[..., :3] * img[..., 3:]).reshape(size, ss, size, ss, 3).sum((1, 3))
    a = img[..., 3].reshape(size, ss, size, ss).sum((1, 3))
    out = np.zeros((size, size, 4))
    nzm = a > 0
    out[..., :3][nzm] = rgb[nzm] / a[nzm][:, None]
    if size == 16:
        out[..., 3] = ICON_CIRCLE
    else:
        out[..., 3] = (a / (ss * ss)) >= 0.45
    if outline:
        # darken the silhouette edge for a crisp Minecraft-style read
        al = out[..., 3] > 0
        edge = al & ~(np.roll(al, 1, 0) & np.roll(al, -1, 0) & np.roll(al, 1, 1) & np.roll(al, -1, 1))
        out[..., :3][edge] *= 0.55
    return out


# ------------------------------------------------------------------------- mesh

def sphere_obj(radius=RADIUS, center=CENTER, seg_u=32, seg_v=16, mtl="bowling_ball", mat="ball"):
    verts, uvs, norms, faces = [], [], [], []
    for j in range(seg_v + 1):
        th = math.pi * j / seg_v
        for i in range(seg_u + 1):
            u = i / seg_u
            n = sphere_point(u, th)
            norms.append(n)
            verts.append(np.array(center) + n * radius)
            uvs.append((u, 1 - j / seg_v))   # OBJ convention (v up); model uses flip_v
    row = seg_u + 1
    for j in range(seg_v):
        for i in range(seg_u):
            a, b = j * row + i, j * row + i + 1
            c, d = (j + 1) * row + i + 1, (j + 1) * row + i
            faces.append(orient([a, b, c, d], verts, center))
    return _obj_text(verts, uvs, norms, faces, mtl, mat)


def orient(face, verts, center):
    """Return the face with counter-clockwise winding seen from outside (away from
    `center`), which is what Minecraft treats as the front face."""
    pts = []
    for k in face:
        if not any(np.allclose(verts[k], verts[q]) for q in pts):
            pts.append(k)
    if len(pts) < 3:
        return face
    p0, p1, p2 = (np.asarray(verts[k]) for k in pts[:3])
    nrm = np.cross(p1 - p0, p2 - p0)
    centroid = np.mean([verts[k] for k in pts], axis=0)
    return face if np.dot(nrm, centroid - np.asarray(center)) >= 0 else face[::-1]


def _obj_text(verts, uvs, norms, faces, mtl, mat):
    lines = ["# generated by tools/assetgen", f"mtllib {mtl}.mtl", f"o {mat}"]
    lines += [f"v {v[0]:.6f} {v[1]:.6f} {v[2]:.6f}" for v in verts]
    lines += [f"vt {t[0]:.6f} {t[1]:.6f}" for t in uvs]
    lines += [f"vn {n[0]:.6f} {n[1]:.6f} {n[2]:.6f}" for n in norms]
    lines.append(f"usemtl {mat}")
    for f in faces:
        # drop degenerate pole quads down to triangles
        uniq = []
        for idx in f:
            if not any(np.allclose(verts[idx], verts[k]) for k in uniq):
                uniq.append(idx)
        if len(uniq) < 3:
            continue
        lines.append("f " + " ".join(f"{k + 1}/{k + 1}/{k + 1}" for k in uniq))
    return "\n".join(lines) + "\n"


# ------------------------------------------------------------------------ models

BALL_DISPLAY = {
    "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 1.5, 0.5], "scale": [1.1, 1.1, 1.1]},
    "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 1.5, 0.5], "scale": [1.1, 1.1, 1.1]},
    "firstperson_righthand": {"rotation": [0, 160, 0], "translation": [1, 2.5, 0], "scale": [1.5, 1.5, 1.5]},
    "firstperson_lefthand": {"rotation": [0, 160, 0], "translation": [1, 2.5, 0], "scale": [1.5, 1.5, 1.5]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [2.6, 2.6, 2.6]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 9, 0], "scale": [3.2, 3.2, 3.2]},
    "gui": {"rotation": [25, 200, 0], "translation": [0, 0, 0], "scale": [3.2, 3.2, 3.2]},
}


def ball_item_model(skin_id):
    tex = rl(f"item/ball/{skin_id}")
    return {
        "loader": "forge:separate_transforms",
        "gui_light": "front",
        "base": {
            "loader": "forge:obj",
            "model": rl("models/item/bowling_ball.obj"),
            "flip_v": True,
            "automatic_culling": False,
            "shade_quads": True,
            "textures": {"ball": tex, "particle": tex},
            "display": BALL_DISPLAY,
        },
        "perspectives": {
            "gui": {"parent": "minecraft:item/generated",
                    "textures": {"layer0": rl(f"item/ball_icon/{skin_id}")}},
        },
    }


def generate():
    write_text("models/item/bowling_ball.obj", sphere_obj())
    write_text("models/item/bowling_ball.mtl", "newmtl ball\nmap_Kd #ball\n")
    icons = {}
    for i, skin in enumerate(SKINS):
        tex = ball_texture(skin, seed=1000 + i * 37)
        write_png(f"textures/item/ball/{skin['id']}.png", tex)
        icon = render_ball(tex)
        icons[skin["id"]] = icon
        write_png(f"textures/item/ball_icon/{skin['id']}.png", icon)
        write_json(f"models/item/ball/{skin['id']}.json", ball_item_model(skin["id"]))
    # The ball item picks its skin through the `bowling:skin` item property. Item
    # properties are clamped to 0..1, so the code returns (index + 0.5) / 100.
    write_json("models/item/bowling_ball.json", {
        **ball_item_model(SKINS[0]["id"]),
        "overrides": [
            {"predicate": {rl("skin"): round(i / 100, 2)}, "model": rl(f"item/ball/{s['id']}")}
            for i, s in enumerate(SKINS)
        ],
    })
    return icons


if __name__ == "__main__":
    generate()
