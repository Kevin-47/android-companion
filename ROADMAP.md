# android-companion — Development Roadmap

**Author:** `kevingeorge`  
**Companion Desktop Repo:** [Kevin-47/windows-companion](https://github.com/Kevin-47/windows-companion)

This roadmap organizes development into **4 minimal, high-impact phases** so `android-companion` and `windows-companion` can evolve together cleanly without unnecessary overhead.

---

## Milestone Summary

| Milestone | Phase | Target Outcome | Status |
| :--- | :--- | :--- | :--- |
| **M1** | Phase 1 — Foundation & Stability | Reliable foreground service, flexible endpoint parsing, unit tests | ✅ Completed |
| **M2** | Phase 2 — Bidirectional Sync & Auto-Discovery | Typed JSON protocol, Android → PC push, zero-config mDNS | ✅ Completed |
| **M3** | Phase 3 — Rich Sync, Files & Remote Control | File/image transfer, clip history, notifications & PC remote deck | ✅ Completed |
| **M4** | Phase 4 — Security, Resilience & Architecture | PIN/TLS pairing, smart network recovery, `DataStore` & DI | ✅ Completed |

---

## Phase 1 — Foundation & Stability (Completed)
- Standardized project, Material 3 theme, and package namespace to `com.kevingeorge.androidcompanion`.
- Fixed `MainActivity` auto-reconnect loop so manual **Disconnect** stays disconnected.
- Fixed `ClipboardSyncService` to access `ClipboardManager` on the main thread and guard against empty `ClipData` and stale WebSocket callbacks.
- Added `ConnectionConfig` parser supporting `ws://`, `wss://`, `http://`, `host:port`, bare IPs, and JSON QR payloads, plus manual address entry.
- Added unit tests in `ConnectionConfigTest`.

---

## Phase 2 — Bidirectional Sync & Auto-Discovery (Completed)
1. **Typed JSON Message Protocol**
   - Implemented `CompanionMessage` (`type`, `payload`, `timestamp`, `deviceId`) with backward-compatible plain-text fallback and unit tests in `CompanionMessageTest`.
2. **Android → Windows Clipboard Push**
   - Added Android **Share Sheet** (`ACTION_SEND` `text/plain`) support in `MainActivity` & `AndroidManifest.xml`.
   - Added **Quick Settings Tile** (`ClipboardTileService`) and **Send Clipboard to PC** + **Auto-push clipboard on open** controls.
3. **Zero-Config LAN Discovery (mDNS / NSD)**
   - Implemented `NsdDiscoveryManager` (`NsdManager` + `MulticastLock`) to discover `_windows-companion._tcp.` on local Wi-Fi with 1-tap connect in the UI.

---

## Phase 3 — Rich Sync, Files & Remote Control (Completed)
1. **Bidirectional File & Image Transfer**
   - Implemented `FileTransferManager` + `ACTION_SEND` / `ACTION_SEND_MULTIPLE` (`*/*`) + in-app file picker with chunked WebSocket transfer (`file_meta`, `file_chunk`, `file_complete`), progress notifications, and `MediaStore` saving to `Downloads/android-companion`.
2. **Clipboard History & Smart Actions**
   - Implemented `ClipboardHistoryBuffer` (25-item deduplicated ring buffer) and `HistoryTab` with one-tap Copy, Re-send to PC, and smart **Open on Phone** / **Open on PC** URL actions.
3. **Notification Mirroring & PC Remote Deck**
   - Implemented `NotificationMirrorService` + `NotificationMirrorFilter` + searchable per-app allowlist in `MirrorTab`.
   - Implemented `RemoteCommand` and `RemoteTab` control deck for Play/Pause, Next/Previous, Volume slider + Mute, Lock/Sleep PC, and Open URL on PC.

---

## Phase 4 — Security, Resilience & Architecture (Completed)
1. **Authenticated Pairing & Encrypted Transport**
   - Implemented `PairingAuthPayload` (`AUTH_CHALLENGE`, `AUTH_RESPONSE`, `AUTH_OK`, `AUTH_ERROR`) with SHA-256 challenge digest, interactive 6-digit PIN dialog, and `TlsPinningHelper` for `wss://` with Trust-On-First-Use (TOFU) SHA-256 certificate pinning.
2. **Smart Network Resilience**
   - Implemented `ReconnectPolicy` (exponential backoff with jitter) and `NetworkMonitor` (`ConnectivityManager.NetworkCallback`) to trigger immediate reconnection when Wi-Fi recovers.
3. **Persistence, DI & Test Coverage**
   - Migrated preferences to Jetpack `DataStore` (`CompanionPreferencesStore`) with automatic legacy `SharedPreferences` migration and multi-PC `SavedPcProfile` switching.
   - Added `CompanionRepository`, Koin DI (`AppModule`, `AndroidCompanionApp`), `Phase4SecurityAndResilienceTest`, and `MainScreenComposeTest`.
