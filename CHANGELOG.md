# Changelog

All notable changes to **MMediatar** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- Repository community and governance files (`LICENSE`, `CHANGELOG.md`, `CONTRIBUTING.md`, `SECURITY.md`, `CODE_OF_CONDUCT.md`, `.gitattributes`, `.editorconfig`).

## [1.0.0] - 2026-12-01

### Added
- Native Linux binary packaging script (`scripts/build-binary.sh`) supporting single-file cross-distro executables (`.run`), `.deb`, `.rpm`, standalone `app-image`, and `SHA256SUMS` verification.
- JUnit 5 unit test suite covering export pipeline, project serialization, timeline, and workspace storage.
- Square multi-resolution application icons, stage icon management, and Linux desktop launcher installer (`scripts/install-desktop-launcher.sh`).
- High-contrast theme support (Solarized, Dark, Light), popup synchronization, and default directory management.
- Adaptive dual-split UI, text opacity controls, and dual-audience documentation (`README.md` + `docs/`).

### Changed
- Upgraded `.mediatar` project format to schema v2.0 (XML with AES-256-GCM encryption) while maintaining backwards-compatible v1 read fallback.
- Hardened FFmpeg export subprocess invocation, media path handling, and cross-distro platform detection (`PlatformUtils`).

### Fixed
- Resolved frozen clips during playback, V2 overlay leaks, clip resize hitboxes, and timeline looping issues.
- Fixed export pipeline edge cases and generalized media format transcoding.

## [beta-1] - 2026-06-14

### Added
- Initial 5-track JavaFX timeline editor (text, 2 video, 2 audio) with real-time preview and 16-band live VU meter.
- Timeline audio waveform visualizer.
- Project save/load with AES-128 binary encryption (schema v1.0).

[Unreleased]: https://github.com/Niccher/M-Mediatar/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/Niccher/M-Mediatar/compare/beta-1...v1.0.0
[beta-1]: https://github.com/Niccher/M-Mediatar/releases/tag/beta-1
