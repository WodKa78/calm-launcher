# Calm Launcher for Android TV and Google TV

Calm Launcher is an ad-free home screen for smart TVs, streaming sticks and TV boxes running
Android TV 8.0 or later, including Google TV devices and the NVIDIA Shield.

Put your favourite apps first, browse the full app grid and choose from twelve themes.
Use the dedicated Rows, Themes and Settings buttons to customise your home screen.
Add only the rows you want, including YouTube recommendations with optional TizenTube playback.
Search your apps and your rows' videos by typing or voice, and see at a glance when an app is
still playing in the background.

No sponsored rows, analytics or account required.

## Search

The **Search** button in the top bar opens a text box that also takes voice input on the remote.
It matches app names and the titles and channels of every video currently on your rows; OK opens
the app or plays the video, Back returns to the home screen.

## Background playback

Pressing Home does not stop a playing video: like any home screen, Calm Launcher leaves the app
running in the background. While that happens, a **♪ Playing in …** chip appears in the top bar;
OK opens the app again so you can pause or close it. When the launcher cannot tell which app it
was, the chip says "Playing in the background" and opens All apps instead.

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
**Settings → Updates**). The first time, Android asks you to allow Calm Launcher to
*Install unknown apps*; after that it's one confirmation per update.

## Install on Android TV or Google TV

Open `CalmLauncher.apk` on your TV or streaming device and follow the installation prompts.
Open **Calm Launcher** from Apps to try it before changing your home screen.

### Optional installation from a computer

Enable debugging in your device’s Developer options. If your device supports network debugging,
connect using its IP address and debugging port. Pair first if your TV prompts you to do so.

```
adb connect <device-ip>:<port>
adb install -r CalmLauncher.apk
```

Allow access to TV listings when prompted if you want to show rows published by other apps.

## Make Calm your home screen

Open **Settings → Default launcher** in Calm. Choose **Make default** if your device offers
a Home app picker. Available options and menu names vary by manufacturer.

If your device has no Home app picker, look for **Calm Launcher · Home button** in Android’s
Accessibility settings. This optional service opens Calm when you press Home or when the
stock launcher appears. It does not read screen content.

### NVIDIA Shield setup

On Shield, find the Home button service under **Settings → Device Preferences → Accessibility**.
For network installation, open **Settings → Device Preferences → About**, select **Build**
seven times, then enable **Network debugging** in Developer options.

### Advanced option for NVIDIA Shield

The commands below apply only to Shield devices using `com.google.android.tvlauncher`.
Other devices may use a different launcher. Confirm that Calm opens from Apps before proceeding.

1. On the Shield home screen, open **Customize channels** and enable **YouTube** if you want
   its recommendations.
2. Disable the stock launcher with `adb shell pm disable-user --user 0 com.google.android.tvlauncher`.
3. Press Home and select Calm Launcher if prompted.

To restore the stock launcher, run `adb shell pm enable com.google.android.tvlauncher`.
Leave `com.android.tvrecommendations` enabled so app rows can work.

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
- an empty YouTube row shows an **Ask again** button.

The request is never sent while the screen is off: while the display is asleep it would start
YouTube's process in the background overnight, and a background-started YouTube resumes its last
playback session — the "a video is playing when I wake the TV" surprise.

If the row still stays empty: open the YouTube app once (signed in) and come back, and check whether your device offers a YouTube channel under **Customize channels**. Some YouTube versions simply don't publish on some devices — that part is YouTube's decision.

### Open in TizenTube

With *Open YouTube videos in → TizenTube* (Settings screen, or the Add a row panel), YouTube cards
open in TizenTube Cobalt (`io.gh.reisxd.tizentube.cobalt`) as a normal `youtube.com/watch?v=…` link.
If TizenTube isn't installed, or a card has no video id, the official YouTube app is used.

## Kodi · Continue watching

Shows the movies and episodes you started in Kodi, and resumes them with OK.

1. In Kodi: **Settings → Services → Control** → turn on **Allow remote control via HTTP**, and set a
   user name and password (Kodi asks for one). Port 8080 is the default.
2. In Calm Launcher: **Settings → Kodi** → enter the same user name and password → **Test connection**
   → **Add row to home screen**.

The launcher remembers the last list, so the row still shows when Kodi isn't running; opening an item
starts Kodi and resumes playback. The password is stored only on your device.

## Remote controls

| Where | OK | Hold OK (or Menu) | Back |
|---|---|---|---|
| App tile | Open | Favourite / move / hide / app info | — |
| Row card | Play | Open in other app / move or remove row | — |
| Panels | Select | — | Close |
| All apps, Themes | Open / select | App options | Home |

## Credits & support

Calm Launcher is completely vibe coded with AI. I take no credit for the code, and there is no support
of any kind: the app is provided as-is, with no warranty, and nothing is promised to work on your
device. Use at your own risk.

## Project layout

```
app/src/main/java/app/calmtv/launcher/
  MainActivity.kt          home activity, permission request, package-change listener
  LauncherViewModel.kt     all state and actions
  data/Apps.kt             installed apps, banners, launch intents
  data/TvRows.kt           reads channels / programs / Play Next; asks apps to publish
  data/Launch.kt           opens apps, videos (YouTube → TizenTube), Android settings
  data/Prefs.kt            settings in one SharedPreferences JSON blob
  ui/                      Compose screens: Home, All apps, Search, Themes, panels, components
```
Dependencies: Jetpack Compose (ui + foundation), AndroidX core/activity/lifecycle, Coil for thumbnails.
