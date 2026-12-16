# Sticker Bridge

A reusable Android workspace for preparing sticker packs and exporting them to WhatsApp.

## Current milestone

This repository currently contains the Android app foundation and a GitHub Actions workflow that builds a debug APK in the cloud. Sticker editing, animated sticker processing, pack persistence, AI integrations, and WhatsApp pack export are the next implementation milestones.

## Build an APK without a computer

1. Open the repository on the phone: https://github.com/satwikr/sticker-bridge
2. Open the **Actions** tab.
3. Select **Android APK**.
4. Tap **Run workflow** and confirm.
5. Open the completed workflow run.
6. Download the **sticker-bridge-debug-apk** artifact.
7. Extract the downloaded ZIP and install the APK on the Pixel.

The first build also runs automatically after commits to the main branch.

## Development

- Kotlin
- Jetpack Compose
- Minimum Android version: Android 6.0 (API 23)
- Target SDK: 35
- CI build: GitHub Actions
