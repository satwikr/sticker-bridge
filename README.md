# Sticker Bridge

Sticker Bridge is an Android app for turning sticker images and ZIP packs into WhatsApp-compatible sticker packs, with a low-step import flow from Gemini and other Android apps.

## Implemented

- Open ZIP files from Android apps using **Open with Sticker Bridge**.
- Receive one or multiple ZIPs and shared images.
- Import WhatsApp-style `contents.json` sticker packs and ordinary ZIPs containing PNG, JPEG, WebP, or GIF images.
- Import three or more shared images directly as a sticker pack.
- Convert static images to transparent 512×512 WebP stickers under WhatsApp's 100 KB limit.
- Convert GIF animations to animated WebP and preserve supported animated WebP files.
- Enforce WhatsApp pack sizes and separate static from animated stickers.
- Store packs locally and expose them through the WhatsApp sticker ContentProvider contract.
- Launch WhatsApp's official add-pack confirmation flow.
- Offline person-background removal using Google's bundled ML Kit selfie segmentation.
- Optional cloud background removal through remove.bg. The user supplies an API key, which is encrypted using Android Keystore. Cloud use uploads the selected image and may consume paid API credits.
- Image decoding is downsampled and EXIF-aware to reduce memory use with large phone photos.

## Current limitations

- Video to animated WebP conversion is not implemented; GIF and animated WebP input are supported.
- On-device segmentation targets people, not arbitrary objects.
- The cloud option uses remove.bg, not a Gemini model. It requires a separate remove.bg API key.
- AI text-to-sticker generation is not implemented.
- WhatsApp acceptance and the complete Gemini-to-WhatsApp flow still require a real-device test.

## Build in GitHub Actions

The `Android APK` workflow runs unit tests and builds a debug APK on pushes to `main`. It uploads the APK as `sticker-bridge-debug-apk` for 90 days.

No local computer is needed to build the APK. Open the repository's **Actions** tab on a phone to inspect completed runs and download the artifact.

## Stack

- Kotlin, Jetpack Compose
- Android min SDK 23, target SDK 35
- Google ML Kit Selfie Segmentation (bundled)
- GitHub Actions, Gradle 8.9, Java 17
