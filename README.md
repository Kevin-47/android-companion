# android-companion

The Android companion app for [Kevin-47/windows-companion](https://github.com/Kevin-47/windows-companion).

**Author:** `kevingeorge`

## Overview

`android-companion` connects to `windows-companion` over your local Wi-Fi network using WebSockets, enabling real-time clipboard synchronization and laying the foundation for cross-device workflows between Windows and Android.

## Features (Phases 1 & 2)

- **QR Code, Manual & mDNS Pairing:** Pair with `windows-companion` by scanning its QR code, entering `IP:PORT` manually, or discovering nearby PCs over LAN via mDNS (`_windows-companion._tcp.`).
- **Bidirectional Clipboard Sync:**
  - **PC → Android:** Foreground service (`ClipboardSyncService`) receives clipboard text from Windows and updates the Android clipboard safely on the main thread.
  - **Android → PC:** Push your Android clipboard using the **Send Clipboard to PC** button, the **Auto-push clipboard on open** toggle, the **Send to PC** Quick Settings tile, or Android's **Share Sheet** (`text/plain`).
- **Typed JSON Protocol:** Uses a `CompanionMessage` JSON envelope (`type`, `payload`, `timestamp`, `deviceId`) with automatic fallback for legacy plain-text payloads.

## How to Use

1. Ensure your Android device and Windows PC running `windows-companion` are on the **same Wi-Fi network**.
2. Start the companion server in `windows-companion`.
3. Open **android-companion** on your phone.
4. Tap **Scan PC QR Code** (or **Enter Address Manually** with `IP:PORT`, default port `8081`).
5. Once connected, text copied on your PC will sync to your Android clipboard.

## Roadmap

See [ROADMAP.md](ROADMAP.md) for the phased development plan (Phases 2–4) to expand `android-companion` with bidirectional sync, mDNS auto-discovery, file sharing, notification mirroring, and encrypted pairing.

## Building

Built with Kotlin and Jetpack Compose in Android Studio (`com.kevingeorge.androidcompanion`). Open the project folder in Android Studio or run `./gradlew assembleDebug` with a configured JDK & Android SDK.
