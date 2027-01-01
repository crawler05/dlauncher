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

## License

MIT

## Developer

**ddex tech**
- GitHub: https://github.com/crawler05
- Telegram: https://t.me/addex_05
