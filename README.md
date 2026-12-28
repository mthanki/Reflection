# Reflection

Standalone Android dashcam app built with **Kotlin**, **Jetpack Compose**, **Camera2**, and **MediaCodec** (HEVC/H.264).

## Features
- **Background Loop Recording:** Capped FIFO ring buffer in app-private storage (`recordings/loop`) with safety free-space reserve and separate protected `recordings/locked` folder.
- **Full Sensor 4:3 FOV (Independent Toggle):** Mix and match **Eco / Balanced / Sharp** presets independently with **`4:3 Max FOV`** (max vertical height for traffic lights & bumper) or standard **16:9**.
- **Car Trigger Automation:** Charging + Car Bluetooth state machine (`IDLE → ARMING_START → RECORDING → ARMING_STOP`) with configurable delays (default `5s / 5s`), **1-tap notification start**, and a **Dashcam Quick Settings tile**.
- **1 Hz GPS Sidecar Telemetry:** Writes synchronized `.srt`, `.json`, and optional `.gpx` files alongside video segments with zero re-encoding overhead.
- **Incident Protection:** Manual Save Clip button + optional G-sensor (`TYPE_LINEAR_ACCELERATION`) auto-lock with mount calibration.
- **Heat & Battery Care:** `PowerManager` thermal status monitoring, **OLED Blackout / Cool Mode**, and no `AUDIO_FOCUS` hijacking when mic is off.
- **Pure Black + Ocean Blue UI:** True `#000000` OLED canvas with adaptive launcher icon, animated splash screen, and landscape-aware Camera2 framing preview.

## Building
Requires **JDK 17** and **Android SDK (API 35)**.

```bash
gradle assembleDebug
```

No proprietary Play Services SDKs are required — ready for future F-Droid packaging.
