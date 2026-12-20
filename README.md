# Pocket Quest (working name)

A retro Android home-screen launcher styled after a 16-bit RPG pause menu.
Your favorite apps are your **party**, the app drawer is your **ITEMS** bag,
quick actions are **MAGIC**, and the phone's battery, steps and notifications
show up as **HP**, **XP** and **GOLD**.

<p>
<img src="docs/screenshots/01-home.png" width="200" alt="Home screen">
<img src="docs/screenshots/03-items.png" width="200" alt="ITEMS menu">
<img src="docs/screenshots/06-equip-ember.png" width="200" alt="EQUIP menu, Ember windows">
<img src="docs/screenshots/10-launching.png" width="200" alt="Launch screen">
</p>
<p>
<img src="docs/screenshots/24-home-day-slate.png" width="200" alt="Home screen by day, Slate windows">
<img src="docs/screenshots/28-party-eight.png" width="200" alt="A party of eight with unread badges">
<img src="docs/screenshots/22-items-hidden.png" width="200" alt="ITEMS showing hidden apps">
<img src="docs/screenshots/08-config.png" width="200" alt="CONFIG menu">
</p>

## Status

| Phase | What | State |
|---|---|---|
| 1 | Interactive HTML mockup | Done |
| 2 | Android app (Kotlin + Jetpack Compose) | First version done; tried on one phone |

## Install it on your phone

1. Get the APK: a signed build from the repository's **Releases** page (see
   [docs/RELEASING.md](docs/RELEASING.md) to make one), or the latest debug build from the
   **Actions** tab (latest green **Android** run > **pocket-quest-debug-apk**). Or build it
   yourself (below).
2. Open the APK on the phone and allow installing from that source.
3. Press Home. Android asks which home app to use: pick **Pocket Quest** (debug builds are
   called **Pocket Quest (debug)**).
   (Or open Pocket Quest, go to **CONFIG**, tap **SET AS HOME APP**.)

To go back to your old launcher, pick it again under Android Settings > Apps > Default apps > Home app.

### Turning on GOLD (notification access)

Tap the GOLD box. The GUIDE box explains each step; tap it to go on, and the last tap opens
Pocket Quest's own notification-access page.

On Android 13 and later the switch there may be greyed out, because Android locks
notification access for apps installed from a file. To unlock it: Settings > Apps >
Pocket Quest (App info) > three-dot menu (top right) > **Allow restricted settings**, then
tap GOLD again. That menu item only appears after you have tried the switch once.

Play Protect may also warn about or block the install, for the same reason: an app from a
file that asks for notification access. That is expected for a build that is not from the
Play Store.

### Turning on double tap to lock

CONFIG > DOUBLE TAP > LOCK. Android only lets a launcher lock the screen through an
accessibility service, so the GUIDE then walks you to Settings > Accessibility, where you
switch on **Pocket Quest double tap to lock** (often under Downloaded or Installed apps). The
service receives no events and cannot read the screen; it only locks the phone (Android 9+).
On Android 13 and later the switch may be greyed out for the same reason as GOLD's: use
**Allow restricted settings** in Pocket Quest's App info first.

## What it does

- **Party**: 4 favorite apps (or 6 or 8: CONFIG > PARTY) with pixel-art portraits and a level
  that grows the more you open them. A gold badge shows each one's unread notifications. Tap
  once to point at one, tap again to open it (CONFIG can switch to one tap). Hold for USE /
  REMOVE / HIDE / INFO / DROP.
- **ITEMS**: every app, with search and an A–Z strip (tap a letter or drag along it). Search
  puts names that start with what you typed first and also matches initials ("gm" finds Google
  Maps); the keyboard's Go key opens the top match. Pick an app, then USE, EQUIP (join the
  party), HIDE (keep it out of ITEMS; it stays installed), INFO (Android's app info) or DROP
  (Android's uninstall prompt). **HID n** shows hidden apps, where SHOW brings one back. Swipe
  up on the home screen to open it; the keyboard comes up ready (CONFIG > SEARCH > LIST to
  start on the list).
- **MAGIC**: LIGHT (flashlight), ALARM, SNAP (camera), SCRY (web search), SUMMON (dialer), and
  **PARTY SKILLS**: the app shortcuts of your party members (like "New message"), up to 4 each.
  Android only shares app shortcuts with the default home app, so they appear once Pocket Quest is it.
- **EQUIP**: window color (Azure, Ember, Moss, Dusk, Slate, Rose), sky (follows the time of day,
  or always night), CRT scanline filter, pixel or original icons.
- **STATUS**: HP, XP, GOLD and an adventure log of the last apps you opened.
- **CONFIG**: sound, haptics, one or two taps to open, motion, search keyboard, party size,
  double tap to lock, turn with the phone, step goal, set as home app.
- **Gestures**: swipe up for ITEMS, swipe down for the notification shade, and (when turned on)
  double tap the sky to lock the phone. Tap TIME for the clock app, HP for the battery page.
- **Less motion**: CONFIG > MOTION > LESS (or Android's "Remove animations", which AUTO follows)
  shows text at once and stops the blinking, bobbing, twinkling and the launch wipe.
- **Landscape**: on its side the home screen becomes three columns (party and dialogue, commands,
  HUD); menus open beside the party. CONFIG > ROTATE OFF keeps it upright.
- **HUD**: HP = battery, XP = steps today (toward CONFIG's step goal), GOLD = unread
  notifications, NEXT QUEST = your next calendar event. Each one is off until you tap it and allow access; the launcher works
  without any of them.
- **Sound**: square-wave chiptune blips generated in code (no audio files).

### Privacy

Nothing leaves the phone; the app has no internet permission. GOLD uses notification access
only to count unread notifications (in total, and per app for the badges on party members),
never to read them. The calendar is read only for the next
event's title and time.

### Known limits

- Tested on the JVM (rendered screens, input and ViewModel tests) and on one phone so far.
  Swipe down for the shade, double tap to lock and the unread badges have only been tested
  on the JVM so far.
- XP counts steps from the first time the launcher reads the step counter each day.
- App icons are pixelated automatically; very detailed icons can look rough. EQUIP > ICON STYLE > ORIG shows the originals.
- PARTY SKILLS shows shortcuts for party members only, not for every app.
- Text follows the phone's font size up to 1.3x normal. The home screen is one fixed screen of
  windows, so larger settings are held at 1.3x; at large sizes ITEMS switches to one column.
- Swipe down uses the same call other launchers use to open the notification shade; a phone
  that refuses it falls back to the double tap to lock service if that is on, and otherwise
  does nothing.
- Not yet: widgets.

## Build it

Needs JDK 17 or newer and the Android SDK (platform 36).

```
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # unit, screen and ViewModel tests
./gradlew lintDebug
./gradlew assembleRelease        # R8-shrunk; signed when a release key is set up
```

Debug builds install as **Pocket Quest (debug)**, beside the release build. Signing,
version numbers and tagged releases on GitHub are in [docs/RELEASING.md](docs/RELEASING.md).

The screen tests render every screen with Robolectric and save them to
`app/build/screenshots/`.

Versions are pinned to the Android Gradle plugin 8.13 line (Compose BOM 2025.12.01).
Newer Compose releases need plugin 9.1 and compileSdk 37. R8 is pinned to 9.6.3 in the root
`build.gradle.kts`, because the one bundled with plugin 8.13 can't read Kotlin 2.4 metadata.

## Project layout

```
app/src/main/java/com/pocketquest/launcher/
  MainActivity.kt          home activity; runs launches, intents and permission prompts
  LauncherViewModel.kt     all launcher behavior: taps, menus, party, messages, HUD
  model/                   UI state, events, leveling
  data/                    installed apps (LauncherApps), saved settings (DataStore)
  hud/                     battery, steps, GOLD notification counter, calendar, flashlight
  pixel/                   icon pixelation pipeline, hand-drawn sprites, icon cache
  audio/                   chiptune generator and player
  ui/                      Compose: theme, windows, home screen, menus
app/src/test/              unit tests, Robolectric screen and ViewModel tests
mockup/                    Phase 1 HTML mockup (open mockup/index.html)
docs/DESIGN.md             design spec
docs/RELEASING.md          release key, signed builds, tagged releases
licenses/                  font licenses (SIL OFL)
```
