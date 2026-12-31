# RETIRED CAM

Minimalist industrial retro film camera for Android built around a tactile 6-chamber revolver cylinder, procedural film optics, half-frame diptychs, and an offline Photo Lab.

![Platform](https://img.shields.io/badge/Android-API%2029%2B-141416?style=flat-square&labelColor=0E0E0E&color=FF6B00)
![Language](https://img.shields.io/badge/Java-Pure%20Views-141416?style=flat-square&labelColor=0E0E0E&color=2C2C32)
![CameraX](https://img.shields.io/badge/CameraX-1.7.0-141416?style=flat-square&labelColor=0E0E0E&color=2C2C32)
![Tests](https://img.shields.io/badge/JUnit-144%20passing-141416?style=flat-square&labelColor=0E0E0E&color=2C2C32)

> **Zero external graphics, font, or audio assets.** All color grading, highlight bloom/halation, film grain, 7-segment LED and 5×7 dot-matrix date stamps, icons, and mechanical shutter/drum sounds are rendered procedurally using Android APIs.

---

## Film Stocks (6-Chamber Drum)

Each chamber has a distinct color-coded metallic/enamel cartridge rim that dims once fired, making stocks recognizable at a glance.

| Chamber | Stock | Look & Optical Profile | Date / Special |
| :--- | :--- | :--- | :--- |
| **`EXP98`** | **EXP '98** | Bold expired 90s emulsion: magenta-violet shift, lifted plum shadows, pink-magenta bloom, coarse grain, medium vignette. | Procedural 7-segment quartz LED date (`'YY MM DD`) + dusty plum-rose rim |
| **`H44`** | **HELIOS 44** | Soviet golden-hour film: amber-warm highlights, lifted chocolate-olive shadows, peripheral lens softness, honey bloom, subtle veiling flare, soft vignette, medium-fine grain. | Aged copper rim |
| **`SX70`** | **SX-70** | Vintage instant film: lifted cool mint-teal shadows, creamy highlights, soft contrast, creamy instant glow. | Muted mint enamel rim |
| **`800T`** | **CINE 800T** | Night tungsten cinema: deep teal/cyan shadows, amber highlights, dual-layer red halation, fine grain. | Steel cyan rim + crimson primer dot |
| **`'05`** | **CCD 2005** | Y2K compact digicam: boosted cyan-blue/red saturation, crisp contrast, cool specular bloom, RGB chroma noise. | Procedural 5×7 dot-matrix date & time (`YYYY/MM/DD HH:MM`) |
| **`H·2×`** | **HOLGA 2×** | Toy medium-format cross-process: heavy dark corner vignette, warm edge light leak, coarse grain. | Automatic 650ms 2-frame double exposure; double concentric rim |

---

## Features

### Camera & Controls
* **Tactile Revolver Drum (`RevolverCylinderView`):** Physics-based spin inertia, tap-to-chamber selection, synthesized mechanical clicks, and a tappable center hub to shuffle chambers and reset spent primers.
* **`AUTO | LOCK` Drum Modes:** `AUTO` advances clockwise by one chamber after each shot; `LOCK` keeps the current stock fixed for rapid series while still allowing manual spins or taps anytime.
* **Independent Format & Smooth Manual Zoom:**
  * Top-bar resolution (`480P`, `720P` default, `1080P`) and aspect ratio (`4:3`, `3:2`, `1:1`, `½`) toggles operate independently of the film drum. Aspect/framing changes rebind the preview mask without rebinding CameraX; changing capture resolution rebinds the camera use cases.
  * Smooth 160ms animated manual zoom cycles through the lens's native focal length, `35MM`, and `50MM` when the camera supports them, with state restoration across `CameraState.Type.OPEN` and gallery navigation.
* **Half-Frame (`½`) Diptych Mode:** Captures two consecutive frames separated by a matte `#0E0E0E` film-gate divider (horizontal diptych for portrait halves, vertical diptych for landscape halves). Displays an armed `1/2` preview chip with one-tap cancel and supports pairing two different film stocks in `AUTO` mode.
* **Orientation-Aware Landscape Capture:** Portrait-locked `Activity` prevents CameraX black-screen restarts; hysteresis-based `OrientationEventListener` updates `ImageCapture` target rotation and smoothly counter-rotates HUD controls and cartridge codes (`180ms`).
* **Practical Controls:** Instant save or 12-frame roll workflow (`ROLL 12`), EV exposure compensation, front screen-flash framing/pulse, tap-to-focus, volume-key shutter, full **English & Russian** localization, and Material You `<monochrome>` adaptive launcher icon support.

### Gallery, Collages & Photo Lab
* **Photo Lab (`LAB`):** Import any existing device photo via the zero-permission system picker (`ACTION_PICK_IMAGES` on Android 13+, `ACTION_OPEN_DOCUMENT` on older versions), preview all 6 stocks in real time using the exact capture `FilmProcessor` engine, pick `ORIG | 4:3 | 3:2 | 1:1` framing, toggle EXIF-backed retro date/time stamps, or blend a 2nd image with `HOLGA 2×`.
* **Editorial Collages:** Select 4–6 shots to export clean aspect-preserving grid collages in **DARK** (`#0E0E0E`) or **PAPER** (`#F2EFE9`) themes.
* **Multi-Select Gallery:** Long-press drag-to-select with edge auto-scroll, batch share (`ACTION_SEND_MULTIPLE` + `ClipData`), and flat delete confirmation dialogs with scoped `MediaStore` deletion.

---

## Performance & Battery Architecture

* **Zero-Starvation Capture Pipeline:** `ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY` with immediate `ImageProxy` release after JPEG byte extraction, `inSampleSize` subsampled decoding, and a single-pass `Matrix` + `ColorMatrix` transform (`FrameTransformCalculator`) running on a bounded 2-thread background executor (up to 24 queued jobs).
* **Pure-CPU Film Optics:** Precomputed tileable `256×256` luminance and RGB noise bitmaps applied via `BitmapShader` with per-shot random translation, plus 2-pass highlight bloom/halation capped at fixed `140px / 56px` working buffers regardless of output resolution.
* **Viewfinder GPU/ISP & Display Efficiency:**
  * API 31+ `RenderEffect` live color filtering, avoiding per-frame `LAYER_TYPE_HARDWARE` offscreen FBO copies, with an automatic API 29–30 fallback.
  * `Preview` stream capped at `960×720` and `15–30 FPS` while `ImageCapture` keeps the user's selected resolution.
  * `60Hz` preferred display refresh rate, pre-rendered `128×128` vignette cache, allocation-free `onDraw()` loops, and `GONE` defaults on inactive overlays.
* **Idle Power Management:** Procedural `SoundHelper` auto-stops static `AudioTrack` instances after each short clip so the audio DSP can sleep; `IdleSleepController` automatically unbinds CameraX after 60 seconds of inactivity and pauses while the guide dialog is open.
* **Photo Lab Previews:** Single-thread, latest-wins preview rendering with stale-job cancellation and deterministic per-photo light-leak seeds so saved output matches the preview.

---

## Tech Stack & Requirements

* **Language:** Java 11 (no Kotlin, no Jetpack Compose)
* **UI:** Android XML Views + custom `Canvas` views
* **Camera:** CameraX `1.7.0` (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`)
* **Build System:** Gradle `9.3.1` (Groovy DSL)
* **SDK:** `minSdk 29` (Android 10) · `targetSdk 36`

---

## Build & Test

Requires JDK 21 and Android SDK platform 36.

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

On Windows:

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`.

---

## Project Structure

```text
app/src/main/java/com/example/retiredcam/
├── audio/      # Procedural PCM SoundHelper with auto-stop AudioTrack pool
├── camera/     # FilmProcessor, FilmProcessOptions, RetroStampRenderer, RollStore, MediaStoreSaver
├── logic/      # Pure-Java domain & math (FilmStyle, FilmColorGrade, FrameTransformCalculator,
│               # CameraAspectRatio, HalfFrameLayout/Session, DeviceOrientationMapper,
│               # CartridgeAppearance, IdleSleepController, LabState, GallerySelectionState, etc.)
└── ui/         # MainActivity, GalleryActivity, LabActivity, RevolverCylinderView,
                # AspectMaskView, PreviewVignetteView, DragSelectTouchListener, FocusReticleView
```
