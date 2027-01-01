# Encore

A YouTube music player for Windows and Android, built on [Metrolist](https://github.com/MetrolistGroup/Metrolist) 14.2.1 (GPL-3.0, so Encore is too).

## What is ours

- `shared/src/commonMain/.../shared/encore`: play records, `EncoreStats` (every number on screen), `EncoreStore` (what screens read), `EncoreLoop`, `EncoreDiscover` (Smart shuffle, On repeat, artist mixes, new releases).
- `shared/src/jvmSharedMain/.../shared/encore`: `PlayRecorder` (player signals to plays), `PlayLog` (files and merging), `EncoreLog` (disk thread, sync, YouTube history).
- `shared/src/commonMain/.../shared/ui/encore`: stats page, song panel, artist panels, Home (`encoreHome`: tiles, spotlight, mixes), player controls, lettering.
- Artist pages: `ArtistBio` finds the Wikipedia article (it must name one of their songs) and `LastFmArtistCache` keeps the longest bio. Last.fm's blank pictures are listed in `LastFM.kt`.
- Background: on Windows closing hides to the tray, and `--minimized` starts there (the relaunch for a moved log folder drops that option, which only happens in test runs); on Android swiping away keeps playing, and `AndroidBackground` asks for the battery exemption.
- Home follows TIDAL: `HomeContent` hands its shelves to `encoreHome`, so YouTube's picks fill what the play log cannot. Speed Dial shows as the tiles at the top.
- `desktopApp/.../desktop/encore/EncorePlays.kt` and `androidApp/.../android/encore/AndroidPlays.kt`: where each platform keeps and trades its log.
- Everything else is Metrolist with small hooks. Package names are unchanged so upstream fixes merge cleanly.

## History, categories and remote control

- History starts at 2026-12-29 00:00 (`EncoreHistory`). Each app cleared older entries once; older YouTube plays are not brought back. Plays from the other device are added from the play log and marked PC, Phone or YouTube.
- `EncoreCategories` sorts songs by artist, then albums, Singles & EPs and the rest. YouTube does not always say what a release is, so a release named after its only known song counts as a single.
- Remote control is Metrolist's Device Connect. `EncoreRemote` adds the Pair card on Home, joining a playing device when this one is idle, and the other device's volume. Both need the same network and the same YouTube account, or both signed out.
- One press moves the music (`EncoreRemote.move`): the pill on Home and in the full player, the devices button in the phone's mini player, the button in the PC's bottom bar, or a row in Connected devices. The device that gave the music away keeps following it. If the other device refuses, the music plays on here; after a lost connection it stays paused, because the other device may have started it.
- A song heard partly on each device is two lines in the play logs. `joinMoved` counts them as one play.
- `EncoreDeviceNames` holds the names given to other devices, on this device only. Renaming this device goes through Device Connect's own name, which the other devices and the play log's device file pick up. Look names up where they are shown, never inside the connection code.
- A paired device that appears at a new address is tried at once, whatever the wait after earlier failures.

## Data

One JSON line per play, one file per device per month: `plays-<device>-<year>-<month>.jsonl`. A device writes only its own files.

- PC: `~/.local/share/encore/plays`, traded through `~/Share/Encore` (`ENCORE_SYNC_DIR` overrides it; always set it in test runs).
- Phone: app storage, traded through the folder behind the Connect card on Home. Android's picker opens at `Share/Encore`; picking `Share` works too.
- `device-<device>.json` says a device is there (rewritten every 10 minutes while Encore is open). `lyrics-<device>.jsonl` holds lyrics the PC wrote.
- Likes and playlists are not in the folder: each app syncs them with the signed-in YouTube account.
- YouTube history gives a day and nothing else. It is counted separately and never mixed into hours, minutes or skips.

## Lyrics found online

`EncoreWebLyrics` runs when no lyrics source has a song: LRCLIB again with cleaned names and loose spelling, then the descriptions of other YouTube uploads. YouTube's automatic captions are never used, also not ones saved earlier. When only the words are found, the PC's listening supplies the times.

## Staying signed in

YouTube stops accepting copied cookies after a while. `SignInRenewal` then fetches fresh ones from the kept browser session (PC: `metrolist/sign-in` in the state folder, through the helper's `--renew`; phone: a hidden WebView). The stored sign-in is only replaced by the same account's, and only the outcome is logged. A sign-in made before build 3 left no session on the PC, so it needs one fresh sign-in.

The PC also renews ahead of time (`SignInRenewal.keepFresh`): at start and about every 90 minutes, because YouTube refuses the old cookies after about two hours. Home waits for a renewal (`settled`) and keeps its saved page when only the cookies changed.

## Lyrics written by the PC

`lyrics-writer/` is a Python program that listens to a Bangla song and writes timed lyrics; its README has the method, accuracy and install. `desktop/encore/LyricsWriter.kt` runs it for songs played lately on any device when `LyricsRepository` finds nothing. The result lives in `EncoreLyrics`, outside the lyrics table, so a source that gets the song later wins. What was tried is in `plays/lyrics/outcomes.json`, the last run in `last-run.log`. It waits while the graphics card is busy and only runs while Encore is open.

## Building

Keep the project in a path without spaces. Use JDK 25 and the SDK named in `local.properties`.

- Tests: `gradlew :shared:desktopTest --tests "com.metrolist.shared.encore.*"` (leave `ENCORE_SYNC_DIR` unset or point it at real logs: with an empty folder the Home click test has nothing to click)
- PC: `gradlew :desktopApp:createReleaseDistributable`
- PC sign-in needs `metro-wv2-helper.exe`, which Gradle does not build. Without it YouTube sign-in cannot open. With `~/android-build/dotnet/dotnet.exe`, in `metro-wv2-helper`: `dotnet publish metro-wv2-helper.csproj -c Release -r win-x64 --self-contained true -o ../desktopApp/src/desktopMain/resources/windows -p:PublishSingleFile=true -p:IncludeNativeLibrariesForSelfExtract=true -p:DebugType=None -p:PublishReadyToRun=true`, then build the PC app. It is kept out of git (130 MB). Check that the installed app has it in `app/resources`.
- Phone: load `~/.config/encore/signing.env`, then `gradlew :androidApp:assembleFossRelease`

- Give Gradle 6 GB (`-Dorg.gradle.jvmargs="-Xmx6g ..."`): 4 GB runs out while compiling. `-PencoreDist=encore-dist` builds the PC app beside a running copy.
- Install: copy the `Encore` folder to `%LOCALAPPDATA%/Programs/Encore` (close Encore first) and start it once. The first start of a new build is slow (30 seconds or more) because it builds a start-up cache; later ones take about 4 seconds.

The signing key is in `~/.config/encore`. Without it, updates cannot install over the phone app: keep a backup.

Metrolist's updater is off in both apps because it would replace Encore.

## Giving out a new version

Raise `encoreBuild` in `gradle.properties` by one, build both apps, then run `tools/publish-update.py` once for the phone (into `Share/Encore`) and once for the PC (beside the installed folder). Each app finds its note within two minutes and shows "Update now" on Home. Nothing is downloaded. Add what changed to `CHANGELOG.md`.

- The note is written last, so half-synced files are never offered. The phone also checks the file's hash and Android checks the signature.
- The PC swaps folders through `swap.ps1` after it closes, keeps the old version as `Encore.old` and goes back to it if the new one cannot start.
- Never put the PC version in `Share`: it would sync to the phone.

## Publishing a release on GitHub

- The Windows installer is made with Inno Setup from the built `Encore` folder: `ISCC /DAppDir=<folder> /DOutDir=<folder> /DEncVer=1.0.0 /DIcon=<logo.ico> /DLicense=<LICENSE> tools/encore.iss`. `/DTest /DFast` makes a separate "Encore Test" for trying it. It installs for the current user, into the folder that Update now swaps, so its uninstaller lives beside that folder.
- A release holds `Encore-Setup.exe`, `Encore.apk` and `SHA256SUMS`. The README's download buttons point at those names in the latest release.
- Commit the exact source first: GPL-3.0 needs it beside the binaries. Search both binaries for private keys and names before uploading.
- Screenshots in `assets/encore` use made-up plays, never a real listening history.

## The look (from 2026-12-29)

The listener asked for simple and elegant, like [Prism](https://github.com/Yigder/Prism) (GPL-3.0), so the look follows it.
The line icons (`EncoreGlyphs.kt`) and the split-light colours are Prism's. The typeface is Outfit (SIL OFL, `licenses/OUTFIT-OFL.txt`).

- `EncoreControls.kt` holds the shared pieces: Play disc, transport row, glass capsule, split-light line.
- `encoreTypography` is thin at large sizes and never under 400 below 21 sp.
- Colour comes from the cover behind the player and from the split light. Everything else stays neutral.
- Only the Living Player background moves by itself, slowly. It stops when paused or minimised.
- `encoreNeutral` in `CommonTheme.kt` holds the fixed greys. Give any new container colour there a dark value, or it turns pale.
