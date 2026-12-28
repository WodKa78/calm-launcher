# Calm Preview

Install the signed Calm-Premium-Preview.apk from the private workflow alongside your existing launcher. Open Calm Lab from Apps and leave your current default launcher in place. The Lab package starts with separate settings. It opens in Premium Studio. Use Done for the test home screen and Settings → Row diagnostics to request TV access. The preview uses its own app storage. It omits the Shield accessibility service and APK installer. The direct edition retains both.

## A first test on Shield

1. In Settings → Premium Studio, use Test edition to compare Free and Premium from the Home profile. No payment is needed. Check the existing themes, custom rows, Kodi, favourites, filters, clock and manual backup in Free.
2. In Premium Studio → Profiles create another profile. Change favourites and the theme, then switch back. Try Guest and Simple Home. PINs restrict entering a profile within Calm. They do not secure the device or prevent access through other launchers. A PIN on Home starts a fresh Premium session in Guest. Keep your PIN safe.
3. Choose photos in Ambient+, select Preview and test Back. Try Match first Ambient photo in Theme Studio. A NAS needs an Android document provider on the TV. Folder selection reads a snapshot of the images. Select again to refresh. Optional weather sends the entered coordinates to Open-Meteo.
4. Open Phone setup only on a trusted LAN. Scan the QR code, change the order and review the proposed changes on TV. Test Discard and Apply. The local HTTP connection is unencrypted. It closes after five minutes or on leaving the screen.
5. In Settings → Media test Kodi online and offline. Check merged viewing progress, long-press menus, focus after closing them and a failed video launch. Smart rows rely on metadata. Test remote services separately with limited-access credentials. Jellyfin, Emby and Plex need HTTPS and tokens. Trakt reads the watchlist. Links, poster access and playback depend on the installed apps and server configuration.
6. Select a writable backup folder and check the exported JSON before trying restore on a spare profile. Daily export runs on launcher activity, without a background scheduling guarantee. It excludes credentials, history, photo permissions and PINs.

## Distribution

The private workflow tests and assembles with `-Pchannel=preview`, then compiles the play and direct Kotlin variants. Only the preview offers the edition switch. Stable installs cannot anonymously read a private GitHub release. Do not put a repository token into the APK.

Before commercial release, configure and test the one-time Play products `calm_premium` and `calm_supporter`, add server verification and refund handling, and test acknowledgement, restore and cancellation with licensed testers. Both products currently grant the same features. Direct distribution expects a public verification key via `-PlicencePublicKey` and separately issued signed licences. No sales, signing service or prices are configured here. Review store requirements, data disclosures and provider licences including commercial weather access before launch.
