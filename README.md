# MarkFlow (Android)

Minimalist MANGA-styled Android whiteboard and floating screen-annotation studio built with Kotlin and Jetpack Compose.

## Key Features
- **Double-mode canvas**: Studio whiteboard + global system overlay annotation with magnetic floating capsule and Quick Settings tile.
- **High-precision handwriting pipeline**: Hardware `historical` sampling + zoom/DPI-invariant 1€ real-time stabilization, multi-scale Taubin smoothing, corner-preserving Centripetal Catmull-Rom spine, and clockwise bitangent variable-width ink rendering.
- **On-device AI handwriting & training**:
  - Offline Chinese online trajectory recognition via `ximeiorg/ochwpro` (`ONNX Runtime Android 1.32.0`, 16 KB page aligned, CPU `XNNPACK` default with optional experimental QNN `HTP v73` fallback).
  - Standard Kai median skeleton alignment (`Make Me a Hanzi` medians-only `MFM1` binary) with a live `像我 ↔ 像楷书` blend slider.
  - Pure-Kotlin decoupled in-app trainer (`ResidualStrokeNet` + `AdamWTrainer`) with local sandbox sample collection (`filesDir/handwriting/`), mini Loss curve, atomic `.mfwt` checkpoints, rollback, and JSONL export.
- **Multi-touch gestures**: Pinch-zoom & pan (`0.5x ~ 5.0x`), 2-finger tap undo, 3-finger tap redo, hold-to-snap geometric shapes, laser trail with `PathMeasure` fade, dual-mode vector eraser, and spotlight.

## CI Builds
APKs are built via GitHub Actions (`.github/workflows/android-build.yml`), targeting `arm64-v8a` with 16 KB page alignment checks and pinned debug signing injected via `ANDROID_DEBUG_KEYSTORE_B64`.

See [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) for license notices regarding `Make Me a Hanzi` (Arphic Public License) and `ochwpro` (MIT code / CASIA-OLHWDB academic weights notice).
