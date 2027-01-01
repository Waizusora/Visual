# Build and Toolchain Policy

## Baseline

| Component | Version |
|---|---:|
| Android Gradle Plugin | 9.6.0 |
| Kotlin / Compose compiler plugin | 2.5.0 |
| Gradle | 9.9.4 |
| Compose BOM | 2026.12.00 |
| compileSdk | Android API 37, minor API 2 |
| targetSdk | 36 (Android 16) |
| Build Tools | 36.0.0 |
| NDK | 30.0.16248370 |
| JDK | 17 |
| Rust | stable channel |

AGP 9.6.0 supersedes the requested AGP 9.5.2 because it is the newer stable release at initialization time. AGP 9.6.0 requires Gradle 9.9.3 or newer and provides built-in Kotlin support; Kotlin 2.5.0 is used for the Compose compiler plugin.

The app compiles against API 37.2 while targeting API 36 (Android 16), as requested by the Android 16 compatibility ceiling. Revisit targetSdk only as an explicit product decision.

## Dependency policy

- Production dependencies must use stable GA releases only: no alpha, beta, RC, EAP, snapshots, or dynamic versions.
- Pin versions through the version catalog.
- Before adding a native crate, audit its latest stable release, license, MSRV, Android ARM64 support, feature flags, transitive dependencies, and maintenance status.
- Avoid duplicate parsers/decoders unless a tested format gap requires one.
- Keep dependency updates isolated and run the full regression gates after upgrades.

## Android platform configuration

- compileSdk uses API 37 minor API 2.
- Build Tools and NDK versions are explicitly pinned.
- Minimum SDK is provisionally API 26 and must be confirmed against the supported-device matrix before release.
- APK distribution is sideloaded; All Files Access permission must still be checked at runtime and may be revoked by the user.

## Gradle wrapper

The repository currently provisions Gradle 9.9.4 in CI using the official Gradle Actions setup action. The Gradle Wrapper JAR is intentionally not fabricated; add the official wrapper scripts/JAR and distribution checksum after generating them with the official Gradle 9.9.4 distribution.
