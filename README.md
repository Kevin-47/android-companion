# android-companion

<p align="center">
  <strong>Seamless LAN bridge between your Android phone and Windows PC.</strong><br/>
  The official Android companion app for <a href="https://github.com/Kevin-47/windows-companion">Kevin-47/windows-companion</a>.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Kotlin-2.2.21-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.2.21" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Min%20SDK-28%20(Android%209)-3DDC84?logo=android&logoColor=white" alt="Min SDK 28" />
  <img src="https://img.shields.io/badge/Target%20SDK-34-3DDC84?logo=android&logoColor=white" alt="Target SDK 34" />
  <img src="https://img.shields.io/badge/Transport-WebSocket%20%2B%20mDNS-0A66C2" alt="WebSocket + mDNS" />
</p>

---

## Overview

`android-companion` connects your Android device to [`windows-companion`](https://github.com/Kevin-47/windows-companion) over your local Wi-Fi network using WebSockets and mDNS auto-discovery. It delivers real-time bidirectional clipboard synchronization today and is architected to expand into file sharing, notification mirroring, and remote PC controls in minimal, focused phases.

**Author:** `kevingeorge` · **Package:** `com.kevingeorge.androidcompanion`

---

## Key Features

| Capability | Details |
| :--- | :--- |
| **Zero-Config LAN Discovery** | Automatically discovers nearby `windows-companion` instances via mDNS/NSD (`_windows-companion._tcp.`) with 1-tap connect. |
| **Flexible Pairing** | Pair via QR code scan (ZXing), manual `IP:PORT` / URL entry (`ws://`, `wss://`, JSON QR payloads), or mDNS discovery. |
| **PC → Android Sync** | `ClipboardSyncService` foreground service listens over WebSocket and safely updates the Android `ClipboardManager` on the main thread. |
| **Android → PC Push** | Push text via **Send Clipboard to PC**, **Auto-push clipboard on open**, **Quick Settings Tile** (`ClipboardTileService`), or Android's **Share Sheet** (`text/plain`). |
| **Bidirectional File Transfer** | Share files/images via Share Sheet (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`) or in-app picker (`FileTransferManager`), and receive PC files into `Downloads/android-companion`. |
| **Clipboard History & Smart Actions** | Local ring-buffer (`ClipboardHistoryBuffer`, up to 25 items) with one-tap copy, re-send, and smart **Open on Phone** / **Open on PC** URL actions. |
| **Notification Mirroring & PC Remote** | `NotificationMirrorService` with searchable per-app allowlist, plus a Compose remote deck (Media, Volume, Lock/Sleep, Open URL) over `MessageType.COMMAND`. |
| **Typed JSON Protocol** | `CompanionMessage` JSON envelope (`clipboard`, `file_meta`, `file_chunk`, `file_complete`, `notification`, `command`, `ping/pong`, `device_info`) with plain-text fallback. |

---

## Architecture

`android-companion` follows a reactive, service-backed architecture: UI and system entry points trigger `ClipboardSyncService`, which owns the OkHttp WebSocket lifecycle and publishes state through `ClipboardState` (`StateFlow`).

```mermaid
flowchart LR
    subgraph Entry["UI & System Entry Points"]
        UI["MainActivity + CompanionTabs\n(Sync / History / Remote / Mirror)"]
        VM["MainViewModel"]
        Tile["ClipboardTileService\n(Quick Settings Tile)"]
        Share["Android Share Sheet\n(ACTION_SEND / SEND_MULTIPLE)"]
        Mirror["NotificationMirrorService\n(NotificationListenerService)"]
    end

    subgraph Core["State, Config & Discovery"]
        State["ClipboardState\n(StateFlows + History + Transfers)"]
        Config["ConnectionConfig\n(URL / JSON / IP Parser)"]
        Proto["CompanionMessage\n+ RemoteCommand / Payloads"]
        NSD["NsdDiscoveryManager\n(mDNS _windows-companion._tcp.)"]
    end

    subgraph Service["Background Sync & Transfer"]
        FG["ClipboardSyncService\n(Foreground Service + OkHttp WS)"]
        Files["FileTransferManager\n(Chunked WS + MediaStore)"]
        Clip["Android ClipboardManager"]
    end

    PC["windows-companion\n(Windows PC on LAN)"]

    UI <--> VM
    VM <--> State
    UI --> Config
    UI --> NSD
    NSD --> State
    Tile --> FG
    Share --> FG
    Mirror --> FG
    UI --> FG
    FG <--> State
    FG <--> Proto
    FG <--> Files
    FG <--> Clip
    FG <-->|"WebSocket (LAN)"| PC
```

### Module Layout

```text
app/src/main/java/com/kevingeorge/androidcompanion/
├── MainActivity.kt               # NavigationBar host, QR scanner, Share Sheet & file picker
├── CompanionTabs.kt              # History, Remote Control, Mirroring, and Transfers UI
├── MainViewModel.kt              # Exposes ClipboardState flows to Compose UI
├── ClipboardState.kt             # Reactive StateFlows for sync, history, transfers & mirror prefs
├── ClipboardHistory.kt           # Bounded ring-buffer (25 items) & URL extraction helpers
├── ClipboardSyncService.kt       # Foreground WebSocket service & Android ClipboardManager bridge
├── FileTransferManager.kt        # Chunked WebSocket file upload/download & MediaStore saving
├── NotificationMirrorService.kt  # NotificationListenerService forwarding alerts to PC
├── NotificationMirrorFilter.kt   # Pure-JVM allowlist and ongoing/summary filter rules
├── ClipboardTileService.kt       # Quick Settings tile for one-tap clipboard push
├── NsdDiscoveryManager.kt        # Android NSD (mDNS) discovery with MulticastLock
├── CompanionMessage.kt           # Typed JSON envelope with legacy plain-text fallback
├── RemoteCommand.kt              # Structured PC remote control actions (media, volume, power, URL)
├── ProtocolPayloads.kt           # FileMeta, FileChunk, FileComplete, and Notification payloads
├── JsonCodec.kt                  # Lightweight pure-JVM JSON helper
├── ConnectionConfig.kt           # Flexible endpoint parser (ws/wss/http/host:port/JSON QR)
├── ConnectionStatus.kt           # DISCONNECTED, CONNECTING, CONNECTED, ERROR
└── ui/theme/                     # Material 3 color, typography, and theme definitions
```

---

## Milestones & Roadmap

Development is organized into **4 minimal, high-impact phases** so `android-companion` and `windows-companion` evolve in lockstep without unnecessary complexity.

| Milestone | Phase | Focus | Status |
| :--- | :--- | :--- | :--- |
| **M1** | **Phase 1 — Foundation & Stability** | Namespace setup, main-thread clipboard safety, disconnect fix, `ConnectionConfig` parser & unit tests | ✅ Completed |
| **M2** | **Phase 2 — Bidirectional Sync & Discovery** | `CompanionMessage` JSON protocol, Share Sheet, Quick Settings Tile, mDNS (`NsdDiscoveryManager`) | ✅ Completed |
| **M3** | **Phase 3 — Rich Sync, Files & Remote Control** | File/image transfer, clipboard history & smart URL actions, notification mirroring & PC remote deck | ✅ Completed |
| **M4** | **Phase 4 — Security, Resilience & Architecture** | PIN/token pairing + `wss://` TLS pinning, `NetworkCallback` smart reconnect, `DataStore` & DI | 🚧 Planned |

<details>
<summary><strong>View Detailed Phase Breakdown</strong></summary>

### Phase 1 — Foundation & Stability ✅
- Standardized package namespace (`com.kevingeorge.androidcompanion`) and Material 3 theme.
- Fixed manual **Disconnect** behavior and main-thread `ClipboardManager` updates.
- Added `ConnectionConfig` parser (`ws://`, `wss://`, `http://`, `host:port`, JSON QR) with `ConnectionConfigTest`.

### Phase 2 — Bidirectional Sync & Auto-Discovery ✅
- Implemented `CompanionMessage` (`clipboard`, `ping`, `pong`, `command`, `device_info`) with plain-text fallback and `CompanionMessageTest`.
- Added Android **Share Sheet** (`ACTION_SEND`), **Quick Settings Tile** (`ClipboardTileService`), and **Auto-push on open**.
- Added zero-config LAN discovery via `NsdDiscoveryManager` (`_windows-companion._tcp.`).

### Phase 3 — Rich Sync, Files & Remote Control ✅
- **Bidirectional File & Image Transfer:** Share files/images from Android (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`) and save incoming PC files to `Downloads/android-companion` via `MediaStore`.
- **Clipboard History & Smart Actions:** Local ring-buffer of recent clips with one-tap copy, re-send, and quick URL open actions.
- **Notification Mirroring & PC Remote Deck:** Optional `NotificationListenerService` (per-app allowlist) plus a Compose remote control deck (Play/Pause, Next/Prev, Volume, Lock/Sleep) built on `MessageType.COMMAND`.

### Phase 4 — Security, Resilience & Architecture 🚧
- **Authenticated Pairing & TLS:** 6-digit PIN / pairing token handshake during QR/mDNS pairing and optional `wss://` with local certificate pinning (TOFU).
- **Smart Network Resilience:** `ConnectivityManager.NetworkCallback` + exponential backoff with jitter to recover seamlessly across Wi-Fi drops.
- **Persistence & Clean DI:** Migrate preferences to Jetpack `DataStore` (multi-PC saved profiles), extract a repository layer with Hilt/Koin, and add Compose UI tests.

</details>

> See [ROADMAP.md](ROADMAP.md) for the full technical checklist per phase.

---

## How to Use

1. Ensure your Android phone and Windows PC running `windows-companion` are on the **same Wi-Fi network**.
2. Start the companion server in `windows-companion`.
3. Open **android-companion** on your phone.
4. Connect using any of the three methods:
   - Tap a discovered PC under **Nearby Devices (mDNS)**.
   - Tap **Scan PC QR Code**.
   - Tap **Enter Address Manually** (e.g., `192.168.1.10:8081`, default port `8081`).
5. Copy text on Windows to sync to Android, or use **Send Clipboard to PC**, the **Quick Settings Tile**, or Android's **Share Sheet** to push text to Windows.

---

## Building & Testing

Built with **Kotlin 2.2.21**, **Jetpack Compose**, **OkHttp 5.2.1**, and **ZXing** (`compileSdk 36`, `minSdk 28`, `targetSdk 34`).

```bash
# Build debug APK
./gradlew assembleDebug

# Run JVM unit tests (ConnectionConfigTest, CompanionMessageTest)
./gradlew testDebugUnitTest
```

Or open the repository directly in **Android Studio**.
