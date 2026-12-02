<div align="center">

# ⚡ QuickSolve Flash

**Sub-600ms native Android on-screen question-answering overlay**  
*Built with Kotlin · Jetpack Compose (Material 3) · MediaProjection · ML Kit OCR · HTTP/2 SSE*

[![Latest Release](https://img.shields.io/github/v/release/adityasing9/quicksolve-flash?style=for-the-badge&color=00E5FF&labelColor=090B10)](https://github.com/adityasing9/quicksolve-flash/releases/latest)
[![Android API](https://img.shields.io/badge/Android-API%2026%2B-B8FF3B?style=for-the-badge&logo=android&logoColor=B8FF3B&labelColor=090B10)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-Coroutines%20%2B%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=090B10)](https://kotlinlang.org)

[Download Latest APK](https://github.com/adityasing9/quicksolve-flash/releases/latest) · [Quick Start](#-quick-start) · [Continuous Watch Mode](#-continuous-watch-mode) · [Architecture](#-architecture)

</div>

---

## Why QuickSolve Flash?

Standard screen assistants add gesture-hold delays, full-screen animations, and confirmation taps. **QuickSolve Flash** keeps a `MediaProjection` + `VirtualDisplay` + `ImageReader` (`RGBA_8888`) pipeline pre-warmed in an Android 14+ foreground service—grabbing frames in **`<10ms`** and streaming the first answer token in **`<600ms`**.

```mermaid
flowchart LR
    A["⚡ Trigger<br/>1-Tap / Drag / Watch"] --> B["📸 Pre-Warmed Frame<br/>MediaProjection (<10ms)"]
    B --> C{"🧠 ML Kit OCR<br/>(~40ms)"}
    C -->|"Clean Text (>15 chars)"| D["📝 Text SSE Stream"]
    C -->|"Diagrams / Math / Sparse"| E["🖼️ WEBP_LOSSY (≤768px)"]
    D --> F["🚀 Groq / Gemini / OpenRouter<br/>HTTP/2 SSE"]
    E --> F
    F --> G["💬 Movable Answer HUD<br/>CAP · TTFT · TOT Telemetry"]
```

---

## ✨ Core Features

| Feature | How It Works |
| :--- | :--- |
| **1-Tap Auto-Crop** | Tap the floating edge pill (or Quick Settings tile) to crop the center 60% of the screen and stream the answer immediately. |
| **Drag-to-Crop** | Long-press or swipe inward from the pill to draw a neon selection box—fires the exact millisecond `ACTION_UP` triggers. |
| **Continuous Watch Mode** | Monitor a live quiz region (e.g., Menti) with `300ms` polling, `32×32` luma-change detection, and automatic quiz-interstitial filtering. |
| **Hybrid OCR Fast-Path** | Runs on-device ML Kit OCR (~40ms) first to skip image uploads on clean text, falling back to `WEBP_LOSSY` for diagrams and equations. |
| **Movable Telemetry HUD** | Always-on-top Compose card with live streaming tokens, `CAP` / `TTFT` / `TOT` latency badges, **Copy**, **Re-try with Vision**, and **Stop Watch**. |
| **Battery-Aware Capture** | Automatically pauses the `ImageReader` listener on `ACTION_SCREEN_OFF` and resumes on `ACTION_SCREEN_ON`. |

---

## 🤖 Supported AI Providers

QuickSolve Flash auto-detects your provider from your API key prefix—just paste your key and tap **Save Key**:

| Provider | Key Prefix | Free Tier Quota | Speed | Models Included |
| :--- | :--- | :--- | :--- | :--- |
| **Groq LPU** *(Recommended)* | `gsk_...` | **14,400 req/day** | ~150–300ms | `llama-3.1-8b-instant` + auto `llama-4-scout` vision |
| **Google Gemini** | `AIzaSy...` | 1,000 req/day *(Flash-Lite)* / 20 *(Flash)* | ~350–600ms | `gemini-2.5-flash` (`thinkingBudget: 0`), `flash-lite`, `pro` |
| **OpenRouter** | `sk-or-...` | 50 req/day *(1,000 w/ \$10 credits)* | Varies | `openrouter/free` (`sort: latency`), `:free` vision models |

---

## 🚀 Quick Start

1. **Install:** Download `QuickSolve-Flash-v1.3.0-debug.apk` from [**GitHub Releases**](https://github.com/adityasing9/quicksolve-flash/releases/latest) (Android 8.0+ / API 26+).
2. **Get a Free Key:**
   - **Groq (Fastest + Highest Free Quota):** [console.groq.com/keys](https://console.groq.com/keys) → Create API Key (`gsk_...`).
   - **Google AI Studio:** [aistudio.google.com](https://aistudio.google.com) → Create API Key (`AIzaSy...`).
   - **OpenRouter:** [openrouter.ai/keys](https://openrouter.ai/keys) → Create Key (`sk-or-...`).
3. **Configure:** Paste your key into **Groq, Gemini, or OpenRouter Key** and tap **Save Key**.
4. **Grant Permissions:** Enable **Display Over Other Apps** (and **Notifications** on Android 13+).
5. **Arm Engine:** Tap **Start Overlay Engine** and accept the one-time screen capture prompt.

---

## 🎯 Continuous Watch Mode

Designed for live online quizzes (like Menti, Kahoot, or timed web forms):

1. Arm the engine and tap **Watch Area** (in the app, foreground notification, or the eye icon on any answer card).
2. Drag a box over the question + options area—a non-touchable corner-bracket reticle marks the watched zone so you can still tap answers underneath.
3. QuickSolve Flash polls every `300ms`, skips non-question screens (`"Get ready to play"`, `"Correct"`, `"Waiting"`), deduplicates identical OCR text, and streams new answers automatically.
4. Tap **Stop Watch** anytime to end monitoring.

---

## 🧱 Architecture

<details>
<summary><strong>View project modules &amp; responsibilities</strong></summary>

| Component | Purpose |
| :--- | :--- |
| `MainActivity.kt` | Edge-to-edge Material 3 host, permission launchers, and `MediaProjection` consent flow |
| `ProjectionConsentActivity.kt` | Translucent trampoline for Quick Settings Tile consent & instant snap |
| `service/OverlayCaptureService.kt` | Android 14+ `mediaProjection` foreground service managing the pill, crop reticle, Watch Mode loop, and answer HUD |
| `service/QuickSolveTileService.kt` | Quick Settings Tile to arm the engine or trigger an instant snap from the shade |
| `capture/ScreenCaptureManager.kt` | Thread-safe `VirtualDisplay` + `ImageReader`, stride-safe `Bitmap` conversion, `WEBP_LOSSY` compression, `32×32` luma diff, and `ACTION_SCREEN_OFF` pause |
| `ocr/MlKitOcrFastPath.kt` | On-device ML Kit OCR fast-path with symbol/diagram heuristic and quiz interstitial filter |
| `network/GeminiStreamClient.kt` | Singleton OkHttp HTTP/2 SSE client supporting Groq, Gemini, and OpenRouter |
| `overlay/OverlayLifecycleOwner.kt` | `LifecycleOwner`, `ViewModelStoreOwner`, and `SavedStateRegistryOwner` bridge for `WindowManager` `ComposeView`s |
| `overlay/CropOverlayView.kt` | Zero-animation hardware-accelerated selection overlay |
| `overlay/WatchReticleOverlayView.kt` | Non-touchable corner-bracket overlay for Continuous Watch Mode |
| `overlay/OverlayComposables.kt` | `FloatingEdgePill` and movable `AnswerCardOverlay` composables |
| `data/SettingsRepository.kt` | Jetpack DataStore persistence for API key, model selection, and OCR fast-path toggle |
| `data/QuickSolveStateHolder.kt` | Reactive `StateFlow` bridge for engine status, streaming answers, and latency metrics |

</details>

---

## 🛠️ Tech Stack & Building

- **Language & Concurrency:** Kotlin, Coroutines, `StateFlow`
- **UI & Typography:** Jetpack Compose, Material 3 (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`)
- **Networking & ML:** OkHttp (`HTTP/2` + SSE), Google ML Kit Text Recognition (`16.0.1`), Jetpack DataStore
- **Targets:** `minSdk 26`, `targetSdk 36`

```bash
# Requires Android SDK (ANDROID_HOME) and JDK 11+
gradle assembleDebug
```

The debug APK is output to `app/build/outputs/apk/debug/app-debug.apk`.
