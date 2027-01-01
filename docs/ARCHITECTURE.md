# Visual Architecture

## Product constraints

- Application ID: `com.waizusora.visual`
- Direct APK distribution.
- All Files Access is the primary shared-storage access model; no legacy storage-permission fallback.
- All Files Access is supported from Android 11 (API 30). Older API levels are reported as unsupported by the storage access gate.
- No MediaStore or SAF as primary indexing/file access.
- Hidden files and directories are excluded; hidden directories prune their subtree.
- Do not follow symlinks.
- Include `Android/media`; exclude `Android/data`, `Android/obb`, and app cache/temp.
- Kotlin owns permission checks and file descriptor acquisition.
- Rust receives duplicated descriptors and owns its duplicate for the native session lifetime.

## Module boundary

- One Android Gradle module: `:app`.
- One Rust native library: `native/`.
- Kotlin/Compose owns UI, lifecycle, permission, Room, DataStore, paging, and cache policy.
- Rust owns image decoding, pixel processing, color transforms, metadata extraction, and rendering.
- JNI is a narrow boundary; UI must not call JNI directly.

## Photo Viewer

- Main viewer background is black in Light and Dark themes.
- Small images use full-frame rendering; large images use tiled rendering.
- RAW uses embedded preview first, then full RAW decode when opened.
- Pixel transfer uses Kotlin-owned DirectByteBuffer. Rust borrows the buffer only for the duration of a JNI call.
- Native sessions use opaque 64-bit handles; requests have independent IDs and cancellation.
- One active viewer session plus at most two temporary prefetch sessions.
- New image navigation resets zoom to Fit, pan to center, and manual rotation to 0 degrees.
- Viewer UI and native session state are separate state models.
- The folder grid and folder contents use two columns, square crop, 2 dp gap, and 0 dp corner radius.
- Folder Contents scroll position is restored when returning from the viewer.

## Resource and failure policy

- Native session release must safely coordinate in-flight requests.
- Cancellation is request-scoped and checked at safe decoder/render checkpoints.
- OOM recovery releases transient buffers and retries once at a lower target resolution.
- Metadata failure must not prevent image display.
- File removal, volume removal, and permission revocation must not purge indexes for incomplete scans.
- Original image files are read-only during viewing; rotation and color conversion are non-destructive.

## Persistence and cache

- Room stores the filesystem index and queryable metadata, not original image bytes.
- Thumbnail generation is lazy.
- RAM LRU and disk LRU caches are bounded and coordinated under a shared memory budget.
- Cache keys include file identity/change data, dimensions, and pipeline version.
- Scanner and repository work use bounded concurrency and batched database writes.

## Testing gates

1. Build and dependency audit.
2. Kotlin unit tests.
3. Rust unit tests.
4. JNI contract tests.
5. Rendering and pixel correctness.
6. Metadata and color management.
7. Lifecycle and memory stress tests.
8. Android integration.
9. Physical-device regression.
10. Final CI.
