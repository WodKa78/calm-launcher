# Calm Launcher (Android TV)

A clean home screen for the NVIDIA Shield: favourites (Kodi and YouTube first), an All apps grid,
four themes built on Pantone's 2027 Color of the Year (Aqua Splash), direct buttons for Themes and Android settings, and home-screen rows that appear
**only when you add them** — including YouTube's own recommendations, opened in TizenTube if you like.

No ads, no sponsored rows, no analytics, no account. The only network use is downloading the
thumbnails that apps put in their rows.

## Build the APK

Pick one:

- **GitHub (no tools needed):** push this folder to the `main` branch of a GitHub repository. The
  included workflow (`.github/workflows/build.yml`) builds it and publishes `CalmLauncher.apk` as a
  new release on the repository's **Releases** page each time.
- **Android Studio:** open the folder, let Gradle sync, then *Build → Build APK(s)*.
- **Command line** (JDK 17 + Android SDK): `./gradlew assembleRelease`
  → `app/build/outputs/apk/release/app-release.apk`

### Signing key (one-time setup)

Every published build must be signed with the same key, or Android refuses to install it as an
update. The key lives in one GitHub secret:

1. GitHub → this repository → **Settings → Secrets and variables → Actions → New repository secret**
2. Name: `SIGNING_KEYSTORE`
3. Value: the contents of `SIGNING_KEYSTORE.txt` (a base64-encoded PKCS12 keystore, alias `calm`)

Without the secret, builds are still compiled and checked but nothing is published.
Keep a private copy of the keystore: losing it means one manual uninstall/reinstall.

## Updating

Once installed, the launcher updates itself: it checks this repository's latest release twice a day.
When there's a new one, an **Update to …** button appears on the home screen (and under
**Themes → Updates**). The first time, Android asks you to allow Calm Launcher to
*Install unknown apps*; after that it's one confirmation per update.

## Install on the Shield

1. Shield: *Settings → Device preferences → About* → click *Build* 7 times, then
   *Developer options → Network debugging* on. Note the IP address.
2. Computer:
   ```
   adb connect <shield-ip>
   adb install -r CalmLauncher.apk
   adb shell pm grant app.calmtv.launcher android.permission.READ_TV_LISTINGS
   ```
   (The launcher also asks for that permission on first start; the `pm grant` line just makes sure.)

## Make it the home screen

**From the launcher (no computer):** Themes → Default launcher.
- *Make default* uses Android's own "default home app" choice where the TV has one.
- *Home button opens Calm Launcher (Shield)*: the Shield has no such choice, so turn on
  **Calm Launcher · Home button** under Settings → Device Preferences → Accessibility. It brings
  Calm Launcher forward whenever the stock home screen appears, and reads nothing on screen.

**With a computer (replaces the stock launcher completely):**

The Shield has no setting to choose a launcher, so the stock one is switched off with adb.
**Do step 1 first** — it matters for YouTube's row.

1. In the stock Shield home screen: *Customize channels* → make sure **YouTube** is switched on.
   This marks YouTube's recommendation row as wanted on the system side.
2. Then:
   ```
   adb shell pm disable-user --user 0 com.google.android.tvlauncher
   ```
   Press Home and pick Calm Launcher if asked.

Undo any time: `adb shell pm enable com.google.android.tvlauncher`
Don't disable `com.google.android.tvrecommendations` — it's part of how app rows work.

## Rows

Home starts with just Favourites. **Add a row** lists every row the apps on the device publish
(YouTube's recommendations, Android's Play Next, any app that offers one). Pick one to add it;
hold OK on any card in a row to move the row up/down, remove it, or open the video in the other app.

### How the launcher makes YouTube present its recommendations

YouTube publishes its row only when the home screen asks it to (normally the stock launcher does this
after YouTube is installed or updated). With the stock launcher switched off, nobody asks — so this
launcher does:

- it sends YouTube the `android.media.tv.action.INITIALIZE_PROGRAMS` request at start, every 3 hours,
  whenever YouTube is updated, whenever you open *Add a row*, and when the YouTube row is empty;
- it watches the system TV database and refreshes the row the moment YouTube writes new videos;
- an empty YouTube row shows an **Ask YouTube again** button.

If the row still stays empty: open the YouTube app once (signed in) and come back, and check step 1
above. Some YouTube versions simply don't publish on some devices — that part is YouTube's decision.

### Open in TizenTube

With *Open YouTube videos in → TizenTube* (Themes screen, or the Add a row panel), YouTube cards
open in TizenTube Cobalt (`io.gh.reisxd.tizentube.cobalt`) as a normal `youtube.com/watch?v=…` link.
If TizenTube isn't installed, or a card has no video id, the official YouTube app is used.

## Kodi · Continue watching

Shows the movies and episodes you started in Kodi, and resumes them with OK.

1. In Kodi: **Settings → Services → Control** → turn on **Allow remote control via HTTP**, and set a
   user name and password (Kodi asks for one). Port 8080 is the default.
2. In Calm Launcher: **Themes → Kodi** → enter the same user name and password → **Test connection**
   → **Add row to home screen**.

The launcher remembers the last list, so the row still shows when Kodi isn't running; opening an item
starts Kodi and resumes playback. The password is stored on the Shield only.

## Remote controls

| Where | OK | Hold OK (or Menu) | Back |
|---|---|---|---|
| App tile | Open | Favourite / move / hide / app info | — |
| Row card | Play | Open in other app / move or remove row | — |
| Panels | Select | — | Close |
| All apps, Themes | Open / select | App options | Home |

## Project layout

```
app/src/main/java/app/calmtv/launcher/
  MainActivity.kt          home activity, permission request, package-change listener
  LauncherViewModel.kt     all state and actions
  data/Apps.kt             installed apps, banners, launch intents
  data/TvRows.kt           reads channels / programs / Play Next; asks apps to publish
  data/Launch.kt           opens apps, videos (YouTube → TizenTube), Android settings
  data/Prefs.kt            settings in one SharedPreferences JSON blob
  ui/                      Compose screens: Home, All apps, Themes, panels, components
```
Dependencies: Jetpack Compose (ui + foundation), AndroidX core/activity/lifecycle, Coil for thumbnails.
