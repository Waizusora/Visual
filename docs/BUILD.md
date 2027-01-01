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
| JNI bindings | jni 0.22.5 |
| Android Rust build tool | cargo-ndk 4.1.2 |

AGP 9.5.3 is the selected stable Android Gradle Plugin. AGP 9.5 requires Gradle 9.6.0 or newer; this project intentionally pins Gradle 9.9.4. Kotlin 2.5.0 remains the Kotlin and Compose compiler plugin version. Compatibility caveat: Kotlin 2.5.0 is fully tested only through Gradle 9.8.1 and AGP 9.4.1. Gradle 9.9.4 and AGP 9.5.3 are beyond that documented fully supported matrix. Kotlin documents that newer Gradle versions may still work, but can produce deprecation warnings or unsupported feature behavior. CI verifies this exact combination; passing CI does not expand Kotlin's official compatibility matrix. Review build warnings after dependency or toolchain changes.

The app compiles against API 37.2 while targeting API 36 (Android 16). Revisit targetSdk only as an explicit product decision.

## Dependency policy

- Production dependencies must use stable GA releases only: no alpha, beta, RC, EAP, snapshots, or dynamic versions.
- Pin plugin and library versions through the Gradle version catalog; use the Compose BOM for Compose artifacts.
- Before adding a native crate, audit its latest stable release, license, MSRV, Android ARM64 support, feature flags, transitive dependencies, and maintenance status.
- Avoid duplicate parsers/decoders unless a tested format gap requires one.
- Keep dependency updates isolated and run the full regression gates after upgrades.
- Review Android runtime dependency trees, Gradle plugin dependency trees, and Rust feature trees in CI.
- Record SPDX license identifiers and required notices for every direct and transitive production dependency before shipping. Do not infer a dependency's license from its repository host.

## Android platform configuration

- compileSdk uses API 37, minor API level 2.
- Build Tools and NDK versions are explicitly pinned.
- Minimum SDK is API 30 (Android 11).
- APK distribution is sideloaded; All Files Access permission must still be checked at runtime and may be revoked by the user.

## GitHub Actions

The Android CI job installs Google's official Android CLI from Google's stable APT repository and uses it to provision the Android platform, Build Tools, NDK, and platform-tools. Gradle 9.9.4 is provisioned separately through the pinned Gradle Actions setup action. The workflow then invokes Gradle directly with `gradle :app:assembleDebug`; it does not require a Gradle Wrapper.

The Android job installs Rust stable with the `aarch64-linux-android`, `armv7-linux-androideabi`, and `x86_64-linux-android` targets plus cargo-ndk 4.1.2. The Gradle `preBuild` task cross-compiles `visual_image_engine` for ARM64, ARMv7, and x86_64 using the pinned NDK and packages it from `app/src/main/jniLibs`. The job prints the app's debug runtime dependency tree and Gradle plugin dependency tree for Gate 1 review, runs Kotlin local unit tests, and builds the debug APK. The Rust job prints Cargo metadata and the dependency/feature tree, then runs formatting, unit tests, and Clippy with warnings denied.

The workflow disables Android CLI usage metrics with `--no-metrics` and does not call the deprecated `sdkmanager` command directly.

## Gradle wrapper

The repository currently provisions Gradle 9.9.4 in CI. The Gradle Wrapper JAR is intentionally not fabricated; add the official wrapper scripts/JAR and distribution checksum after generating them with the official Gradle 9.9.4 distribution.

## Native Android build

- Install Rust stable and the `aarch64-linux-android`, `armv7-linux-androideabi`, and `x86_64-linux-android` targets.
- Install cargo-ndk 4.1.2 (`cargo install cargo-ndk --version 4.1.2 --locked`).
- Ensure the Android SDK contains NDK 30.0.16248370.
- Gradle invokes cargo-ndk during `:app:preBuild` and packages ARM64, ARMv7, and x86_64 native libraries automatically.

