# Putting Pocket Quest on Google Play

What to do in the [Play Console](https://play.google.com/console), in order, with answers to paste. The app's side is
ready: it targets Android 16 (API 36), asks for consent before every access, and links its privacy policy in
CONFIG > ABOUT.

These answers were written in December 2026 from excerpts of Google's rules, not from the full pages. Google changes its forms
often, so compare each answer with the page linked beside it before you send it.

## 1. Before anything else

- **The privacy policy must be online.** In this repository: Settings > Pages > Source > **GitHub Actions**, then run
  the **Website** workflow from the Actions tab (it also runs when `site/` changes on `main`). Check that
  <https://abdoomar01.github.io/retro-launcher/privacy.html> opens.
- **Developer account.** Google asks for a one-time fee and proof of who you are, and shows a developer name and email
  address on the store page. Consider an address made for this.
- **Testers.** A personal account made after 13 November 2023 must run a closed test with at least 12 testers, opted in for 14
  days in a row, before it may ask to publish to everyone. An open test doesn't count.
  [Google's page](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en)

## 2. Create the app, and mind the key

App name **Pocket Quest: Retro Launcher**, language English, **App** (not game), free.

**When Play asks about app signing, choose to use your own key**, the one that already signs the GitHub releases (the page
offers a tool to send it encrypted). Then the APK from GitHub and the app from Play are the same app to Android, and
either can update the other. If Google makes a new key, people who installed from GitHub have to uninstall first, and lose their
party and levels. This can't be changed later without trouble, so do it before the first upload.

Upload `pocket-quest-v0.9.0.aab` from the GitHub release. Not the APK.

## 3. Store listing

Text: [store/listing.md](../store/listing.md). Pictures: the PNG files in [store/](../store).
[Google's sizes](https://support.google.com/googleplay/android-developer/answer/9866151?hl=en)

Category **Personalization**. Privacy policy: `https://abdoomar01.github.io/retro-launcher/privacy.html`

## 4. App content (Policy and programs > App content)

**Ads:** no. **App access:** all of it works without an account. **Content rating:** answer no to everything about violence,
gambling and the like; the app has no content from other users of its own. **Target audience:** 13 and over, not made for children.

### Data safety

[Google's page](https://support.google.com/googleplay/android-developer/answer/10787469?hl=en)

| Question | Answer |
|---|---|
| Does the app collect or share user data? | Yes |
| Which? | **Location > Approximate location**. Nothing else |
| Collected or shared? | It leaves the phone for Open-Meteo, so mark it **collected**. Mark it **shared** as well unless Google's definition of a service provider fits Open-Meteo |
| Processed only for a moment? | No, unless you have checked how long Open-Meteo keeps its logs |
| Required or optional? | Optional: WEATHER is off until it is turned on |
| Why? | App functionality |
| Encrypted on the way? | Yes, HTTPS |
| Can people ask for it to be deleted? | The developer receives nothing to delete. Turning WEATHER off deletes what the phone keeps |

Notifications, steps, calendar and opened apps never leave the phone, and Google counts only data that does.

### Health apps

Every app has to fill this in, also those without health features.
[Google's page](https://support.google.com/googleplay/android-developer/answer/13996367?hl=en)

Choose **Activity and fitness**, for the step counter. To paste:

> The home screen shows today's step count, from the phone's own step counter, next to a goal the user sets. It is
> optional and off until the user turns it on. The count is never stored as a history and never leaves the phone.

### Accessibility service

Pocket Quest is **not** an accessibility tool, and doesn't say it is.
[Google's page](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en)

What it is for: **app functionality**. To paste:

> Pocket Quest is a home screen (launcher). Its optional "Double tap to lock" setting locks the phone when the user double
> taps an empty part of the home screen. Android offers launchers no other way that suits this: device admin locks by
> force and then refuses the fingerprint. The service only calls performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) and, on phones where the
> notification shade opens no other way, GLOBAL_ACTION_NOTIFICATIONS. It subscribes to no events, has
> canRetrieveWindowContent set to false, and collects no data. It is off by default. Before the settings open, a
> window in the app explains this and the user has to tap AGREE.

**The video.** Record the screen, upload it to YouTube as unlisted, and paste its link. With the service switched off, show slowly:

1. Open Pocket Quest from the app list, so that its home screen shows.
2. CONFIG > DOUBLE TAP LOCK. The window ACCESSIBILITY SERVICE appears. Leave it up long enough to read.
3. Tap **NOT NOW**. The switch stays off.
4. Tap DOUBLE TAP LOCK again, then **AGREE**.
5. Tap through the guide, switch the service on in Android's settings, and go back.
6. Double tap the sky. The phone locks. Some phones stop recording there, so say in the form that this is the end.

### Notification access

I found no form of its own for this when these answers were written. If a reviewer or the Console asks:

> The launcher shows the number of unread notifications (GOLD), lists them so that the user can read, answer and dismiss them
> from the home screen (LETTERS), and shows the song that is playing (BARD). A window in the app explains this and
> the user has to tap AGREE before Android's settings open. What notifications say is held in memory only while
> LETTERS is open. It is never stored and never leaves the phone.

## 5. Test, then publish

1. **Internal testing** first, with only yourself: install it from Play and check that updating from the GitHub APK works.
2. **Closed testing** with your testers, if your account needs it.
3. Ask for production access, then publish. An app with these permissions may take longer to review.

Installs from Play don't have the greyed-out switches of an app from a file, and the guide leaves those steps out.
