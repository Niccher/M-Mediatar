# Engineering: Release and Compatibility Matrix

This document defines the compatibility matrix, semantic versioning rules, and release protocols for **MMediatar**.

## Compatibility Matrix

MMediatar dependencies must remain synchronized to ensure consistent desktop video decoding and native rendering performance:

| MMediatar Release | Target JDK | JavaFX Release | GStreamer Core | FFmpeg Baseline | .mediatar Schema |
|---|---|---|---|---|---|
| **1.0.1 (Current)** | OpenJDK 11, 17, 21, 24+ | 22.0.1 | 1.16+ / 1.18+ / 1.20+ | 4.4+ / 5.x / 6.x / 7.x | 2.0 (XML/AES-256-GCM, v1 read fallback) |
| **1.0.0** | OpenJDK 11, 17, 21 | 22.0.1 | 1.16+ / 1.18+ / 1.20+ | 4.4+ / 5.x / 6.x / 7.x | 2.0 (XML/AES-256-GCM, v1 read fallback) |
| **0.9.x (Beta)** | OpenJDK 11 | 21.0.2 | 1.16+ | 4.2+ | 1.0 (XML/AES-128) |

---

## Semantic Versioning Policy

MMediatar follows [Semantic Versioning 2.0.0](https://semver.org/):

$$\text{MAJOR}.\text{MINOR}.\text{PATCH}$$

- **MAJOR (e.g. 2.0.0):**  
  Incompatible changes to the `.mediatar` project serialization schema, removal of supported timeline tracks, or upgrading baseline JDK past Java 11.
- **MINOR (e.g. 1.1.0):**  
  Addition of new video/audio export presets, new editing tools (Slip/Slide), or new theme options while maintaining backwards compatibility with existing `.mediatar` project files.
- **PATCH (e.g. 1.0.1):**  
  Bug fixes, GStreamer native path adjustments, or rendering performance optimizations with zero schema or UI breakage.

---

## Backwards Compatibility Protocol

1. **Forward Compatibility of `.mediatar` Projects:**  
   New versions of MMediatar must always open and cleanly deserialize project files saved by older releases.
2. **Graceful Fallbacks:**  
   If an older release opens a project file created by a newer release, unknown XML tags must be discarded safely without crashing the DOM parser.
3. **Deprecation Window:**  
   Before retiring any export format or codec option, notice must be posted in release notes for at least one minor release cycle.

---

## Distribution Strategy (Git Releases vs. `git clone`)

- **End-Users (Recommended):** Download versioned Git release artifacts from GitHub Releases (`vX.Y.Z` tags). Each release provides pre-built Linux binaries (`.run`, `.deb`, `.rpm`) with `SHA256SUMS` verification, plus GitHub's automatic source `.zip`/`.tar.gz` archives.
- **Developers & Contributors:** Use `git clone` (staging work on `dev`) to inspect source code, run tests, and build locally with Maven or `./scripts/build-binary.sh`.

---

## Release Checklist

- [ ] Stage and verify all changes on `dev`, then merge `dev` → `master` via Merge/Pull Request (or fast-forward merge).
- [ ] Update `<version>` in `pom.xml` to `<MAJOR>.<MINOR>.<PATCH>`.
- [ ] Run complete test suite (`mvn -B clean test`) and verification smoke tests.
- [ ] Execute `python3 scripts/lint-docs.py .` to ensure documentation quality passes cleanly.
- [ ] Verify local binary builds (`./scripts/build-binary.sh --portable` and `--deb`) and `SHA256SUMS`.
- [ ] Create an annotated git tag `v<MAJOR>.<MINOR>.<PATCH>` on `master` and push both branches and tags to `origin`.
- [ ] Create the GitHub Release for `v<MAJOR>.<MINOR>.<PATCH>` and upload `dist/*.run`, `dist/*.deb` (and `dist/*.rpm` if built), and `dist/SHA256SUMS`.
- [ ] Verify downloaded release binary on clean Ubuntu, Fedora, and Arch installations.

For crash recovery and operational procedures, see [runbooks/restart.md](../runbooks/restart.md).
