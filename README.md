# QuickSolve Flash

An ultra-low-latency native Android on-screen question-answering assistant built with **Kotlin**, **Jetpack Compose (Material 3)**, **MediaProjection**, **Google ML Kit OCR**, and **HTTP/2 SSE streaming**.

Designed to eliminate gesture-hold delays, full-screen animations, and confirmation taps—capturing, analyzing, and streaming the first answer token in **under 600ms**.

[![Latest Release](https://img.shields.io/github/v/release/adityasing9/quicksolve-flash?style=flat-square)](https://github.com/adityasing9/quicksolve-flash/releases/latest)

---

## Features

- **Pre-Warmed Screen Capture:** Keeps a `MediaProjection` + `VirtualDisplay` + `ImageReader` (`RGBA_8888`) pipeline armed in an Android 14+ compliant foreground service (`foregroundServiceType="mediaProjection"`), so the system consent dialog is shown only once per session and frame grabs take `<10ms`.
- **Dual-Mode Instant Triggers:**
  - **1-Tap Auto-Crop:** Tap the floating edge pill (or Quick Settings tile) to crop the center 60% of the screen and stream the answer immediately.
  - **Drag-to-Crop:** Long-press or swipe inward from the floating pill to draw a neon selection box—fires the request the millisecond your finger lifts (`ACTION_UP`).
- **Continuous Watch Mode (Live Quizzes):** Draw a monitored region on live quiz apps or websites (e.g., Menti). Polls every `300ms` using a `32×32` luma-change detector, skips quiz interstitials (`"Get ready to play"`, `"Correct"`, `"Waiting"`), deduplicates identical OCR text, and automatically streams answers as each new question appears.
- **Hybrid ML Kit OCR Fast-Path:** Runs on-device ML Kit text recognition (~40ms) first. Clean text is sent directly; equations, diagrams, or sparse text automatically fall back to `WEBP_LOSSY` compression (max width `768px`, quality `75`).
- **Multi-Provider SSE Streaming:** Auto-detects your API key prefix and streams via a singleton `OkHttpClient` with HTTP/2 connection pooling:
  - **Groq (`gsk_...`)** — Recommended free tier (`14,400 req/day` on `llama-3.1-8b-instant` + automatic `meta-llama/llama-4-scout-17b-16e-instruct` vision fallback).
  - **Google Gemini (`AIzaSy...`)** — `gemini-2.5-flash` (`thinkingBudget: 0`), `gemini-2.5-flash-lite`, `gemini-2.5-pro`.
  - **OpenRouter (`sk-or-...`)** — `openrouter/free` (with `provider.sort = "latency"`, `reasoning.enabled = false`) and `:free` vision models.
- **Movable Floating Answer HUD:** Displays live streaming tokens, latency telemetry (`CAP`, `TTFT`, `TOT`), **Copy**, **Re-try with Vision**, **Watch Area / Stop Watch**, and tap-to-dismiss.

---

## Quick Start

1. Download the latest APK from [GitHub Releases](https://github.com/adityasing9/quicksolve-flash/releases/latest) and install it on Android 8.0+ (API 26+).
2. Get a free API key:
   - **Groq (Recommended for speed & quota):** Create a key at [console.groq.com/keys](https://console.groq.com/keys) (`gsk_...`).
   - **Google AI Studio:** Create a key at [aistudio.google.com](https://aistudio.google.com) (`AIzaSy...`).
   - **OpenRouter:** Create a key at [openrouter.ai/keys](https://openrouter.ai/keys) (`sk-or-...`).
3. Open **QuickSolve Flash**, paste your key, and tap **Save Key**.
4. Grant **Display Over Other Apps** (and **Notifications** on Android 13+).
5. Tap **Start Overlay Engine** and accept the one-time screen capture prompt.

---

## Architecture

| File | Responsibility |
| :--- | :--- |
| `MainActivity.kt` | Edge-to-edge Material 3 host, permission launchers, and `MediaProjection` consent flow |
| `ProjectionConsentActivity.kt` | Translucent trampoline for Quick Settings Tile consent & instant snap |
| `service/OverlayCaptureService.kt` | Foreground `mediaProjection` service managing the floating pill, crop reticle, Watch Mode loop, and answer HUD |
| `service/QuickSolveTileService.kt` | Android Quick Settings Tile for arming or snapping from the notification shade |
| `capture/ScreenCaptureManager.kt` | Thread-safe `VirtualDisplay` + `ImageReader`, stride-safe `Bitmap` conversion, `WEBP_LOSSY` compression, `32×32` luma diff, and `ACTION_SCREEN_OFF` power pause |
| `ocr/MlKitOcrFastPath.kt` | On-device ML Kit OCR fast-path with symbol/diagram heuristic and quiz interstitial filter |
| `network/GeminiStreamClient.kt` | Singleton OkHttp HTTP/2 SSE client supporting Groq, Gemini, and OpenRouter |
| `overlay/OverlayLifecycleOwner.kt` | `LifecycleOwner`, `ViewModelStoreOwner`, and `SavedStateRegistryOwner` bridge for `WindowManager` `ComposeView`s |
| `overlay/CropOverlayView.kt` | Zero-animation hardware-accelerated selection overlay |
| `overlay/WatchReticleOverlayView.kt` | Non-touchable corner-bracket overlay for Continuous Watch Mode |
| `overlay/OverlayComposables.kt` | `FloatingEdgePill` and movable `AnswerCardOverlay` composables |
| `data/SettingsRepository.kt` | Jetpack DataStore persistence for API key, model selection, and OCR fast-path toggle |
| `data/QuickSolveStateHolder.kt` | Reactive `StateFlow` bridge for engine status, streaming answers, and latency metrics |

---

## Tech Stack

- **Language:** Kotlin + Coroutines + `StateFlow`
- **UI:** Jetpack Compose + Material 3 (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`)
- **Networking:** OkHttp (`HTTP/2`, connection pooling, SSE line-by-line parser)
- **On-Device ML:** `com.google.mlkit:text-recognition`
- **Persistence:** Jetpack DataStore Preferences
- **SDK:** `minSdk 26`, `targetSdk 36`

---

## Building from Source

```bash
# Requires Android SDK (ANDROID_HOME) and JDK 11+
gradle assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.
