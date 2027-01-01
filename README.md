<div align="center">

<img src="assets/encore/icon.png" alt="Encore app icon" width="150" height="150" />

# Encore

**A YouTube music player for Windows and Android with deep listening stats, PC–phone sync and remote control.**

<a href="https://github.com/taifur-rahaman/Encore/releases/latest"><img src="https://img.shields.io/github/v/release/taifur-rahaman/Encore?style=for-the-badge&labelColor=0d1117" alt="Latest release" /></a>
<a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue?style=for-the-badge&labelColor=0d1117" alt="Licence: GPL-3.0" /></a>
<a href="https://github.com/taifur-rahaman/Encore/releases"><img src="https://img.shields.io/github/downloads/taifur-rahaman/Encore/total?style=for-the-badge&labelColor=0d1117" alt="Downloads" /></a>

Created by [Taifur Rahaman](https://github.com/taifur-rahaman). Built on [Metrolist](https://github.com/MetrolistGroup/Metrolist).

## Download

<a href="https://github.com/taifur-rahaman/Encore/releases/latest/download/Encore-Setup.exe"><img src="assets/badges/platform/windows-installer.svg" alt="Download the Windows installer" /></a>
<a href="https://github.com/taifur-rahaman/Encore/releases/latest/download/Encore.apk"><img src="assets/badges/platform/android-stable.svg" alt="Download the Android app" /></a>

Windows 10 or later (64-bit) · Android 7 or later

</div>

> [!WARNING]
> Encore uses YouTube Music unofficially, which may break YouTube's terms. Use it at your own risk. It is not connected to YouTube, Google or Metrolist.

## On the PC

<div align="center">
<img src="assets/encore/pc-home.jpg" alt="Home on the PC" width="49%" />
<img src="assets/encore/pc-history.jpg" alt="History on the PC" width="49%" />
<img src="assets/encore/pc-statistics.jpg" alt="Statistics on the PC" width="49%" />
<img src="assets/encore/pc-player.jpg" alt="The player on the PC" width="49%" />
</div>

## On the phone

<div align="center">
<img src="assets/encore/phone-home.jpg" alt="Home on the phone" width="24%" />
<img src="assets/encore/phone-library.jpg" alt="Library on the phone" width="24%" />
<img src="assets/encore/phone-history.jpg" alt="History on the phone" width="24%" />
<img src="assets/encore/phone-player.jpg" alt="The player on the phone" width="24%" />
</div>

The listening data in these pictures is made up.

## Features

**What Encore adds**

- **Deep statistics:** every play, skip, pause and replay, by song, artist, hour, habit and record.
- **Your week in music:** a story to swipe through and share.
- **PC and phone together:** plays, history and statistics sync through a folder you share between them, with no server of ours.
- **One press moves the music** from one device to the other, and each can control the other on the same network.
- **Playlists that build themselves:** Never skipped, Gone quiet and After midnight.
- **Ask for a mood:** type "sad Hindi songs" and Encore plays songs that match.
- **History and Library by cover, artist, album and single.**
- **Lyrics search for Bangla songs** that the usual lyrics sources don't have.
- **Artist pages** with a picture, bio, top songs, albums and singles.

**From Metrolist**

- YouTube Music playback with or without signing in, and no ads
- Downloads, equaliser, crossfade and sleep timer
- Listen Together, casting and music recognition
- Lyrics with translation and romanization
- Last.fm and ListenBrainz scrobbling

What is new in each version: [CHANGELOG.md](CHANGELOG.md)

## Install

**Windows**

1. Download and open `Encore-Setup.exe`.
2. Windows may say "Windows protected your PC", because the installer isn't signed with a paid certificate. Choose **More info**, then **Run anyway**.
3. The first start can take 30 seconds or more. Signing in needs Microsoft Edge WebView2, which Windows 11 already has.

**Android**

1. Download `Encore.apk` on the phone and open it.
2. If Android asks, allow installing from that app.

**Sync the two (optional)**

1. Share a folder between the PC and the phone with [Syncthing](https://syncthing.net). On the PC, Encore uses `Share\Encore` in your user folder.
2. On the phone, press **Connect** on Encore's Home page and choose the same `Encore` folder.

To update, download the newest version and install it over the old one. Your history and settings stay. `SHA256SUMS` in each release lets you check a download.

## Build it yourself

[ENCORE.md](ENCORE.md) explains how the project is put together, built and released.

## Credits and licence

[GPL-3.0](LICENSE), the same as Metrolist. Encore stands on the work of Mo Agamy and the [Metrolist contributors](https://github.com/MetrolistGroup/Metrolist/graphs/contributors); their original README is in [docs/METROLIST-README.md](docs/METROLIST-README.md). The line icons follow [Prism](https://github.com/Yigder/Prism) (GPL-3.0), and the typeface is Outfit (SIL Open Font License).
