# Design spec

Shared by the HTML mockup (Phase 1) and the Android app (Phase 2).
The look borrows genre conventions only (beveled gradient windows, a pointing
cursor, menu commands). It copies no specific game's art, fonts, names or sounds.

## Palette

| Token | Hex | Use |
|---|---|---|
| ink | `#080820` | outlines, inset panels, launch screen |
| white | `#F8F8F8` | window border, primary text |
| steel | `#A8B0C8` | inner frames, bar borders |
| mist | `#D0D8F0` | secondary text (passes 4.5:1 on every window color) |
| gold | `#F8D030` | cursor-selected text, labels, XP bar |
| hp-green | `#40C060` | HP bar, level-progress bars |
| hp-red | `#E04040` | HP bar under 20% |
| sky | `#05061A` → `#1A2360` | background gradient |

Window colors (EQUIP), each a top-to-bottom gradient:

| Name | Top | Bottom |
|---|---|---|
| AZURE (default) | `#101850` | `#3048B8` |
| EMBER | `#3A0C12` | `#A8302C` |
| MOSS | `#0C2A16` | `#1F6A38` |
| DUSK | `#1C0C3A` | `#5E34A0` |
| SLATE | `#1A1E2C` | `#4A5470` |
| ROSE | `#3A0C2A` | `#9C2E68` |

Mist and white text reach 4.5:1 on every bottom color (checked by `PaletteTest`).

Sky (EQUIP > SKY > TIME follows the clock; NIGHT keeps a clear night). Each look blends into the
next over the 75 minutes before and after sunrise and sunset; the glow holds for the nearest 25.
Those are 6:30 and 18:30, or the real ones once WEATHER is on:

| Phase | Around | Sky top → mid → bottom | Extras |
|---|---|---|---|
| NIGHT | sunset to sunrise | `#05061A` → `#0B1038` → `#1A2360` | stars twinkle, the moon in its phase |
| DAWN | sunrise | `#1A2360` → `#6A4A8C` → `#F0905A` | faint stars, low orange sun |
| DAY | sunrise to sunset | `#2C64D8` → `#5C9CF0` → `#A8D8F8` | gold sun, no stars |
| DUSK | sunset | `#140C38` → `#5A2A6A` → `#E0603A` | some stars, low orange sun |

**Sun and moon** (`model/SkyClock.kt`): the sun crosses from the left horizon at sunrise to the
right one at sunset, then the moon does the same until sunrise. The top of the arc fits the
strip of sky between NEXT QUEST and the guide box.

**The moon's shape** (`model/Moon.kt`) is the real one, from the time alone: the angle between moon and sun,
by the largest terms of the moon's motion, good to about half a degree. It is not taken from the Hijri
date, which can be more than two days away from the moon itself. The light comes from 25° below
level, on the right while waxing and on the left while waning, as the northern half of the world
sees it. The dark side is a tenth lighter than the sky and hides the stars. The seas are `#D0C6A4`
on `#F0E8C8`.

**Weather** (EQUIP > WEATHER, `model/Weather.kt`; colors turn grey by the gloom):

| Kind | WMO codes | Gloom | In the sky |
|---|---|---|---|
| CLEAR (also without WEATHER) | 0, 1 | 0% | 4 clouds |
| CLOUDY | 2 | 12% | 7 clouds |
| OVERCAST | 3 | 75% | many clouds |
| FOG | 45, 48 | 60% | three rolling banks among the mountains |
| DRIZZLE | 51–57 | 60% | short, slow rain |
| RAIN | 61–67, 80–82 | 80% | slanted by the wind |
| SNOW | 71–77, 85, 86 | 60% | swaying flakes |
| STORM | 95–99 | 100% | heavy rain; one 16% white flash with a bolt, at least 8 s apart |

**Scenes** (EQUIP > SCENE, `ui/components/Lands.kt`). Three layers each, back to front:

| Name | Back (3dp a second) | Middle (8dp) | Front (18dp) |
|---|---|---|---|
| PEAKS (default) | ridge | ridge | ridge |
| SEA | islands on the horizon | water with the light of the sun or moon on it, a ship | waves with foam |
| DESERT | mesas | dunes, shaded on one side | dunes with cacti |
| FOREST | hills | small pines | tall pines |
| TOWN | hills | roofs that touch, a castle now and then (5dp) | houses, trees and a green |

Shapes come from their column alone, so the land has no end and never flickers. PEAKS uses the colors of the
sky table; the others have colors for noon and lean towards those of PEAKS at night, at dawn and dusk and
under grey skies. In TOWN the windows are lit (`#F8D070`) while it is less than 60% light. The back layer of the newer
lands is never under 58 blocks (174dp) high, so the sun and moon always have something to set behind.

**Lock screen** (EQUIP > LOCK SCREEN, `wallpaper/`): the same scenery with blocks 1.4 times as big (rounded to
whole screen pixels) and the land at its full height, as no windows cover it. No CRT filter. STILL is
one picture for the lock screen only. Its sky is a plain color for each row of blocks, and its land moves by screen pixels instead of dp.
LIVE aims for 20 steps a second while it is visible (10 in battery saver), and keeps its speed on phones that manage fewer; it is redrawn
once a minute with less motion, and rests while the 16-bit home screen hides it, but never on a locked phone.

**Movement** (`ui/components/SkyScene.kt`): about 20 steps a second, everything to the left, as if
travelling past. Parallax: the three layers of land scroll at 3, 8 and 18dp a second, back to front, and small,
middle and big clouds drift at 10, 14 and 18dp, faster in the wind. The sun, moon and stars don't
scroll. Clouds are always there, also with SKY on NIGHT. All of it rests with less motion.

**Window:** gradient fill, 2px white border, 6px radius, a 2px ink ring outside
and inside the border, and a hard drop shadow offset 4px right and 6px down.

## Type

- **Press Start 2P** (OFL): labels, names, numbers. 9, 10, 11, 14, 16 px.
- **VT323** (OFL): body text, lists, dialogue. 18–26 px.
- Both are bundled in the app (Phase 2); the mockup loads them from Google Fonts.
- **Pocket Naskh** (our own, `tools/font/`): Arabic, in joined Naskh letters. 16 pixels to the em, so beside Press
  Start 2P (8 pixels) it is set at twice the size and the pixels match. Upright strokes are 2 pixels wide and level
  ones 1, as in Press Start 2P. A line whose letters are mostly Arabic is read from the right.

## Home screen (portrait, 390×844 reference)

1. **Party** (top-left): 4 favorite apps (EQUIP > PARTY SIZE: 6 or 8). Each has a pixel icon portrait, a name, `LV n` and a level-progress bar, and a gold badge with its unread count. Six use short rows; eight (and six on its side) use two columns of tiles.
2. **Commands** (top-right): ITEMS · MAGIC · EQUIP · STATUS · CONFIG · PORTAL.
3. **GOLD**: unread notification count; tap for LETTERS. **TIME**: clock and date, and the Hijri date (`model/Hijri.kt`) when EQUIP > HIJRI DATE is on, for which the label gives way on short screens; tap to open the clock app.
4. **HUD**: HP = battery % (tap for the battery page), XP = steps today toward a goal (CONFIG > STEP GOAL).
5. **Next quest**: next calendar event; tap to open the calendar.
6. **Swipe-up hint** for ITEMS, over the sky (night, dawn, day or dusk; see Palette) and pixel mountains.
   **BARD** (the song that is playing, with previous / play / next) joins it here while a player is active; where there is room for only one, BARD takes the hint's place.
7. **Guide dialogue box**: typewriter text that greets, describes the selected app, and reports actions.

Command menus open as one large window over the top half; the dialogue box stays visible and describes what is selected.

## Interaction

- Tap moves the cursor (blip). Tapping the selected app launches it (boot jingle + wipe to a "NOW LOADING" screen). CONFIG can switch to single-tap launch.
- ITEMS: search ("FIND ITEM": name starts first, then later words, then initials, then anywhere; the keyboard's Go key uses the top match); select an app, then USE / EQUIP (join party, replacing the selected slot when full) / HIDE or SHOW / INFO (Android app details) / DROP (uninstall request). A `HID n` button lists hidden apps, dimmed.
- POUCHES: a row above the ITEMS list (beside the title when on its side): ALL, each pouch, + NEW, and EDIT for the open one. The row steps aside while searching.
- BACK closes a menu (cancel sound). Swipe up from home opens ITEMS; swipe down opens LETTERS, or Android's notification shade while GOLD is off or CONFIG > SWIPE DOWN is ANDROID.
- LETTERS (not in the command list): one inset panel per notification with the app's icon (a sealed envelope for senders outside ITEMS), its name in gold, age, title and two lines of text, in Android's order, then ONGOING. Tap unfolds (gold frame, full text, OPEN / REPLY / the notification's own buttons / DISMISS), a second tap opens; a sideways swipe dismisses. DISMISS ALL and ANDROID (the real shade) sit on top, or beside the title on its side. REPLY puts a text box on top, clear of the keyboard; BACK leaves the reply first.
- Double tap on the sky (not on a window) locks the phone, if CONFIG > DOUBLE TAP LOCK is on and the lock accessibility service is on.
- Long-press any app for a small window with USE / EQUIP (or REMOVE for party members) / HIDE or SHOW / INFO / DROP, and POUCH.
- Swipe left, or the PORTAL command, opens PORTAL; swipe right, Back or Home returns.

## Consent

Before Android is asked for any access (notifications, accessibility, location, activity, calendar), a window over the dimmed screen
says what it is for and where it goes (`model/Consent.kt`). NOT NOW and AGREE are equally wide; only AGREE is gold and only it
is a yes. Back and Home mean no, and touches beside the window do nothing. The text scrolls on small screens, the buttons don't.

## Settings

EQUIP is what the player sees (WINDOW COLOR, SCENE, SKY, LOCK SCREEN, SCREEN, HOME SCREEN); CONFIG is how the launcher
behaves (TOUCH, FEEL, GOALS, ABOUT). A new setting goes where its effect shows, under one of those headings.

- On or off: a pixel switch (gold when on), and the whole row flips it. Named choices: buttons of
  equal width, gold frame on the chosen one. Numbers: - and +.
- Choices and numbers go below the label where they would squeeze it (large text, narrow screens).
- While Pocket Quest is not the home app, a gold SET AS HOME APP button leads CONFIG; after that, ABOUT has it.
- A gold arrow shows while a menu has more to scroll to: on the window's frame for below, in the gap
  under the title for above. ITEMS has its A–Z strip instead.

## PORTAL

The one place that is not 16-bit: real widgets on the phone's wallpaper, in the system font
and (Android 12+) the phone's own colors. Only the 16-BIT button keeps the retro look, as the
way back. No blips in there; the warp sound plays on the way in and out.

- Grid: 4 columns (8 when 600dp or wider), rows of 84dp, gaps of 8dp. Widgets fill it in order,
  each in the first place it fits.
- Transition (`pixel/Mosaic.kt`), 11 steps of 55 ms: the 16-bit screen in blocks of 4, 8, 16 and
  32dp; the 32dp blocks turn over to the new screen in 4 scattered steps; then 16, 8 and 4dp.
  The new screen's 32 and 16dp blocks use the icon palette, the smaller ones their real colors.
  Reversed on the way back. Less motion swaps at once.

## Cursor and logo

The cursor is a white glove with a red cuff, 13×11 pixels of 2dp, that bobs by one of its pixels.
The logo is a potion on a 36×36 grid of 3dp blocks (the 108dp icon canvas), inside the 66dp circle
every launcher shows, over a night sky with mountains. `Sprites.potion` is the same potion at 16×16.

## Pixel icons

Mockup: hand-drawn 16×16 sprites with up to 5 colors each.
App (`pixel/PixelArt.kt`): render each real app icon at 108×108, area-average it
down to 18×18, snap every pixel to a shared 32-color palette (soft edges become
fully clear or fully opaque), pad to 20×20 and outline in ink. Drawn with
nearest-neighbor scaling; cached as PNG per app version.

## Sound

Generated square-wave sequences, no audio files:

| Name | Notes (Hz, seconds) |
|---|---|
| blip | 880 for 0.04 |
| select | 660 for 0.06, 990 for 0.09 |
| cancel | 520 for 0.06, 330 for 0.09 |
| cast | 784, 988, 1319 for 0.05 each, 1568 for 0.1 |
| boot | 523, 659, 784 for 0.08 each, 1047 for 0.18 |
| warp | 262 up to 1568 in 9 steps of 0.055, 2093 for 0.2 |
| unwarp | 1568 down to 330 in 8 steps of 0.055, 262 for 0.16 |

## CRT filter

Toggleable overlay: 1dp dark scanline every 3dp at 22% black, plus a radial
vignette to 50% black at the corners. The app draws it with a Compose Canvas on
every Android version (no shader needed).
