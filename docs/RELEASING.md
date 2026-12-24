# Releasing Pocket Quest

A release build is shrunk with R8 and signed with **your** release key. The key is the app's
identity: Android only installs an update when it is signed with the same key as the
installed app. Keep it, and its passwords, safe and out of the repository.

## 1. Make the release key (once)

```
keytool -genkeypair -v -keystore pocket-quest-release.jks -alias pocketquest \
  -keyalg RSA -keysize 4096 -validity 10000
```

It asks for a password and a name. Then:

- Store `pocket-quest-release.jks` and the password in a password manager, and keep a
  second backup somewhere else.
- **If you lose it, phones with your app can never get another update from you.** They would
  have to uninstall it and lose its data (party, levels, adventure log). If you publish on
  Google Play with Play App Signing, this key is only your *upload key* and Google can
  reset it; otherwise it can't be replaced.
- `.jks` files and `keystore.properties` are git-ignored, so they won't be committed by
  accident. Keep the key outside the project folder anyway.

## 2. Build a signed release on your computer

Create `keystore.properties` in the project root:

```
storeFile=/full/path/to/pocket-quest-release.jks
storePassword=...
keyAlias=pocketquest
keyPassword=...
```

Then:

```
./gradlew assembleRelease   # app/build/outputs/apk/release/app-release.apk  (install on phones)
./gradlew bundleRelease     # app/build/outputs/bundle/release/app-release.aab (Google Play)
```

Without `keystore.properties` (or the environment variables below) the release build still
works, but comes out as `app-release-unsigned.apk`, which phones won't install.

Keep `app/build/outputs/mapping/release/mapping.txt` for each release: R8 renames the code,
and that file turns crash reports back into readable stack traces.

## 3. Or let GitHub build releases

Add these repository secrets (Settings > Secrets and variables > Actions):

| Secret | Value |
|---|---|
| `POCKET_QUEST_KEYSTORE_BASE64` | the key file as base64: `base64 -w0 pocket-quest-release.jks` (macOS: `base64 -i pocket-quest-release.jks`) |
| `POCKET_QUEST_KEYSTORE_PASSWORD` | the keystore password |
| `POCKET_QUEST_KEY_ALIAS` | `pocketquest` |
| `POCKET_QUEST_KEY_PASSWORD` | the key password |

To release:

1. In `app/build.gradle.kts`, raise `versionCode` by one and set `versionName` (for example
   `0.3.0`). Android refuses an update whose `versionCode` isn't higher.
2. Commit, then tag and push the tag:
   ```
   git tag v0.3.0
   git push origin v0.3.0
   ```
   Or, without a computer: on GitHub, Releases > Draft a new release, type the new tag, keep `main` as
   the target and publish. The files are added to it when the workflow is done.

The **Release** workflow checks that the tag matches `versionName`, runs the tests, builds
the signed APK and app bundle, verifies the signature, and attaches both to a GitHub release
named after the tag. The R8 mapping file is kept with the workflow run's files.

Until `POCKET_QUEST_KEYSTORE_BASE64` is set, pushing a tag builds nothing and the workflow
only leaves a notice. In that case build the APK yourself (step 2) and attach it to a release
by hand, signed with the same key as the releases before it.

## Moving your phone from the debug build

Debug builds are now called **Pocket Quest (debug)** and have their own app id, so a debug
and a release build can be installed side by side. The build you installed before this
change is an old-style debug build, signed with a different key, so:

1. Install the release APK. It is a separate app; your party and levels start fresh.
2. Pick it as the home app (Settings > Apps > Default apps > Home app).
3. Turn GOLD on again: notification access is granted per app, and on Android 13+ the
   "Allow restricted settings" step applies again to a file-installed app.
4. Uninstall the old build.

## Before publishing on Google Play

- Upload the `.aab`, not the APK, and use Play App Signing.
- Google reviews apps that use notification access and physical activity data. Expect to
  explain in the Play Console why the app needs them: GOLD counts unread notifications and
  LETTERS shows them, with their buttons and replies; XP counts steps. None of it leaves the
  phone, except a reply, which goes to the app that posted the notification.
- The Data safety form: with EQUIP > WEATHER on (off by default) the app sends approximate location,
  rounded to about 10 km, to Open-Meteo over HTTPS to fetch the weather. It is optional. The
  rounded location is kept on the phone, for when its location is off, until WEATHER is turned off. Nothing else is collected or shared. A privacy policy link is needed because of the
  location permission.
- Play installs don't hit the "restricted settings" lock or the Play Protect warning, which
  only apply to apps installed from a file.
