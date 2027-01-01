# ddex launcher

An ultra-lightweight, high-performance Android Home Launcher built with Kotlin and classic Android Views.

## Overview

ddex launcher is a minimal, fast, and customizable Android home launcher designed for budget hardware. It focuses on:

- **Minimal footprint** — small APK, low RAM usage
- **Classic Views** — no Jetpack Compose, pure XML/custom ViewGroups for maximum performance
- **Rich customization** — icon packs, widgets, gestures, multi-page grids
- **Clean architecture** — modular packages for ui, grid, drawer, icons, widgets, gestures, settings, and data

## Features

- Multi-page home screen grid with spring physics
- Gesture-driven app drawer with instant search
- AppWidgetHost integration (add, remove, resize widgets)
- External icon pack support (ADW, Nova, Apex, Lawnchair, etc.)
- Per-app customization (rename, icon override, hide)
- Configurable gestures (swipe up/down, double-tap)
- Backup & restore via JSON
- Dark-friendly settings screen

## Tech Stack

- **Language:** Kotlin
- **UI:** Classic Android Views (XML / custom ViewGroups / RecyclerView)
- **Dependencies:** AndroidX Core, AppCompat, RecyclerView, DynamicAnimation, Coroutines
- **Persistence:** JSON files in filesDir / SharedPreferences

## Building

```bash
./gradlew assembleDebug
```

Debug builds use Android's standard per-user debug keystore. Release builds use a stable external keystore when these Gradle properties or environment variables are supplied:

- `ddex.signing.keystore` / `DDEX_KEYSTORE_PATH`
- `ddex.signing.storePassword` / `DDEX_KEYSTORE_PASSWORD`
- `ddex.signing.keyAlias` / `DDEX_KEY_ALIAS`
- `ddex.signing.keyPassword` / `DDEX_KEY_PASSWORD`

Keep the keystore and passwords outside the repository. Installing over an existing app requires the same signing key that signed that installation.

## License

MIT

## Developer

**ddex tech**
- GitHub: https://github.com/crawler05
- Telegram: https://t.me/addex_05
