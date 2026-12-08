# android-companion — Development Roadmap

**Author:** `kevingeorge`  
**Companion Desktop Repo:** [Kevin-47/windows-companion](https://github.com/Kevin-47/windows-companion)

This roadmap splits upcoming work into focused phases so `android-companion` and `windows-companion` can evolve together cleanly.

---

## Phase 1 — Foundation & Stability (Completed)
- Renamed project, app theme, and package namespace to `com.kevingeorge.androidcompanion`.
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

## Phase 3 — File Sharing, Notifications & Remote Controls
1. **Bidirectional File & Image Transfer**
   - Accept shared files/images via `ACTION_SEND` / `ACTION_SEND_MULTIPLE` and stream them to `windows-companion` with progress notifications.
   - Receive files pushed from Windows and save them to `Downloads/android-companion`.
2. **Notification Mirroring**
   - Optional `NotificationListenerService` (with per-app allowlist) to forward incoming Android notifications to Windows.
3. **PC Remote & Media Controls**
   - Compose control deck for Play/Pause, Next/Previous track, Volume slider, and quick PC actions (Lock, Sleep, Open URL).

---

## Phase 4 — Security, Reliability & Architecture Polish
1. **Authenticated Pairing & Transport Security**
   - Challenge/token handshake during QR pairing (e.g., 6-digit PIN or pairing token) and optional TLS (`wss://`) with certificate pinning for local trust.
2. **Smart Reconnection**
   - Exponential backoff with jitter + `ConnectivityManager.NetworkCallback` to reconnect immediately when Wi-Fi switches or recovers.
3. **Architecture & Persistence Upgrade**
   - Migrate `SharedPreferences` to Jetpack `DataStore` (multi-device history list).
   - Introduce Hilt/Koin DI, repository layer, and Compose UI tests.
