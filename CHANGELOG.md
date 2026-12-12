# Changelog

All notable changes to **MMediatar** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- Rich, theme-aware 3-tab `AboutDialog` (Overview, System & Diagnostics, Shortcuts & License) with copyable system diagnostics and log folder shortcut.
- `PlatformUtils.openUrl()`, `PlatformUtils.isValidHttpUrl()`, and cached `PlatformUtils.detectFfmpegVersion()` helpers with JUnit 5 unit tests.
- `.env.example` documenting optional runtime environment variables and dynamic 256-bit `SecureRandom` project key storage.
- Dynamic `build.properties` generation (`app.version`, `build.date`, `git.commit`) and `--module-version` metadata in `scripts/build-binary.sh`, plus JAR `Implementation-Version` manifest entry in `pom.xml`.
- Two-branch Git workflow (`master` + `dev` staging branch) documented across `README.md`, `CONTRIBUTING.md`, and `docs/`.

### Changed
- Updated `README.md` and `docs/` with WIP/hobby-project-built-to-scale positioning, component interactions, release distribution strategy (Git Releases vs. `git clone`), local-first privacy/data governance, `AppLog`/`AboutDialog` subsystems, and `v1.0.1` version references.
- Aligned `docs/engineering/ci.md` with local verification quality gates (no `.github/` workflows or Dependabot configs).

### Fixed
- Corrected export codec options in `docs/user/configuration.md` to match `ExportConfig` allowlists (removed invalid video `copy`, changed `opus` to `libopus`).
- Updated stale `1.0.0` version comments in `scripts/build-binary.sh` usage header.

### Removed
- Removed unused `.dockerignore` file (MMediatar is a standalone Linux desktop application with no Docker stack).

## [1.0.1] - 2026-12-03

### Added
- Zero-dependency `AppLog` activity logger printing concise, timestamped terminal updates (`[APP]`, `[MEDIA]`, `[PROJ]`, `[RENDER]`) while routing full Java stack traces and raw FFmpeg diagnostics quietly to `~/.local/state/mediatar/mediatar.log` (`--debug` / `MEDIATAR_DEBUG=1` for verbose terminal output).
- Automatic Linux desktop menu & dock icon integration for `.deb`/`.rpm` (`--linux-shortcut`, `--linux-menu-group "AudioVideo;Video;"`) and the portable `.run` executable (auto-installs hicolor PNG/SVG icons and `mediatar.desktop` with `StartupWMClass=Mediatar`, plus `--install-desktop`, `--uninstall-desktop`, and `--no-desktop-install` flags).
- Repository community and governance files (`LICENSE`, `CHANGELOG.md`, `CONTRIBUTING.md`, `SECURITY.md`, `CODE_OF_CONDUCT.md`, `.gitattributes`, `.editorconfig`).

### Changed
- Eliminated noisy `Picked up JAVA_TOOL_OPTIONS` messages by reading `GST_PLUGIN_PATH` directly in `App.java`.
- Added version-gated JDK 24+ runtime flags (`--enable-native-access`, `--sun-misc-unsafe-memory-access=allow`) in `scripts/build-binary.sh` to silence JavaFX 22 startup warnings.
- Replaced all raw `e.printStackTrace()` calls across the codebase with structured `AppLog.error(...)` reporting.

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

[Unreleased]: https://github.com/Niccher/M-Mediatar/compare/v1.0.1...HEAD
[1.0.1]: https://github.com/Niccher/M-Mediatar/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/Niccher/M-Mediatar/compare/beta-1...v1.0.0
[beta-1]: https://github.com/Niccher/M-Mediatar/releases/tag/beta-1
