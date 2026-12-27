<div align="center">

<img src="https://capsule-render.vercel.app/api?type=waving&color=0:0f0c29,50:302b63,100:24243e&height=220&section=header&text=AUREN&fontSize=80&fontColor=ffffff&fontAlignY=38&desc=Pure%20sound.%20Zero%20noise.&descAlignY=60&descSize=20" alt="AUREN. Pure sound. Zero noise." width="100%">

![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Native-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue?style=for-the-badge&logo=gnu&logoColor=white)](LICENSE)

**More than a music player: every journey gets its own soundtrack.**

[**Journey**](#auren-journey) · [**Dynamic UI**](#dynamic-interface) · [**Features**](#features) · [**Architecture**](#architecture) · [**Build**](#getting-started) · [**Releases**](#signed-releases) · [**Contributing**](#contributing)

</div>

---

AUREN brings on-device audio and online music discovery into a calm, dark interface, with a full-screen player, synced lyrics, a five-band equalizer, and a library that stays yours.

> [!NOTE]
> AUREN is an independent, community-oriented Android project. It is not affiliated with YouTube, Google, LRCLIB, or Kugou.

<div align="center">

<img src="https://cdn.jsdelivr.net/gh/devicons/devicon@2.16.0/icons/android/android-original.svg" width="44" height="44" alt="Android" title="Android">&nbsp;&nbsp;&nbsp;
<img src="https://cdn.jsdelivr.net/gh/devicons/devicon@2.16.0/icons/kotlin/kotlin-original.svg" width="44" height="44" alt="Kotlin" title="Kotlin">&nbsp;&nbsp;&nbsp;
<img src="https://cdn.jsdelivr.net/gh/devicons/devicon@2.16.0/icons/jetpackcompose/jetpackcompose-original.svg" width="44" height="44" alt="Jetpack Compose" title="Jetpack Compose">&nbsp;&nbsp;&nbsp;
<img src="https://cdn.jsdelivr.net/gh/devicons/devicon@2.16.0/icons/androidstudio/androidstudio-original.svg" width="44" height="44" alt="Android Studio" title="Android Studio">&nbsp;&nbsp;&nbsp;
<img src="https://cdn.jsdelivr.net/gh/devicons/devicon@2.16.0/icons/gradle/gradle-original.svg" width="44" height="44" alt="Gradle" title="Gradle">&nbsp;&nbsp;&nbsp;
<img src="https://cdn.jsdelivr.net/gh/devicons/devicon@2.16.0/icons/githubactions/githubactions-original.svg" width="44" height="44" alt="GitHub Actions" title="GitHub Actions">&nbsp;&nbsp;&nbsp;

</div>

## AUREN Journey

**Choose where you are going, and AUREN creates a song mix for the trip.** Travel from one place to another with a soundtrack made for that journey, then save the mix to keep it.

```mermaid
flowchart LR
    A["Start and destination"] --> B["Route planned"] --> C["Song mix created"] --> D["Travel with location tracking"] --> E["Save the mix"]
```

- **Plan:** pick a destination and follow the route with foreground location tracking.
- **Listen:** get a song mix created for the trip.
- **Keep:** save the mix, and keep journey memories alongside the music.

## Dynamic interface

**The app takes on the colours of what you are playing.** AUREN reads the colour of each song's cover art and restyles the interface to match, so every track has its own atmosphere.

```mermaid
flowchart LR
    A["Song plays"] --> B["Cover art loaded"] --> C["Colours taken from the artwork"] --> D["Interface restyled"]
    D -. "next song" .-> A
```

- **Artwork-led:** colours follow the cover of the current song.
- **Always changing:** a new track brings a new look.
- **Still focused:** built on a dark visual system with adaptive presentation.

## Features

<table>
<tr>
<td width="50%" valign="top">

<img src="https://api.iconify.design/lucide/headphones.svg?color=%237F52FF" width="28" height="28" alt="">

**Device library**
Browse and play local audio, with favorites, playlists, and listening history.

</td>
<td width="50%" valign="top">

<img src="https://api.iconify.design/lucide/globe.svg?color=%237F52FF" width="28" height="28" alt="">

**Online discovery**
Search tracks, artists, albums, and playlists through the InnerTube provider.

</td>
</tr>
<tr>
<td valign="top">

<img src="https://api.iconify.design/lucide/circle-play.svg?color=%237F52FF" width="28" height="28" alt="">

**Seamless playback**
Queue controls, background playback, lock-screen and notification controls, and a dedicated player.

</td>
<td valign="top">

<img src="https://api.iconify.design/lucide/mic-vocal.svg?color=%237F52FF" width="28" height="28" alt="">

**Synced lyrics**
Time-synced lyrics through LRCLIB, with a Kugou lookup fallback.

</td>
</tr>
<tr>
<td valign="top">

<img src="https://api.iconify.design/lucide/sliders-vertical.svg?color=%237F52FF" width="28" height="28" alt="">

**Sound shaping**
Playback presets and a five-band custom equalizer.

</td>
<td valign="top">

<img src="https://api.iconify.design/lucide/library.svg?color=%237F52FF" width="28" height="28" alt="">

**A library that remembers**
Organize playlists, revisit history, and save available device audio for offline playback.

</td>
</tr>
<tr>
<td valign="top">

<img src="https://api.iconify.design/lucide/map.svg?color=%237F52FF" width="28" height="28" alt="">

**AUREN Journey**
Turns a trip into a song mix you can save. [See how it works](#auren-journey).

</td>
<td valign="top">

<img src="https://api.iconify.design/lucide/palette.svg?color=%237F52FF" width="28" height="28" alt="">

**Coherent design**
A dynamic interface that follows your cover art. [See how it works](#dynamic-interface).

</td>
</tr>
</table>

## Architecture

```mermaid
flowchart TD
    UI["Jetpack Compose + Material 3"] --> B["Provider and repository boundaries"]
    B --> L["Local audio"]
    B --> D["Music discovery<br/>InnerTubeX"]
    B --> Y["Lyrics<br/>LRCLIB / Kugou"]
    B --> J["Journey<br/>Photon / Nominatim / OSRM"]
    UI --> P["AndroidX Media3<br/>playback and sessions"]
    B --> S[("Room + DataStore")]
```

| Layer | Technology |
| :--- | :--- |
| Language | Kotlin |
| Interface | Jetpack Compose, Material 3 |
| Playback | AndroidX Media3 |
| Storage | Room (library and journeys), DataStore (preferences) |
| Maps and routing | Photon, Nominatim, OSRM |

Journey search and routing use public OpenStreetMap ecosystem services. These community services have their own usage policies and availability; AUREN does not operate them.

### Lyrics lookup

```mermaid
sequenceDiagram
    participant P as Player
    participant L as LRCLIB
    participant K as Kugou
    P->>L: Request synced lyrics
    alt Found
        L-->>P: Synced lyrics
    else Not found
        P->>K: Fallback lookup
        K-->>P: Result, if available
    end
```

### Feature map

```mermaid
mindmap
  root((AUREN))
    Listen
      Local audio
      Online discovery
      Background playback
    Personalize
      Favorites and playlists
      Listening history
      Five-band equalizer
    Experience
      Synced lyrics
      Artwork-led colors
      Journey song mixes
```

## Getting started

### Requirements

- Android Studio with a JDK compatible with the Gradle wrapper
- Android SDK Platform 37 and Android SDK Build Tools
- A device or emulator running Android 7.0 (API 24) or newer

### Build and install

```bash
git clone https://github.com/ankitkhatrik6/auren-apk.git
cd AUREN
./gradlew assembleDebug   # build the debug APK
./gradlew installDebug    # install on a connected device
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Debug APKs are for development, not production releases.

> [!TIP]
> Google Services configuration is optional; Gradle only warns when `google-services.json` is absent. The documented build needs no secrets or private service keys.

## Signed releases

The **AUREN Android CI** workflow runs unit tests and builds an unsigned debug APK on pushes and pull requests. It keeps no Actions artifacts, so routine runs don't use your artifact storage quota.

```mermaid
flowchart LR
    A["Push or pull request"] --> B["Unit tests"] --> C["Unsigned debug APK"]
    D["v* tag or manual run"] --> E["Decode keystore"] --> F["Signed app-release.apk"] --> G["GitHub Release"]
```

<details>
<summary><b>Publish a signed APK (no paid signing service)</b></summary>

<br>

**1. Create a release keystore and back it up**

```bash
keytool -genkeypair -v -keystore auren-release.jks -alias auren \
  -keyalg RSA -keysize 2048 -validity 10000
base64 -w 0 auren-release.jks > auren-release.jks.base64
```

**2. Add repository secrets** under **Settings → Secrets and variables → Actions → New repository secret**

| Secret | Value |
| :--- | :--- |
| `ANDROID_KEYSTORE_BASE64` | Full contents of `auren-release.jks.base64` |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | `auren`, or the alias you chose |
| `ANDROID_KEY_PASSWORD` | Password for that key |

**3. Tag a release**

Increase `versionCode` and update `versionName` in `app/build.gradle.kts`, commit, then create and push a matching tag (for example `v1.1.0`). Pushing a `v*` tag runs the signed release job. You can also select **AUREN Android CI → Run workflow**, choose the release branch, and enter a release tag; a manual run always attempts a signed release.

The workflow builds `app-release.apk` and attaches it directly to a GitHub Release, with no Actions artifact and no external signing service. The keystore is decoded only into the runner's temporary directory.

</details>

> [!CAUTION]
> Never commit the keystore or its base64 file. Keep a secure backup: losing the signing key prevents compatible future updates. Android only accepts an update with a higher version code and the same signing key.

## How the app is put together

AUREN is a native Kotlin application using Jetpack Compose and Material 3 for its interface. AndroidX Media3 handles playback and media sessions. Room stores library and journey data, while DataStore keeps preferences. Provider and repository boundaries keep local audio, music discovery, lyrics, and journey services separate from the screens that use them.

Journey search and routing use public OpenStreetMap ecosystem services (Photon, Nominatim, and OSRM). These community services have their own usage policies and availability; they are not operated by AUREN.

## Music sources and rights

Online discovery and stream resolution use InnerTubeX to communicate with YouTube Music endpoints. AUREN is an independent client and is not endorsed by YouTube or Google. Provider availability can change, and online content remains subject to the rights and terms of its providers and owners.

Offline saving is intended for audio files already in your device library. AUREN provides no general-purpose download feature for online streams. Only save or share media when you have the right to do so.

Lyrics come from third-party catalogs; their coverage, timing, and availability are outside AUREN's control.

> [!IMPORTANT]
> AUREN is under active development. Features, provider behavior, and supported Android versions may change. Current application ID: `com.auren.music`.

## Contributing

Bug reports and focused contributions are welcome.

- **Issues:** include the device or emulator, Android version, steps to reproduce, and relevant logs with personal data removed.
- **Code:** keep the scope clear and describe the behavior you verified.

## License

AUREN's source code is licensed under the **GNU General Public License, version 3**. See [`LICENSE`](LICENSE) for the complete terms. Third-party components may carry their own licenses; see [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) and the upstream projects.

```text
Copyright (C) 2026 Ankit Khatri KC
```

Unless a file or its upstream project says otherwise, AUREN project files are distributed under GPL-3.0. The GPL grants broad rights to use, study, modify, and redistribute the covered code; it does not grant rights to third-party music, artwork, names, or services.

## Acknowledgements

Built on the work of the Android, Kotlin, Jetpack Compose, Media3, InnerTubeX, OpenStreetMap, and open-source communities. Details are in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

<div align="center">

---

**If AUREN sounds good to you, consider starring the repository**

<img src="https://capsule-render.vercel.app/api?type=waving&color=0:24243e,50:302b63,100:0f0c29&height=100&section=footer" alt="" width="100%">

</div>
