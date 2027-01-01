# 212 Tuner

212 Tuner is an early beta Android app for Predator 212 and clone engines. It listens with the phone microphone, estimates RPM, and scores how steady the engine is. From there it walks through guided carburetor tuning, a camera screw guide that can learn fuel/air screw direction, jet recommendations, and an optional training-data program that stays off until you opt in.

This is a tuning aid. It is **not a certified tachometer**. Readings can be wrong, especially at idle, in wind, or around other engines.

## Safety

- Wear hearing protection.
- Keep hands, clothing, and the phone clear of the hot muffler, exhaust blast, and rotating parts.
- Hold the phone 30–50 cm from the muffler. Do not put it in the exhaust stream.
- Work outdoors or with strong ventilation.
- Stock governed wide-open throttle is about 3600 RPM. Stock rotating parts can fail above 5000 RPM. Do not overspeed a stock flywheel or rod.
- Before removing the float bowl, shut the fuel valve and drain the bowl.
- Follow the engine and carburetor maker’s service instructions. Stop if anything feels unsafe.

## Install the APK from Releases

Early builds are sideloaded from GitHub Releases. They are debug-signed, so you must uninstall this beta before installing a later Play Store version (the signatures will not match).

1. Open [Releases](https://github.com/TheFlipcyde/212-tuner/releases) and download `212-tuner-1.0.0-beta.1.apk` (or the latest APK on that page).
2. On the phone, allow installs from the browser or file manager you used: **Settings → Apps → Special app access → Install unknown apps**, then turn on **Allow from this source**.
3. Open the downloaded APK and install **212 Tuner**.
4. Launch the app and grant **Microphone**. Grant **Camera** when you open **Cam**.

Minimum Android version: **8.0 (API 26)**.

If you opt in, training uploads go to `https://tuner-training.apps.grok.bot`. Review before upload is off by default for new installs and new opt-ins. The program stays off until you opt in.

## 1.0.5

See [CHANGELOG.md](CHANGELOG.md). Opening Cam no longer starts listening. The microphone starts only from Listen or a guided step you started. The Live graph labels RPM and time. No new tuning features.

## 1.0.4

See [CHANGELOG.md](CHANGELOG.md). Review before upload is off by default for new installs and new opt-ins. Consent text is shorter. No new features.

## 1.0.3

See [CHANGELOG.md](CHANGELOG.md). Consent and training text meets contrast requirements in light and dark themes. No new features.

## 1.0.2

See [CHANGELOG.md](CHANGELOG.md). The main screens show shorter labels. Longer explanations sit behind Why, and raw RPM details sit behind Details. The Stage 1 tools are unchanged.

## 1.0.1

See [CHANGELOG.md](CHANGELOG.md). The camera guide uses a larger preview, draws the turn on the screw that needs it, and dims the other marks. RPM lock, stability scoring, and the training review queue include the field-test fixes listed there.

## Report bugs

Use [GitHub Issues](https://github.com/TheFlipcyde/212-tuner/issues) for now. Include:

- Phone model
- Android version
- Carb setup (mixture screw Fuel / Air / Unknown, jet sizes, mods, altitude)
- Steps to reproduce
- The session CSV from the last measurement, if you have one (Setup → Report a bug / Send feedback can attach it to an email draft; you can also copy the CSV into the issue)

Feature ideas belong in Issues as well.

## Build from source

Requirements:

- [Android Studio](https://developer.android.com/studio)
- Gradle JDK **21** (Android Studio: Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK)
- Android SDK 36

```bash
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

DSP and app unit tests:

```bash
./gradlew :dsp:test :app:testDebugUnitTest
```

Release signing is optional for local work. Copy `keystore.properties.example` to `~/AndroidKeys/keystore.properties`, or set `TUNER_KEYSTORE_PROPS` to that file. Never commit a keystore, `keystore.properties`, `.env` files, or other secrets.

## Project layout

- `app/` — Kotlin / Jetpack Compose Android app
- `dsp/` — RPM, stability, camera-guide, and training helpers, with unit tests
- `backend/` — optional training-data ingestion service (not live yet)
- `play-store/` — listing text, privacy policy, and graphics

## Beta status

212 Tuner is early software for invited testers. Expect rough edges, missing automatic screw detection, and RPM estimates that are useful for tuning but not certified measurements.
