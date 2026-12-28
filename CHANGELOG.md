# Changelog

What changed in each version of Calm Launcher. Newest first.

## 0.1.34 · GitHub update compatibility

- Support newer Let's Encrypt certificate chains on older TVs when checking GitHub and downloading releases. HTTPS certificate and hostname verification stay enabled.
- If 0.1.33 reports a certificate error, check your TV clock and install this APK over the existing app. Then open Settings → Device → Updates and check again.

## 0.1.33 · Premium Studio included

- Open Settings → Premium Studio for profiles, custom themes, Ambient+ slideshows, smart rows and advanced filters. This GitHub build includes Studio at no charge.
- Group apps, set custom icons and try the new media connections. Set up your layout by phone on a trusted local network or choose a folder for daily settings backups.
- Keep your existing launcher settings and Shield Home button support. Find future updates under Settings → Device → Updates.

## 0.1.32 · More rows and themed ambient clock

- Open Add more rows at either end of the Rows menu. Select several rows, refresh app sources or choose Done. Kodi and Watch later are available without TV provider access.
- The Themes menu scrolls the evening controls into view with extra room below the time buttons.
- Ambient mode and Activate now use the current theme, including scheduled changes, gradients and a contrasting clock colour.

## 0.1.31 · Theme gallery and six new palettes

- Open Themes on Home to preview all twelve palettes. Select a card with OK.
- Try Graphite for greyscale, Citrus for orange, Scarlet for red, Bloom for pink, Sunset for all three warm colours, or Aurora for violet and teal.
- Pick an accent and schedule separate day and evening themes from the same screen.
- Open Settings for updates, Ambient clock, Kodi, Android settings and other launcher controls. On older versions update through Themes → Updates.

## 0.1.30 · Rows menu and ambient preview

- Open Rows beside Themes to choose, reorder and remove home screen rows or combine Kodi with Play Next.
- Rows show all available cards after filtering. Previous card limits no longer apply.
- Select Activate now under Themes → Ambient clock to preview the clock even with the timer off. Press an arrow to return without changing the timer.

## 0.1.29 · Combined playback and home screen controls

- Combine Kodi and Android TV Play Next in one Continue watching row with source icons and progress.
- Reorder or disable rows and choose 5, 10, 20 or all cards under Themes.
- Show a moving ambient clock after 2, 5 or 10 minutes of inactivity.
- Enable Performance mode to reduce motion, artwork memory and background refreshes.
- Export and restore layout, favourites and filters. Kodi credentials, saved videos and viewing history stay on the device.
- Check source status, cache size and refresh time, and export a diagnostic report.

## 0.1.28 · Titles always visible when moving down

- Moving down to a row now scrolls far enough to show the whole focused card (picture, title and info line), not just the picture

## 0.1.27 · Calmer rows, Kodi and day & night themes

- **Hide Shorts:** YouTube rows leave out videos of a minute or less, or tagged #shorts (on by default; Themes → YouTube rows)
- **Hide videos I've watched:** videos you open from Calm Launcher disappear from Recommended and Subscriptions (on by default; can be cleared)
- **Hide a channel:** hold OK on a video → "Don't show <channel>"; hidden channels can be shown again under Themes → YouTube rows
- **Kodi · Continue watching:** a new row with the movies and episodes you started in Kodi, with progress bars; OK resumes them in Kodi. Set up under Themes → Kodi (needs Kodi's "Allow remote control via HTTP"). The last list is remembered when Kodi isn't running
- **Day & night themes:** switch automatically to an evening theme (e.g. Dusk) from a chosen hour until 07:00

## 0.1.26 · Runtime on video cards

- Every video card shows its runtime in the bottom-right corner ("12:34", "1:02:45"), also in Watch later

## 0.1.25 · Release notes on GitHub

- No changes to the app itself
- Each release on GitHub now explains what changed; this list is kept in CHANGELOG.md

## 0.1.24 · Smoother move up to favourites

- Pressing Up into the favourites row scrolls to the very top, so the clock, buttons and the whole favourites row are visible in one move
- Rows only count as visible when they're completely on screen, so moving down shows the next row in full

## 0.1.23 · Steady screen

- The screen no longer shifts up and down when moving between cards: lists only scroll when the focused card isn't already fully on screen

## 0.1.22 · Posting time shows; better return after updates

- On the Shield, SmartTube separates the parts of its info line with wide gaps instead of "•". The launcher now splits on those too, so posting times like "51 min ago" appear
- After an update, Calm Launcher comes back on whatever screen appears next, instead of leaving you on Settings (e.g. Shield's System update page)

## 0.1.21 · Posting time: smarter detection

- The posting time is now found by what it says ("3 days ago", "Streamed 2 weeks ago", "1 dag geleden", "vor 2 Tagen", …) rather than by its position in the line
- Row diagnostics show each row's first video's raw text and what the launcher makes of it

## 0.1.20 · Watch later

- Hold OK on any video → **Watch later**. Saved videos appear in a **Watch later** row (added the first time you save something; it can be moved like any row)
- They open in your chosen player; hold OK → **Remove from Watch later** to take one off
- Saved on the Shield only; not synced with your YouTube account's Watch later list

## 0.1.19 · Favourites size

- The size setting is now called **Favourites size** and only changes the favourites row; all other cards stay at Medium

## 0.1.18 · No more blur

- Removed the blur from Recommended and Subscriptions cards so text on thumbnails is readable
- Unfocused cards keep a lighter dim so the screen stays calm

## 0.1.17 · Android settings button fix

- Opening Android settings twice in a row works again. The Home button service mistook the Settings app for another home screen; it now ignores Settings and Android's hidden backup home screens

## 0.1.16 · Posting time fix

- The line under each video showed the view count instead of the posting time; it now reads the part after the channel name

## 0.1.15 · System sounds and two new themes

- Android's navigation and click sounds now play in the launcher (when System sounds is on in the Shield's settings)
- Two new calm, dark themes: **Dusk** (soft lavender on plum-grey) and **Sage** (calm green on dark moss)

## 0.1.14 · Stays your home screen

- Calm Launcher reopens itself after an update
- The Home button service brings Calm back when another home screen (e.g. Projectivy) comes up by itself, for example after an update or a restart

## 0.1.13 · Posting time and calmer cards

- A line under each video shows when it was posted and the channel
- Unfocused cards are dimmed (and were softened; the blur was removed again in 0.1.18); the focused card stays bright
- More space between card and title so the focus ring never covers the text

## 0.1.12 · Clearer focus

- Thicker focus ring (4dp), drawn just outside the card with a small gap, so it shows on any card colour, including aqua-filled buttons
- The update button keeps focus while checking, downloading and installing
- The focused card's title scrolls so you can read all of it

## 0.1.11 · Update check without GitHub's limit

- The update check now uses github.com's own "latest release" link instead of the GitHub API. The API allows only 60 checks per hour per internet address (shared with VPNs/proxies) and answered **403** after that

## 0.1.10 · Home button fix

- The Home button service now catches the Home key itself, the same way Projectivy does, instead of waiting for the stock home screen to appear
- The Default launcher section shows which app is currently the default home app, with a shortcut to release it, and warns when another launcher's Home button option is still on
- After installing: switch **Calm Launcher · Home button** off and on once under Accessibility

## 0.1.9 · Card size that works

- **Small / Medium / Large** card sizes that every tile follows, including the All apps grid (8, 7 or 6 apps across)

## 0.1.8 · Favourites first, default launcher options

- Row 1 now shows only the favourites you pick, followed by **All apps**; recommendation rows start at row 2. The apps grid is gone from the home screen
- **All apps → Choose favourites**: press OK to tick apps (★). Nothing is picked automatically any more
- New **Default launcher** section on the Themes screen: **Make default** (Android's own setting, where the TV has one) and a **Home button** option for the Shield (an accessibility service)

## 0.1.7 · YouTube recommendations via SmartTube

- The official YouTube app doesn't publish a readable row on the Shield. SmartTube's **Recommended** and **Subscriptions** rows are now treated as YouTube rows (shown as "YouTube via SmartTube")
- Their videos open in **TizenTube** or the **official YouTube app**, whichever you choose; hold OK on a video to open it in the other
- Row diagnostics explain this

## 0.1.6 · In-app updates

- Updates install from inside the launcher: **Themes → Updates**, and an **Update to …** button on the home screen when a new version is out
- Every build is now signed with one permanent key, so updates install over the previous version
- One time only: uninstall versions 0.1.2–0.1.4 before installing this one

## 0.1.4 · All apps on the home screen, rearranging

- An **Apps** section on the home screen with every app (replaced in 0.1.8 by a favourites-only first row)
- Move apps and favourites with the arrow keys: hold OK → **Move**
- **Sort A–Z** and **Hidden apps** buttons

_Signed with a temporary key, so it can't be updated in place; install 0.1.6 or later instead._

## 0.1.3 · Row diagnostics

- New **Themes → Row diagnostics** screen: shows the permission, the YouTube app's status, and every row the launcher can read, with card counts
- Empty rows get a **Why is it empty?** button

_Signed with a temporary key, so it can't be updated in place; install 0.1.6 or later instead._

## 0.1.2 · First build

Calm Launcher: a clean, ad-free home screen for Android TV / NVIDIA Shield.
- Clock, plus **Themes** and **Android settings** buttons on the home screen
- Favourites, and an **All apps** screen with a hold-OK menu (favourite, hide, app info)
- Rows appear only when you add them: **Add a row** lists the rows your apps publish (YouTube, Play Next, …)
- YouTube videos can open in **TizenTube** or the official YouTube app
- Four calm themes built on Pantone's 2027 colour **Aqua Splash**: Aqua Night, Aqua OLED, Aqua Mist, Lagoon; plus accent colour, clock format, card size and animations
- Asks the YouTube app to publish its recommendation row
- No ads, no analytics, no account

_Signed with a temporary key, so it can't be updated in place; install 0.1.6 or later instead._
