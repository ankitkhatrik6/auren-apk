<div align="center">
 
<img src="logo.png" alt="AUREN logo" width="144" height="144">
 
# AUREN
 
**A native Android music player that builds a soundtrack for your journey.**
 
[![Release](https://img.shields.io/github/v/release/ankitkhatrik6/auren-apk?style=flat-square&labelColor=101010&color=e0dcda&label=release)](https://github.com/ankitkhatrik6/auren-apk/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/ankitkhatrik6/auren-apk/total?style=flat-square&labelColor=101010&color=e0dcda)](https://github.com/ankitkhatrik6/auren-apk/releases)
[![CI](https://img.shields.io/github/actions/workflow/status/ankitkhatrik6/auren-apk/android-ci.yml?style=flat-square&labelColor=101010&label=build)](https://github.com/ankitkhatrik6/auren-apk/actions/workflows/android-ci.yml)
[![Stars](https://img.shields.io/github/stars/ankitkhatrik6/auren-apk?style=flat-square&labelColor=101010&color=e0dcda)](https://github.com/ankitkhatrik6/auren-apk/stargazers)
 
![Android 7.0+](https://img.shields.io/badge/Android-7.0%2B-e0dcda?style=flat-square&labelColor=101010&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-e0dcda?style=flat-square&labelColor=101010&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-e0dcda?style=flat-square&labelColor=101010&logo=jetpackcompose&logoColor=white)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-e0dcda?style=flat-square&labelColor=101010)](LICENSE)
 
[Download](https://github.com/ankitkhatrik6/auren-apk/releases/latest) &nbsp;|&nbsp;
[Features](#features) &nbsp;|&nbsp;
[Journey](#journey) &nbsp;|&nbsp;
[Architecture](#architecture) &nbsp;|&nbsp;
[Build](#build-from-source) &nbsp;|&nbsp;
[Contributing](#contributing)
 
</div>
 
---
 
## Overview
 
AUREN plays the audio on your device and discovers music online, in one dark, artwork-driven interface. Its defining feature is **Journey**: choose a destination and AUREN assembles a queue sized to the trip, with room for traffic.
 
## Features
 
| Area | What you get |
| :--- | :--- |
| **Playback** | Background playback, queue, shuffle and repeat, notification and lock-screen controls, restored playback position |
| **Library** | Local audio, favorites, playlists, saved albums and artists, listening history |
| **Discovery** | Search tracks, artists, albums and playlists through InnerTube |
| **Lyrics** | Time-synced lyrics from LRCLIB, with Kugou as fallback |
| **Sound** | Equalizer with presets and custom bands |
| **Offline** | Save tracks with cover art and lyrics, resumable transfers, Wi-Fi-only option |
| **Interface** | Colors extracted from cover art, translucent glass controls, OLED-first dark theme |
| **Backup** | JSON export and restore of your library, no account required |
 
## Journey
 
```mermaid
flowchart LR
    A[Choose destination] --> B[Plan route]
    B --> C[Build soundtrack]
    C --> D[Travel with live tracking]
    D --> E[Keep the memory]
    C -.-> F[Save for offline]
```
 
**Sized for real traffic.** The queue is deliberately longer than the estimated travel time, so the music does not run out in a jam. Trips up to 15 minutes get at least 8 extra minutes; longer trips get 45% extra, bounded between 8 and 20 minutes.
 
```mermaid
xychart-beta
    title "Target music length by estimated trip time"
    x-axis "Trip (minutes)" [5, 10, 20, 30, 45, 60]
    y-axis "Music (minutes)" 0 --> 90
    bar [13, 18.5, 29, 43.5, 65, 80]
```
 
**Familiar, not repetitive.** When enough tracks are available, roughly three similar-song discoveries are queued for each favorite or recent play.
 
```mermaid
pie showData
    title Target soundtrack blend
    "Similar discoveries" : 75
    "Favorites and recent plays" : 25
```
 
**Offline trips.** A saved journey stores the route, queues its soundtrack for download and caches map tiles along the corridor.
 
## Dynamic interface
 
```mermaid
flowchart LR
    A[Track starts] --> B[Load cover art] --> C[Extract palette] --> D[Restyle interface]
```
 
When nothing has played yet, AUREN falls back to a brushed-silver accent.
 
## Install
 
1. Download the APK from the [latest release](https://github.com/ankitkhatrik6/auren-apk/releases/latest).
2. Open it on a device running Android 7.0 (API 24) or newer.
3. Allow installation from your browser or file manager when Android asks.
 
| Permission | Why it is needed |
| :--- | :--- |
| Music and audio / storage | Read the audio on your device |
| Location | Plan and track a Journey |
| Notifications | Playback and journey controls |
 
## Architecture
 
```mermaid
flowchart TD
    subgraph Presentation
        UI[Compose screens] --> VM[ViewModels]
    end
    subgraph Core
        DOM[Domain models and repository contracts]
        PB[Media3 playback service]
        JR[Journey engine]
    end
    subgraph Data
        DB[(Room and DataStore)]
        LOCAL[Device audio]
        NET[InnerTubeX, LRCLIB, Kugou]
        MAPS[Photon, Nominatim, OSRM, OpenStreetMap]
    end
    VM --> DOM
    VM --> PB
    VM --> JR
    DOM --> DB
    DOM --> LOCAL
    DOM --> NET
    JR --> MAPS
    JR --> DB
```
 
| Layer | Technology |
| :--- | :--- |
| Language | Kotlin, coroutines |
| Interface | Jetpack Compose, Material 3, Coil, Palette |
| Playback | AndroidX Media3 |
| Persistence | Room, DataStore |
| Networking | OkHttp, Ktor, Moshi |
| Maps and location | osmdroid, Play Services Location |
 
## Codebase
 
About 31,000 lines of Kotlin across 72 source files.
 
```mermaid
pie showData
    title Lines of Kotlin by package
    "ui" : 18376
    "data" : 6285
    "playback" : 2386
    "journey" : 1992
    "domain" : 1100
    "app entry and DI" : 1211
```
 
```mermaid
xychart-beta
    title "Unit tests by area (48 total)"
    x-axis [Core, Journey, Robolectric, TilePlanner, Recommend, Streams, Downloads, Soundtrack, Sample]
    y-axis "Tests" 0 --> 24
    bar [21, 6, 6, 4, 4, 2, 2, 2, 1]
```
 
## Build from source
 
Requirements: JDK 21 (used by CI), Android SDK Platform 37, and a recent Android Studio.
 
```bash
git clone https://github.com/ankitkhatrik6/auren-apk.git
cd auren-apk
./gradlew :app:testDebugUnitTest   # run unit tests
./gradlew :app:assembleDebug       # build a debug APK
./gradlew :app:installDebug        # install on a connected device
```
 
Output: `app/build/outputs/apk/debug/app-debug.apk`. No API keys are required, and `google-services.json` is optional.
 
## Releases
 
```mermaid
flowchart LR
    A[Push or pull request] --> B[Unit tests] --> C[Debug build]
    D[Version tag or manual run] --> E[Tests] --> F[Signed APK] --> G[GitHub Release]
```
 
<details>
<summary><b>Signing setup for maintainers and forks</b></summary>
 
<br>
 
Create a keystore and keep a secure backup. Never commit it.
 
```bash
keytool -genkeypair -v -keystore auren-release.jks -alias auren \
  -keyalg RSA -keysize 2048 -validity 10000
base64 -w 0 auren-release.jks > auren-release.jks.base64
```
 
Add these under **Settings > Secrets and variables > Actions**:
 
| Secret | Value |
| :--- | :--- |
| `ANDROID_KEYSTORE_BASE64` | Contents of the base64 file |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Key alias |
| `ANDROID_KEY_PASSWORD` | Key password |
 
Push a tag such as `v1.4.0`, or run the **AUREN Android CI** workflow manually.
 
</details>
 
## Contributing
 
1. Open an issue with your device, Android version and steps to reproduce. Remove personal data from logs.
2. Fork the repository and create a focused branch.
3. Run `./gradlew :app:testDebugUnitTest`.
4. Open a pull request describing what you changed and how you verified it.
 
## Star history
 
<a href="https://star-history.com/#ankitkhatrik6/auren-apk&Date">
  <img src="https://api.star-history.com/svg?repos=ankitkhatrik6/auren-apk&type=Date" alt="Star history chart" width="100%">
</a>
 
## Legal
 
AUREN is an independent project, not affiliated with or endorsed by YouTube, Google, LRCLIB or Kugou. Online content belongs to its respective owners and is subject to the provider's terms. Download and share only media you have the right to use. Map data is from OpenStreetMap contributors; public geocoding, routing and tile services have their own usage policies.
 
## License
 
Copyright (C) 2026 Ankit Khatri KC. Released under the [GNU General Public License v3.0](LICENSE). Third-party components are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
 
## Acknowledgements
 
[InnerTubeX](https://github.com/MetrolistGroup/innertubex), AndroidX Media3, Jetpack Compose, OpenStreetMap, OSRM, Photon and LRCLIB.
 
