<p align="center">
<img src="docs/banner.png" alt="Pocket Quest: your home screen, as a 16-bit RPG pause menu">
</p>

<p align="center">
<a href="https://github.com/abdoOmar01/retro-launcher/releases/latest"><img src="https://img.shields.io/github/v/release/abdoOmar01/retro-launcher?label=release&color=F8D030" alt="Latest release"></a>
<img src="https://img.shields.io/badge/Android-8.0%2B-40C060" alt="Android 8.0 or newer">
<a href="https://github.com/abdoOmar01/retro-launcher/actions/workflows/android.yml"><img src="https://github.com/abdoOmar01/retro-launcher/actions/workflows/android.yml/badge.svg?branch=main" alt="Build status"></a>
</p>

# Pocket Quest

An Android home-screen launcher that turns your phone into a 16-bit RPG pause menu.
Your favorite apps are your **party**, the app drawer is your **ITEMS** bag, quick actions
are **MAGIC**, and battery, steps and notifications show up as **HP**, **XP** and **GOLD**.

**[Download the latest APK](https://github.com/abdoOmar01/retro-launcher/releases/latest)** · [How to install](#install)

## Screenshots

<table>
<tr>
<td align="center" width="33%"><img src="docs/screenshots/28-party-eight.png" alt="A party of eight apps with levels and unread badges"><br><b>PARTY</b></td>
<td align="center" width="33%"><img src="docs/screenshots/03-items.png" alt="ITEMS: every app, with search and an A to Z strip"><br><b>ITEMS</b></td>
<td align="center" width="33%"><img src="docs/screenshots/15-magic-skills.png" alt="MAGIC: quick actions and app shortcuts"><br><b>MAGIC</b></td>
</tr>
<tr>
<td align="center" width="33%"><img src="docs/screenshots/06-equip-ember.png" alt="EQUIP: window colors, sky, icon style and home screen"><br><b>EQUIP</b></td>
<td align="center" width="33%"><img src="docs/screenshots/07-status.png" alt="STATUS: battery, steps, unread count and recent apps"><br><b>STATUS</b></td>
<td align="center" width="33%"><img src="docs/screenshots/08-config.png" alt="CONFIG: touch, sound, motion and more"><br><b>CONFIG</b></td>
</tr>
<tr>
<td align="center" width="33%"><img src="docs/screenshots/51-portal.png" alt="PORTAL: full-color Android widgets on the phone's wallpaper"><br><b>PORTAL</b> (sample widgets)</td>
<td align="center" width="33%"><img src="docs/screenshots/40-bard.png" alt="BARD: the song that is playing, with its buttons, on the home screen"><br><b>BARD</b></td>
<td align="center" width="33%"><img src="docs/screenshots/45-pouch.png" alt="POUCHES: a folder of travel apps in ITEMS"><br><b>POUCHES</b></td>
</tr>
<tr>
<td align="center" width="33%"><img src="docs/screenshots/61-letters.png" alt="LETTERS: notifications in 16-bit style, one unfolded with its buttons"><br><b>LETTERS</b></td>
<td align="center" width="33%"><img src="docs/screenshots/70-sky-sunrise.png" alt="The home screen at sunrise, the sun coming up from behind the mountains"><br><b>SUNRISE</b></td>
<td align="center" width="33%"><img src="docs/screenshots/84-weather-rain.png" alt="The home screen on a rainy afternoon"><br><b>WEATHER</b></td>
</tr>
<tr>
<td align="center" width="33%"><img src="docs/screenshots/121-home-sea.png" alt="The home screen by the sea at sunset, with a sailing ship"><br><b>SCENE: SEA</b></td>
<td align="center" width="33%"><img src="docs/screenshots/122-home-desert.png" alt="The home screen in the desert, with mesas, dunes and cacti"><br><b>SCENE: DESERT</b></td>
<td align="center" width="33%"><img src="docs/screenshots/130-lock-town-night.png" alt="The lock screen wallpaper: a town at night under the moon"><br><b>LOCK SCREEN</b> wallpaper</td>
</tr>
<tr>
<td align="center" width="33%"><img src="docs/screenshots/140-arabic-party.png" alt="The party with Arabic app names in pixel letters"><br><b>ARABIC</b> names</td>
<td align="center" width="33%"><img src="docs/screenshots/145-arabic-letters.png" alt="An Arabic notification in LETTERS"><br><b>ARABIC</b> letters</td>
</tr>
</table>

The moon in the sky has the shape of the real one that night:

<img src="docs/screenshots/76-moon-phases.png" alt="The moon from new to full and back, in pixels">

It works on its side too:

<img src="docs/screenshots/19-landscape.png" alt="The home screen in landscape, in three columns">

## Features

- **Apps that level up**: party members gain levels the more you open them.
- **A home screen that is a HUD**: battery, steps, unread notifications and your next
  calendar event. Each one is optional.
- **A portal to full color**: swipe left and the 16-bit world breaks into pixels and resolves
  into your real Android widgets, on your own wallpaper.
- **Notifications in 16-bit style**: swipe down to read, answer and dismiss them as letters.
- **Music controls**: a bard shows the song that is playing.
- **Pouches**: folders for your apps.
- **Fast app search**: swipe up and type; initials work too ("gm" finds Google Maps).
- **Your colors**: six window colors, an optional CRT filter, and pixel or original icons.
- **Five scenes**: peaks, sea, desert, forest and town, behind your windows and, if you like, on your lock screen.
- **A living sky**: the sun crosses the sky by day and the moon, in its real phase, by night, while clouds and
  three layers of land drift past, the near ones fastest. Turn on the weather and your real
  clouds, rain, snow, fog and storms roll in.
- **A Hijri date**, if you want one, under the ordinary date.
- **Arabic in pixels**: Arabic names and messages have a pixel font of their own, drawn for this app.
- **Chiptune sounds**, generated in code. They can be turned off.
- **Private**: nothing goes online unless you turn on the weather, which sends only your rough location.

<details>
<summary><b>Everything it does, menu by menu</b></summary>

- **Party**: 4 favorite apps (or 6 or 8: EQUIP > PARTY SIZE) with pixel-art portraits and a level
  that grows the more you open them. A gold badge shows each one's unread notifications. Tap
  once to point at one, tap again to open it (CONFIG can switch to one tap). Hold for USE /
  REMOVE / HIDE / INFO / DROP.
- **ITEMS**: every app, with search and an A–Z strip (tap a letter or drag along it). Search
  puts names that start with what you typed first and also matches initials ("gm" finds Google
  Maps); the keyboard's Go key opens the top match. Pick an app, then USE, EQUIP (join the
  party), HIDE (keep it out of ITEMS; it stays installed), INFO (Android's app info) or DROP
  (Android's uninstall prompt). **HID n** shows hidden apps, where SHOW brings one back. Swipe
  up on the home screen to open it; the keyboard comes up ready (CONFIG > ITEMS OPENS >
  LIST to start on the list).
- **POUCHES**: folders in ITEMS. **+ NEW** makes one; hold an app and tap POUCH to put it in or
  take it out. An app can be in several pouches and always stays in ALL. EDIT renames or deletes
  the open pouch. Search looks through everything.
- **MAGIC**: LIGHT (flashlight), ALARM, SNAP (camera), SCRY (web search), SUMMON (dialer), and
  **PARTY SKILLS**: the app shortcuts of your party members (like "New message"), up to 4 each.
  Android only shares app shortcuts with the default home app, so they appear once Pocket Quest is it.
- **EQUIP** is what you see: window color (Azure, Ember, Moss, Dusk, Slate, Rose), scene, sky (follows the
  time of day, or always night; it names the moon's phase too), weather (off until you turn it on),
  lock screen wallpaper, CRT scanline filter, pixel or original icons, party size, BARD and the Hijri date.
- **SCENE** (EQUIP): PEAKS, SEA, DESERT, FOREST or TOWN. Each keeps the sun, the moon, the clouds and the weather.
- **LOCK SCREEN** (EQUIP): your scene as the wallpaper behind Android's own clock and notifications. **STILL** puts a
  picture of it there, as the sky looks now; tap it again for a new one. **LIVE** opens Android's preview of a live
  wallpaper that follows your scene, the time of day and the weather. Once it has been on screen, the line under
  WALLPAPER says how it went, such as why it stands still.
- **STATUS**: HP, XP, GOLD and an adventure log of the last apps you opened.
- **CONFIG** is how it behaves: one or two taps to open, what a swipe down opens, double tap to
  lock, how ITEMS opens, sound, haptics, motion, turn with the phone, step goal, home app and version.
- **HIJRI DATE** (EQUIP, off at first): today in Android's Umm al-Qura calendar, in the TIME window. **HIJRI DAY**
  moves it up to two days either way, for places where the month starts by sighting the moon.
- **PORTAL**: a full-color screen for other apps' widgets, on your wallpaper. **Add widget** lists
  them by app; Android asks once whether Pocket Quest may show them. Hold a widget to resize,
  move, set up or remove it. Swipe right, 16-BIT, Back or Home returns.
- **BARD**: the song that is playing, with previous, play and next; tap it to open the player.
  It uses the same access as GOLD. Shown on the home screen where there is room, and in STATUS.
- **LETTERS**: your notifications, once GOLD is on. Swipe down on the home screen or tap GOLD. Tap
  a letter to unfold it, tap again to open it; hold unfolds it too. Unfolded, it has OPEN, REPLY
  (for messages), the notification's own buttons and DISMISS; swiping it sideways also dismisses
  it. Ongoing ones (navigation, downloads) are listed last. **ANDROID** opens the phone's own
  shade, with Wi-Fi and the rest. CONFIG > SWIPE DOWN > ANDROID gives the swipe back to it.
- **Gestures**: swipe up for ITEMS, swipe left for PORTAL, swipe down for LETTERS (or, while GOLD is off, Android's notification shade), and (when turned on)
  double tap the sky to lock the phone. Tap TIME for the clock app, HP for the battery page.
- **Less motion**: CONFIG > MOTION > LESS (or Android's "Remove animations", which AUTO follows)
  shows text at once and stops the blinking, bobbing, twinkling, the moving scenery, the launch
  wipe and PORTAL's pixels.
- **Landscape**: on its side the home screen becomes three columns (party and dialogue, commands,
  HUD); menus open beside the party. Turning CONFIG > ROTATE off keeps it upright.
- **HUD**: HP = battery, XP = steps today (toward CONFIG's step goal), GOLD = unread
  notifications, NEXT QUEST = your next calendar event. Each one is off until you tap it and allow access; the launcher works
  without any of them.
- **Sound**: square-wave chiptune blips generated in code (no audio files).

</details>

## Install

Needs Android 8.0 or newer.

1. On your phone, open the **[latest release](https://github.com/abdoOmar01/retro-launcher/releases/latest)** and
   download the `.apk` file.
2. Open it and allow installing from that source if Android asks. Play Protect may warn about
   it or block it, because it is an app from a file that asks for notification access. That is
   expected for a build that is not from the Play Store.
3. Press Home and pick **Pocket Quest**. (Or open Pocket Quest, go to **CONFIG**, tap
   **SET AS HOME APP**.)

To go back to your old launcher, pick it again under Android Settings > Apps > Default apps >
Home app.

<details>
<summary><b>Turning on GOLD (notification access)</b></summary>

Tap the GOLD box. A window says what the access is for; tap **AGREE** to go on. The GUIDE box then explains
the steps, and its last tap opens Pocket Quest's own notification-access page.

On Android 13 and later the switch there may be greyed out, because Android locks
notification access for apps installed from a file. To unlock it: Settings > Apps >
Pocket Quest (App info) > three-dot menu (top right) > **Allow restricted settings**, then
tap GOLD again. That menu item only appears after you have tried the switch once.

</details>

<details>
<summary><b>Turning on double tap to lock</b></summary>

Turn on CONFIG > DOUBLE TAP LOCK. Android only lets a launcher lock the screen through an
accessibility service, so a window explains that first, and after **AGREE** the GUIDE walks you to Settings > Accessibility, where you
switch on **Pocket Quest double tap to lock** (often under Downloaded or Installed apps). The
service receives no events and cannot read the screen; it only locks the phone (Android 9+).
On Android 13 and later the switch may be greyed out for the same reason as GOLD's: use
**Allow restricted settings** in Pocket Quest's App info first.

</details>

<details>
<summary><b>Trying the newest debug build</b></summary>

Every push builds a debug APK: open the latest green **Android** run in the
[Actions tab](https://github.com/abdoOmar01/retro-launcher/actions/workflows/android.yml) and download
**pocket-quest-debug-apk** (you need to be signed in to GitHub). It installs as
**Pocket Quest (debug)**, beside the release build.

</details>

## Privacy

The full [privacy policy](https://abdoomar01.github.io/retro-launcher/privacy.html) is also under CONFIG > ABOUT. Before each
access the app says what it is for and asks you to agree.

Pocket Quest goes online for one thing only: the weather, which is off until you turn it on in
EQUIP > WEATHER. While it is on and the home screen or the LIVE wallpaper is showing, it asks
[Open-Meteo](https://open-meteo.com) for the weather about every half hour. That request carries
your approximate location, rounded to about 10 km, and no account, name or device id; like any
website, Open-Meteo also sees your IP address. That rounded location is kept on the phone with the
last report (the weather and the times of sunrise and sunset), so the weather goes on for the last known
place while the phone's location is off. Turning WEATHER off deletes both. If you take the location
permission away, nothing is asked. Android's own backup, if you use it, includes the launcher's settings and these.

Nothing else leaves the phone. GOLD uses notification access
to count unread notifications (in total, and per app for the badges on party members).
LETTERS uses it to show them: what they say is read only while that window is open, kept in
memory until it closes, and never stored. A reply goes to the app that sent the notification,
which delivers it. BARD uses the same access to show the title and artist of the song that is
playing, which are not stored. Widgets belong to their own apps, and those may go online. The
calendar is read only for the next
event's title and time.

## Known limits

- Tested on the JVM (rendered screens, input and ViewModel tests) and on one phone so far.
  Swipe down for the shade, double tap to lock and the unread badges have only been tested
  on the JVM so far.
- How much battery the moving scenery uses has not been measured yet, on the home screen or as a live wallpaper.
  The live wallpaper moves only while it can be seen, and in half as many steps in battery saver.
- Android doesn't let apps replace the lock screen itself, only its wallpaper. On the first phone LIVE was
  tried on (a Tecno) it moves since 0.8.0, but only about three times a second; 0.9.0 has fixes for that which have not been confirmed there
  yet. The line under WALLPAPER says how often it moved. Some makers' lock screens don't show other apps' live wallpapers; STILL is for those.
- Before Android 14 a live wallpaper is always the home screen's too, so LIVE also shows behind PORTAL's widgets.
- STILL doesn't change with the time of day, the weather or a new scene until you tap it again.
- The moon's phase is the real one, drawn as the northern half of the world sees it. Its path is not: it is up from
  sunset to sunrise every night, so there is always one to see.
- The Hijri date changes at midnight, not at sunset.
- Without WEATHER the sun rises at 6:30 and sets at 18:30 everywhere.
- XP counts steps from the first time the launcher reads the step counter each day.
- App icons are pixelated automatically; very detailed icons can look rough. EQUIP > ICON STYLE > ORIGINAL shows the originals.
- PARTY SKILLS shows shortcuts for party members only, not for every app.
- Text follows the phone's font size up to 1.3x normal. The home screen is one fixed screen of
  windows, so larger settings are held at 1.3x; at large sizes ITEMS switches to one column.
- Android doesn't let apps restyle its notification shade. LETTERS is a window of the launcher:
  a swipe from the very top edge, or inside another app, still opens Android's shade, and
  pop-up notifications keep Android's look.
- LETTERS shows text only, no pictures or custom layouts. Android 15 and later may hide
  sensitive text, such as login codes, from it. Characters the pixel fonts lack appear in the
  phone's font; so does Arabic script with letters that only other languages use, such as Urdu's.
- Opening Android's shade uses the same call other launchers use to open the notification shade; a phone
  that refuses it falls back to the double tap to lock service if that is on, and otherwise
  does nothing.
- PORTAL's widgets keep their own look; they are not pixelated, because small text would become
  unreadable. Moving them is by buttons, not by dragging.
- Android doesn't let apps read the wallpaper, so in PORTAL's opening it is uncovered block by
  block instead of being pixelated itself.
- On short screens with large text BARD only shows in STATUS.

## Build it yourself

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

<details>
<summary><b>Project layout</b></summary>

```
app/src/main/java/com/pocketquest/launcher/
  MainActivity.kt          home activity; runs launches, intents and permission prompts
  LauncherViewModel.kt     all launcher behavior: taps, menus, party, messages, HUD
  model/                   UI state, events, leveling, the sun and moon, the Hijri date
  data/                    installed apps (LauncherApps), saved settings (DataStore)
  hud/                     battery, steps, GOLD notification counter, LETTERS, BARD, calendar, flashlight, weather
  widgets/                 hosts other apps' widgets for PORTAL
  wallpaper/               the scenery on the lock screen, live or as a picture
  pixel/                   icon pixelation, PORTAL's mosaic frames, hand-drawn sprites, icon cache
  audio/                   chiptune generator and player
  ui/                      Compose: theme, windows, home screen, menus, PORTAL
app/src/test/              unit tests, Robolectric screen and ViewModel tests
mockup/                    Phase 1 HTML mockup (open mockup/index.html)
docs/DESIGN.md             design spec
docs/RELEASING.md          release key, signed builds, tagged releases
docs/PLAY.md               publishing on Google Play, with answers for its forms
site/                      the website with the privacy policy, published on GitHub Pages
store/                     text and pictures for the Google Play listing
licenses/                  font licenses (SIL OFL)
tools/font/                the Arabic pixel font: its letters as text, and the script that builds it
```

</details>

Weather data by [Open-Meteo.com](https://open-meteo.com), under
[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

The app started as an interactive HTML mockup, which is still here: open `mockup/index.html`
in a browser. The look is described in [docs/DESIGN.md](docs/DESIGN.md).
