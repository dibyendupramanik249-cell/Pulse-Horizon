# PulseBeam — Direct Android ↔ Windows E2EE File Transfer & Remote PC

**Installable APK:** `app/result/PulseBeam.apk` (signed debug APK, ~21 MB)  
**Package ID:** `com.aistudio.pulsebeam.k7m2vx`  
**Minimum Android:** Android 7.0 (API 24) • **Recommended:** Android 8.0+ (API 26–36)  
**APK SHA-256:** `7682852398da72ac19df83319e4bb7cbd7916e87c1b6788ca76b2b5d0046e1a9`

---

## How It Works

PulseBeam transfers files and controls your Windows PC directly over an isolated **IPv4 Local-Only Hotspot** with **100% End-to-End Encryption (E2EE)**:
- **End-to-End Encrypted Everything:** Browser sessions negotiate an ephemeral **X25519 + HKDF-SHA256** session key and encrypt file listings, upload metadata, 1 MB file chunks, binary downloads, and `PulseBeam-Remote.cmd` delivery using **ChaCha20-Poly1305 AEAD**. The Remote PC companion encrypts all TCP commands and UDP mouse/scroll datagrams with a per-session 256-bit **ChaCha20-Poly1305** key.
- **Instant QR Pairing & Browser QR Login:** Generate scannable offline QR codes for **Wi-Fi Hotspot Join** (`WIFI:T:WPA;...`) and **Portal URL**, or use the built-in **CameraX + ZXing QR Scanner** to scan the browser's `pulsebeam://pair` QR code for one-tap encrypted login (with Emergency PIN kept as an optional fallback process).
- **Zero external servers, cloud accounts, router Wi-Fi, USB cables, or Windows software installation**
- **Zero silent corruption:** Every incoming file from Windows is encrypted client-side, decrypted and verified in **1 MB SHA-256 chunks** into a temporary `.part` staging file, verified by full-file SHA-256, and committed atomically to `Downloads/PulseBeam`.
- **Low battery impact:** No background services or polling run when idle; an automatic idle shutdown timer (default 10 minutes, configurable on **Shield**) turns off the hotspot and server automatically.

---

## How to Install

1. Copy `app/result/PulseBeam.apk` to your Android phone (or download it from the exported project).
2. Open the `.apk` file on your Android phone and allow **Install unknown apps** if prompted.

---

## How to Use (Step-by-Step)

1. **Check Readiness (Connect Tab):**
   - Open **PulseBeam** and tap **Connect** (or **Hotspot Config & Windows Setup Guide** on the Transfer tab).
   - Grant the requested Wi-Fi permission (**Nearby Wi-Fi Devices** on Android 13+, or **Location** permission + Location toggle ON on Android 8–12). Camera permission is requested only when opening **Scan QR**.
   - Optionally customize your **Device Name** and preferred **TCP Port** (`8765` default).
2. **Start Local-Only Hotspot:**
   - Tap **Start Local-Only Hotspot** on the **Transfer** or **Connect** tab.
   - PulseBeam displays a private **Wi-Fi Name (SSID)**, **Password**, **Portal URL** (e.g. `http://192.168.43.1:8765`), and **Show QR / Scan QR** controls (**Emergency PIN** stays tucked under an optional backup toggle).
3. **Connect Your Windows PC (or Phone-to-Phone Wi-Fi via QR):**
   - Click the Wi-Fi icon on Windows and connect to the displayed **SSID** + **Password** (or tap **Show QR** → **1. Wi-Fi Join** for another device to scan).
   - Windows shows **"No Internet, Secured"** — expected for a strictly private local link.
4. **Open & Unlock the Windows Portal (Choose 1 Process):**
   - Open Edge, Chrome, or Firefox on Windows and enter the **Portal URL** (or share/scan the **2. Portal URL** QR code).
   - Choose **1 verification process** in the portal:
     - **Scan QR Code (Recommended):** Active by default — tap **Scan QR** in PulseBeam on Android and point the camera at the browser QR (`pulsebeam://pair?...`). Logs in automatically with X25519 + ChaCha20-Poly1305 E2EE.
     - **Emergency PIN (Optional Backup):** Switch to the **Emergency PIN** tab if your camera is unavailable, then reveal **Emergency PIN (Optional Backup)** on your Android screen.
5. **Send & Receive Files (E2EE):**
   - **Windows → Android:** Drag & drop files into **Send to Android** in your Windows browser. Chunks are encrypted with ChaCha20-Poly1305 and SHA-256 verified into `Downloads/PulseBeam` (**Received** tab).
   - **Android → Windows:** Tap **Add Files** or **Photos & Video** on your phone's **Transfer** tab, then click **Download** in the Windows browser for E2EE streamed + SHA-256 verified delivery.
6. **Remote PC Control (100% E2EE):**
   - In the Windows browser portal, click **Download PulseBeam-Remote.cmd** and double-click it on Windows (zero installation; built-in PowerShell + C# `PbCrypto` ChaCha20-Poly1305 + Win32 `SendInput`).
   - **Touchscreen App Launcher**, **Precision UDP Touchpad & Mouse**, **Auto-Opening Android Keyboard**, and **Dynamic Two-Way Clipboard Sync** all run over encrypted TCP/UDP channels.
7. **Finish:**
   - Tap **Stop Hotspot** when finished (or let the auto-off timer shut it down automatically).

---

## Verification & Real-World Notes

- **Verified automatically:** APK compiles cleanly (`assembleDebug`), JS crypto/QR implementations match RFC/ZXing vectors via `node` + ZXing verification, and Robolectric/JVM unit tests (`E2eeQrTest`, `RemoteControlTest`, `TransferEngineTest`, `ExampleRobolectricTest`, `ExampleUnitTest`) verify RFC 7748 X25519, RFC 5869 HKDF-SHA256, RFC 8439 ChaCha20-Poly1305, QR generation/decoding, browser QR login approval + mismatched-key rejection, E2EE file upload/download, tampered packet rejection (`403`), and E2EE Remote PC TCP/UDP messaging.
- **Device-hardware caveat:** Because this build environment has no physical Android Wi-Fi chip, camera hardware, or Windows PC attached, `WifiManager.startLocalOnlyHotspot`, live CameraX preview scanning, and `PulseBeam-Remote.cmd` execution on Windows must be tested on real Android + Windows devices.
- **Carrier/OEM fallback:** On Android 8–12, Location Services must be switched ON for `startLocalOnlyHotspot` to succeed. If a device or carrier blocks `LocalOnlyHotspot` (`ERROR_INCOMPATIBLE_MODE`), turn on your phone's standard **Portable Hotspot** and tap **Start Local-Only Hotspot** again—PulseBeam detects the active hotspot IPv4 interface automatically.

