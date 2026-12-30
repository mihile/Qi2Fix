<p align="center">
  <strong>English</strong> | <a href="./README.ko.md">한국어</a>
</p>

<h1 align="center">Qi2Fix</h1>

<p align="center">
  Automatically recovers Qi2 fast wireless charging on <strong>Galaxy S25 Edge</strong> when a native Qi2 charger falls back to standard wireless charging.
</p>

<p align="center">
  <img src="./docs/screenshot.png" alt="Qi2Fix main screen" width="290" />
</p>

---

## Why This Exists

On the **Samsung Galaxy S25 Edge (`SM-S937N`)**, Qi2 wireless charging alignment and negotiation are unusually strict:

- On **native Qi2 chargers**, using a non-Qi2 Ready case—or even aligning the bare phone carefully—frequently starts in fast wireless charging for a moment and then immediately drops back to **standard wireless charging** (`online=10`).
- Even with an official **Qi2 Ready** case, roughly **1 in 8** placements still gets stuck in standard wireless charging.
- By comparison, **Qi2.2 chargers** reliably engage fast wireless charging even through non-Qi2 cases.

### What Testing Revealed

During ADB testing on the S25 Edge **without moving the phone, case, or charger at all**, temporarily turning off Samsung's wireless charging receiver via `samsungnfc` and turning it back on forced a fresh handshake that switched standard wireless charging (`online=10`) into **Qi2 fast wireless charging (`online=100`)** and passed **Qi authentication**.

Crucially, **how long charging stays paused matters** when escaping a cold-start standard-charging state:

| Receiver OFF Duration (from cold regular charge) | Fast Charge + Qi Auth Success |
| :---: | :---: |
| `1s` | `0 / 1` |
| `3s` | `0 / 9` |
| `5s` | `0 / 1` |
| `6s` | `0 / 1` (+ auto-scan failed) |
| `7s` | `0 / 1` (+ auto-scan failed) |
| **`8s`** | **`2 / 2`** (manual + auto-scan passed) |
| **`9s`** | **`1 / 1`** |
| **`10s`** | **`3 / 3`** |

Short disconnects (`1–7s`) consistently returned to standard wireless charging, whereas `8–10s` reset the handshake and established Qi2 fast wireless charging every time on the tested charger. Because the minimum pause time can vary by charger, **Qi2Fix** defaults to **10 seconds**, lets you tune **1–12 seconds**, and includes a built-in **1–12s auto-finder**.

---

## Features

- **Automatic Fast-Charge Recovery**: When standard wireless charging (`online=10`) persists for **6 seconds** (so chargers that naturally negotiate fast charging in ~2 seconds are never interrupted), Qi2Fix briefly pauses wireless charging and reconnects to trigger Qi2 fast charging.
- **One Retry per Attachment**: Runs at most once per charger placement to prevent infinite disconnect loops.
- **Safe Restore-First Design**: Schedules the receiver re-enable command on-device *before* pausing the receiver, ensuring wireless charging is restored even if the app is killed mid-cycle.
- **Built-in Optimal Time Finder (Customizable Start → 12s)**: Use the left slider handle (default `8s`) to pick where auto-scan begins (e.g., `8–12s` or `1–12s`), while the right handle sets the active pause duration. Saves the shortest working duration and marks both the found time and `10s` default on the slider.
- **Live Qi2 Ring Status & System Restriction Alerts**: Always-visible One UI-styled Qi2 coil animation that reflects real-time wireless charging and recovery states, and surfaces when Galaxy itself restricts or pauses fast wireless charging (e.g., thermal protection with live temperature, cold protection, Battery Protection, or disabled fast wireless charging setting).
- **Automatic Localization**: Displays Korean on Korean-locale devices and English everywhere else (with Android 13+ per-app language support).
- **Ultra-Low Battery & Zero Network Access**:
  - Does **not** request `INTERNET` permission.
  - Near-zero screen-off background drain (`~0.0008 mAh` in doze, `0%` idle CPU, no persistent wakelocks).
  - Avoids redundant disk writes on unplugged battery broadcasts and caps the UI animation to ~30 fps only while the screen is visible.

---

## Requirements & Compatibility

> [!IMPORTANT]
> **Strict Model & Firmware Guard**: Qi2Fix invokes a firmware-specific Samsung Binder transaction (`samsungnfc` transaction `7`). To prevent unintended behavior on other devices, [`ReceiverCycle.java`](./src/main/java/kr/mihile/qiauto/ReceiverCycle.java) explicitly restricts execution to:
> - **Model**: `SM-S937N` (Galaxy S25 Edge, Korea)
> - **Firmware (`Build.VERSION.INCREMENTAL`)**: `S937NKSUCDZL8`
>
> If you fork this project for another model or firmware update, verify the `ISamsungNfcAdapter` transaction ID on your build before modifying the guard.

- **Android 12+ (minSdk 31, targetSdk 35)**
- **[Shizuku](https://shizuku.rikka.app/)**: Required. Regular apps cannot access `samsungnfc_service` due to Android SELinux policy (even with `WRITE_SECURE_SETTINGS` or older target SDKs).
  - After rebooting your phone, Shizuku must be started again (Shizuku 13.6+ supports wireless auto-start on trusted Wi-Fi networks).
- Samsung's system **Fast wireless charging** setting must be enabled.

---

## Installation & Usage

1. Download the latest `Qi2Fix.apk` from [**Releases**](../../releases) and install it.
2. Install and start **[Shizuku](https://shizuku.rikka.app/guide/setup/)**.
3. Open **Qi2Fix** and turn the main switch **ON**.
   - If Shizuku is not running, Qi2Fix opens the Shizuku app automatically.
   - When prompted, grant Shizuku permission (`Allow all the time`).
4. *(Optional)* Adjust the left handle to pick the scan start time (default `8s`), tap **Auto scan**, and place your phone on your charger in standard wireless charging mode to automatically find the shortest working pause duration.

---

## Building & Testing

Requires **JDK 17** and **Android SDK 35**.

```powershell
# Run state-machine and return-timer verification scripts
python check-scan.py
python check-timing.py

# Build unsigned release APK
.\gradlew.bat assembleRelease
```

---

## License

[MIT](./LICENSE)
