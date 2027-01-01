# Changelog

All notable changes to Visual are documented in this file.

This project is currently under active development. Entries are recorded after the corresponding CI checks pass.

## [Unreleased]

### Added
- Added a pure Kotlin storage-scan path policy that excludes hidden paths, symbolic links, path traversal, absolute paths, and the `Android/data` and `Android/obb` subtrees while allowing `Android/media`.
- Added JVM unit tests for the storage-scan path policy and included them in the Android CI job.
- Added testing documentation describing the current test coverage and planned module-level regression coverage.

### Verified
- CI run #29 passed: Kotlin unit tests, Android Debug build, Rust tests, Rust formatting, and Clippy.
