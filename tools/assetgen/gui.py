"""GUI textures (vanilla-style 256x256 sheets) and the scoresheet HUD.

Layouts (all coordinates in GUI pixels; spare sprites live outside the panel):

oil_machine.png  panel 176x166
  graph screen  (8,18)  130x42  -> blit gui/oil_pattern/<id>.png (128x40) at (9,19)
  oil gauge     (148,18) 20x42  -> fill sprite (176,0) 18x40, draw bottom-up
  info box      (8,64)  160x34  -> pattern name / length / volume / ratio text
  progress bar  (8,102) 160x8   -> fill sprite (0,166) 158x6
  buttons       (8,116) / (64,116) / (120,116), 48x20 -> sprites (0,172) normal,
                (48,172) hover, (96,172) disabled; arrow glyphs (144,172) / (152,172) 8x8
ball_station.png panel 176x166 (with player inventory)
  ball preview  (8,17)  56x56, ball slot item position (35,55) inside the frame
  sliders       tracks at (72,22) (72,40) (72,58) 96x8 -> knob (176,0) 6x14, hover (182,0)
  skin arrows   (72,4)/(160,4) via sprites (188,0) (196,0) 8x8
  inventory     (8,84) 9x3, hotbar (8,142)
pinsetter.png    panel 176x166
  pin diagram   (8,18) 62x54 -> pin sprites (176,0) standing / (186,0) down / (196,0) highlighted 10x10
  score area    (74,18) 94x54, buttons row (8,78) like oil_machine
scoresheet.png   256x64 HUD: row 0 (y0-24) empty sheet, row 1 (y24-48) current-frame
                 highlights (18/27/40 wide), markers at y52: strike, spare, split, foul (7x7)
"""
import numpy as np

from lane import PIN_SPOTS
from util import bevel, hexc, paint, rect_mask, write_png

BG = "#c6c6c6"


def sheet():
    return np.zeros((256, 256, 4))


def panel(img, x, y, w, h):
    """Vanilla container background: black outline, white/grey bevel, #C6C6C6 fill."""
    H, W = img.shape[:2]
    paint(img, rect_mask(W, H, x + 1, y, x + w - 1, y + h), "#000000")
    paint(img, rect_mask(W, H, x, y + 1, x + w, y + h - 1), "#000000")
    paint(img, rect_mask(W, H, x + 1, y + 1, x + w - 1, y + h - 1), BG)
    bevel(img, x + 1, y + 1, x + w - 1, y + h - 1, "#ffffff", "#555555", width=2)
    paint(img, rect_mask(W, H, x + 3, y + 3, x + w - 3, y + h - 3), BG)
    # rounded outer corners
    for cx, cy in ((x + 1, y + 1), (x + w - 2, y + 1), (x + 1, y + h - 2), (x + w - 2, y + h - 2)):
        img[cy, cx] = [0, 0, 0, 1]
    return img


def recess(img, x, y, w, h, fill="#8b8b8b"):
    H, W = img.shape[:2]
    paint(img, rect_mask(W, H, x, y, x + w, y + h), fill)
    bevel(img, x, y, x + w, y + h, "#373737", "#ffffff")
    return img


def slot(img, x, y):
    return recess(img, x, y, 18, 18)


def button(img, x, y, w, h, state):
    H, W = img.shape[:2]
    fill = {"normal": "#6f6f6f", "hover": "#7e8cbf", "disabled": "#3a3a3a"}[state]
    paint(img, rect_mask(W, H, x, y, x + w, y + h), "#000000")
    paint(img, rect_mask(W, H, x + 1, y + 1, x + w - 1, y + h - 1), fill)
    if state != "disabled":
        bevel(img, x + 1, y + 1, x + w - 1, y + h - 1, "#aaaaaa" if state == "normal" else "#bccaff",
              "#4a4a4a" if state == "normal" else "#55608a")
    return img


def arrow(img, x, y, right=True, color="#ffffff"):
    for i in range(4):
        h0, h1 = 3 - i, 4 + i + 1
        col = x + (2 + i if right else 5 - i)
        img[y + h0:y + h1, col, :3] = hexc(color)
        img[y + h0:y + h1, col, 3] = 1
    return img


def inventory(img, x0=8, y0=84):
    for r in range(3):
        for c in range(9):
            slot(img, x0 - 1 + c * 18, y0 - 1 + r * 18)
    for c in range(9):
        slot(img, x0 - 1 + c * 18, y0 + 58 - 1)


def oil_machine_gui():
    img = sheet()
    panel(img, 0, 0, 176, 166)
    recess(img, 8, 18, 130, 42, "#0d1424")
    recess(img, 148, 18, 20, 42, "#2b2b2b")
    for y in range(22, 58, 6):                          # gauge ticks
        img[y, 165:167, :3] = hexc("#d0d0d0")
    recess(img, 8, 64, 160, 34, "#2a2f36")
    recess(img, 8, 102, 160, 8, "#2b2b2b")
    # sprites
    gauge = np.linspace(0, 1, 40)[:, None].repeat(18, 1)
    img[0:40, 176:194, :3] = hexc("#f2b530") * (0.75 + 0.25 * gauge[..., None])
    img[0:40, 176:194, 3] = 1
    img[0:40, 176, :3] *= 1.15
    img[0:40, 193, :3] *= 0.7
    img[166:172, 0:158, :3] = hexc("#2f8de0")
    img[166, 0:158, :3] = hexc("#7fc4ff")
    img[171, 0:158, :3] = hexc("#1a5a99")
    img[166:172, 0:158, 3] = 1
    for i, st in enumerate(("normal", "hover", "disabled")):
        button(img, i * 48, 172, 48, 20, st)
    arrow(img, 144, 172, right=False)
    arrow(img, 152, 172, right=True)
    return np.clip(img, 0, 1)


def ball_station_gui():
    img = sheet()
    panel(img, 0, 0, 176, 166)
    recess(img, 8, 17, 56, 56, "#1d2229")
    # soft spotlight behind the ball preview
    ys, xs = np.mgrid[0:56, 0:56]
    glow = np.exp(-(((xs - 28) ** 2 + (ys - 24) ** 2) / 300.0))
    img[18:72, 9:63, :3] = np.clip(img[18:72, 9:63, :3] + glow[1:55, 1:55, None] * 0.18, 0, 1)
    slot(img, 34, 54)
    for y in (22, 40, 58):
        recess(img, 72, y, 96, 8, "#3a3a3a")
        for k in range(1, 8):                           # tick marks
            img[y + 8: y + 10, 72 + k * 12, :3] = hexc("#7a7a7a")
            img[y + 8: y + 10, 72 + k * 12, 3] = 1
    # coloured scale hints: weight (grey), hook (blue->red), length (short->long green)
    img[24:28, 73:167, :3] = np.linspace(hexc("#6e6e6e"), hexc("#dcdcdc"), 94)[None]
    img[42:46, 73:167, :3] = np.linspace(hexc("#3a7bd5"), hexc("#e0413a"), 94)[None]
    img[60:64, 73:167, :3] = np.linspace(hexc("#2e8b57"), hexc("#bfe86a"), 94)[None]
    inventory(img)
    # sprites: slider knob + hover, skin arrows
    for i, (fill, hl) in enumerate((("#d8d8d8", "#ffffff"), ("#bccaff", "#e6ecff"))):
        x = 176 + i * 6
        img[0:14, x:x + 6, :3] = hexc(fill)
        img[0:14, x:x + 6, 3] = 1
        img[0, x:x + 6, :3] = hexc(hl)
        img[0:14, x, :3] = hexc(hl)
        img[13, x:x + 6, :3] = hexc("#555555")
        img[0:14, x + 5, :3] = hexc("#555555")
    arrow(img, 188, 0, right=False, color="#404040")
    arrow(img, 196, 0, right=True, color="#404040")
    return np.clip(img, 0, 1)


def pinsetter_gui():
    img = sheet()
    panel(img, 0, 0, 176, 166)
    recess(img, 8, 18, 62, 54, "#20262e")
    # faint pin-deck triangle guide
    for x, z in PIN_SPOTS:
        px = int(8 + 1 + (x - 0) / 16 * 58)
        py = int(18 + 1 + z / 16 * 50) - 6   # head pin at the bottom
        img[py + 1:py + 9, px - 4:px + 4, :3] = np.clip(img[py + 1:py + 9, px - 4:px + 4, :3] + 0.06, 0, 1)
    recess(img, 74, 18, 94, 54, "#0a1b3d")
    for i, st in enumerate(("normal", "hover", "disabled")):
        button(img, i * 48, 172, 48, 20, st)
    ys, xs = np.mgrid[0:10, 0:10] + 0.5
    d = np.hypot(xs - 5, ys - 5)
    for k, (fill, rim) in enumerate((("#f4f3ee", "#9a9a9a"), ("#3a3f46", "#22262b"), ("#ffd34a", "#b8860b"))):
        x0 = 176 + k * 10
        reg = img[0:10, x0:x0 + 10]
        reg[d < 4.6, :3] = hexc(rim)
        reg[d < 4.6, 3] = 1
        reg[d < 3.6, :3] = hexc(fill)
        if k == 0:
            reg[(np.abs(d - 1.4) < 0.5), :3] = hexc("#c8102e")   # neck stripe hint
    return np.clip(img, 0, 1)


def scoresheet():
    """HUD scoresheet: name 40px, frames 1-9 18px, 10th 27px, total 24px (253px)."""
    img = np.zeros((64, 256, 4))

    def sheet_row(y0, highlight=False):
        paint(img, rect_mask(256, 64, 0, y0, 253, y0 + 24), "#0b1730", 0.88)
        x = 0
        cells = [40] + [18] * 9 + [27, 24]
        for i, w in enumerate(cells):
            col = "#5fa8ff"
            paint(img, rect_mask(256, 64, x, y0, x + w + 1, y0 + 1), col)
            paint(img, rect_mask(256, 64, x, y0 + 23, x + w + 1, y0 + 24), col)
            paint(img, rect_mask(256, 64, x, y0, x + 1, y0 + 24), col)
            if 1 <= i <= 10:
                n = 2 if i < 10 else 3
                for b in range(n):
                    bx = x + w - (b + 1) * 8
                    paint(img, rect_mask(256, 64, bx, y0, bx + 1, y0 + 9), col)
                paint(img, rect_mask(256, 64, x + w - n * 8, y0 + 8, x + w, y0 + 9), col)
            x += w
        paint(img, rect_mask(256, 64, 253, y0, 254, y0 + 24), "#5fa8ff")

    sheet_row(0)
    # highlight overlays for the frame being bowled
    for x0, w in ((0, 18), (20, 27), (49, 40)):
        paint(img, rect_mask(256, 64, x0, 24, x0 + w + 1, 48), "#ffd34a", 0.18)
        bevel(img, x0, 24, x0 + w + 1, 48, "#ffd34a", "#ffd34a")
    # strike / spare / split / foul markers (7x7) for the small 8px ball boxes
    xm = 0
    for kind in ("strike", "spare", "split", "foul"):
        reg = np.zeros((7, 7, 4))
        yy, xx = np.mgrid[0:7, 0:7]
        if kind == "strike":
            m = (xx == yy) | (xx == 6 - yy)
            col = "#ffd34a"
        elif kind == "spare":
            m = (xx + yy == 6)
            col = "#7fffb0"
        elif kind == "split":
            m = (np.hypot(xx - 3, yy - 3) > 1.9) & (np.hypot(xx - 3, yy - 3) < 3.1)
            col = "#ff6b6b"
        else:
            m = (yy == 3) & (xx > 0) & (xx < 6)
            col = "#ff3b3b"
        reg[m, :3] = hexc(col)
        reg[m, 3] = 1
        img[52:59, xm:xm + 7] = reg
        xm += 8
    return np.clip(img, 0, 1)


def generate():
    write_png("textures/gui/oil_machine.png", oil_machine_gui())
    write_png("textures/gui/ball_station.png", ball_station_gui())
    write_png("textures/gui/pinsetter.png", pinsetter_gui())
    write_png("textures/gui/scoresheet.png", scoresheet())


if __name__ == "__main__":
    generate()
