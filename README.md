# Sticker Bridge

**Turn sticker packs created or collected with Gemini into WhatsApp-ready sticker packs—directly on Android.**

Sticker Bridge exists because Gemini does not currently provide a built-in, ChatGPT-style flow for importing sticker packs directly into WhatsApp. Gemini can help create sticker artwork, but getting that artwork from a ZIP into WhatsApp still takes manual extraction, conversion and pack-import steps. Sticker Bridge fills that gap: share a supported ZIP from Gemini (or another Android app), prepare the stickers on-device, and hand the packs to WhatsApp through its supported import flow. It is an independent companion app—not an official Google, Gemini, OpenAI or WhatsApp product. Share a supported ZIP (or a selection of sticker images) from Android, review the pack, and hand it to WhatsApp using WhatsApp's supported sticker-pack ContentProvider and add-pack confirmation flow.

## The problem

Creating or collecting stickers is easy; getting them into WhatsApp is not.

A typical workflow can involve downloading a ZIP, finding and extracting it in a file manager, checking image formats, resizing and converting files to WhatsApp's required sticker format, splitting images into valid packs, and then importing each pack through a compatible sticker app. That is a lot of manual work—especially when an AI tool such as Gemini has already prepared the stickers in a ZIP.

Sticker Bridge brings those steps together on the phone. The goal is simple: **share the ZIP to Sticker Bridge, prepare the packs, and add them to WhatsApp.** No desktop computer or manual file conversion is required.

## How it works

1. **Create or collect stickers** with Gemini or another app, and get a supported ZIP file.
2. **Share the ZIP** from the Android share sheet and choose Sticker Bridge (or open the ZIP with Sticker Bridge).
3. **Review and prepare** the detected sticker pack or packs. You can also share multiple ZIPs or select multiple sticker images.
4. **Convert and organize.** Sticker Bridge validates supported images, converts them to WhatsApp-compatible WebP, and separates static and animated stickers into valid packs.
5. **Add to WhatsApp.** Sticker Bridge exposes the prepared packs through WhatsApp's sticker ContentProvider contract and launches WhatsApp's own add-pack confirmation screen. Confirm the import in WhatsApp.

## Features

- **Android sharing and file opening:** Receive supported ZIP files from Android apps using the share sheet / Open with flow.
- **Multiple inputs:** Handle multiple shared ZIPs and images, and create packs from three or more shared images.
- **ZIP pack parsing:** Read WhatsApp-style sticker archives containing `contents.json`, as well as ordinary ZIPs containing supported image files.
- **Image validation and conversion:** Process PNG, JPEG, WebP and GIF inputs; convert static images to transparent 512 × 512 WebP stickers and keep them within WhatsApp's 100 KB static-sticker limit.
- **Animated stickers:** Convert GIF animations to animated WebP and preserve supported animated WebP input.
- **Pack organization:** Enforce WhatsApp pack constraints and keep static and animated stickers in separate packs.
- **Local pack library:** Keep prepared packs on the device for later access and sharing.
- **Native WhatsApp handoff:** Use the WhatsApp sticker ContentProvider integration and WhatsApp's official add-pack confirmation flow rather than attempting to write into WhatsApp's private storage.
- **Background removal:** Remove people from image backgrounds offline with bundled Google ML Kit Selfie Segmentation. An optional remove.bg integration is also available.
- **Large-photo handling:** Downsample image decoding and respect EXIF orientation to reduce memory use and display photos correctly.

## Background removal and privacy

The on-device background-removal option uses Google's bundled ML Kit selfie segmentation and is intended for people—not arbitrary object segmentation.

The optional cloud background-removal option uses **remove.bg**, not Gemini. It requires an API key supplied by the user; the key is encrypted with Android Keystore. When this option is used, the selected image is uploaded to remove.bg and the service may consume paid API credits. Stickers and packs are otherwise processed and stored locally by the app.

Gemini is an optional upstream way to create or obtain sticker images and ZIP packs. Sticker Bridge does not require a Gemini API key and does not claim to generate sticker artwork with Gemini itself.

## Download and install

No computer is required. The project currently distributes a GitHub Actions build artifact (a debug APK), rather than a Play Store listing.

1. Open the [GitHub Actions page](https://github.com/satwikr/sticker-bridge/actions).
2. Open the latest successful **Android APK** run on the `main` branch.
3. In **Artifacts**, download `sticker-bridge-debug-apk`.
4. Open the downloaded ZIP on the Android phone and extract `app-debug.apk`.
5. Tap the APK to install. If Android asks, allow your browser or file manager to install unknown apps, then return to the installer.
6. Open Sticker Bridge. To use it with Gemini, share a supported ZIP from Gemini and choose Sticker Bridge from Android's share sheet. Review the pack and confirm **Add to WhatsApp** in WhatsApp.

Only install APKs downloaded from this repository's Actions runs or a future signed release linked here. A debug artifact is intended for testing and may show Android's normal sideloading warnings.

## Project layout and sticker-pack format

This is a conventional Android Gradle project, not a loose collection of files to copy into an `assets` folder:

- `app/src/main/java/com/satwikr/stickerbridge/` — Kotlin app code, ZIP importer, image processors, local pack store and WhatsApp ContentProvider.
- `app/src/main/res/` — Android resources such as XML provider paths.
- `app/src/test/` — unit tests.
- `app/build.gradle.kts` — Android SDK, version, ABI and dependency configuration.
- `.github/workflows/android.yml` — automated test and APK build workflow.

For incoming WhatsApp-style sticker ZIPs, the app understands the `contents.json` pack metadata convention. Imported packs are processed and stored in the app's private on-device storage; they are not shipped as bundled app assets. The ContentProvider exposes prepared packs to WhatsApp when the user chooses to add them.

## Supported inputs and limitations

- ZIP archives with WhatsApp-style `contents.json` metadata or ordinary supported image files.
- Shared PNG, JPEG, WebP and GIF images.
- Static image conversion and GIF / supported animated-WebP sticker workflows.
- **Video conversion is not currently supported.**
- On-device segmentation is person-focused; use the optional remove.bg service for its supported cloud background-removal workflow.
- AI text-to-sticker generation is not built into Sticker Bridge. Generate or collect the artwork elsewhere, then share the resulting files or ZIP to the app.
- WhatsApp displays its own confirmation before adding a pack; the user must approve the import there.

## Build

The project is an Android app built with Kotlin and Jetpack Compose.

- Minimum Android SDK: 23 (Android 6.0+; actual feature compatibility depends on device and WhatsApp version)
- Target Android SDK: 35
- Java: 17
- Gradle wrapper: 8.9
- Current application version: 0.6.0 (version code 6)

Build a debug APK with:

```bash
./gradlew testDebugUnitTest assembleDebug
```

The APK is generated at:

```
app/build/outputs/apk/debug/app-debug.apk
```

### GitHub Actions

The **Android APK** workflow runs unit tests and builds the debug APK on pushes to `main`. It uploads the APK as the `sticker-bridge-debug-apk` artifact for 90 days. The build is configured to package the native ABIs supplied by its dependencies rather than restricting the APK to the maintainer's Pixel. This is intended to cover common recent Android phones and tablets; it is not a claim that every device has been individually tested.

To download it without a computer, follow the steps in [Download and install](#download-and-install).

## Tech stack

- Kotlin
- Jetpack Compose / Material 3
- Android Sharesheet and intents
- WhatsApp sticker ContentProvider integration
- Google ML Kit Selfie Segmentation
- Android Keystore
- Gradle and GitHub Actions

## Project status and compatibility

The core ZIP/image-to-WhatsApp workflow has been exercised successfully on the maintainer's Android device. The project targets Android 6.0+ and now builds without a Pixel-only ABI restriction, allowing Gradle to package the native architectures actually provided by dependencies. Most current mainstream Android phones use ARM64, but compatibility still depends on the device, OS, native dependency support and WhatsApp version. The project has not been certified on every model; additional device testing is part of the roadmap.

The debug APK is available from Actions as described above. A signed, versioned public release is a separate distribution milestone.

## License

See [LICENSE](LICENSE) if present in this repository.
