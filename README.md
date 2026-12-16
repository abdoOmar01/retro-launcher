# Pocket Quest (working name)

A retro Android home-screen launcher styled after a 16-bit RPG pause menu.
Your favorite apps are your **party**, the app drawer is your **ITEMS** bag,
quick actions are **MAGIC**, and the phone's battery, steps and notifications
show up as **HP**, **XP** and **GOLD**.

## Status

| Phase | What | State |
|---|---|---|
| 1 | Interactive HTML mockup | Done, under review |
| 2 | Kotlin + Jetpack Compose launcher | Not started |

## Try the mockup

Open [`mockup/index.html`](mockup/index.html) in a browser (it is one
self-contained file). It is sized for a phone (390×844), so it also works
straight from a phone's browser.

- Tap a party member to move the cursor; tap it again to "launch" it.
- **ITEMS**: searchable app list. Select an app, then USE / EQUIP (add to party) / INFO / DROP.
- **MAGIC**: quick actions (flashlight, alarm, camera, note, favorite contact).
- **EQUIP**: window color (Azure, Ember, Moss, Dusk) and the CRT scanline filter.
- **STATUS**: HUD details and an adventure log of recent apps.
- **CONFIG**: sound, haptics, 1-tap or 2-tap launch, "set as home app".
- Chiptune blips play after your first tap (Web Audio square waves, no audio files).

## Layout

```
mockup/
  index.html               generated standalone mockup (do not edit)
  design/Main.dc.html      design source, the same file as the design canvas
  design/canvas.json       canvas layout
  tools/dc-runtime.js      small runtime that renders the design outside the canvas
  tools/build_standalone.py  rebuilds index.html from the design source
docs/
  DESIGN.md                design spec shared by the mockup and the Android app
```

After editing `mockup/design/Main.dc.html`, rebuild with:

```
python3 mockup/tools/build_standalone.py
```
