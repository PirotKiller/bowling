"""Lane surfaces, gutters, lane markings (decals), oil textures and oil patterns.

Scale: real-life 1:1. A lane is 41.5" (39 boards) wide which maps onto exactly
one block, a gutter is 9.25" (~4 px). A pair of lanes therefore uses the layout
  [gutter_edge] [lane] [gutter] [lane] [gutter] [lane] ... [gutter_edge]
so a 36-lane centre is 73 blocks wide. Lanes run along Z; models face north
(bowler looks north, pins are at the north end).

Lane markings are thin "decal" blocks placed on top of ANY floor block (spruce
planks, other mods' wood...), the way carpet sits on a block. Every surface
texture is 64x64 so one board is ~1.64 px.
"""
import numpy as np

from util import (axis_blockstate, binarize_alpha, box, facing_blockstate,
                  gradient_map, hexc, paint, rl, solid, supersample_mask,
                  tile_fbm, tile_noise, write_json, write_png)

S = 64
BOARDS = 39
BOARD_PX = S / BOARDS                    # texture px per board
IN_X = S / 41.5                          # texture px per inch across the lane
IN_Z = S / 39.37                         # texture px per inch along the lane (1 m)


def board_x(b):
    """Texture x of the centre of board b (board 1 = right edge for right-handers)."""
    return S - (b - 0.5) * BOARD_PX


# ------------------------------------------------------------ surface blocks

def boards_texture(stops, seed, grain=0.10, tone=0.07, seam=0.05, knots=0):
    ys, xs = np.mgrid[0:S, 0:S]
    b = np.floor((xs + 0.5) / BOARD_PX).astype(int)
    rng = np.random.default_rng(seed)
    board_tone = rng.random(BOARDS + 1)
    t = 0.5 + (board_tone[b] - 0.5) * 2 * tone / 0.1 * 0.25
    g = tile_fbm(S, S, 64, 2, seed + 1, octaves=3)            # long grain streaks
    g2 = tile_fbm(S, S, 32, 4, seed + 2, octaves=2)
    t = t + (g - 0.5) * grain * 3 + (g2 - 0.5) * grain
    col = gradient_map(t, stops)
    edge = np.floor((xs - 0.5) / BOARD_PX) != np.floor((xs + 0.5) / BOARD_PX)
    col[edge] *= 1 - seam
    for _ in range(knots):
        cx, cy = rng.integers(0, S), rng.integers(0, S)
        d = ((xs - cx) % S) ** 2 / 2 + ((ys - cy) % S) ** 2 / 18
        col *= (1 - 0.18 * np.exp(-d))[..., None]
    return np.concatenate([np.clip(col, 0, 1), np.ones((S, S, 1))], -1)


LANE_SURFACES = {
    # real lanes: hard maple on the approach / heads / pin deck, pine mid-lane
    "maple_lane": dict(stops=[(0, "#c9a36f"), (0.5, "#e2c495"), (1, "#f1dcb2")], grain=0.08, knots=0),
    "pine_lane": dict(stops=[(0, "#bf8343"), (0.5, "#d9a463"), (1, "#ecc58c")], grain=0.12, knots=3),
    "synthetic_lane": dict(stops=[(0, "#d7b480"), (0.5, "#e8cb9c"), (1, "#f4dfba")], grain=0.05, tone=0.04, knots=0),
    "pin_deck": dict(stops=[(0, "#d9d3c4"), (0.5, "#e8e3d7"), (1, "#f6f3ea")], grain=0.03, tone=0.03, knots=0),
    "approach": dict(stops=[(0, "#c19761"), (0.5, "#d9b885"), (1, "#ead2a6")], grain=0.09, knots=1),
}


def surface_textures():
    for i, (name, kw) in enumerate(LANE_SURFACES.items()):
        top = boards_texture(seed=300 + i * 11, **kw)
        if name == "pin_deck":
            # pin marks / scuffs from pins being knocked around
            rng = np.random.default_rng(9)
            ys, xs = np.mgrid[0:S, 0:S]
            for _ in range(40):
                cx, cy, r = rng.uniform(0, S), rng.uniform(0, S), rng.uniform(0.6, 1.6)
                m = ((xs - cx) ** 2 + (ys - cy) ** 2) < r * r
                top[m, :3] *= 0.9
        write_png(f"textures/block/lane/{name}.png", top)
        side = top.copy()
        side[..., :3] *= 0.86
        write_png(f"textures/block/lane/{name}_side.png", side)
        write_json(f"models/block/{name}.json", {
            "parent": "minecraft:block/cube",
            "textures": {"particle": rl(f"block/lane/{name}"),
                         "up": rl(f"block/lane/{name}"), "down": rl(f"block/lane/{name}_side"),
                         "north": rl(f"block/lane/{name}_side"), "south": rl(f"block/lane/{name}_side"),
                         "east": rl(f"block/lane/{name}_side"), "west": rl(f"block/lane/{name}_side")},
        })
        write_json(f"blockstates/{name}.json", axis_blockstate(rl(f"block/{name}")))
        write_json(f"models/item/{name}.json", {"parent": rl(f"block/{name}")})


# ------------------------------------------------------------------- gutters

def gutter_textures():
    ys, xs = np.mgrid[0:S, 0:S]
    brushed = tile_fbm(S, S, 64, 1, 41, octaves=3)
    g = gradient_map(0.35 + (brushed - 0.5) * 0.5, [(0, "#1d1f23"), (0.5, "#2f3238"), (1, "#4a4e56")])
    # soft specular band down the middle of the channel
    g = g + 0.06 * np.exp(-((xs - S / 2) / 14.0) ** 2)[..., None]
    write_png("textures/block/lane/gutter.png", np.concatenate([np.clip(g, 0, 1), np.ones((S, S, 1))], -1))

    grain = tile_fbm(S, S, 3, 48, 42, octaves=3)
    cap = gradient_map(0.4 + (grain - 0.5) * 0.6, [(0, "#24201c"), (0.5, "#3b342d"), (1, "#57493b")])
    cap[:, :1] *= 1.25
    cap[:, -1:] *= 0.8
    write_png("textures/block/lane/capping.png", np.concatenate([np.clip(cap, 0, 1), np.ones((S, S, 1))], -1))

    # kickbacks (side boards of the pin deck): dark laminate with vertical grain
    kb = gradient_map(0.4 + (tile_fbm(S, S, 48, 3, 43, octaves=3) - 0.5) * 0.7,
                      [(0, "#1c1714"), (0.5, "#2e2620"), (1, "#4a3a2c")])
    kb[:3] *= 0.7
    write_png("textures/block/lane/kickback.png", np.concatenate([np.clip(kb, 0, 1), np.ones((S, S, 1))], -1))


def _channel(x0, flip=False):
    """4 px wide concave gutter channel running along Z, made of stepped strips."""
    steps = [(0.0, 0.5, 15.3), (0.5, 1.2, 14.4), (1.2, 2.8, 14.0), (2.8, 3.5, 14.4), (3.5, 4.0, 15.3)]
    out = []
    for a, b, top in steps:
        out.append(box((x0 + a, 12, 0), (x0 + b, top, 16),
                       {"up": "#gutter", "north": "#gutter", "south": "#gutter",
                        "east": "#gutter", "west": "#gutter"}))
    return out


def gutter_models():
    base = box((0, 0, 0), (16, 12, 16), {"north": "#capping", "south": "#capping", "east": "#capping",
                                          "west": "#capping", "down": "#capping"})
    cap_faces = {"up": "#capping", "north": "#capping", "south": "#capping", "east": "#capping", "west": "#capping"}
    textures = {"gutter": rl("block/lane/gutter"), "capping": rl("block/lane/capping"),
                "particle": rl("block/lane/gutter")}
    # gutter between two lanes: channel | capping | channel
    write_json("models/block/gutter.json", {
        "textures": textures,
        "elements": [base] + _channel(0) + [box((4, 12, 0), (12, 16, 16), cap_faces)] + _channel(12),
    })
    # outside edge of a lane: channel then a full capping (lane is to the west / left)
    write_json("models/block/gutter_edge.json", {
        "textures": textures,
        "elements": [base] + _channel(0) + [box((4, 12, 0), (16, 16, 16), cap_faces)],
    })
    write_json("blockstates/gutter.json", axis_blockstate(rl("block/gutter")))
    write_json("blockstates/gutter_edge.json", facing_blockstate(rl("block/gutter_edge")))
    write_json("models/item/gutter.json", {"parent": rl("block/gutter")})
    write_json("models/item/gutter_edge.json", {"parent": rl("block/gutter_edge")})


# -------------------------------------------------------------------- decals

MARK = "#22170f"


def _dots(img, xs_list, y, r, color=MARK):
    def f(X, Y):
        m = np.zeros_like(X, bool)
        for x in xs_list:
            m |= (X - x) ** 2 + (Y - y) ** 2 <= r * r
        return m
    return paint(img, supersample_mask(S, S, f), color)


def _blank():
    return np.zeros((S, S, 4))


def decal_foul_line():
    """The real foul line (60 ft from the head pin) falls ~0.19 blocks into this block."""
    img = _blank()
    y0 = 0.188 * S
    paint(img, supersample_mask(S, S, lambda X, Y: (Y >= y0 - 0.9) & (Y < y0 + 0.9)), "#0d0d0d")
    # locator dots on the approach just behind the foul line
    boards = [3, 5, 8, 11, 14, 20, 26, 29, 32, 35, 37]
    _dots(img, [board_x(b) for b in boards], y0 + 2 + 3 * IN_Z, 1.1)
    return img


def decal_approach_dots():
    img = _blank()
    boards = [3, 5, 8, 11, 14, 20, 26, 29, 32, 35, 37]
    _dots(img, [board_x(b) for b in boards], S / 2, 1.6)
    return img


def decal_lane_dots():
    img = _blank()
    boards = [3, 5, 8, 11, 14, 26, 29, 32, 35, 37]
    _dots(img, [board_x(b) for b in boards], S / 2, 1.15)
    return img


def decal_arrows():
    """Targeting arrows ~15 ft: boards 5..35, centre arrow furthest down-lane."""
    img = _blank()
    length = 6.5 * IN_Z
    half_w = BOARD_PX * 0.95

    def f(X, Y):
        m = np.zeros_like(X, bool)
        for k, b in enumerate([5, 10, 15, 20, 25, 30, 35]):
            step = abs(k - 3)                     # 0 for the centre arrow
            tip = 6 + step * 5.5 * IN_Z * 0.95    # each outer pair ~5.5" closer to the bowler
            cx = board_x(b)
            t = (Y - tip) / length
            m |= (t >= 0) & (t <= 1) & (np.abs(X - cx) <= half_w * t)
        return m
    paint(img, supersample_mask(S, S, f), MARK)
    return img


def decal_range_finders():
    """Two long guide lines on board 10 from each side (34-40 ft), tile along Z."""
    img = _blank()
    paint(img, supersample_mask(S, S, lambda X, Y: (np.abs(X - board_x(10)) < 0.9) | (np.abs(X - board_x(30)) < 0.9)), MARK)
    return img


PIN_SPOTS = []  # (x, z) in model pixels within the pin-deck block, pins 1..10
_rows = [[0], [-6, 6], [-12, 0, 12], [-18, -6, 6, 18]]
_HEAD_Z = 14.4
for _r, _row in enumerate(_rows):
    for _dx in _row:
        PIN_SPOTS.append((8 + _dx * 16 / 41.5, _HEAD_Z - _r * 10.392 * 16 / 39.37))


def decal_pin_spots():
    img = _blank()
    pts = [(x * S / 16, z * S / 16) for x, z in PIN_SPOTS]

    def ring(X, Y):
        m = np.zeros_like(X, bool)
        for x, y in pts:
            m |= np.hypot(X - x, Y - y) <= 1.8
        return m
    paint(img, supersample_mask(S, S, ring), "#2b2b2b")
    return img


def decal_boards():
    """Faint board seams so plain planks read as a 39-board lane (translucent)."""
    img = _blank()
    xs = np.arange(S)
    edge = np.floor((xs - 0.5) / BOARD_PX) != np.floor((xs + 0.5) / BOARD_PX)
    img[:, edge, :3] = hexc("#2a1a0c")
    img[:, edge, 3] = 0.28
    return img


DECALS = {
    "foul_line": (decal_foul_line, "cutout"),
    "approach_dots": (decal_approach_dots, "cutout"),
    "lane_dots": (decal_lane_dots, "cutout"),
    "lane_arrows": (decal_arrows, "cutout"),
    "range_finders": (decal_range_finders, "cutout"),
    "pin_spots": (decal_pin_spots, "cutout"),
    "lane_boards": (decal_boards, "translucent"),
}


def decal_icon(tex):
    """16x16 item icon: the marking over a little piece of maple lane."""
    base = boards_texture([(0, "#c9a36f"), (0.5, "#e2c495"), (1, "#f1dcb2")], 300, grain=0.06)
    comp = base.copy()
    a = tex[..., 3:4]
    comp[..., :3] = base[..., :3] * (1 - a) + tex[..., :3] * a
    small = comp.reshape(16, 4, 16, 4, 4).mean((1, 3))
    # darken marks that got averaged away so they stay visible at 16 px
    mark = tex[..., 3].reshape(16, 4, 16, 4).max((1, 3)) > 0.5
    small[mark, :3] = small[mark, :3] * 0.45
    small[..., 3] = 1
    small[0, :, :3] *= 0.8
    small[-1, :, :3] *= 0.7
    small[:, 0, :3] *= 0.8
    small[:, -1, :3] *= 0.7
    return small


def decal_models():
    for name, (fn, rtype) in DECALS.items():
        tex = fn()
        if rtype == "cutout":
            tex = binarize_alpha(tex)
        write_png(f"textures/block/lane/decal/{name}.png", tex)
        write_png(f"textures/item/decal/{name}.png", decal_icon(tex))
        t = rl(f"block/lane/decal/{name}")
        write_json(f"models/block/decal/{name}.json", {
            "parent": rl("block/decal/template_decal"),
            "render_type": f"minecraft:{rtype}",
            "textures": {"decal": t, "particle": t},
        })
        write_json(f"blockstates/{name}.json", facing_blockstate(rl(f"block/decal/{name}")))
        write_json(f"models/item/{name}.json", {"parent": "minecraft:item/generated",
                                                "textures": {"layer0": rl(f"item/decal/{name}")}})
    write_json("models/block/decal/template_decal.json", {
        "ambientocclusion": False,
        "textures": {"particle": "#decal"},
        "elements": [box((0, 0, 0), (16, 0.1, 16), {"up": "#decal", "down": "#decal"})],
    })


# ----------------------------------------------------------------------- oil

def oil_textures():
    ys, xs = np.mgrid[0:S, 0:S]
    streak = tile_fbm(S, S, 48, 2, 51, octaves=3)
    a = 0.26 + (streak - 0.5) * 0.22
    col = gradient_map(streak, [(0, "#e8d18a"), (1, "#fff6d2")])
    glint = tile_noise(S, S, 64, 8, 52) > 0.93
    col[glint] = 1.0
    a = np.where(glint, 0.55, a)
    write_png("textures/block/lane/oil_sheen.png", np.concatenate([col, a[..., None]], -1))
    # ball track (oil pushed around / carried down by the ball)
    t = tile_fbm(S, S, 16, 2, 53, octaves=3)
    track = np.exp(-((xs - S / 2) / 7.0) ** 2) * (0.6 + 0.4 * t)
    col2 = gradient_map(t, [(0, "#a8956a"), (1, "#d7c79c")])
    write_png("textures/block/lane/oil_track.png", np.concatenate([col2, (track * 0.3)[..., None]], -1))


# Pattern specs from published PBA / USBC sheets (see README). ratio = centre:outside.
# `est` marks values that were not published and were estimated.
OIL_PATTERNS = [
    dict(id="house", name="House Shot", length=40, volume=22.0, ratio=8.0, color="#3aa655", est=True),
    dict(id="cheetah", name="PBA Cheetah 33", length=33, volume=25.43, ratio=1.48, color="#e8b923"),
    dict(id="wolf", name="PBA Wolf 33", length=33, volume=21.73, ratio=1.21, color="#8a8f99"),
    dict(id="bear", name="PBA Bear 39", length=39, volume=24.62, ratio=2.10, color="#7a4e2d"),
    dict(id="scorpion", name="PBA Scorpion 42", length=42, volume=28.90, ratio=2.30, color="#d4472b"),
    dict(id="shark", name="PBA Shark 48", length=48, volume=26.35, ratio=2.50, color="#3f6f9a", est=True),
    dict(id="us_open_2025_1", name="2025 U.S. Open #1", length=44, volume=30.43, ratio=2.09, color="#b22234"),
    dict(id="us_open_2025_2", name="2025 U.S. Open #2", length=37, volume=27.0, ratio=1.30, color="#ffffff", est=True),
    dict(id="us_open_2025_3", name="2025 U.S. Open #3", length=52, volume=32.0, ratio=1.22, color="#3c3b6e"),
    dict(id="us_open_2025_4", name="2025 U.S. Open #4", length=41, volume=22.76, ratio=1.57, color="#6f8fbf"),
]


def oil_field(p, dist_ft=64, boards=BOARDS, res_ft=1.0):
    """Relative oil units [board, foot] for a pattern. A visual model of how the
    machine lays the pattern: heavier in the middle by `ratio`, outside boards
    stop earlier, and everything tapers out at the pattern length."""
    b = np.arange(1, boards + 1)[:, None]
    d = np.arange(0, dist_ft, res_ft)[None, :] + res_ft / 2
    centre = np.exp(-((b - 20) / (6.5 + 9 / max(p["ratio"], 1.0))) ** 2)
    lateral = 1 + (p["ratio"] - 1) * centre
    end = p["length"] * (0.72 + 0.28 * np.exp(-((b - 20) / 12.0) ** 2) ** (0.6 if p["ratio"] < 2 else 1))
    taper = np.clip((end - d) / (0.28 * end), 0, 1)
    heads = 1.25 - 0.35 * np.clip(d / p["length"], 0, 1)
    f = lateral * taper * heads
    return f / f.max()


def pattern_graph(p):
    """128x40 lane graph for the oil machine screen: x = distance (2 px / ft,
    foul line on the left), y = boards (board 1 at the bottom)."""
    W, H = 128, 40
    f = oil_field(p, 64, BOARDS, 0.5)       # 39 x 128
    img = np.zeros((H, W, 4))
    img[..., :3] = hexc("#0d1424")
    img[..., 3] = 1
    col = gradient_map(f[::-1] ** 0.8, [(0, "#0d1424"), (0.05, "#123a6b"), (0.35, "#1f78c1"),
                                         (0.7, "#7fd0ff"), (1, "#f2fbff")])
    img[0:39, :, :3] = col
    # foul line, arrows (15 ft) and the pattern length marker
    img[0:39, 0, :3] = hexc("#e04040")
    img[0:39, 30, :3] = img[0:39, 30, :3] * 0.5 + hexc("#ffffff") * 0.25
    x = min(int(p["length"] * 2), W - 1)
    img[0:39:2, x, :3] = hexc("#ffd34a")
    img[39, :, :3] = hexc("#000000")
    return img


def pattern_card_icon(p):
    img = np.zeros((16, 16, 4))
    paint(img, supersample_mask(16, 16, lambda X, Y: (X >= 2) & (X < 14) & (Y >= 1) & (Y < 15), 1), "#2b2b2b")
    paint(img, supersample_mask(16, 16, lambda X, Y: (X >= 3) & (X < 13) & (Y >= 2) & (Y < 14), 1), "#f1ead8")
    band = p["color"]
    paint(img, supersample_mask(16, 16, lambda X, Y: (X >= 3) & (X < 13) & (Y >= 2) & (Y < 5), 1), band)
    if p["id"].startswith("us_open"):
        # stars-and-stripes hint
        img[3, 3:13:2, :3] = hexc("#ffffff") if band != "#ffffff" else hexc("#b22234")
    # mini oil graph (boards vertical, distance up the card)
    f = oil_field(p, 60, BOARDS, 1.0)                 # 39 x 60
    small = f.reshape(BOARDS, 60)[:, :54].reshape(39, 9, 6).mean(2)  # 39 x 9
    cols = np.array([small[int(i * 39 / 10):int((i + 1) * 39 / 10)].mean(0) for i in range(10)])  # 10 x 9
    g = gradient_map(cols.T[::-1] ** 0.8, [(0, "#2a3550"), (0.1, "#1d5fa3"), (0.6, "#6ec6ff"), (1, "#e9f8ff")])
    img[5:14, 3:13, :3] = g
    img[5:14, 3:13, 3] = 1
    return img


def oil_patterns():
    for p in OIL_PATTERNS:
        write_png(f"textures/gui/oil_pattern/{p['id']}.png", pattern_graph(p))
        write_png(f"textures/item/oil_pattern/{p['id']}.png", pattern_card_icon(p))
        write_json(f"models/item/oil_pattern/{p['id']}.json", {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": rl(f"item/oil_pattern/{p['id']}")},
        })
    # one card item, pattern chosen via the `bowling:pattern` item property
    write_json("models/item/oil_pattern_card.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": rl(f"item/oil_pattern/{OIL_PATTERNS[0]['id']}")},
        "overrides": [{"predicate": {rl("pattern"): round(i / 100, 2)}, "model": rl(f"item/oil_pattern/{p['id']}")}
                      for i, p in enumerate(OIL_PATTERNS)],
    })


def generate():
    surface_textures()
    gutter_textures()
    gutter_models()
    decal_models()
    oil_textures()
    oil_patterns()


if __name__ == "__main__":
    generate()
