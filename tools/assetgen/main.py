"""Regenerate every model and texture for the bowling mod.

    python tools/assetgen/main.py

Output: src/main/resources/assets/bowling/ (then run validate.py).
"""
import balls
import data
import gui
import lane
import machines
import pin
import teststructure
from util import write_json


def lang():
    names = {
        "item.bowling.bowling_ball": "Bowling Ball",
        "item.bowling.bowling_pin": "Bowling Pin",
        "item.bowling.oil_pattern_card": "Oil Pattern Card",
        "block.bowling.maple_lane": "Maple Lane",
        "block.bowling.pine_lane": "Pine Lane",
        "block.bowling.synthetic_lane": "Synthetic Lane",
        "block.bowling.pin_deck": "Pin Deck",
        "block.bowling.approach": "Approach",
        "block.bowling.gutter": "Gutter (Between Lanes)",
        "block.bowling.gutter_edge": "Gutter (Lane Edge)",
        "block.bowling.foul_line": "Foul Line Marking",
        "block.bowling.approach_dots": "Approach Dots",
        "block.bowling.lane_dots": "Lane Dots",
        "block.bowling.lane_arrows": "Lane Arrows",
        "block.bowling.range_finders": "Range Finders",
        "block.bowling.pin_spots": "Pin Spots",
        "block.bowling.lane_boards": "Lane Board Lines",
        "block.bowling.oil_machine": "Lane Conditioning Machine",
        "block.bowling.pinsetter": "Pinsetter",
        "block.bowling.masking_unit": "Masking Unit",
        "block.bowling.ball_return": "Ball Return",
        "block.bowling.scoring_monitor": "Scoring Monitor",
        "block.bowling.ball_rack": "Ball Rack",
        "block.bowling.ball_station": "Pro Shop Ball Station",
        "itemGroup.bowling": "Bowling",
    }
    pretty = {
        "motiv_jackal": "Motiv Jackal", "motiv_jackal_ghost": "Motiv Jackal Ghost",
        "motiv_jackal_onyx": "Motiv Jackal Onyx", "motiv_apex_jackal": "Motiv Apex Jackal",
        "storm_ice_black_white_gold": "Storm Ice (Black/White/Gold)",
        "storm_ice_ocean_blue_white": "Storm Ice (Ocean Blue/White)",
        "storm_ice_teal_silver_graphite": "Storm Ice (Teal/Silver/Graphite)",
        "storm_pitch_black": "Storm Pitch Black",
    }
    for s in balls.SKINS:
        sid = s["id"]
        names[f"skin.bowling.{sid}"] = pretty.get(sid, "House Ball (" + sid.split("_", 1)[1].title() + ")")
    for p in lane.OIL_PATTERNS:
        names[f"pattern.bowling.{p['id']}"] = p["name"]
    for d in machines.MASKING_DESIGNS:
        names[f"masking.bowling.{d}"] = d.title()
    write_json("lang/en_us.json", names)


def main():
    balls.generate()
    pin.generate()
    lane.generate()
    machines.generate()
    gui.generate()
    lang()
    data.generate()
    teststructure.generate()
    print("assets generated")


if __name__ == "__main__":
    main()
