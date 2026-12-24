#!/usr/bin/env python3
"""Makes Google Play's pictures from the screens the tests render.

    ./gradlew testDebugUnitTest
    pip install pillow
    python3 store/build.py
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
SCREENS = ROOT / "app/build/screenshots"
FONTS = ROOT / "app/src/main/res/font"
OUT = ROOT / "store"

# In the order Google Play shows them.
SHOTS = [
    ("28-party-eight", "1-party"),
    ("121-home-sea", "2-sea"),
    ("03-items", "3-items"),
    ("61-letters-unfolded", "4-letters"),
    ("06-equip-ember", "5-equip"),
    ("84-weather-rain", "6-rain"),
    ("45-pouch", "7-pouches"),
    ("07-status", "8-status"),
]

INK, WHITE, GOLD = (8, 8, 32), (248, 248, 248), (248, 208, 48)


def screenshots():
    for name, to in SHOTS:
        shot = Image.open(SCREENS / f"{name}.png").convert("RGB")
        assert 320 <= min(shot.size) and max(shot.size) <= 3840 and max(shot.size) <= 2.3 * min(shot.size), name
        shot.save(OUT / f"screenshot-{to}.png", optimize=True)


def icon():
    # The first of the three is the whole icon at 4 pixels to the dp. Play shows a square and rounds it itself.
    whole = Image.open(SCREENS / "00-icon.png").convert("RGB").crop((0, 0, 432, 432))
    # The middle 72 of 108dp, as on a phone: 288 pixels in blocks of 12, so 512 has blocks of 21 and a third.
    middle = whole.crop((72, 72, 360, 360))
    sharp = middle.resize((1536, 1536), Image.Resampling.NEAREST).resize((512, 512), Image.Resampling.BOX)
    sharp.convert("RGBA").save(OUT / "icon-512.png", optimize=True)


def feature_graphic():
    art = Image.open(SCREENS / "133-store-backdrop.png").convert("RGB")
    assert art.size == (1024, 500)
    draw = ImageDraw.Draw(art)
    # A window like the app's, over the sky and clear of the edges, which Play may cut off.
    left, top, right, bottom = 132, 66, 892, 322
    draw.rounded_rectangle((left + 6, top + 9, right + 6, bottom + 9), 12, fill=INK)
    draw.rounded_rectangle((left - 4, top - 4, right + 4, bottom + 4), 12, fill=INK)
    draw.rounded_rectangle((left, top, right, bottom), 9, fill=WHITE)
    draw.rounded_rectangle((left + 4, top + 4, right - 4, bottom - 4), 7, fill=INK)
    for y in range(top + 8, bottom - 7):
        down = (y - top - 8) / (bottom - top - 16)
        draw.line((left + 8, y, right - 8, y), fill=tuple(round(a + (b - a) * down) for a, b in zip((16, 24, 80), (48, 72, 184))))
    potion = Image.open(SCREENS / "00-icon.png").convert("RGBA").crop((432, 0, 864, 432))
    potion = potion.crop(potion.getbbox())
    art.paste(potion, (left + 118 - potion.width // 2, (top + bottom - potion.height) // 2), potion)
    title = ImageFont.truetype(FONTS / "press_start_2p.ttf", 40)
    line = ImageFont.truetype(FONTS / "vt323.ttf", 36)
    x = left + 230
    for dx, color in ((4, INK), (0, WHITE)):
        draw.text((x + dx, top + 80 + dx), "POCKET QUEST", font=title, fill=color)
    draw.text((x, top + 140), "Your home screen as an RPG menu", font=line, fill=GOLD)
    art.save(OUT / "feature-graphic.png", optimize=True)


if __name__ == "__main__":
    screenshots()
    icon()
    feature_graphic()
