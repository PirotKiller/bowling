"""Builds docs/bowling-guide.html: a single self-contained guide (images embedded).

    python tools/docs/build_guide.py
"""
import base64
import html
import io
import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
PREV = ROOT / "previews"
RECIPES = ROOT / "src" / "main" / "resources" / "data" / "bowling" / "recipes"
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "bowling"
OUT = ROOT / "docs" / "bowling-guide.html"


def img(path, width=None, quality=86, crop=False):
    im = Image.open(path).convert("RGBA")
    if crop:
        bbox = im.getbbox()
        if bbox:
            im = im.crop(bbox)
    if width and im.width > width:
        im = im.resize((width, round(im.height * width / im.width)), Image.LANCZOS)
    buf = io.BytesIO()
    im.save(buf, "WEBP", quality=quality, method=6)
    return "data:image/webp;base64," + base64.b64encode(buf.getvalue()).decode()


def px(path, scale):
    """Pixel-art image scaled up crisply."""
    im = Image.open(path).convert("RGBA")
    im = im.resize((im.width * scale, im.height * scale), Image.NEAREST)
    buf = io.BytesIO()
    im.save(buf, "PNG")
    return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()


def pretty(item):
    name = item.split(":", 1)[1].replace("_", " ")
    return name.title().replace("Of", "of")


# ------------------------------------------------------------------ data

BALLS = [
    ("motiv_jackal", "Motiv Jackal", "Red / black pearl reactive", 15, 9.0, 4.0),
    ("motiv_jackal_ghost", "Motiv Jackal Ghost", "Black / purple solid reactive", 15, 8.5, 3.5),
    ("motiv_jackal_onyx", "Motiv Jackal Onyx", "Black / gray / red solid", 15, 9.5, 3.0),
    ("motiv_apex_jackal", "Motiv Apex Jackal", "3-tone teal pearl", 15, 8.0, 6.0),
    ("storm_pitch_black", "Storm Pitch Black", "Solid black urethane", 15, 4.5, 2.5),
    ("storm_ice_black_white_gold", "Storm Ice", "Black / white / gold polyester", 15, 1.5, 9.0),
    ("storm_ice_ocean_blue_white", "Storm Ice", "Ocean blue / white polyester", 15, 1.5, 9.0),
    ("storm_ice_teal_silver_graphite", "Storm Ice", "Teal / silver / graphite polyester", 15, 1.5, 9.0),
    ("house_red", "House ball", "Red polyester", 8, 2.0, 8.5),
    ("house_orange", "House ball", "Orange polyester", 9, 2.0, 8.5),
    ("house_yellow", "House ball", "Yellow polyester", 10, 2.0, 8.5),
    ("house_green", "House ball", "Green polyester", 11, 2.0, 8.5),
    ("house_blue", "House ball", "Blue polyester", 12, 2.0, 8.5),
    ("house_purple", "House ball", "Purple polyester", 13, 2.0, 8.5),
    ("house_pink", "House ball", "Pink polyester", 14, 2.0, 8.5),
    ("house_black", "House ball", "Black polyester", 16, 2.0, 8.5),
]

PATTERNS = [
    ("house", "House Shot", 40, 22.0, 8.0, True, "Heavy oil in the middle, dry outside. Very forgiving: misses to the right hook back, misses left hold."),
    ("cheetah", "PBA Cheetah 33", 33, 25.43, 1.48, False, "Short and flat. The ball reads the lane early; play close to the gutter."),
    ("wolf", "PBA Wolf 33", 33, 21.73, 1.21, False, "Short and the flattest animal pattern: almost no help, accuracy rules."),
    ("bear", "PBA Bear 39", 39, 24.62, 2.10, False, "Medium length, fairly flat. Rewards a consistent line through the middle."),
    ("scorpion", "PBA Scorpion 42", 42, 28.90, 2.30, False, "Medium-long. Play a little deeper inside and let the ball finish."),
    ("shark", "PBA Shark 48", 48, 26.35, 2.50, True, "Long pattern: the ball skids far, so play straighter and further in."),
    ("us_open_2025_1", "2025 U.S. Open #1", 44, 30.43, 2.09, False, "Qualifying round 1 pattern. Long-ish and oily."),
    ("us_open_2025_2", "2025 U.S. Open #2", 37, 27.0, 1.30, True, "37 ft flat pattern (only the length was published)."),
    ("us_open_2025_3", "2025 U.S. Open #3", 52, 32.0, 1.22, False, "52 ft and nearly flat: one of the hardest conditions there is."),
    ("us_open_2025_4", "2025 U.S. Open #4", 41, 22.76, 1.57, False, "Match-play pattern, medium and flat."),
]

RECIPE_ORDER = [
    ("Lanes & gutters", ["maple_lane", "pine_lane", "synthetic_lane", "approach", "pin_deck", "gutter", "gutter_edge"]),
    ("Lane markings", ["foul_line", "approach_dots", "lane_dots", "lane_arrows", "range_finders", "pin_spots", "lane_boards"]),
    ("Equipment", ["bowling_ball", "bowling_pin", "oil_pattern_card"]),
    ("Machines & furniture", ["pinsetter", "masking_unit", "oil_machine", "ball_return", "scoring_monitor", "ball_rack", "ball_station"]),
]

NAMES = json.loads((ASSETS / "lang" / "en_us.json").read_text())


def item_name(key):
    return NAMES.get(f"block.bowling.{key}") or NAMES.get(f"item.bowling.{key}") or pretty("bowling:" + key)


def recipe_html(key):
    r = json.loads((RECIPES / f"{key}.json").read_text())
    count = r["result"].get("count", 1)
    cells = []
    if r["type"].endswith("shaped"):
        pat = [row.ljust(3) for row in r["pattern"]] + ["   "] * (3 - len(r["pattern"]))
        for row in pat[:3]:
            for ch in row[:3]:
                cells.append(pretty(r["key"][ch]["item"]) if ch != " " else "")
        kind = "Shaped"
    else:
        for ing in r["ingredients"]:
            cells.append(pretty(ing["item"]))
        cells += [""] * (9 - len(cells))
        kind = "Shapeless"
    grid = "".join(f'<div class="cell{" empty" if not c else ""}">{html.escape(c)}</div>' for c in cells)
    return (f'<div class="recipe"><div class="grid3">{grid}</div><div class="arrow">&rarr;</div>'
            f'<div class="result"><b>{html.escape(item_name(key))}</b><span>&times;{count}</span>'
            f'<small>{kind}</small></div></div>')


# ----------------------------------------------------------------- SVGs

def lane_svg():
    """Top-down plan of one lane (bowling north = up)."""
    B = 22                     # px per block
    x0, y0 = 92, 30
    rows = 27                  # 2 pit rows + 25 lane rows
    parts = [f'<svg viewBox="0 0 400 {y0 + rows * B + 40}" role="img" aria-label="Top-down plan of a lane">']
    parts.append('<defs><pattern id="wood" width="6" height="22" patternUnits="userSpaceOnUse">'
                 '<rect width="6" height="22" fill="#e2c495"/><rect x="5" width="1" height="22" fill="#c9a36f"/></pattern></defs>')
    for r in range(rows):
        y = y0 + r * B
        for c, kind in enumerate(("edge", "lane", "edge")):
            x = x0 + c * B
            if r < 2:
                fill = "#2a2a30"
            elif kind == "lane":
                fill = "#efe9dc" if r == 2 else "url(#wood)"
            else:
                fill = "#3b342d"
            parts.append(f'<rect x="{x}" y="{y}" width="{B}" height="{B}" fill="{fill}" stroke="#00000033"/>')
            if kind == "edge" and r >= 2:
                gx = x + (B - 6 if c == 0 else 0)
                parts.append(f'<rect x="{gx}" y="{y}" width="6" height="{B}" fill="#1d1f23"/>')
    lane_x = x0 + B
    # pinsetter footprint + pins on deck
    parts.append(f'<rect x="{lane_x - 11}" y="{y0 + 2 * B - 14}" width="{B + 22}" height="{B + 14}" fill="none" '
                 f'stroke="#e0b020" stroke-width="2" stroke-dasharray="4 3"/>')
    for i, (dx, dz) in enumerate([(0, 0), (-1, -1), (1, -1), (-2, -2), (0, -2), (2, -2), (-3, -3), (-1, -3), (1, -3), (3, -3)]):
        cx = lane_x + B / 2 + dx * 2.6
        cy = y0 + 2 * B + B * 0.85 + dz * 4.4
        parts.append(f'<circle cx="{cx:.1f}" cy="{cy:.1f}" r="1.6" fill="#c8102e"/>')

    def mark(row, label, color, y_off=0.5, line=True):
        y = y0 + row * B + B * y_off
        if line:
            parts.append(f'<line x1="{lane_x}" y1="{y}" x2="{lane_x + B}" y2="{y}" stroke="{color}" stroke-width="2.5"/>')
        parts.append(f'<line x1="{x0 + 3 * B + 4}" y1="{y}" x2="{x0 + 3 * B + 18}" y2="{y}" stroke="#8a8f99" stroke-dasharray="2 2"/>')
        parts.append(f'<text x="{x0 + 3 * B + 22}" y="{y + 4}" class="lbl">{label}</text>')

    foul_row = 2 + 19
    mark(0.5, "Pit — dig 2 deep", "#555", line=False)
    mark(2, "Pin deck + pinsetter", "#e0b020", y_off=0.6, line=False)
    mark(foul_row - 11, "Range finders", "#22170f")
    mark(foul_row - 4.5, "Arrows (15 ft)", "#22170f")
    mark(foul_row - 2, "Lane dots (7 ft)", "#22170f")
    mark(foul_row, "Foul line (19 from deck)", "#c03030", y_off=0.19)
    mark(foul_row + 4, "Approach dots", "#22170f")
    mark(rows - 1, "Approach — stand here", "#555", line=False)
    # labels on the left
    parts.append(f'<text x="{x0 - 8}" y="{y0 + 12 * B}" class="lbl" text-anchor="end">Gutter</text>')
    parts.append(f'<text x="{x0 - 8}" y="{y0 + 12 * B + 14}" class="lbl dim" text-anchor="end">(lane edge)</text>')
    parts.append(f'<text x="{x0 - 8}" y="{y0 + 20}" class="lbl" text-anchor="end">&uarr; pins (north)</text>')
    parts.append(f'<text x="{x0 - 8}" y="{y0 + rows * B - 4}" class="lbl" text-anchor="end">&darr; bowler</text>')
    parts.append(f'<text x="{x0 + 1.5 * B}" y="{y0 + rows * B + 22}" class="lbl" text-anchor="middle">1 block = 1 m</text>')
    parts.append("</svg>")
    return "".join(parts)


def section_svg():
    """Side view of the pin end: deck, pit, pinsetter, masking unit."""
    B = 46
    return f'''<svg viewBox="0 0 520 260" role="img" aria-label="Side view of the pin end">
  <text x="10" y="18" class="lbl dim">Side view (bowler on the right, looking left)</text>
  <!-- floor -->
  <rect x="{20 + 2 * B}" y="{170}" width="{6 * B}" height="{B}" fill="#c9a36f" stroke="#0003"/>
  <rect x="{20 + 2 * B}" y="{170}" width="{B}" height="{B}" fill="#efe9dc" stroke="#0003"/>
  <!-- pit -->
  <rect x="20" y="{170 + B - 92 + 46}" width="{2 * B}" height="{46}" fill="#3a3a40"/>
  <rect x="20" y="{170 - 0}" width="{2 * B}" height="{B}" fill="#1c1c22"/>
  <text x="{20 + B}" y="{170 + B / 2 + 4}" class="lbl light" text-anchor="middle">pit (2 deep)</text>
  <!-- pinsetter block -->
  <rect x="{20 + 2 * B}" y="{170 - B}" width="{B}" height="{B}" fill="none" stroke="#e0b020" stroke-width="2" stroke-dasharray="4 3"/>
  <rect x="{20 + 0.6 * B}" y="{170 - 2 * B}" width="{2.4 * B}" height="{0.6 * B}" fill="#4b5560"/>
  <rect x="{20 + 2.7 * B}" y="{170 - 2 * B + 6}" width="6" height="{B * 1.4}" fill="#8d939b"/>
  <g fill="#f4f3ee" stroke="#999">
    <rect x="{20 + 2 * B + 10}" y="{170 - 17}" width="5" height="17" rx="2"/>
    <rect x="{20 + 2 * B + 22}" y="{170 - 17}" width="5" height="17" rx="2"/>
    <rect x="{20 + 2 * B + 34}" y="{170 - 17}" width="5" height="17" rx="2"/>
  </g>
  <text x="{20 + 2.5 * B}" y="{170 - B - 6}" class="lbl" text-anchor="middle">Pinsetter</text>
  <!-- masking unit: 1 toward bowler, 1 up -->
  <rect x="{20 + 3 * B}" y="{170 - 2 * B}" width="{B}" height="{B}" fill="none" stroke="#3ff0ff" stroke-width="2" stroke-dasharray="4 3"/>
  <rect x="{20 + 3 * B + 4}" y="{170 - 2 * B + 6}" width="8" height="{B - 12}" fill="#16306b"/>
  <text x="{20 + 4.2 * B}" y="{170 - 1.6 * B}" class="lbl">Masking unit</text>
  <text x="{20 + 4.2 * B}" y="{170 - 1.6 * B + 14}" class="lbl dim">1 toward you, 1 up</text>
  <text x="{20 + 2.5 * B}" y="{170 + B + 18}" class="lbl dim" text-anchor="middle">pin deck</text>
  <text x="{20 + 5.5 * B}" y="{170 + B + 18}" class="lbl dim" text-anchor="middle">lane &rarr; foul line (19 blocks)</text>
</svg>'''


# ------------------------------------------------------------------ page

def build():
    hero = img(PREV / "scene_bowler_view.png", 820, crop=True)
    overview = img(PREV / "scene_overview.png", 760, crop=True)
    deck = img(PREV / "scene_pin_deck.png", 520, crop=True)
    lineup = img(PREV / "ball_lineup.png", 1200, crop=True)
    gui = img(PREV / "gui.png", 1100, crop=True)
    machines = {k: img(PREV / f"m_{k}.png", 260, crop=True) for k in
                ("pinsetter", "masking_unit_classic", "oil_machine", "ball_return", "scoring_monitor",
                 "ball_rack", "ball_station", "gutter", "pin")}
    icons = {b[0]: px(ASSETS / "textures" / "item" / "ball_icon" / f"{b[0]}.png", 3) for b in BALLS}
    cards = {p[0]: px(ASSETS / "textures" / "item" / "oil_pattern" / f"{p[0]}.png", 3) for p in PATTERNS}
    graphs = {p[0]: img(PREV / f"graph_{p[0]}.png", 384) for p in PATTERNS}
    decals = {d: px(ASSETS / "textures" / "item" / "decal" / f"{d}.png", 3) for d in
              ("foul_line", "approach_dots", "lane_dots", "lane_arrows", "range_finders", "pin_spots", "lane_boards")}

    ball_rows = "".join(
        f'<tr><td><img class="pix" src="{icons[i]}" alt=""></td><td><b>{n}</b><br><small>{c}</small></td>'
        f'<td>{w} lb</td><td><div class="bar"><span style="width:{h * 10}%"></span></div>{h:.1f}</td>'
        f'<td><div class="bar len"><span style="width:{l * 10}%"></span></div>{l:.1f}</td></tr>'
        for i, n, c, w, h, l in BALLS)
    pattern_cards = "".join(
        f'''<div class="pattern"><div class="phead"><img class="pix" src="{cards[i]}" alt="">
        <div><b>{n}</b>{' <span class="est">est.</span>' if est else ''}<br>
        <small>{ln} ft · {vol:.2f} mL · {rat:.2f}:1</small></div></div>
        <img class="graph" src="{graphs[i]}" alt="Oil graph for {n}"><p>{d}</p></div>'''
        for i, n, ln, vol, rat, est, d in PATTERNS)
    recipe_sections = "".join(
        f'<h3>{title}</h3><div class="recipes">{"".join(recipe_html(k) for k in keys)}</div>'
        for title, keys in RECIPE_ORDER)
    decal_rows = "".join(
        f'<div class="decal"><img class="pix" src="{decals[k]}" alt=""><div><b>{item_name(k)}</b><br><small>{t}</small></div></div>'
        for k, t in (("foul_line", "On the foul-line block (19 blocks from the deck)"),
                     ("approach_dots", "4 blocks behind the foul line"),
                     ("lane_dots", "2 blocks past the foul line"),
                     ("lane_arrows", "4–5 blocks past the foul line"),
                     ("range_finders", "Blocks 10–12 past the foul line (tile them)"),
                     ("pin_spots", "Already painted under the pinsetter"),
                     ("lane_boards", "Optional: makes plain planks look like 39 boards")))

    def card(key, title, text):
        return f'<div class="mcard"><img src="{machines[key]}" alt=""><div><h4>{title}</h4>{text}</div></div>'

    machine_cards = "".join([
        card("pinsetter", "Pinsetter", "<p>Defines the lane and runs the rack. Place it on top of the pin deck while looking down the lane. Right-click for the console: standing pins, scores, <b>New Game</b>, <b>Reset Pins</b>.</p>"),
        card("masking_unit_classic", "Masking Unit", "<p>The panel above the pins. One block toward you and one up from the pinsetter. Right-click to cycle <i>Classic, Cosmic, Retro, Strike</i>.</p>"),
        card("oil_machine", "Lane Conditioning Machine", "<p>Strips the lane and lays a real oil pattern as it walks to the pins (~14 s). See <a href='#oil'>Oil patterns</a>.</p>"),
        card("ball_return", "Ball Return", "<p>Your ball pops out of the hood ~3 s after it reaches the pit. Right-click empty-handed to grab the front ball, or with a ball to set it on the rail (holds 7).</p>"),
        card("scoring_monitor", "Scoring Monitor", "<p>Place it under a ceiling and it <b>hangs</b> (screen tilted down). Place it on the floor and it <b>stands</b> on a pole like a console. It turns to face the bowlers of the nearest lane, and right-clicking rotates it. It shows the two nearest lanes: pattern, last result, and up to 3 bowlers each with frame marks and running totals.</p>"),
        card("ball_rack", "Ball Rack", "<p>Holds 12 balls on 3 tiers. Right-click with a ball to store it, empty-handed to take one.</p>"),
        card("ball_station", "Pro Shop Ball Station", "<p>Re-cover and re-drill any ball: cover (skin), weight, hook and length. See <a href='#proshop'>Pro shop</a>.</p>"),
        card("gutter", "Gutters", "<p><b>Gutter (Lane Edge)</b> on the outside of a lane (auto-orients); <b>Gutter (Between Lanes)</b> shared by two neighbouring lanes.</p>"),
    ])

    page = TEMPLATE
    for k, v in {
        "{{HERO}}": hero, "{{OVERVIEW}}": overview, "{{DECK}}": deck, "{{LINEUP}}": lineup, "{{GUI}}": gui,
        "{{PIN}}": machines["pin"], "{{BALL_ROWS}}": ball_rows, "{{PATTERNS}}": pattern_cards,
        "{{RECIPES}}": recipe_sections, "{{LANE_SVG}}": lane_svg(), "{{SECTION_SVG}}": section_svg(),
        "{{DECALS}}": decal_rows, "{{MACHINES}}": machine_cards,
    }.items():
        page = page.replace(k, v)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(page, encoding="utf-8")
    print(f"wrote {OUT} ({OUT.stat().st_size / 1024:.0f} KB)")


TEMPLATE = (Path(__file__).parent / "guide_template.html").read_text(encoding="utf-8")

if __name__ == "__main__":
    build()
