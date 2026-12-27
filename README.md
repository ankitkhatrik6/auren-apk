# AUREN

**Pure sound. Zero noise.**

AUREN is an Android music player built around a simple idea: listening should feel considered, not cluttered. It brings on-device audio and online music discovery into a calm, dark interface, with a full-screen player, synced lyrics, a five-band equalizer, and a library that stays yours.

> AUREN is an independent, community-oriented Android project. It is not affiliated with YouTube, Google, LRCLIB, or Kugou.

## Listening, with room to breathe

- **Your device library** — browse and play local audio, with favorites, playlists, and listening history.
- **Online discovery** — search tracks, artists, albums, and playlists through the InnerTube provider.
- **Playback that stays with you** — queue controls, background playback, lock-screen and notification controls, and a dedicated player experience.
- **Lyrics in time** — find synchronized lyrics through LRCLIB, with a Kugou lookup fallback.
- **Shape the sound** — use playback presets and a five-band custom equalizer.
- **A library that remembers** — organize playlists, revisit listening history, and save available device audio for offline playback.
- **AUREN Journey** — plan a destination, follow a route with foreground location tracking, and keep journey memories alongside the music.
- **Made to feel coherent** — artwork-led colors, adaptive presentation, and a focused dark visual system.

## Project status

AUREN is under active development. The repository currently builds an Android application with version `1.0` and application ID `com.auren.music`. Features, provider behavior, and supported Android versions may change as the project evolves.

## Build from source

### Requirements

- Android Studio with a JDK compatible with the Gradle wrapper
- Android SDK Platform 37 and the Android SDK Build Tools installed
- An Android device or emulator running Android 7.0 (API 24) or newer

### Build

Clone the repository and build the debug APK with the Gradle wrapper:

```bash
git clone https://github.com/ankitkhatrik6/AUREN.git
cd AUREN
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. To install it on a connected device:

```bash
./gradlew installDebug
```

Google Services configuration is optional for this build; Gradle warns when `google-services.json` is absent. No secrets or private service keys are required by the documented build steps.

## GitHub Actions builds and signed releases

The `AUREN Android CI` workflow runs unit tests and builds an unsigned debug APK on pushes and pull requests. It does not retain APKs as Actions artifacts, so routine CI runs do not consume the repository's Actions artifact storage quota. For a local debug APK, run `./gradlew assembleDebug`; it is written to `app/build/outputs/apk/debug/app-debug.apk`. Debug APKs are for development and are not suitable as production releases.

To publish a signed APK without a paid signing service:

1. Create a release keystore locally and keep it backed up. Android signing keys are needed to update the same installed app later.

   ```bash
   keytool -genkeypair -v -keystore auren-release.jks -alias auren \
     -keyalg RSA -keysize 2048 -validity 10000
   base64 -w 0 auren-release.jks > auren-release.jks.base64
   ```

2. In the GitHub repository, open **Settings → Secrets and variables → Actions → New repository secret** and add:

   | Secret | Value |
   | --- | --- |
   | `ANDROID_KEYSTORE_BASE64` | Full contents of `auren-release.jks.base64` |
   | `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
   | `ANDROID_KEY_ALIAS` | `auren`, or the alias you chose |
   | `ANDROID_KEY_PASSWORD` | Password for that key |

3. Increase `versionCode` and update `versionName` in `app/build.gradle.kts`, commit the version change, then create and push a matching tag (for example `v1.0.1`). Pushing a `v*` tag runs the signed release job automatically. You can also select **AUREN Android CI → Run workflow**, choose the release branch, and enter a release tag; a manual run always attempts a signed release.

The workflow builds `app-release.apk` and attaches it directly to a GitHub Release. It does not upload an Actions artifact. The keystore is decoded only into the runner's temporary directory. Never commit the keystore or its base64 file; keep the original secure backup because losing the signing key prevents compatible future updates. The workflow uses GitHub Actions and GitHub Releases directly, with no external signing service.

Android only accepts an update when its version code is higher and its signing key matches the installed app.

## How the app is put together

AUREN is a native Kotlin application using Jetpack Compose and Material 3 for its interface. AndroidX Media3 handles playback and media sessions. Room stores library and journey data, while DataStore keeps preferences. Provider and repository boundaries keep local audio, music discovery, lyrics, and journey services separate from the screens that use them.

Journey search and routing use public OpenStreetMap ecosystem services (Photon, Nominatim, and OSRM). These community services have their own usage policies and availability; they are not operated by AUREN.

## Music sources and rights

Online discovery and stream resolution use InnerTubeX to communicate with YouTube Music endpoints. AUREN is an independent client and is not endorsed by YouTube or Google. Provider availability can change, and online content remains subject to the rights and terms of its respective providers and owners.

Offline saving in AUREN is intended for audio files available in the user's device library. The app does not provide a general-purpose download feature for online streams. Only save or share media when you have the right to do so.

Lyrics are retrieved from third-party catalogs. Their coverage, timing, and availability are outside AUREN's control.

## Licensing

AUREN's source code is licensed under the **GNU General Public License, version 3**. See [`LICENSE`](LICENSE) for the complete terms. Third-party components may carry their own licenses; see [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) and the relevant upstream projects for details.

```text
Copyright (C) 2026 Ankit Khatri KC
```

Unless a file or its upstream project says otherwise, the AUREN project files are distributed under GPL-3.0. The GPL grants broad rights to use, study, modify, and redistribute the covered code under its terms; it does not grant rights to third-party music, artwork, names, or services.

## Contributing

Bug reports and focused contributions are welcome. For a useful issue, include the device or emulator, Android version, steps to reproduce, and relevant logs with personal data removed. For code changes, keep the scope clear and describe the behavior you verified.

## Acknowledgements

AUREN is built on the work of the Android, Kotlin, Jetpack Compose, Media3, InnerTubeX, OpenStreetMap, and open-source communities. Third-party attribution and license details are listed in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
