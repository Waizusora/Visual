# Visual

Visual is an Android photo viewer built with Kotlin, Jetpack Compose, and a Rust image engine.

## Project status

The repository is initialized with the build and CI foundation. Feature implementation follows the approved architecture and is introduced incrementally behind tests.

## Application identity

- Name: Visual
- Application ID: `com.waizusora.visual`
- Distribution: sideloaded APK
- Storage access: All Files Access (`MANAGE_EXTERNAL_STORAGE`)
- MediaStore and Storage Access Framework are not used as the primary indexing or file-access paths.

## Architecture

- Android application: one Gradle module (`:app`)
- Native engine: one Rust library connected through JNI
- UI: Jetpack Compose + Material 3
- Persistence: Room and DataStore
- Async work: Kotlin Coroutines
- Image pipeline: Rust decoders, color management, metadata extraction, full-frame and tiled rendering
- Pixel transfer: Kotlin-owned DirectByteBuffer; Rust borrows the memory only for the duration of a JNI call

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the approved architecture and [docs/BUILD.md](docs/BUILD.md) for toolchain policy.

## Build prerequisites

- JDK 17
- Android CLI
- Android SDK Platform 37.2
- Android SDK Build Tools 36.0.0
- Android NDK 30.0.16248370
- Gradle 9.9.4
- Rust stable toolchain (pinned through `rust-toolchain.toml`)

## Build

GitHub Actions installs Google's Android CLI, provisions the pinned Android SDK packages through `android sdk install`, and builds the debug target through `android build :app@debug`. Rust formatting, tests, and Clippy run in a separate CI job.
