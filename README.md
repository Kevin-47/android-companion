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
  <img src="https://img.shields.io/badge/Transport-WebSocket%20%2B%20WSS%20%2B%20mDNS-0A66C2" alt="WebSocket + WSS + mDNS" />
  <img src="https://img.shields.io/badge/Architecture-Koin%20DI%20%2B%20DataStore-5C6BC0" alt="Koin DI + DataStore" />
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
| **Authenticated Pairing & TLS** | Challenge/PIN & pairing-token handshake (`AUTH_CHALLENGE` / `AUTH_RESPONSE`) plus `wss://` TLS with Trust-On-First-Use (TOFU) SHA-256 certificate pinning (`TlsPinningHelper`). |
| **Smart Network Resilience** | Exponential backoff with jitter (`ReconnectPolicy`) paired with `ConnectivityManager.NetworkCallback` (`NetworkMonitor`) for instant Wi-Fi recovery. |
| **Multi-PC Profiles & DI** | Jetpack `DataStore` persistence (`CompanionPreferencesStore`) with automatic legacy `SharedPreferences` migration, `CompanionRepository`, and Koin DI (`AppModule`). |
| **Typed JSON Protocol** | `CompanionMessage` JSON envelope (`clipboard`, `file_*`, `notification`, `command`, `auth_*`, `ping/pong`, `device_info`) with plain-text fallback. |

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

    subgraph Core["DI, Persistence & Discovery"]
        Repo["CompanionRepository\n+ DataStore (Multi-PC Profiles)"]
        State["ClipboardState\n(StateFlows + History + Transfers)"]
        Config["ConnectionConfig\n(URL / JSON / TLS / Token / Pin)"]
        Proto["CompanionMessage\n+ Auth / Remote / File Payloads"]
        NSD["NsdDiscoveryManager\n(mDNS _windows-companion._tcp.)"]
    end

    subgraph Service["Background Sync, Security & Transfer"]
        FG["ClipboardSyncService\n(Foreground Service + OkHttp WS)"]
        TLS["TlsPinningHelper\n(wss:// TOFU Pinning)"]
        Net["NetworkMonitor + ReconnectPolicy\n(NetworkCallback + Backoff)"]
        Files["FileTransferManager\n(Chunked WS + MediaStore)"]
        Clip["Android ClipboardManager"]
    end

    PC["windows-companion\n(Windows PC on LAN)"]

    UI <--> VM
    VM <--> Repo
    Repo <--> State
    UI --> Config
    UI --> NSD
    NSD --> State
    Tile --> FG
    Share --> FG
    Mirror --> FG
    UI --> FG
    FG <--> Repo
    FG <--> Proto
    FG <--> TLS
    FG <--> Net
    FG <--> Files
    FG <--> Clip
    FG <-->|"ws:// or wss:// (LAN)"| PC
```

### Module Layout

```text
app/src/main/java/com/kevingeorge/androidcompanion/
├── AndroidCompanionApp.kt        # Application class initializing Koin DI
├── AppModule.kt                  # Koin module wiring DataStore, Repository, NSD & ViewModel
├── MainActivity.kt               # NavigationBar host, QR scanner, Share Sheet, PIN & profile UI
├── CompanionTabs.kt              # Saved PCs, History, Remote Control, Mirroring, Transfers UI
├── MainViewModel.kt              # ViewModel backed by CompanionRepository
├── CompanionRepository.kt        # Mediates DataStore persistence and reactive ClipboardState
├── CompanionPreferencesStore.kt  # Jetpack DataStore persistence + SharedPreferences migration
├── SavedPcProfile.kt             # Multi-PC profile model with TLS & cert pin metadata
├── ClipboardState.kt             # Reactive StateFlows for sync, history, transfers & profiles
├── ClipboardHistory.kt           # Bounded ring-buffer (25 items) & URL extraction helpers
├── ClipboardSyncService.kt       # Foreground WebSocket service, auth handshake & reconnect loop
├── ReconnectPolicy.kt            # Exponential backoff with jitter
├── NetworkMonitor.kt             # ConnectivityManager.NetworkCallback for Wi-Fi recovery
├── TlsPinningHelper.kt           # wss:// SSLContext + TOFU SHA-256 certificate pinning
├── PairingAuthPayload.kt         # Challenge/PIN/token auth payloads & SHA-256 digest
├── FileTransferManager.kt        # Chunked WebSocket file upload/download & MediaStore saving
├── NotificationMirrorService.kt  # NotificationListenerService forwarding alerts to PC
├── NotificationMirrorFilter.kt   # Pure-JVM allowlist and ongoing/summary filter rules
├── ClipboardTileService.kt       # Quick Settings tile for one-tap clipboard push
├── NsdDiscoveryManager.kt        # Android NSD (mDNS) discovery with MulticastLock
├── CompanionMessage.kt           # Typed JSON envelope with legacy plain-text fallback
├── RemoteCommand.kt              # Structured PC remote control actions (media, volume, power, URL)
├── ProtocolPayloads.kt           # FileMeta, FileChunk, FileComplete, and Notification payloads
├── JsonCodec.kt                  # Lightweight pure-JVM JSON helper
├── ConnectionConfig.kt           # Flexible endpoint parser (ws/wss/http/host:port/JSON QR/pin)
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
| **M4** | **Phase 4 — Security, Resilience & Architecture** | PIN/token pairing + `wss://` TLS pinning, `NetworkCallback` smart reconnect, `DataStore` & DI | ✅ Completed |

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

### Phase 4 — Security, Resilience & Architecture ✅
- **Authenticated Pairing & TLS:** 6-digit PIN / pairing token handshake during QR/mDNS pairing and optional `wss://` with local certificate pinning (TOFU).
- **Smart Network Resilience:** `ConnectivityManager.NetworkCallback` + exponential backoff with jitter to recover seamlessly across Wi-Fi drops.
- **Persistence & Clean DI:** Migrate preferences to Jetpack `DataStore` (multi-PC saved profiles), extract a repository layer with Hilt/Koin, and add Compose UI tests.

</details>

> See [ROADMAP.md](ROADMAP.md) for the full technical checklist per phase.

---

## Wire Protocol Reference

All WebSocket text frames use a `CompanionMessage` JSON envelope (with automatic plain-text fallback for legacy `clipboard` messages):

```json
{
  "type": "clipboard | file_meta | file_chunk | file_complete | notification | command | auth_challenge | auth_response | auth_ok | auth_error | device_info | ping | pong",
  "payload": "<string or serialized JSON payload>",
  "timestamp": 1733620000000,
  "deviceId": "Google Pixel 9"
}
```

| `type` | Direction | `payload` Schema |
| :--- | :--- | :--- |
| `clipboard` | Bidirectional | Plain clipboard text |
| `file_meta` | Bidirectional | `{"transferId","fileName","mimeType","sizeBytes","totalChunks"}` |
| `file_chunk` | Bidirectional | `{"transferId","index","data"}` (Base64 chunk, 48 KB raw) |
| `file_complete` | Bidirectional | `{"transferId","fileName"}` |
| `notification` | Android → PC | `{"packageName","appName","title","text","timestamp"}` |
| `command` | Android → PC | `{"action":"media_play_pause \| media_next \| media_prev \| volume_set \| volume_mute \| lock_pc \| sleep_pc \| open_url","value":"..."}` |
| `auth_challenge` | PC → Android | `{"nonce":"...","requiresPin":true}` |
| `auth_response` | Android → PC | `{"token","pin","deviceId","digest"}` (SHA-256 of `nonce:secret`) |

---

## Permissions

| Permission | Purpose |
| :--- | :--- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | WebSocket communication and `ConnectivityManager.NetworkCallback` Wi-Fi recovery |
| `CHANGE_WIFI_MULTICAST_STATE` | mDNS/NSD LAN discovery (`_windows-companion._tcp.`) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `POST_NOTIFICATIONS` | Persistent background sync service and file transfer progress alerts |
| `CAMERA` | Optional ZXing QR code pairing |
| `BIND_NOTIFICATION_LISTENER_SERVICE` | Optional Android → PC notification mirroring (user-granted in Settings) |
| `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="28"`) | Fallback saving to `Downloads/android-companion` on Android 9 (`MediaStore` on Android 10+) |

---

## How to Use

1. Ensure your Android phone and Windows PC running `windows-companion` are on the **same Wi-Fi network**.
2. Start the companion server in `windows-companion`.
3. Open **android-companion** and connect from the **Sync** tab via:
   - **Nearby PCs (mDNS)** — tap **Scan LAN** and pick your PC.
   - **Scan PC QR Code** — supports `ws://`, `wss://`, and JSON QR payloads (`ip`, `port`, `tls`, `token`, `pin`).
   - **Enter Address Manually** — configure host/IP, optional PC name, `Use TLS (wss://)`, and optional pairing token/PIN.
   - **Saved PCs** — switch between previously connected PCs with 1 tap or unpin a TOFU certificate.
4. Use the 4 navigation tabs:
   - **Sync:** Push clipboard text, share files/images (**Send Files / Images to PC** or Android **Share Sheet**), and track active transfers.
   - **History:** Browse the 25-item clipboard ring buffer, copy, re-send to PC, or open detected URLs on phone/PC.
   - **Remote:** Control PC media playback, volume/mute, Lock/Sleep, or open URLs on Windows.
   - **Mirror:** Grant Notification Access, toggle mirroring, and customize the searchable per-app allowlist.

---

## Building & Testing

Built with **Kotlin 2.2.21**, **Jetpack Compose**, **OkHttp 5.2.1**, **Jetpack DataStore 1.1.1**, **Koin 4.0.0**, and **ZXing** (`compileSdk 36`, `minSdk 28`, `targetSdk 34`).

```bash
# Build debug APK
./gradlew assembleDebug

# Run JVM unit tests (ConnectionConfigTest, CompanionMessageTest, Phase3ModelsTest, Phase4SecurityAndResilienceTest)
./gradlew testDebugUnitTest

# Run Compose UI instrumented tests (requires emulator or connected device)
./gradlew connectedDebugAndroidTest
```

Or open the repository directly in **Android Studio**.
