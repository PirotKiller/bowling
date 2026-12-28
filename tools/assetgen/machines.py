"""Machines and furniture: oil machine, pinsetter (+ animated parts), masking
units, ball return, scoring monitor, ball rack and the pro-shop ball station.

All models face north (the bowler looks north). Coordinates are model pixels
(16 = 1 block = 1 m). Animated parts (pinsetter sweep + setting table) are
separate models a BlockEntityRenderer draws with a Y/Z offset.
"""
import math

import numpy as np

from lane import PIN_SPOTS
from util import (box, cylinder, facing_blockstate, gradient_map, hexc, paint,
                  rl, solid, supersample_mask, tile_fbm, tile_noise, write_json,
                  write_png)

M = 32  # material texture size


# ---------------------------------------------------------------- materials

def _noise_tex(stops, seed, cx=8, cy=8, amp=0.35, size=M):
    n = tile_fbm(size, size, cx, cy, seed, octaves=3)
    col = gradient_map(0.5 + (n - 0.5) * amp * 2, stops)
    return np.concatenate([col, np.ones((size, size, 1))], -1)


def _rivets(img, step=8, inset=2, color="#9aa0a8"):
    h, w = img.shape[:2]
    for y in (inset, h - inset - 1):
        for x in range(inset, w - inset, step):
            img[y, x, :3] = hexc(color)
            img[min(y + 1, h - 1), x, :3] *= 0.6
    return img


def _border(img, light=1.18, dark=0.7):
    img[0, :, :3] *= light
    img[:, 0, :3] *= light
    img[-1, :, :3] *= dark
    img[:, -1, :3] *= dark
    np.clip(img, 0, 1, out=img)
    return img


def _vents(img, x0, x1, y0, y1, gap=3):
    for y in range(y0, y1, gap):
        img[y, x0:x1, :3] *= 0.35
        img[y + 1, x0:x1, :3] = np.clip(img[y + 1, x0:x1, :3] * 1.25, 0, 1)
    return img


def materials():
    tex = {}
    tex["metal_dark"] = _border(_noise_tex([(0, "#2c2f33"), (1, "#45494f")], 1))
    brushed = tile_fbm(M, M, 1, 32, 2, octaves=3)
    tex["metal_brushed"] = np.concatenate([gradient_map(0.3 + brushed * 0.5, [(0, "#8d939b"), (1, "#d3d7dc")]),
                                           np.ones((M, M, 1))], -1)
    tex["rubber"] = _noise_tex([(0, "#141414"), (1, "#262626")], 3, 16, 16)
    tex["plastic_black"] = _border(_noise_tex([(0, "#1c1d20"), (1, "#2a2b2f")], 4, 4, 4, 0.2))

    frame = _noise_tex([(0, "#3e454c"), (1, "#56606a")], 5, 6, 6)
    tex["pinsetter_frame"] = _border(_rivets(frame))
    panel = _noise_tex([(0, "#46505a"), (1, "#5d6873")], 6, 6, 6)
    panel = _vents(panel, 6, 26, 8, 24)
    tex["pinsetter_panel"] = _border(_rivets(panel))

    # turret seen from above: ring of 10 pin slots around a hub
    t = _noise_tex([(0, "#4a535c"), (1, "#606b76")], 7)
    ys, xs = np.mgrid[0:M, 0:M] + 0.5
    r = np.hypot(xs - 16, ys - 16)
    ang = np.arctan2(ys - 16, xs - 16)
    t[(r > 14.5), :3] *= 0.0 + 0.0
    t[(r > 14.5), 3] = 1
    t[(r > 14.5), :3] = hexc("#3a4148")
    slots = (r > 8) & (r < 13) & (np.cos(ang * 10) > 0.55)
    t[slots, :3] = hexc("#15181b")
    t[(r < 4), :3] = hexc("#9aa0a8")
    t[(r < 1.5), :3] = hexc("#2a2d31")
    tex["pinsetter_turret"] = t

    c = np.zeros((M, M, 4))
    folds = 0.55 + 0.45 * np.sin(np.arange(M) / M * 2 * np.pi * 5)[None, :]
    c[..., :3] = hexc("#1a1a1c") * (0.6 + 0.6 * folds[..., None])
    c[..., 3] = 1
    c[-2:, :, :3] *= 0.6
    tex["pit_curtain"] = c

    light = np.zeros((M, M, 4))
    light[..., :3] = hexc("#fff6dc")
    light[..., 3] = 1
    light[:, ::8, :3] = hexc("#e8d9b0")
    light[:2] = np.array([*hexc("#8d939b"), 1])
    light[-2:] = np.array([*hexc("#8d939b"), 1])
    tex["deck_light"] = light

    sweep = _noise_tex([(0, "#141517"), (1, "#25272b")], 8, 4, 4, 0.2)
    sweep[13:17, :, :3] = hexc("#c9ccd1")          # reflective strip across the bar
    sweep[13, :, :3] = hexc("#f2f3f5")
    sweep[:, :2, :3] *= 0.7
    tex["sweep"] = _border(sweep)

    table = tex["metal_brushed"].copy()
    table = np.concatenate([gradient_map(0.25 + brushed * 0.4, [(0, "#7c828a"), (1, "#b5bac1")]),
                            np.ones((M, M, 1))], -1)
    for x, z in PIN_SPOTS:
        d = np.hypot(xs - x * 2, ys - z * 2)
        table[d < 2.6, :3] = hexc("#2a2d31")
        table[(d >= 2.6) & (d < 3.2), :3] = hexc("#d6d9dd")
    tex["setting_table"] = table

    # ---- oil machine (charcoal body, blue accent stripe like modern walkers)
    side = _noise_tex([(0, "#2e3136"), (1, "#3d4147")], 10)
    side[18:21, :, :3] = hexc("#1f6fd1")
    side[18, :, :3] = hexc("#5aa0f0")
    side = _vents(side, 4, 14, 5, 15)
    side[6:12, 19:28, :3] = hexc("#c7cbd1")     # name plate
    side[7:11, 20:27, :3] = hexc("#9aa0a8")
    tex["oil_machine_side"] = _border(_rivets(side, 10))
    top = _noise_tex([(0, "#33363b"), (1, "#42464c")], 11)
    top[2:5, :, :3] = hexc("#1f6fd1")
    tex["oil_machine_top"] = _border(top)
    front = _noise_tex([(0, "#2e3136"), (1, "#3d4147")], 12)
    front[20:, :, :3] = hexc("#141414")         # applicator/buffer opening
    front[24:, ::2, :3] = hexc("#7a5a32")      # buffer brush fibres
    front[22:24, :, :3] = hexc("#8d939b")
    front[4:7, :, :3] = hexc("#1f6fd1")
    tex["oil_machine_front"] = _border(front)
    back = _noise_tex([(0, "#2e3136"), (1, "#3d4147")], 13)
    back[14:18, 4:8, :3] = hexc("#e0b020")      # power inlet
    back[14:18, 24:28, :3] = hexc("#c03030")    # e-stop
    back[4:7, :, :3] = hexc("#1f6fd1")
    tex["oil_machine_back"] = _border(back)

    # LCD: mini lane graph + status bar
    scr = np.zeros((M, M, 4))
    scr[..., 3] = 1
    scr[..., :3] = hexc("#08243a")
    yy, xx = np.mgrid[0:M, 0:M]
    oil = np.exp(-((yy - 14) / (5 + xx / 6)) ** 2) * (xx < 24)
    scr[..., :3] += (oil * 0.7)[..., None] * hexc("#7fd0ff")
    scr[2:4, 2:30, :3] = hexc("#4ad66d")
    scr[26:29, 2:18, :3] = hexc("#e6f2ff")
    scr[26:29, 20:30, :3] = hexc("#ffcc33")
    scr[0, :, :3] = scr[-1, :, :3] = scr[:, 0, :3] = scr[:, -1, :3] = hexc("#111111")
    tex["oil_machine_screen"] = np.clip(scr, 0, 1)

    # ---- ball return: grey pedestal + glossy coloured hood
    tex["ball_return_body"] = _border(_noise_tex([(0, "#5a6068"), (1, "#7a8189")], 14))
    hood = _noise_tex([(0, "#13397a"), (0.6, "#1f56b0"), (1, "#3d7fe0")], 15, 4, 4, 0.5)
    hood[2:4, :, :3] = np.clip(hood[2:4, :, :3] * 1.4, 0, 1)
    tex["ball_return_hood"] = _border(hood)
    hf = tex["ball_return_hood"].copy()
    d = np.hypot((xs - 16) / 11, (ys - 24) / 13)
    hf[(d < 1) & (ys > 12), :3] = hexc("#0c0c0e")       # ball opening
    hf[(np.abs(d - 1) < 0.08) & (ys > 12), :3] = hexc("#9aa0a8")
    tex["ball_return_hood_front"] = hf
    grille = _noise_tex([(0, "#2a2d31"), (1, "#3a3d42")], 16)
    for y in range(3, 30, 3):
        grille[y, 3:29, :3] = hexc("#0e0f10")
    tex["ball_return_grille"] = _border(grille)

    # ---- monitor
    tex["monitor_casing"] = _border(_noise_tex([(0, "#151618"), (1, "#222428")], 17, 4, 4, 0.2))

    # ---- ball rack & pro-shop station
    tex["rack_frame"] = _border(_noise_tex([(0, "#26313d"), (1, "#36444f")], 18))
    body = _noise_tex([(0, "#4f5d52"), (1, "#66766a")], 19)
    tex["station_body"] = _border(_rivets(body, 10))
    drawers = body.copy()
    for y0 in (3, 13, 23):
        drawers[y0:y0 + 8, 3:29, :3] *= 1.08
        drawers[y0, 3:29, :3] *= 1.2
        drawers[y0 + 7, 3:29, :3] *= 0.6
        drawers[y0 + 3:y0 + 5, 13:19, :3] = hexc("#c7cbd1")
    tex["station_front"] = _border(np.clip(drawers, 0, 1))
    steel = np.concatenate([gradient_map(0.35 + tile_fbm(M, M, 2, 2, 20, 3) * 0.4,
                                         [(0, "#6f757d"), (1, "#a9afb7")]), np.ones((M, M, 1))], -1)
    tex["steel"] = _border(steel)
    tablet = np.zeros((M, M, 4))
    tablet[..., 3] = 1
    tablet[..., :3] = hexc("#0b1a2b")
    cy, cx = 16, 12
    rr = np.hypot(xs - cx, ys - cy)
    tablet[rr < 9, :3] = hexc("#264d7a")
    tablet[(np.abs(rr - 9) < 0.7), :3] = hexc("#8fd3ff")
    tablet[(np.hypot(xs - 9, ys - 12) < 1.5) | (np.hypot(xs - 14, ys - 12) < 1.5)
           | (np.hypot(xs - 11.5, ys - 20) < 1.8), :3] = hexc("#e9f6ff")
    for k, y in enumerate((8, 14, 20)):
        tablet[y:y + 2, 23:30, :3] = hexc("#2b3d52")
        tablet[y:y + 2, 23:23 + 3 + k * 2, :3] = hexc("#4ad66d")
    tablet[0, :, :3] = tablet[-1, :, :3] = tablet[:, 0, :3] = tablet[:, -1, :3] = hexc("#111111")
    tex["station_screen"] = tablet

    for name, img in tex.items():
        write_png(f"textures/block/machine/{name}.png", img)


# ------------------------------------------------------------ big graphics

PIX_FONT = {
    "0": ["111", "101", "101", "101", "111"], "1": ["010", "110", "010", "010", "111"],
    "2": ["111", "001", "111", "100", "111"], "3": ["111", "001", "111", "001", "111"],
    "4": ["101", "101", "111", "001", "001"], "5": ["111", "100", "111", "001", "111"],
    "6": ["111", "100", "111", "101", "111"], "7": ["111", "001", "010", "010", "010"],
    "8": ["111", "101", "111", "101", "111"], "9": ["111", "101", "111", "001", "111"],
    "X": ["101", "101", "010", "101", "101"], "/": ["001", "001", "010", "100", "100"],
    "-": ["000", "000", "111", "000", "000"],
}


def draw_text(img, x, y, text, color, scale=1):
    for ch in text:
        g = PIX_FONT.get(ch)
        if g:
            for gy, row in enumerate(g):
                for gx, bit in enumerate(row):
                    if bit == "1":
                        img[y + gy * scale:y + (gy + 1) * scale, x + gx * scale:x + (gx + 1) * scale, :3] = hexc(color)
                        img[y + gy * scale:y + (gy + 1) * scale, x + gx * scale:x + (gx + 1) * scale, 3] = 1
        x += 4 * scale
    return img


PIN_ICON = ["010", "111", "010", "010", "111", "111", "111", "010"]  # 3x8 pin pictogram


def draw_pin(img, x, y, color):
    for gy, row in enumerate(PIN_ICON):
        for gx, bit in enumerate(row):
            if bit == "1":
                img[y + gy, x + gx, :3] = hexc(color)
    img[y + 2, x:x + 3, :3] = hexc("#c8102e") if color != "#c8102e" else hexc("#ffffff")


def monitor_screen():
    """Overhead score monitor (64x22 used): two bowlers, ten frames each."""
    img = np.zeros((64, 64, 4))
    img[..., 3] = 1
    img[..., :3] = hexc("#0a1b3d")
    img[:22, :, :3] = gradient_map(np.linspace(0, 1, 22)[:, None].repeat(64, 1),
                                   [(0, "#123064"), (1, "#081530")])
    img[0:3, :, :3] = hexc("#1f6fd1")
    grid = hexc("#5fa8ff")
    rows = [(4, ["X", "9/", "X", "81", "X", "X", "7/", "9-", "X", "XX9"], ["20", "40", "60", "69", "99", "126", "146", "155", "184", "213"]),
            (13, ["72", "X", "8/", "9-", "X", "X", "X", "8/", "9/", "X81"], ["9", "29", "48", "57", "87", "115", "135", "154", "174", "193"])]
    for y0, marks, totals in rows:
        img[y0:y0 + 8, 0:9, :3] = hexc("#1f3f7a")         # bowler name box
        img[y0 + 2:y0 + 4, 1:8, :3] = hexc("#cfe3ff")
        img[y0 + 5:y0 + 6, 1:6, :3] = hexc("#8fb6ea")
        for f in range(10):
            x0 = 9 + f * 5
            w = 5 if f < 9 else 63 - x0
            img[y0, x0:x0 + w + 1, :3] = grid
            img[y0 + 8, x0:x0 + w + 1, :3] = grid
            img[y0:y0 + 9, x0, :3] = grid
            m = marks[f]
            col = "#ffd34a" if "X" in m else ("#7fffb0" if "/" in m else "#ffffff")
            if f < 9:
                # tiny mark + running-total bar keep it readable at this scale
                img[y0 + 2, x0 + 2:x0 + 4, :3] = hexc(col)
                img[y0 + 3, x0 + 3, :3] = hexc(col)
                bar = max(1, min(4, int(totals[f]) // 55 + 1))
                img[y0 + 6, x0 + 1:x0 + 1 + bar, :3] = hexc("#e6f2ff")
            else:
                draw_text(img, x0 + 2, y0 + 2, totals[f][-2:], "#ffffff")
        img[y0:y0 + 9, 63, :3] = grid
    return img


def masking_designs():
    """64x24 artwork for the masking unit (front panel above the pins)."""
    out = {}
    H, W = 24, 64
    ys, xs = np.mgrid[0:64, 0:64] + 0.5

    def base(stops):
        img = np.zeros((64, 64, 4))
        img[..., 3] = 1
        img[..., :3] = gradient_map(np.clip(ys / H, 0, 1), stops)
        return img

    # classic: navy, gold stars, row of pins, red pinstripe
    img = base([(0, "#16306b"), (1, "#0a1636")])
    rng = np.random.default_rng(3)
    for _ in range(26):
        x, y = rng.integers(1, 63), rng.integers(1, 15)
        img[y, x, :3] = hexc("#ffd34a")
        if rng.random() < 0.3:
            img[y, max(0, x - 1):x + 2, :3] = hexc("#ffd34a")
            img[max(0, y - 1):y + 2, x, :3] = hexc("#ffd34a")
    for i in range(10):
        draw_pin(img, 4 + i * 6, 12, "#f4f3ee")
    img[21:22, :, :3] = hexc("#c8102e")
    img[22:23, :, :3] = hexc("#f4f3ee")
    img[23:24, :, :3] = hexc("#c8102e")
    out["classic"] = img

    # cosmic: purple space with neon swooshes
    img = base([(0, "#2a0a4a"), (1, "#05030f")])
    for _ in range(60):
        x, y = rng.integers(0, 64), rng.integers(0, 24)
        img[y, x, :3] = hexc("#ffffff") * rng.uniform(0.5, 1)
    for k, col in enumerate(("#ff3fd2", "#3ff0ff", "#a8ff3f")):
        yy = 12 + 7 * np.sin(xs[0] / 64 * 2 * np.pi * (1 + k * 0.5) + k)
        for x in range(64):
            y = int(yy[x])
            if 0 <= y < 24:
                img[y, x, :3] = hexc(col)
    img[16:24, 26:38] = img[16:24, 26:38]
    draw_pin(img, 30, 8, "#ffffff")
    draw_pin(img, 34, 8, "#ffffff")
    out["cosmic"] = img

    # retro 70s: stacked rounded stripes
    img = base([(0, "#2b1a0e"), (1, "#2b1a0e")])
    for k, col in enumerate(("#f2a33a", "#e2622b", "#b8322a", "#2f8f8a")):
        y0 = 4 + k * 4
        img[y0:y0 + 3, :, :3] = hexc(col)
    for i in range(3):
        draw_pin(img, 50 + i * 4, 9, "#f4f3ee")
    out["retro"] = img

    # strike: black with a bold red X and scattered pins
    img = base([(0, "#141414"), (1, "#050505")])
    m = (np.abs((xs - 32) - (ys - 12) * 1.0) < 2.2) | (np.abs((xs - 32) + (ys - 12) * 1.0) < 2.2)
    m &= (np.abs(xs - 32) < 11) & (ys < 23) & (ys > 1)
    img[m, :3] = hexc("#e3242b")
    for i, (x, y) in enumerate([(6, 6), (12, 13), (18, 4), (44, 5), (50, 13), (56, 7)]):
        draw_pin(img, x, y, "#f4f3ee")
    out["strike"] = img
    return out


# ------------------------------------------------------------------- models

def _bounds(elements):
    lo = np.min([e["from"] for e in elements], axis=0)
    hi = np.max([e["to"] for e in elements], axis=0)
    return lo, hi


def _euler(rx, ry, rz):
    def R(axis, d):
        a = math.radians(d)
        c, s = math.cos(a), math.sin(a)
        return {"x": np.array([[1, 0, 0], [0, c, -s], [0, s, c]]),
                "y": np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]]),
                "z": np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])}[axis]
    return R("x", rx) @ R("y", ry) @ R("z", rz)


def block_display(elements, gui_fill=0.625 * 16):
    """Item display transforms that fit an oversized block model into GUI/hand."""
    lo, hi = _bounds(elements)
    ext = float(np.max(hi - lo))
    centre = (lo + hi) / 2 - 8
    disp = {}
    for ctx, rot, base_scale in (("gui", (30, 225, 0), 0.625), ("ground", (0, 0, 0), 0.25),
                                 ("fixed", (0, 0, 0), 0.5), ("thirdperson_righthand", (75, 45, 0), 0.375),
                                 ("firstperson_righthand", (0, 45, 0), 0.40),
                                 ("firstperson_lefthand", (0, 225, 0), 0.40)):
        s = base_scale * min(1.0, 16 / ext) if ext > 16 else base_scale
        t = -(_euler(*rot) @ (centre * s))
        if ctx == "thirdperson_righthand":
            t = t + np.array([0, 2.5, 0])
        if ctx == "ground":
            t = t + np.array([0, 3, 0])
        t = np.clip(t, -80, 80)
        disp[ctx] = {"rotation": list(rot), "translation": [round(float(v), 3) for v in t],
                     "scale": [round(s, 4)] * 3}
    return disp


def machine_model(name, textures, elements, display=True, extra=None):
    m = {"textures": {k: (v if ":" in v else rl(v)) for k, v in textures.items()}, "elements": elements}
    if display:
        m["display"] = block_display(elements)
    if extra:
        m.update(extra)
    write_json(f"models/block/{name}.json", m)
    return m


def oil_machine():
    T = {"particle": "block/machine/oil_machine_side", "side": "block/machine/oil_machine_side",
         "top": "block/machine/oil_machine_top", "front": "block/machine/oil_machine_front",
         "back": "block/machine/oil_machine_back", "screen": "block/machine/oil_machine_screen",
         "dark": "block/machine/metal_dark", "metal": "block/machine/metal_brushed",
         "rubber": "block/machine/rubber", "plastic": "block/machine/plastic_black"}
    els = [
        box((-1, 1.5, 3), (17, 8, 13), {"north": "#front", "south": "#back", "east": "#side",
                                         "west": "#side", "up": "#top", "down": "#dark"}, name="body"),
        box((0, 0.5, 1.5), (16, 4, 3), "#dark", name="applicator_head"),
        box((0.5, 0, 1.8), (15.5, 0.5, 2.8), "#rubber", name="buffer_brush"),
        box((3, 8, 8), (13, 9.5, 12.5), "#plastic", name="control_panel"),
        box((4, 9.5, 8.8), (12, 9.6, 12), {"up": "#screen"}, light=12, name="screen"),
        *cylinder(12, 5, 8, 9, 2, "#metal", name="oil_cap"),
        box((-2.2, 0.2, 4), (-1, 2.4, 6), "#rubber", name="guide_wheel"),
        box((-2.2, 0.2, 10), (-1, 2.4, 12), "#rubber", name="guide_wheel"),
        box((17, 0.2, 4), (18.2, 2.4, 6), "#rubber", name="guide_wheel"),
        box((17, 0.2, 10), (18.2, 2.4, 12), "#rubber", name="guide_wheel"),
        box((0, 0, 11.5), (2, 2, 13.5), "#rubber", name="transport_wheel"),
        box((14, 0, 11.5), (16, 2, 13.5), "#rubber", name="transport_wheel"),
        box((1.5, 8, 12.5), (2.5, 19, 13.5), "#metal", rot=("x", 22.5, (8, 8, 13)), name="handle"),
        box((13.5, 8, 12.5), (14.5, 19, 13.5), "#metal", rot=("x", 22.5, (8, 8, 13)), name="handle"),
        box((1.5, 18.5, 12.5), (14.5, 19.8, 13.5), "#rubber", rot=("x", 22.5, (8, 8, 13)), name="grip"),
    ]
    machine_model("oil_machine", T, els)
    write_json("blockstates/oil_machine.json", facing_blockstate(rl("block/oil_machine")))
    write_json("models/item/oil_machine.json", {"parent": rl("block/oil_machine")})


def pinsetter():
    T = {"particle": "block/machine/pinsetter_frame", "frame": "block/machine/pinsetter_frame",
         "panel": "block/machine/pinsetter_panel", "turret": "block/machine/pinsetter_turret",
         "dark": "block/machine/metal_dark", "metal": "block/machine/metal_brushed",
         "curtain": "block/machine/pit_curtain", "light": "block/machine/deck_light",
         "kickback": "block/lane/kickback", "spots": "block/lane/decal/pin_spots"}
    els = [
        # pin spots painted on the deck under the machine
        box((0, 0, 0), (16, 0.1, 16), {"up": "#spots"}, uv={"up": [0, 0, 16, 16]}, name="pin_spots"),
        # kickbacks: tall side boards either side of the pin deck, outside the gutters
        box((-5.5, 0, -16), (-4, 24, 16), "#kickback", name="kickback_left"),
        box((20, 0, -16), (21.5, 24, 16), "#kickback", name="kickback_right"),
        # pit curtain (ball/pin cushion) hanging at the back of the pit
        box((-4, -6, -14.5), (20, 22, -13.5), {"north": "#curtain", "south": "#curtain", "down": "#dark"},
            name="pit_curtain"),
        # main machine housing above the deck
        box((-6, 22, -16), (22, 30, 14), {"north": "#panel", "south": "#panel", "east": "#panel",
                                           "west": "#panel", "up": "#frame", "down": "#dark"}, name="housing"),
        box((-6, 21, 14), (22, 30, 15), "#frame", name="front_beam"),
        # deck light shining down on the pins
        box((-4, 20.2, 11.5), (20, 21, 14), {"down": "#light", "south": "#light", "north": "#dark",
                                             "east": "#dark", "west": "#dark"}, light=15, name="deck_light"),
        # sweep guides
        box((-4.5, 2, 15), (-3.5, 21, 16), "#metal", name="sweep_guide"),
        box((19.5, 2, 15), (20.5, 21, 16), "#metal", name="sweep_guide"),
        # turret (pin distributor) on top
        *cylinder(8, -3, 30, 32, 15, {"up": "#turret", "north": "#frame", "south": "#frame",
                                      "east": "#frame", "west": "#frame"}, steps=(0, 22.5, 45, -22.5),
                  name="turret"),
        # gearbox / motor
        box((-5, 30, -14), (0, 32, -6), "#dark", name="gearbox"),
        box((17, 30, 4), (21, 32, 10), "#dark", name="motor"),
        # pin elevator on the right, reaching down into the pit
        box((21.5, -6, -16), (24, 30, -4), {"north": "#frame", "south": "#frame", "east": "#panel",
                                             "west": "#frame", "up": "#frame", "down": "#dark"}, name="elevator"),
        box((22, 26, -4), (24, 30, 14), "#frame", name="elevator_chute"),
    ]
    machine_model("pinsetter", T, els, extra={"render_type": "minecraft:cutout"})
    write_json("blockstates/pinsetter.json", facing_blockstate(rl("block/pinsetter")))
    write_json("models/item/pinsetter.json", {"parent": rl("block/pinsetter")})

    # --- animated: sweep (lowered position; renderer raises it / pushes it back)
    sweep_T = {"particle": "block/machine/sweep", "sweep": "block/machine/sweep",
               "metal": "block/machine/metal_brushed"}
    machine_model("pinsetter/sweep", sweep_T, [
        box((-3.5, 0.5, 16), (19.5, 4.5, 17), {"north": "#sweep", "south": "#sweep", "up": "#metal",
                                                "down": "#metal", "east": "#metal", "west": "#metal"},
            uv={"south": [0, 4, 16, 12], "north": [0, 4, 16, 12]}, name="sweep_bar"),
        box((-3.5, 4.5, 16), (-2.5, 21, 17), "#metal", name="sweep_arm"),
        box((18.5, 4.5, 16), (19.5, 21, 17), "#metal", name="sweep_arm"),
    ], display=False)

    # --- animated: setting table (lowered/'spotting' position; pins hang in the cups)
    tbl_T = {"particle": "block/machine/setting_table", "table": "block/machine/setting_table",
             "metal": "block/machine/metal_brushed", "dark": "block/machine/metal_dark"}
    els = [box((-0.5, 6.5, -0.5), (16.5, 7.5, 16.5), {"up": "#table", "down": "#table", "north": "#metal",
                                                      "south": "#metal", "east": "#metal", "west": "#metal"},
               uv={"up": [0, 0, 16, 16], "down": [0, 0, 16, 16]}, name="plate")]
    for i, (x, z) in enumerate(PIN_SPOTS):
        els += cylinder(x, z, 4.6, 6.5, 2.4, "#dark", name=f"cup_{i + 1}")
    els += [
        box((7, 7.5, 7), (9, 22, 9), "#metal", name="lift_column"),
        box((-1.5, 7.5, 7), (-0.5, 22, 9), "#metal", name="lift_rod"),
        box((16.5, 7.5, 7), (17.5, 22, 9), "#metal", name="lift_rod"),
        box((-1.5, 20.5, 7), (17.5, 21.5, 9), "#metal", name="crossbar"),
    ]
    machine_model("pinsetter/table", tbl_T, els, display=False)


MASKING_DESIGNS = ("classic", "cosmic", "retro", "strike")


def masking_unit(designs):
    for name, img in designs.items():
        write_png(f"textures/block/masking/{name}.png", img)
    T = {"particle": "#art", "frame": "block/machine/pinsetter_frame"}
    els = [
        box((-8, 2, 2), (24, 14, 4), {"south": "#art", "north": "#frame", "east": "#frame", "west": "#frame",
                                      "up": "#frame", "down": "#frame"},
            uv={"south": [0, 0, 16, 6]}, name="panel"),
        box((-8, 14, 1.5), (24, 15, 4.5), "#frame", name="top_trim"),
        box((-8, 1, 1.5), (24, 2, 4.5), "#frame", name="bottom_trim"),
    ]
    tmpl = {"textures": {"frame": rl("block/machine/pinsetter_frame"), "particle": "#art"},
            "elements": els, "display": block_display(els)}
    write_json("models/block/masking_unit/template.json", tmpl)
    variants = {}
    for d in designs:
        write_json(f"models/block/masking_unit/{d}.json", {
            "parent": rl("block/masking_unit/template"),
            "textures": {"art": rl(f"block/masking/{d}")}})
        for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            v = {"model": rl(f"block/masking_unit/{d}")}
            if y:
                v["y"] = y
            variants[f"design={d},facing={facing}"] = v
    write_json("blockstates/masking_unit.json", {"variants": variants})
    write_json("models/item/masking_unit.json", {"parent": rl("block/masking_unit/classic")})


def ball_return():
    T = {"particle": "block/machine/ball_return_hood", "body": "block/machine/ball_return_body",
         "hood": "block/machine/ball_return_hood", "hood_front": "block/machine/ball_return_hood_front",
         "grille": "block/machine/ball_return_grille", "metal": "block/machine/metal_brushed",
         "rubber": "block/machine/rubber"}
    els = [
        box((4.5, 0, 0), (11.5, 7.5, 30), "#body", name="pedestal"),
        box((5.5, 7.5, 4), (6.75, 9.3, 30), "#metal", name="rail_left"),
        box((9.25, 7.5, 4), (10.5, 9.3, 30), "#metal", name="rail_right"),
        box((6.75, 7.5, 4), (9.25, 7.8, 30), "#rubber", name="track"),
        box((4.5, 7.5, 29), (11.5, 10.5, 30.5), "#rubber", name="end_bumper"),
        box((3, 7.5, -2), (13, 16, 6), {"south": "#hood_front", "north": "#hood", "east": "#hood",
                                        "west": "#hood", "up": "#hood", "down": "#body"},
            uv={"south": [0, 0, 16, 16]}, name="hood"),
        box((3.8, 16, -1.2), (12.2, 18, 5.2), "#hood", name="hood_top"),
        box((5, 18, 0), (11, 20, 4), {"south": "#grille", "north": "#grille", "east": "#grille",
                                      "west": "#grille", "up": "#grille", "down": "#grille"}, name="hand_dryer"),
        box((2.5, 0, -2.5), (13.5, 7.5, 6.5), "#body", name="hood_base"),
    ]
    machine_model("ball_return", T, els)
    write_json("blockstates/ball_return.json", facing_blockstate(rl("block/ball_return")))
    write_json("models/item/ball_return.json", {"parent": rl("block/ball_return")})


def scoring_monitor():
    """Two variants sharing one screen: hanging from a ceiling (screen tilted down toward the
    bowler) and standing on a pole (screen at chest height, tilted up like a console).
    ScoringMonitorRenderer mirrors these transforms to draw the live scores."""
    write_png("textures/block/machine/monitor_screen.png", monitor_screen())
    T = {"particle": "block/machine/monitor_casing", "casing": "block/machine/monitor_casing",
         "screen": "block/machine/monitor_screen", "metal": "block/machine/metal_brushed",
         "dark": "block/machine/metal_dark"}
    casing = {f: "#casing" for f in ("north", "east", "west", "up", "down", "south")}

    def screen(y0, tilt):
        return [box((-8, y0, 7), (24, y0 + 11, 9), casing, rot=tilt, name="housing"),
                box((-7.5, y0 + 0.5, 9), (23.5, y0 + 10.5, 9.05), {"south": "#screen"},
                    uv={"south": [0, 0, 16, 5.5]}, rot=tilt, light=15, name="screen")]

    hanging = [box((7.25, 12, 7.25), (8.75, 16, 8.75), "#metal", name="pole"),
               box((6, 10.5, 6.5), (10, 12, 9.5), "#dark", name="bracket")] + screen(0, ("x", 22.5, (8, 11, 8)))
    standing = [box((3, 0, 4), (13, 1, 12), "#dark", name="foot"),
                box((7.25, 1, 7.25), (8.75, 6, 8.75), "#metal", name="pole"),
                box((6, 4.5, 6.5), (10, 6, 9.5), "#dark", name="bracket")] + screen(5, ("x", -22.5, (8, 5, 8)))
    machine_model("scoring_monitor", T, hanging)
    machine_model("scoring_monitor_standing", T, standing)
    variants = {}
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for hang, model in (("true", "scoring_monitor"), ("false", "scoring_monitor_standing")):
            v = {"model": rl(f"block/{model}")}
            if y:
                v["y"] = y
            variants[f"facing={facing},hanging={hang}"] = v
    write_json("blockstates/scoring_monitor.json", {"variants": variants})
    write_json("models/item/scoring_monitor.json", {"parent": rl("block/scoring_monitor")})


def ball_rack():
    T = {"particle": "block/machine/rack_frame", "frame": "block/machine/rack_frame",
         "rubber": "block/machine/rubber"}
    els = []
    for x0 in (0, 15):
        els += [box((x0, 0, 2), (x0 + 1, 15, 3), "#frame", name="post"),
                box((x0, 0, 13), (x0 + 1, 15, 14), "#frame", name="post"),
                box((x0, 0.5, 3), (x0 + 1, 1.5, 13), "#frame", name="foot")]
    for y in (2.2, 7.6, 13.0):
        els += [box((0, y, 6), (16, y + 1, 6.75), "#rubber", name="rail"),
                box((0, y, 9.25), (16, y + 1, 10), "#rubber", name="rail"),
                box((1, y - 0.5, 5.5), (15, y, 10.5), "#frame", name="shelf_brace")]
    machine_model("ball_rack", T, els)
    write_json("blockstates/ball_rack.json", facing_blockstate(rl("block/ball_rack")))
    write_json("models/item/ball_rack.json", {"parent": rl("block/ball_rack")})


def ball_station():
    T = {"particle": "block/machine/station_body", "body": "block/machine/station_body",
         "front": "block/machine/station_front", "steel": "block/machine/steel",
         "dark": "block/machine/metal_dark", "rubber": "block/machine/rubber",
         "screen": "block/machine/station_screen", "metal": "block/machine/metal_brushed"}
    els = [
        box((1, 0, 3), (15, 11, 15), {"south": "#front", "north": "#body", "east": "#body", "west": "#body",
                                      "up": "#body", "down": "#body"}, uv={"south": [0, 0, 16, 16]}, name="cabinet"),
        box((0, 11, 2), (16, 12, 16), "#steel", name="worktop"),
        box((6.5, 12, 2.5), (9.5, 30, 5.5), "#body", name="column"),
        box((5, 22, 3), (11, 28, 11), "#body", name="drill_head"),
        box((5.5, 28, 3.5), (10.5, 31, 8), "#dark", name="motor"),
        *cylinder(8, 9, 19.5, 22, 2, "#metal", name="chuck"),
        *cylinder(8, 9, 15.5, 19.5, 0.8, "#metal", name="bit"),
        box((11, 24.6, 6.5), (15, 25.4, 7.3), "#metal", rot=("z", -22.5, (11, 25, 7)), name="feed_handle"),
        box((14.3, 24, 6), (15.6, 26, 7.8), "#rubber", rot=("z", -22.5, (11, 25, 7)), name="feed_knob"),
        # ball cradle (vise jaws) - a ball sits at (8, 13.7, 9)
        box((5.4, 12, 8), (6.4, 14, 10), "#rubber", name="jaw"),
        box((9.6, 12, 8), (10.6, 14, 10), "#rubber", name="jaw"),
        box((7, 12, 6.4), (9, 14, 7.4), "#rubber", name="jaw"),
        box((7, 12, 10.6), (9, 14, 11.6), "#rubber", name="jaw"),
        # layout tablet
        box((11.5, 12, 12.5), (15.5, 15, 13), {"south": "#screen", "north": "#dark", "east": "#dark",
                                               "west": "#dark", "up": "#dark", "down": "#dark"},
            uv={"south": [0, 0, 16, 16]}, rot=("x", -22.5, (13.5, 12, 12.75)), light=10, name="tablet"),
    ]
    machine_model("ball_station", T, els)
    write_json("blockstates/ball_station.json", facing_blockstate(rl("block/ball_station")))
    write_json("models/item/ball_station.json", {"parent": rl("block/ball_station")})


def generate():
    materials()
    oil_machine()
    pinsetter()
    masking_unit(masking_designs())
    ball_return()
    scoring_monitor()
    ball_rack()
    ball_station()


if __name__ == "__main__":
    generate()
