"""Server data: block loot tables (drop themselves) and tool tags."""
import json

from util import MODID, ROOT

DATA = ROOT / "src" / "main" / "resources" / "data"

WOOD = ["maple_lane", "pine_lane", "synthetic_lane", "approach", "pin_deck", "gutter", "gutter_edge"]
DECALS = ["foul_line", "approach_dots", "lane_dots", "lane_arrows", "range_finders", "pin_spots", "lane_boards"]
MACHINES = ["pinsetter", "masking_unit", "oil_machine", "ball_return", "scoring_monitor", "ball_rack", "ball_station"]


def _write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def generate():
    for b in WOOD + DECALS + MACHINES:
        _write(DATA / MODID / "loot_tables" / "blocks" / f"{b}.json", {
            "type": "minecraft:block",
            "pools": [{
                "rolls": 1,
                "entries": [{"type": "minecraft:item", "name": f"{MODID}:{b}"}],
                "conditions": [{"condition": "minecraft:survives_explosion"}],
            }],
        })
    recipes()
    _write(DATA / "minecraft" / "tags" / "blocks" / "mineable" / "axe.json",
           {"replace": False, "values": [f"{MODID}:{b}" for b in WOOD + DECALS]})
    _write(DATA / "minecraft" / "tags" / "blocks" / "mineable" / "pickaxe.json",
           {"replace": False, "values": [f"{MODID}:{b}" for b in MACHINES]})


def _shaped(name, pattern, key, count=1):
    _write(DATA / MODID / "recipes" / f"{name}.json", {
        "type": "minecraft:crafting_shaped", "category": "misc", "pattern": pattern,
        "key": {k: {"item": v} for k, v in key.items()},
        "result": {"item": f"{MODID}:{name}", "count": count}})


def _shapeless(name, items, count=1, file=None):
    _write(DATA / MODID / "recipes" / f"{file or name}.json", {
        "type": "minecraft:crafting_shapeless", "category": "misc",
        "ingredients": [{"item": i} for i in items],
        "result": {"item": f"{MODID}:{name}", "count": count}})


def recipes():
    mc = lambda n: f"minecraft:{n}"  # noqa: E731
    for lane, plank in (("maple_lane", "birch_planks"), ("pine_lane", "spruce_planks"),
                        ("approach", "oak_planks")):
        _shapeless(lane, [mc(plank)] * 4 + [mc("honeycomb")], 4)
    _shapeless("synthetic_lane", [mc("birch_planks")] * 4 + [mc("honeycomb"), mc("quartz")], 4)
    _shapeless("pin_deck", [mc("birch_planks")] * 4 + [mc("honeycomb"), mc("bone_meal")], 4)
    _shaped("gutter", ["C C", "CCC"], {"C": mc("black_concrete")}, 4)
    _shaped("gutter_edge", ["C  ", "CCC"], {"C": mc("black_concrete")}, 4)
    for decal, extra in (("foul_line", None), ("approach_dots", "wheat_seeds"), ("lane_dots", "melon_seeds"),
                         ("lane_arrows", "arrow"), ("range_finders", "string"), ("pin_spots", "bone_meal")):
        _shapeless(decal, [mc("paper"), mc("black_dye")] + ([mc(extra)] if extra else []), 8)
    _shapeless("lane_boards", [mc("paper"), mc("brown_dye")], 8)
    _shaped("bowling_pin", ["B", "R", "B"], {"B": mc("birch_planks"), "R": mc("red_dye")}, 2)
    _shaped("bowling_ball", [" O ", "OSO", " O "], {"O": mc("black_concrete"), "S": mc("slime_ball")})
    _shapeless("oil_pattern_card", [mc("paper"), mc("blue_dye")])
    _shaped("pinsetter", ["III", "PRP", "IHI"], {"I": mc("iron_ingot"), "P": mc("piston"),
                                                  "R": mc("redstone_block"), "H": mc("hopper")})
    _shaped("masking_unit", ["WWW", "GTG"], {"W": mc("white_concrete"), "G": mc("glass_pane"), "T": mc("glowstone_dust")})
    _shaped("oil_machine", ["III", "BHB", "IRI"], {"I": mc("iron_ingot"), "B": mc("bucket"),
                                                    "H": mc("honeycomb"), "R": mc("redstone")})
    _shaped("ball_return", ["CCC", "I I", "III"], {"C": mc("blue_concrete"), "I": mc("iron_ingot")})
    _shaped("scoring_monitor", ["CCC", "GRG", "CCC"], {"C": mc("black_concrete"), "G": mc("glass_pane"),
                                                        "R": mc("redstone")})
    _shaped("ball_rack", ["I I", "III", "I I"], {"I": mc("iron_ingot")})
    _shaped("ball_station", ["III", " A ", "CCC"], {"I": mc("iron_ingot"), "A": mc("anvil"), "C": mc("smooth_stone")})


if __name__ == "__main__":
    generate()
