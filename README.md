<div align="center">

# Kodmak

A fast, lightweight Shizuku-based APK installer built for Android developers.  
Shizuku · Direct `pm` Streaming · Developer Flags · Material 3 · Android 8–16

![status](https://img.shields.io/static/v1?label=status&message=active&color=22c55e&style=flat-square)
![license](https://img.shields.io/static/v1?label=license&message=MIT&color=0284c7&style=flat-square)
![platform](https://img.shields.io/static/v1?label=platform&message=Android%208.0%2B&color=3ddc84&style=flat-square&logo=android&logoColor=white)
![backend](https://img.shields.io/static/v1?label=backend&message=Shizuku&color=6366f1&style=flat-square)
![built with](https://img.shields.io/static/v1?label=built%20with&message=Kotlin%20%2B%20Compose&color=18181b&style=flat-square&logo=kotlin&logoColor=white)

[English](README.md) · [Türkçe](README.tr.md)

</div>

---

## Overview

Kodmak streamlines local APK installation on Android devices using [Shizuku](https://shizuku.rikka.app/) (`ADB / Shell` UID 2000 or `Root` UID 0). Instead of relying on fragile hidden `IPackageInstaller` reflection or `UserService` processes that can crash on Android 16 (`LoadedApk.makeApplicationInner` NPE with Shizuku 13.6.0), Kodmak streams APK bytes directly through `IShizukuService.newProcess` into `cmd package install -S`.

This design requires **no storage permissions**, connects immediately without `UserService` startup latency, and remains resilient across Android 8 through Android 16 (SDK 36).

## Features

- **Direct Shell Streaming:** Streams APKs via `cmd package install -S <size>` with real-time byte transfer progress and a 120-second process timeout.
- **Developer Install Flags:**
  - `-r` — Replace existing package while keeping application data
  - `-t` — Allow `testOnly` (debug / Android Studio) packages
  - `--bypass-low-target-sdk-block` — Bypass Android 14+ low `targetSdk` enforcement
  - `-d` — Allow version downgrade (automatically toggled when a downgrade is detected)
  - `-g` — Grant all requested runtime permissions at install time
  - `-i <package>` — Optional custom installer package name
- **Package Inspection:** Displays application icon, package ID, version comparison (`New Install`, `Update`, `Reinstall`, `Downgrade`), `minSdk` / `targetSdk`, file size, and SHA-256 signing certificate fingerprint before installation.
- **System Integration:** Registers for `ACTION_VIEW` and `ACTION_SEND` so `.apk` files can be opened directly from file managers, browsers, or messaging apps.
- **Actionable Diagnostics:** Translates common `INSTALL_FAILED_*` status codes (including Xiaomi/HyperOS `INSTALL_FAILED_USER_RESTRICTED`, Play Protect blocks, ABI mismatches, and signature conflicts) while exposing the full raw command output.
- **Localization:** Built-in English and Turkish (`values-tr`) support.

## Architecture

| Component | Responsibility |
| --- | --- |
| `ShizukuManager` | Shizuku binder lifecycle, permission handling, `IShizukuService.newProcess` streaming, timeout control, and `pm` error parsing |
| `ApkMetadataReader` | Staged APK metadata extraction, installed version comparison, SHA-256 certificate hashing, and automatic cache cleanup |
| `MainViewModel` | Unidirectional UI state (`StateFlow`), install concurrency guards, and lifecycle-safe intent handling |
| `KodmakApp` | Single-screen Jetpack Compose + Material 3 (Dynamic Color) interface |

## Requirements

- Android 8.0+ (API 26+) — Android 11+ recommended for PC-free Wireless Debugging
- [Shizuku](https://shizuku.rikka.app/) installed and running on the device

## Build from Source

```bash
git clone https://github.com/ApoBen/Kodmak.git
cd Kodmak
./gradlew assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

To build a minified release APK with signing:

```bash
KEYSTORE_PATH=/path/to/release.keystore \
KEYSTORE_PASSWORD=your_store_password \
KEY_ALIAS=your_alias \
KEY_PASSWORD=your_key_password \
./gradlew assembleRelease
```

## License

Kodmak is distributed under the [MIT License](LICENSE).
