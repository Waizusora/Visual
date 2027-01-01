# Build and Toolchain Policy

## Baseline

| Component | Version |
|---|---:|
| Android Gradle Plugin | 9.5.3 |
| Kotlin / Compose compiler plugin | 2.5.0 |
| Gradle | 9.9.4 |
| Compose BOM | 2026.12.00 |
| compileSdk | Android API 37, minor API 2 |
| targetSdk | 36 (Android 16) |
| Build Tools | 36.0.0 |
| NDK | 30.0.16248370 |
| JDK | 17 |
| Rust | stable channel |

AGP 9.5.3 is the selected stable Android Gradle Plugin. AGP 9.5 requires Gradle 9.6.0 or newer; this project intentionally pins Gradle 9.9.4. Kotlin 2.5.0 remains the Kotlin and Compose compiler plugin version. Compatibility caveat: Kotlin 2.5.0 is fully tested only through Gradle 9.8.1 and AGP 9.4.1. Gradle 9.9.4 and AGP 9.5.3 are beyond that documented fully supported matrix. Kotlin documents that newer Gradle versions may still work, but can produce deprecation warnings or unsupported feature behavior. CI must verify this exact combination; do not treat the version matrix as fully supported until the build passes and warnings are reviewed.

The app compiles against API 37.2 while targeting API 36 (Android 16). Revisit targetSdk only as an explicit product decision.

## Dependency policy

- Production dependencies must use stable GA releases only: no alpha, beta, RC, EAP, snapshots, or dynamic versions.
- Pin versions through the version catalog.
- Before adding a native crate, audit its latest stable release, license, MSRV, Android ARM64 support, feature flags, transitive dependencies, and maintenance status.
- Avoid duplicate parsers/decoders unless a tested format gap requires one.
- Keep dependency updates isolated and run the full regression gates after upgrades.

## Android platform configuration

- compileSdk uses API 37, minor API level 2.
- Build Tools and NDK versions are explicitly pinned.
- Minimum SDK is provisionally API 26 and must be confirmed against the supported-device matrix before release.
- APK distribution is sideloaded; All Files Access permission must still be checked at runtime and may be revoked by the user.

## GitHub Actions

The Android CI job installs Google's official Android CLI from Google's stable APT repository. It uses `android sdk install` to provision the Android platform, Build Tools, NDK, and platform-tools, then invokes `android build :app@debug` for the Gradle debug target.

The Android CLI is installed from Google's stable APT repository and is used for Android SDK management and build orchestration. API 37.2 is provisioned as the `platforms/android-37.2` package (not `platforms/android-37`). Gradle 9.9.4 is provisioned separately through the pinned Gradle Actions setup action. The workflow disables Android CLI usage metrics with `--no-metrics` and does not call the deprecated `sdkmanager` command directly.

The Rust CI job uses the stable Rust toolchain and runs formatting, unit tests, and Clippy with warnings denied.

## Gradle wrapper

The repository currently provisions Gradle 9.9.4 in CI. The Gradle Wrapper JAR is intentionally not fabricated; add the official wrapper scripts/JAR and distribution checksum after generating them with the official Gradle 9.9.4 distribution.
