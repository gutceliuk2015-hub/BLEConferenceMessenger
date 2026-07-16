# ConfMessenger — Secure BLE Booth Messenger (Android)

A native Android app for exhibiting companies to run at conference booths:
attendees discover each other's phones over Bluetooth Low Energy and chat,
with the exhibitor's brand/chip line front and center in the UI.

## How it works

- **Discovery**: every phone running the app advertises a BLE GATT service
  (peripheral role) and simultaneously scans for that same service
  (central role), so two nearby phones find each other automatically —
  no pairing codes, accounts, or internet connection needed.
- **Handshake**: on connect, both sides exchange ephemeral X25519 public
  keys and derive a shared AES-256 key via ECDH. The private key never
  leaves the device and is regenerated every app launch.
- **Messaging**: every chat message is encrypted with AES-256-GCM (a new
  random nonce per message) before going over the air, and authenticated
  so a tampered or replayed packet fails to decrypt instead of silently
  corrupting the conversation.
- **No backend**: everything is peer-to-peer over BLE. Nothing is sent to
  a server, which keeps it simple and fast to demo on a show floor with
  unreliable venue WiFi.

## Project layout

```
app/src/main/java/com/chipco/confmessenger/
  ble/          BlePeripheral, BleCentral, BleConnectionManager, BleConstants
  crypto/       CryptoManager (ECDH + AES-GCM)
  data/         Peer, ChatMessage models
  ui/           PeerListScreen, ChatScreen (Jetpack Compose)
  viewmodel/    MessengerViewModel
  MainActivity.kt
```

## Building it

1. Open the `BLEConferenceMessenger` folder in Android Studio (Iguana or newer).
2. Let Gradle sync — it will pull dependencies from Google/Maven Central.
3. Run on two physical Android devices (BLE peripheral/advertising mode
   does **not** work on most emulators — you need real hardware).

## Branding for your booth

- `viewmodel/MessengerViewModel.kt` → `BOOTH_DISPLAY_NAME` constant.
- `ui/theme/Theme.kt` → `BoothPrimary` / `BoothSecondary` colors.
- `ble/BleConstants.kt` → generate your own `SERVICE_UUID` (any UUID v4
  generator) so your booth's app only talks to itself, not to unrelated
  BLE traffic on the show floor.

## Known limitations / things to harden before a real deployment

- **X25519 provider support**: fixed — `CryptoManager` uses Bouncy
  Castle's lightweight `org.bouncycastle.crypto.*` API rather than the
  platform's built-in `KeyPairGenerator`/`KeyAgreement`, so key exchange
  works identically on every device from Android 8 (API 26) up,
  including Android 9 hardware, instead of depending on the OS's own
  crypto provider version.
- **No identity verification**: the ECDH handshake proves both sides
  hold *some* private key, not *whose* phone it is — this is intentional
  for anonymous walk-up booth use, but means it doesn't protect against
  a sophisticated on-site man-in-the-middle relaying the handshake
  between two victims. For higher assurance, add a visual fingerprint
  (e.g. a short numeric code derived from the shared secret) that both
  users can compare before trusting the channel — a common pattern in
  apps like Signal.
- **`characteristic.value =` is deprecated on API 33+** in favor of
  `BluetoothGatt.writeCharacteristic(gatt, characteristic, value, writeType)`.
  The code here targets broad compatibility (API 26+); consider adding
  an API-level branch if you want to silence the deprecation warnings.
- **Range/reliability**: BLE realistically works well up to roughly
  10–20 meters depending on venue interference — expect to tune
  `AdvertiseSettings`/`ScanSettings` power modes for a crowded hall.
- **iOS**: this repo is Android/Kotlin only. An iOS counterpart would
  use CoreBluetooth with the same UUIDs and the same crypto scheme
  (CryptoKit's `Curve25519` + `AES.GCM` map almost 1:1 to what's here)
  — happy to build that as a follow-up if you need both platforms.

## Testing at a real booth

Test with at least 3–4 phones in a crowded room before the event — BLE
connection reliability and discovery latency depend heavily on how
much other Bluetooth traffic is nearby (which a conference hall has a
lot of).
