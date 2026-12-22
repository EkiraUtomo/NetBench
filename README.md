# NetBench

Rate-capped HTTP load tester for Android, built with Jetpack Compose + Material 3.
Designed for testing **your own endpoints** (staging APIs, health checks, CDN origins
you control) from a phone.

## What it does
- GET/HEAD load runs against one http(s) URL
- Live req/s, success/error counts, throughput, p50/p95/p99 latency, latency histogram
- Saved targets and persistent run history (last 50)
- Dark/light Material 3 theme

## Hard caps (by design)
- ≤ 16 concurrent workers
- ≤ 100 requests/second aggregate (global token-slot limiter)
- ≤ 120 seconds per run
- Foreground only — no service, no background mode, no auto-trigger
- Response bodies counted up to 8 MB each

This is not a flood tool and intentionally cannot be configured into one.

## Build
CI: push to `main` (or run the **Build APK** workflow manually). The workflow runs
unit tests, assembles the debug APK, and uploads it as the `NetBench-debug-apk`
artifact. Download it from the workflow run's Artifacts section and install:

    adb install app-debug.apk

Local build (JDK 17 + Gradle 8.7, no wrapper required):

    gradle :app:testDebugUnitTest :app:assembleDebug

Output: `app/build/outputs/apk/debug/app-debug.apk`

## Stack
Kotlin 2.0.20 · AGP 8.5.2 · Gradle 8.7 · Compose BOM 2024.09.00 (Material 3 1.3.0) ·
OkHttp 4.12.0 · kotlinx-serialization 1.7.1 · coroutines 1.8.1 · minSdk 26 · targetSdk 34
