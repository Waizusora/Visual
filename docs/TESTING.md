# Testing Strategy

## Kotlin unit tests

Run local JVM tests with:

```sh
gradle :app:testDebugUnitTest
```

The CI Android job runs this task before assembling the debug APK.

### Current tested production logic

- `StorageScanPolicy`: deterministic filtering for hidden entries, hidden ancestors, symbolic links, absolute/traversal paths, and protected Android directories.
- `Android/media` remains eligible for scanning.
- The policy accepts both Unix and Windows path separators as relative separators.

### Scanner boundary

`StorageScanPolicy` does not access the filesystem and does not determine whether an entry is a symlink or hidden. The future scanner must obtain those facts from the filesystem and pass them to this policy. Permission checks, volume discovery, descriptor acquisition, and scan recovery are tested with their respective implementations when those modules are introduced.

## Planned test coverage as implementation lands

- Storage: volume discovery, permission revocation, hidden-directory pruning, symlink exclusion, Android/media inclusion, Android/data and Android/obb exclusion, interrupted scan recovery.
- Index: Room migrations, stable identities, move detection, stale-entry handling, and incomplete scan safety.
- Metadata: field provenance, conflicting tags, absent fields, and extraction failures.
- Cache: key invalidation, bounded eviction, atomic writes, cancellation, and concurrent access.
- Viewer state: navigation reset, zoom/pan transitions, stale-result suppression, and request cancellation.
- JNI: handle validation, DirectByteBuffer capacity/stride checks, descriptor ownership, cancellation, and release lifecycle.

Tests must exercise implemented production behavior. Do not add placeholder tests that merely assert constants or duplicate implementation logic.
