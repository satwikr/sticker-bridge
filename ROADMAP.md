# Sticker Bridge — completion roadmap

This roadmap is for incremental, low-risk improvements after the maintainer-confirmed working 0.6.0 workflow. Preserve the existing Gemini/ZIP → Sticker Bridge → WhatsApp path; do not replace a working flow just to refactor it.

## Working baseline

- The maintainer has tested the core workflow on a real Android phone and reported that it works perfectly.
- Keep the current import, conversion, pack library and WhatsApp ContentProvider handoff as regression-critical behavior.
- Do not ask the maintainer to install intermediate builds. Ask for a device test only when a meaningful milestone is ready and automated checks pass.

## Ordered work

### 1. Compatibility and distribution
- [x] Remove the Pixel-only ARM64 ABI filter so dependency-provided ABIs can be packaged.
- [ ] Inspect native ABIs actually shipped by every native dependency and publish a compatibility matrix.
- [ ] Add CI checks for APK contents / ABI packaging and minimum-SDK compatibility.
- [ ] Produce a signed, versioned release APK (and optionally an AAB) with a documented signing-key process; never commit signing secrets.
- [ ] Verify install/upgrade behavior on representative recent devices: Pixel, Samsung Galaxy, OnePlus, Xiaomi/Redmi, Motorola and Nothing. Prioritize Android 13–16 and common ARM64 hardware.

### 2. Importer hardening
- [ ] Add automated tests for valid WhatsApp-style contents.json archives, ordinary ZIPs, multiple archives, duplicate names, unsupported files and empty archives.
- [x] Validate manifest-provided sticker paths before ZIP lookup so absolute paths and parent-directory traversal cannot fall through to basename matching.
- [x] Reject unsafe ZIP entry paths (absolute paths, Windows drive paths, parent-directory traversal and control characters) and cover them with unit tests.
- [x] Reject duplicate ZIP entry paths (case-insensitive, locale-independent lookup) instead of silently replacing an earlier entry.
- [ ] Defend against malformed archives, ZIP bombs, oversized entries, excessive file counts and decompression/memory exhaustion.
- [ ] Improve actionable error messages while keeping partial successful imports recoverable.
- [ ] Verify Android Sharesheet handling for ACTION_VIEW, ACTION_SEND and ACTION_SEND_MULTIPLE across common file providers and MIME types.

### 3. Sticker format and animation support
- [ ] Add conversion tests for PNG, JPEG, WebP, GIF and animated WebP, including transparency, EXIF rotation, large images and corrupt files.
- [ ] Evaluate video-to-animated-WebP conversion with Android-supported codecs; enforce WhatsApp frame, duration, dimension and file-size constraints.
- [ ] Handle codec/device capability differences gracefully and retain a clear unsupported-format path.
- [ ] Test static/animated separation, pack size boundaries and preview fidelity.

### 4. Background removal and creation
- [ ] Evaluate a supported on-device general-object segmentation option; keep person segmentation as the reliable offline fallback.
- [ ] Document remove.bg cloud processing, API-key handling, privacy and possible paid usage in-app and in the README.
- [ ] Keep AI artwork generation separate from the importer. Do not imply Gemini API generation exists unless a real integration is implemented and tested.

### 5. WhatsApp integration and quality
- [ ] Add tests for the sticker ContentProvider contract, metadata, sticker file access and pack handoff.
- [ ] Verify WhatsApp Messenger and WhatsApp Business behavior where available.
- [ ] Add instrumentation tests and a repeatable manual device-test checklist.
- [ ] Run the complete regression suite before each release and retain the maintainer-confirmed happy path.

## Working cadence

Take one small, reviewable task per work session. Prefer tests and safety hardening before adding new codecs or AI features. Stop and ask the maintainer only when a decision, credential, real-device observation or product preference is genuinely required. Do not claim work is continuing between sessions unless an actual scheduled run performs and reports work.
