"""Shared helpers for the bowling asset generator.

Everything in src/main/resources/assets/bowling is produced by these scripts,
so tweak colours / shapes here and re-run `python tools/assetgen/main.py`.
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image

MODID = "bowling"
ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / MODID

# 1 block = 1 metre = 16 model pixels
INCH = 0.0254            # metres
PX_PER_INCH = 16 * INCH  # model pixels per inch (0.4064)


# --------------------------------------------------------------------------- IO

def write_png(rel, img):
    """Write an RGBA image (PIL image or float/uint8 HxWx3/4 array) under assets/."""
    path = ASSETS / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    if not isinstance(img, Image.Image):
        a = np.asarray(img)
        if a.dtype != np.uint8:
            a = np.clip(np.rint(a * 255.0), 0, 255).astype(np.uint8)
        if a.shape[-1] == 3:
            a = np.concatenate([a, np.full(a.shape[:2] + (1,), 255, np.uint8)], -1)
        img = Image.fromarray(a, "RGBA")
    img.save(path)
    return path


def write_json(rel, obj):
    path = ASSETS / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")
    return path


def write_text(rel, text):
    path = ASSETS / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")
    return path


def rl(path):
    """Resource location in this mod's namespace."""
    return f"{MODID}:{path}"


# ----------------------------------------------------------------------- colour

def hexc(h):
    h = h.lstrip("#")
    return np.array([int(h[i:i + 2], 16) / 255.0 for i in (0, 2, 4)])


def lerp(a, b, t):
    t = np.asarray(t)[..., None] if np.ndim(t) else t
    return a + (b - a) * t


def gradient_map(t, stops):
    """Map scalar field t (0..1) through [(pos, '#hex'), ...] colour stops."""
    t = np.clip(t, 0.0, 1.0)
    pos = np.array([p for p, _ in stops])
    cols = np.array([hexc(c) for _, c in stops])
    out = np.empty(t.shape + (3,))
    for ch in range(3):
        out[..., ch] = np.interp(t, pos, cols[:, ch])
    return out


def rgba(rgb, alpha=1.0):
    a = np.broadcast_to(np.asarray(alpha, float), rgb.shape[:-1])[..., None]
    return np.concatenate([rgb, a], -1)


def solid(w, h, color, alpha=1.0):
    return rgba(np.broadcast_to(hexc(color), (h, w, 3)).copy(), alpha)


# ------------------------------------------------------------------------ noise

def _smooth(t):
    return t * t * (3 - 2 * t)


def tile_noise(w, h, cells_x, cells_y, seed):
    """Tileable 2D value noise in [0,1] with cells_x x cells_y lattice."""
    r = np.random.default_rng(seed)
    lat = r.random((cells_y, cells_x))
    ys = (np.arange(h) + 0.5) / h * cells_y
    xs = (np.arange(w) + 0.5) / w * cells_x
    y0 = np.floor(ys).astype(int)
    x0 = np.floor(xs).astype(int)
    fy = _smooth(ys - y0)[:, None]
    fx = _smooth(xs - x0)[None, :]
    y1, x1 = (y0 + 1) % cells_y, (x0 + 1) % cells_x
    y0, x0 = y0 % cells_y, x0 % cells_x
    a = lat[y0][:, x0]
    b = lat[y0][:, x1]
    c = lat[y1][:, x0]
    d = lat[y1][:, x1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def tile_fbm(w, h, cells_x, cells_y, seed, octaves=4, gain=0.5):
    total, amp, norm = np.zeros((h, w)), 1.0, 0.0
    for o in range(octaves):
        total += amp * tile_noise(w, h, cells_x * 2 ** o, cells_y * 2 ** o, seed + 101 * o)
        norm += amp
        amp *= gain
    return total / norm


class Noise3:
    """Smooth 3D value noise, used for seamless sphere / cylinder textures."""

    def __init__(self, seed, size=64):
        r = np.random.default_rng(seed)
        self.size = size
        self.lat = r.random((size, size, size))

    def __call__(self, p):
        s = self.size
        p = np.asarray(p, float)
        i = np.floor(p).astype(int)
        f = _smooth(p - i)
        i0 = i % s
        i1 = (i + 1) % s
        L = self.lat
        out = 0.0
        for dx in (0, 1):
            ix = i1[..., 0] if dx else i0[..., 0]
            wx = f[..., 0] if dx else 1 - f[..., 0]
            for dy in (0, 1):
                iy = i1[..., 1] if dy else i0[..., 1]
                wy = f[..., 1] if dy else 1 - f[..., 1]
                for dz in (0, 1):
                    iz = i1[..., 2] if dz else i0[..., 2]
                    wz = f[..., 2] if dz else 1 - f[..., 2]
                    out = out + L[ix, iy, iz] * wx * wy * wz
        return out

    def fbm(self, p, octaves=5, gain=0.5, lac=2.0):
        total, amp, norm, freq = 0.0, 1.0, 0.0, 1.0
        for o in range(octaves):
            total = total + amp * self(p * freq + o * 17.3)
            norm += amp
            amp *= gain
            freq *= lac
        return total / norm


# --------------------------------------------------------------------- drawing

def supersample_mask(w, h, fn, ss=4):
    """Anti-aliased coverage mask; fn(x, y) gets pixel-space float grids."""
    ys = (np.arange(h * ss) + 0.5) / ss
    xs = (np.arange(w * ss) + 0.5) / ss
    X, Y = np.meshgrid(xs, ys)
    m = fn(X, Y).astype(float)
    return m.reshape(h, ss, w, ss).mean(axis=(1, 3))


def paint(img, mask, color, alpha=1.0):
    """Alpha-composite a flat colour into an RGBA float image using a 0..1 mask."""
    col = hexc(color) if isinstance(color, str) else np.asarray(color)
    m = np.clip(mask * alpha, 0, 1)[..., None]
    img[..., :3] = img[..., :3] * (1 - m) + col * m
    img[..., 3:] = np.maximum(img[..., 3:], m)
    return img


def rect_mask(w, h, x0, y0, x1, y1):
    m = np.zeros((h, w))
    m[max(0, y0):max(0, y1), max(0, x0):max(0, x1)] = 1.0
    return m


def bevel(img, x0, y0, x1, y1, light="#ffffff", dark="#555555", width=1, alpha=1.0):
    """Minecraft-GUI style 1px bevel: light top-left edge, dark bottom-right edge."""
    h, w = img.shape[:2]
    for i in range(width):
        paint(img, rect_mask(w, h, x0 + i, y0 + i, x1 - i, y0 + i + 1), light, alpha)
        paint(img, rect_mask(w, h, x0 + i, y0 + i, x0 + i + 1, y1 - i), light, alpha)
        paint(img, rect_mask(w, h, x0 + i, y1 - i - 1, x1 - i, y1 - i), dark, alpha)
        paint(img, rect_mask(w, h, x1 - i - 1, y0 + i, x1 - i, y1 - i), dark, alpha)
    return img


def shade(img, factor):
    out = img.copy()
    out[..., :3] = np.clip(out[..., :3] * factor, 0, 1)
    return out


def binarize_alpha(img, threshold=0.5):
    """Cutout textures: make alpha strictly 0/1 so the 0.1 alpha test is stable."""
    out = img.copy()
    out[..., 3] = (out[..., 3] >= threshold).astype(float)
    return out


# ----------------------------------------------------------------------- models

FACES = ("north", "east", "south", "west", "up", "down")


def _fit(a, b):
    """Map a model-space span [a, b] to a UV span inside 0..16."""
    lo, hi = min(a, b), max(a, b)
    span = hi - lo
    if span >= 16:
        return 0.0, 16.0
    off = lo % 16
    if off + span > 16:
        off = 16 - span
    return round(off, 4), round(off + span, 4)


def auto_uv(face, f, t):
    """Vanilla default UVs for a face, wrapped/clamped into 0..16 so elements that
    extend outside the block never sample neighbouring atlas sprites."""
    x1, y1, z1 = f
    x2, y2, z2 = t
    if face == "up":
        u, v = _fit(x1, x2), _fit(z1, z2)
    elif face == "down":
        u, v = _fit(x1, x2), _fit(16 - z2, 16 - z1)
    elif face == "north":
        u, v = _fit(16 - x2, 16 - x1), _fit(16 - y2, 16 - y1)
    elif face == "south":
        u, v = _fit(x1, x2), _fit(16 - y2, 16 - y1)
    elif face == "west":
        u, v = _fit(z1, z2), _fit(16 - y2, 16 - y1)
    else:  # east
        u, v = _fit(16 - z2, 16 - z1), _fit(16 - y2, 16 - y1)
    return [u[0], v[0], u[1], v[1]]


def box(f, t, tex, faces=None, uv=None, rot=None, name=None, skip=(), light=None, shade=True):
    """Build a model element.

    tex   -- '#texture' used for every face, or dict face->'#texture'
    uv    -- optional dict face->[u1,v1,u2,v2] overriding auto UVs
    rot   -- optional (axis, angle, origin) element rotation
    skip  -- faces to omit
    light -- 0..15 emissive light for the element (Forge `forge_data`)
    """
    el = {"from": [round(c, 4) for c in f], "to": [round(c, 4) for c in t]}
    if name:
        el["name"] = name
    if rot:
        axis, angle, origin = rot
        el["rotation"] = {"angle": angle, "axis": axis, "origin": list(origin)}
    if not shade:
        el["shade"] = False
    fdict = {}
    for face in faces or FACES:
        if face in skip:
            continue
        tx = tex.get(face) if isinstance(tex, dict) else tex
        if tx is None:
            continue
        fd = {"uv": (uv or {}).get(face) or auto_uv(face, f, t), "texture": tx}
        fdict[face] = fd
    el["faces"] = fdict
    if light is not None:
        el["forge_data"] = {"block_light": light, "sky_light": light, "ambient_occlusion": False}
    return el


def cylinder(cx, cz, y1, y2, d, tex, steps=(0, 45), **kw):
    """Approximate a vertical cylinder with rotated square boxes about the Y axis.
    steps=(0,45) gives an octagon-ish silhouette; (0,22.5,45,-22.5) is rounder."""
    h = d / 2
    out = []
    for a in steps:
        rot = ("y", a, (cx, y1, cz)) if a else None
        out.append(box((cx - h, y1, cz - h), (cx + h, y2, cz + h), tex, rot=rot, **kw))
    return out


def facing_blockstate(model, uvlock=False, extra=None):
    """4-way horizontal blockstate; models are authored facing north."""
    variants = {}
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        v = {"model": model}
        if y:
            v["y"] = y
        if uvlock:
            v["uvlock"] = True
        variants[f"facing={facing}"] = v
    return {"variants": variants}


def axis_blockstate(model):
    return {"variants": {
        "axis=z": {"model": model},
        "axis=x": {"model": model, "y": 90},
    }}
