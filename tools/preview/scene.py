"""Compose a little bowling-alley scene from the generated models to check that
everything lines up at real scale. Writes previews/scene_*.png."""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

from render import model_triangles, render

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "assetgen"))
from lane import PIN_SPOTS  # noqa: E402
from pin import PIN_BASE_Y  # noqa: E402

OUT = Path(__file__).resolve().parents[2] / "previews"


def place(loc, bx, by, bz, rot=0, offset=(0, 0, 0)):
    """Model at block (bx,by,bz) with blockstate-style y rotation (clockwise)."""
    tris = []
    for pts, uv, tex in model_triangles(loc):
        p = pts.copy() + np.array(offset, float)
        for _ in range(rot // 90):
            # +90 blockstate rotation turns north -> east: (x, z) -> (16 - z, x)
            p = np.stack([16 - p[:, 2], p[:, 1], p[:, 0]], -1)
        p = p + np.array([bx, by, bz], float) * 16
        tris.append((p, uv, tex))
    return tris


def lane_scene(lanes=2, length=7, with_parts=True):
    tris = []
    for li in range(lanes):
        x = li * 2
        for z in range(length):
            floor = "bowling:block/pin_deck" if z == 0 else "bowling:block/maple_lane"
            tris += place(floor, x, -1, z)
            if li == 0:
                tris += place("bowling:block/gutter_edge", x - 1, -1, z, rot=180)
            tris += place("bowling:block/gutter" if li < lanes - 1 else "bowling:block/gutter_edge", x + 1, -1, z)
        tris += place("bowling:block/lane_arrows", x, 0, length - 2)
        tris += place("bowling:block/foul_line", x, 0, length - 1)
        tris += place("bowling:block/pinsetter", x, 0, 0)
        tris += place(f"bowling:block/masking_unit/{['classic', 'cosmic'][li % 2]}", x, 1, 1)
        if with_parts:
            tris += place("bowling:block/pinsetter/sweep", x, 0, 0, offset=(0, 12, 0))
            tris += place("bowling:block/pinsetter/table", x, 0, 0, offset=(0, 13, 0))
        for px, pz in PIN_SPOTS:
            off = (px - 8, -PIN_BASE_Y * 16, pz - 8)
            tris += place("bowling:item/bowling_pin", x, 0, 0, offset=off)
    return tris


if __name__ == "__main__":
    OUT.mkdir(exist_ok=True)
    tris = lane_scene()
    # bowler's eye view from the approach, and an overview
    render(tris, size=900, yaw=10, pitch=12, bg=(25, 25, 30, 255)).save(OUT / "scene_bowler_view.png")
    render(tris, size=900, yaw=-35, pitch=32, bg=(25, 25, 30, 255)).save(OUT / "scene_overview.png")
    pins = []
    for px, pz in PIN_SPOTS:
        pins += place("bowling:item/bowling_pin", 0, 0, 0, offset=(px - 8, -PIN_BASE_Y * 16, pz - 8))
    pins += place("bowling:block/pin_deck", 0, -1, 0)
    pins += place("bowling:item/ball/motiv_jackal", 0, 0, 1, offset=(0, -8 + 1.736, -4))
    render(pins, size=700, yaw=20, pitch=22, bg=(25, 25, 30, 255)).save(OUT / "scene_pin_deck.png")
