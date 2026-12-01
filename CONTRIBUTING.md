# Contributing to MMediatar

Thank you for your interest in contributing to **MMediatar**! Every bug report, documentation improvement, and pull request helps make the editor better for Linux users.

## Code of Conduct

All contributors and participants are expected to follow our [Code of Conduct](CODE_OF_CONDUCT.md).

## Getting Started

1. Fork and clone the repository:
   ```bash
   git clone https://github.com/Niccher/M-Mediatar.git
   cd M-Mediatar
   ```
2. Install the prerequisites listed in [README.md](README.md#prerequisites) (OpenJDK 11+, Maven 3.8+, FFmpeg, and GStreamer 1.0).
3. Review the engineering guide in [docs/engineering/making-changes.md](docs/engineering/making-changes.md) before modifying core components.

## Development Workflow

1. Create a feature or fix branch from `master`:
   ```bash
   git checkout -b feat/short-description
   ```
2. Follow the repository formatting rules in [`.editorconfig`](.editorconfig) and [`.gitattributes`](.gitattributes).
3. Write clear, focused commits using [Conventional Commits](https://www.conventionalcommits.org/) (for example: `feat(timeline): ...`, `fix(export): ...`, `docs: ...`).

## Testing & Verification

Before opening a pull request, verify your changes locally:

- **Unit tests:**
  ```bash
  mvn -B clean test
  ```
- **Documentation lint:**
  ```bash
  python3 scripts/lint-docs.py .
  ```
- **Shell script syntax:**
  ```bash
  bash -n scripts/build-binary.sh
  bash -n scripts/install-desktop-launcher.sh
  ```
- **Binary packaging (when touching build/runtime behavior):**
  ```bash
  ./scripts/build-binary.sh --portable
  ```

See [docs/engineering/testing.md](docs/engineering/testing.md) for the full testing strategy.

## Reporting Bugs

When opening an issue, please include:
- MMediatar version or git commit hash
- Linux distribution and desktop environment (X11 / Wayland)
- Output of `java -version` and `ffmpeg -version`
- Clear steps to reproduce and any relevant stack trace or console output

## Pull Requests

- Keep pull requests scoped to a single feature or bug fix.
- Update relevant documentation under `docs/` and add an entry under `[Unreleased]` in [CHANGELOG.md](CHANGELOG.md) for user-visible changes.
- Do not commit build outputs (`target/`, `dist/`) or local IDE secrets.
