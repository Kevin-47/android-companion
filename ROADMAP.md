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
| **M3** | Phase 3 — Rich Sync, Files & Remote Control | File/image transfer, clip history, notifications & PC remote deck | 🚧 Planned |
| **M4** | Phase 4 — Security, Resilience & Architecture | PIN/TLS pairing, smart network recovery, `DataStore` & DI | 🚧 Planned |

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

## Phase 3 — Rich Sync, Files & Remote Control (Planned)
1. **Bidirectional File & Image Transfer**
   - Accept shared files/images via `ACTION_SEND` / `ACTION_SEND_MULTIPLE` and stream them to `windows-companion` with progress notifications.
   - Receive files pushed from Windows and save them to `Downloads/android-companion` using `MediaStore`.
2. **Clipboard History & Smart Actions**
   - Maintain a local ring-buffer of recent synced/pushed clips with one-tap re-copy, re-send, and quick URL open actions (e.g., "Open on PC").
3. **Notification Mirroring & PC Remote Deck**
   - Optional `NotificationListenerService` (with per-app allowlist) to forward incoming Android notifications to Windows.
   - Compose control deck for Play/Pause, Next/Previous track, Volume slider, and quick PC actions (Lock, Sleep, Open URL) powered by `CompanionMessage.MessageType.COMMAND`.

---

## Phase 4 — Security, Resilience & Architecture (Planned)
1. **Authenticated Pairing & Encrypted Transport**
   - Challenge/token handshake during QR and mDNS pairing (e.g., 6-digit PIN or pairing token) and optional TLS (`wss://`) with Trust-On-First-Use (TOFU) certificate pinning.
2. **Smart Network Resilience**
   - Exponential backoff with jitter + `ConnectivityManager.NetworkCallback` to reconnect immediately when Wi-Fi switches or recovers.
3. **Persistence, DI & Test Coverage**
   - Migrate `SharedPreferences` to Jetpack `DataStore` with multi-PC saved device profiles.
   - Introduce a repository layer + Hilt/Koin DI to decouple `ClipboardState`, plus Compose UI and service integration tests.
