# Testing Strategy

## Kotlin unit tests

Run local JVM tests with:

```sh
gradle :app:testDebugUnitTest
```

The CI Android job runs this task before assembling the debug APK.

## Current tested production logic

- Storage access policy: Android 11 (API 30) minimum and All Files Access only.
- Storage path policy and tree walker: hidden/protected paths, symlinks, early termination, and inaccessible entries.
- Storage volume identity/discovery: primary, UUID-backed removable volumes, mounted state, and fresh availability checks.
- Storage scan completion: successful pruning requires complete traversal and continued access/volume availability.
- Image format detection: bounded file signatures rather than extensions.
- Image index writer and DAO: bounded 128-image batches, sampled fingerprints, stable identities, and stale-row pruning only after complete scans.
- Metadata extraction policy: unchanged images with current COMPLETE EXIF state are skipped; new/changed, missing, stale, failed, and outdated metadata is queued.
- Metadata queue: process-scoped bounded channel (256 pending) and two IO workers; metadata work does not block scan completion.
- Metadata JNI: Kotlin duplicates the source descriptor, transfers the duplicate to Rust, and receives dimensions and EXIF fields. Rust closes the owned descriptor.
- Native ABIs built and packaged by CI: `arm64-v8a` and `x86_64` only.

## Scanner and metadata boundary

The scanner persists image candidates in batches. DAO upserts return only records requiring EXIF extraction. A successful current extraction is reused on later scans when the file size, modification time, and format are unchanged. Changed files are marked STALE while their previous metadata payload is retained until a replacement succeeds.

Metadata workers independently revalidate All Files Access, volume availability, path containment, symlink status, and file size/modification time before opening files. Each worker opens the file on IO and passes its descriptor to the JNI bridge, which duplicates and transfers ownership of the duplicate. The queue has a fixed capacity; if it is full, the unqueued image remains eligible and is retried on the next scan. Metadata failures are persisted as FAILED without deleting the last successfully extracted values. The scanner does not await the queue.

## Planned regression coverage

- Room transaction tests for new/unchanged/changed image batches, EXIF state invalidation, and metadata payload retention.
- Queue integration tests for permission revocation, removable-volume loss, changed files between indexing and extraction, and bounded queue saturation.
- Android-backed descriptor ownership and native extraction tests.
- Physical-device tests on ARMv8 Android hardware and x86-64 Android emulator.
- EXIF/XMP/IPTC/ICC provenance, conflict, and parser-failure tests.
- Cache key invalidation, bounded eviction, atomic writes, and cancellation.
- Viewer lifecycle, zoom/pan transitions, stale-result suppression, and request cancellation.

Tests must exercise implemented production behavior. Do not add placeholder tests that merely assert constants or duplicate implementation logic.
