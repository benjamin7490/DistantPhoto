# Distant Photo

> **Vibe-coded open-source Android + Wear OS camera app.**
>
> **Minimum requirements:** Android 9.0+ (API 28) on phone · Wear OS 3.0+ (API 30) on watch.
>
> **Hardware testing note:** This app has been **tested only on a Fairphone 6 and a OnePlus Watch 4**. While it is engineered to dynamically detect camera sensors, display cutouts, and Wear OS rotary inputs on other devices, compatibility on other phones and smartwatches has **not been verified** and may vary.

[![Android](https://img.shields.io/badge/Android-9.0%2B%20(API%2028%2B)-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Wear OS](https://img.shields.io/badge/Wear%20OS-3.0%2B%20(API%2030%2B)-4285F4?logo=wearos&logoColor=white)](https://wearos.google.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

**Distant Photo** is an open-source **Android Camera & Wear OS Remote Viewfinder** app. It streams a smooth, low-latency live camera preview (**30 FPS over direct local Wi-Fi** with automatic **Bluetooth Wear OS fallback**) from your Android smartphone to your Wear OS smartwatch, paired with a minimalist Pixel/Fairphone-inspired camera interface.

---

## Requirements & Tested Devices

| Platform | Minimum Version | Tested Hardware | Other Devices |
| :--- | :--- | :--- | :--- |
| **Phone (`:mobile`)** | **Android 9.0 (API 28)** | Fairphone 6 (Android 17) | Untested — dynamic hardware probing adapts available lenses, modes & display cutouts automatically |
| **Watch (`:wear`)** | **Wear OS 3.0 (Android 11 / API 30)** | OnePlus Watch 4 (Wear OS 6) | Untested — supports both round & square screens, standard Wear OS Data Layer & rotary APIs (digital crown & Samsung Galaxy Watch physical/virtual bezel) |

> **Important:** Both APKs (`mobile` and `wear`) share the same package ID (`com.distantphoto.app`) and **must be signed with the exact same keystore** so Google Play Services Wearable Data Layer can pair them. Pre-built matching APKs are attached automatically on the [GitHub Releases](../../releases) page.

---

## Key Features

### Live Watch Viewfinder & Remote Control (`:wear`)
- **Ultra-smooth 30 FPS Live Preview** over direct local Wi-Fi TCP (`TCP_NODELAY`), automatically falling back to Wear OS `ChannelClient` Bluetooth when away from Wi-Fi.
- **Synced Rotation & True Aspect Ratio**: Automatically rotates the live watch preview smoothly when you turn the phone to landscape (`±90°` / `180°`) and preserves true camera proportions with an **always-visible Fill / Full-Frame (`CropFree`) toggle**.
- **Animated Visual Mode & Resolution Pickers**: Long-press the viewfinder (or the bottom-left mode button) for a spring-animated 2-column mode picker (`Night`, `Portrait`, `Photo`, `HDR+`, `Pro`, `Burst` / `Slow-Mo`, `Video`, `Timelapse`) and 1-tap photo resolution picker (`50 MP / 13 MP / 8 MP / 5 MP / 3 MP`).
- **Fluid Rotary Zoom**: Works with digital crowns (OnePlus Watch, Pixel Watch) AND rotating bezels — both **physical bezels** (Galaxy Watch Classic/Ultra) and **virtual touch bezels** (Galaxy Watch 4/5/6/7/8) — featuring optimistic 60 FPS arc feedback, velocity-adaptive sensitivity, gentle micro-haptics, and vertical swipe fallback.
- **Responsive Watch Menus**: Automatically pauses background JPEG decoding while menus are open (without dropping the connection) for smooth menu animations and scrolling on both **round and square** Wear OS screens.
- **Smart Wake Without Annoyance**: Never forces the phone app to reopen in the background when you exit it — instead displays a clean **"Open camera"** button on the watch whenever the phone app is closed.
- **Full Remote Controls**: Photo / Video switch, Video Pause/Resume, Long-Press Continuous Burst, Tap-to-Focus, Double-Tap Camera Flip, Flash/Torch (including Front Screen Flash), Timer (3s/5s/10s), Last Capture Review, and Remote Phone Screen-Dim (Stealth Mode).

### Hardware-Aware Pro Camera (`:mobile`)
- **Automatic Hardware Discovery (`CameraCapabilityProbe`)**:
  - Automatically detects all lenses (**Ultra-Wide**, **Main**, **Telephoto**, **Front**) and builds dynamic zoom stops tailored to each device.
  - Dynamically enables or hides features (50/108 MP, RAW DNG, Pro Manual, 4K, 60 fps, 120/240 fps Slow-Mo, Stabilization) depending on each sensor's actual capabilities.
- **Anti-Blur Top Shot (Lucky Imaging)**:
  - Monitors the phone's gyroscope during capture: if hand movement is detected, automatically shoots a rapid 3-frame micro-burst and selects the **sharpest frame** via Laplacian-variance optical sharpness scoring (also used to pick the sharpest alignment anchor in Night / Super Night).
- **Front-Camera Screen Flash (Selfie Flash & Ring-Light)**:
  - **`Torch` mode**: Displays a permanent warm-white **Ring-Light border** around the screen at 95% brightness for low-light selfies and front videos.
  - **`On` / `Auto` mode**: Illuminates the full screen in warm white at **100% brightness** right at the moment of capture.
- **Google-Photos-Style Dynamic Auto-Enhance & Native Gallery Integration**:
  - Uses native **CameraX Vendor Extensions (`AUTO`)** when exposed by the device, paired with an ultra-fast native-Skia **Dynamic Auto-Enhance** engine (`< 120 ms`, non-blocking shutter): adaptive black/white point, subtle white balance, **Local Tone Mapping (`SoftLight` shadow lift & highlight recovery)**, "Pop" micro-clarity, and smart vibrance.
  - **Linked Default Gallery**: Loads the latest phone photo thumbnail on cold launch; **tap** opens the device's default gallery (Google Photos, Samsung Gallery, etc.) in full swipeable camera-roll mode (`ACTION_REVIEW`), and **long-press** jumps straight into the photo editor (`ACTION_EDIT`) for 1-tap Google Photos AI tools.
- **Complete Photo Modes**:
  - **Photo**: Direct 1-tap pop-up picker for resolutions (`50 MP` / `13 MP` / `8 MP` / `5 MP` / `3 MP`), aspect ratio (`4:3`, `16:9`, `1:1`), AI Auto-Enhance (`AI`), RAW, and EV. Supports Android 12+ native `SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION` with memory-safe strip-based multi-frame Super-Resolution fallback on Quad-Bayer sensors.
  - **Night & Super Night**:
    - **Night (Handheld)**: 5-frame aligned exposure bracket (4 bright frames + 1 highlight recovery frame) with sharpest-anchor selection, anti-ghosting fusion, deep-black filmic tone mapping, and noise-gated sharpening.
    - **Super Night (Tripod / Steady)**: 8-frame high-exposure stacking with highlight protection for crisp, low-noise night scenes when held completely still.
  - **HDR+**: 3-exposure bracketed HDR fusion (`-EV`, `0 EV`, `+EV`) with alignment & anti-ghosting.
  - **Super Macro**: Automatically uses a dedicated physical **Macro lens** when present (e.g. 2 MP / 5 MP sensors), or falls back to the close-focus **Ultra-Wide lens** (like Fairphone 6 / Pixel Pro) with `CONTROL_AF_MODE_MACRO` and tight framing.
  - **Portrait**: Flattering telephoto framing and soft tonal finish.
  - **Pro (Manual)**: Live Camera2 manual **ISO**, **Shutter Speed**, **White Balance**, **Auto/Manual Focus (`AF`/`MF`)**, and **12-bit RAW (`.dng`) + JPEG** capture via `DngCreator`.
  - **Burst / Intervalometer**: Automated hands-free series (`3`, `5`, `10`, or `∞` photos every `1s–10s`).
- **Complete Video Modes**:
  - **Video**: Direct 1-tap pop-up pickers for `720p` / `1080p` / `4K`, **`24` / `30` / `60 fps`** (with Camera2 FPS range override for true 60 FPS preview & recording), **Video Stabilization (`Off` / `Standard` / `Active`)**, **Pause / Resume**, Audio toggle, and Torch.
  - **Slow Motion**: Camera2 Constrained High-Speed recording at **`120 fps (4×)`** and **`240 fps (8×)`**.
  - **Timelapse**: Hardware-encoded **`2×` / `5×` / `10×` / `30×`** up to 4K.
- **Ergonomic Gestures, Full Rotation & Cutout-Safe UI**:
  - Full edge-to-edge **display cutout / punch-hole awareness** (including the Settings bottom sheet) so controls never hide behind the front camera.
  - Full portrait & landscape rotation adaptation (horizon level, zoom labels, countdown, badges, and icons rotate smoothly without interrupting the camera or watch stream).
  - **Long-press Shutter** → Continuous Burst with live `×N` counter.
  - **Double-tap Viewfinder** → Smooth animated Front ↔ Back camera flip.
  - **Long-press Viewfinder** → AE/AF Lock with amber padlock indicator.
  - **Firm Long-press on Zoom Pill (480 ms)** → Expands into a damped **Precision Graduated Zoom Ruler** with haptic detents at optical stops.

### Multilingual Support
Automatically adapts to your system language (and Android 13+ per-app language settings):
- English (default) · Français · Español · Deutsch · Italiano · Português

---

## Architecture

```text
├── shared/   # Protocol constants, FrameCodec, JSON state/command models, CameraCapabilities & i18n resources
├── mobile/   # Android phone camera app (Jetpack Compose Material 3, CameraX + Camera2, Wi-Fi/BT streamer)
└── wear/     # Wear OS companion app (Wear Compose Material 3, Zero-GC Wi-Fi/BT preview receiver, crown/bezel zoom)
```

---

## Installing from GitHub Releases

1. Open the **[Releases](../../releases)** page and download the matching `distant-photo-mobile-*.apk` and `distant-photo-wear-*.apk` from the same release.
2. Install the mobile APK on your Android 9+ phone and the wear APK on your Wear OS 3+ watch (via ADB or Wear Installer).

> To trigger a new automated GitHub Release with APKs and an auto-generated changelog, push a version tag (e.g. `git tag v1.0.1 && git push origin v1.0.1`) or run the **Release APKs** workflow manually from the Actions tab.

---

## Building Locally

### Prerequisites
- **Android Studio** (Meerkat / Narwhal or newer with JDK 21+)
- An **Android 9.0+ (API 28+)** phone and a paired **Wear OS 3.0+ (API 30+)** watch with **ADB debugging** enabled.

### Build & Install via ADB
```bash
./gradlew :mobile:assembleDebug :wear:assembleDebug

adb devices -l
adb -s <PHONE_SERIAL> install -r mobile/build/outputs/apk/debug/mobile-debug.apk
adb -s <WATCH_SERIAL> install -r wear/build/outputs/apk/debug/wear-debug.apk
```

Media is saved directly to standard gallery folders:
- Photos & RAW `.dng`: `DCIM/DistantPhoto/`
- Videos, Slow-Mo & Timelapses: `Movies/DistantPhoto/`

---

## License
Released under the [MIT License](LICENSE).
