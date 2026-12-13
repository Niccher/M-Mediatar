# MMediatar

[![Status](https://img.shields.io/badge/Status-Work_in_Progress-orange.svg)](CONTRIBUTING.md)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Linux_x86__64-informational.svg)](#prerequisites)
[![Java](https://img.shields.io/badge/Java-11+-ED8B00.svg)](pom.xml)
[![JavaFX](https://img.shields.io/badge/JavaFX-22.0.1-4285F4.svg)](pom.xml)

> **Work in Progress — Hobby Project Built to Scale:** MMediatar started as a passion/hobby desktop video editor for Linux, designed with a clean architecture that scales to handle larger timelines and heavy media workloads. **Fellow coders and contributors are very welcome** — see [CONTRIBUTING.md](CONTRIBUTING.md) to jump in!

A lightweight, multi-track non-linear desktop video editor for Linux built with **JavaFX** and **FFmpeg**. Features 5-track timeline editing (text, 2 video, 2 audio), real-time playback preview, waveform visualization, AES-256-GCM encrypted `.mediatar` project files, and a multi-pass FFmpeg export engine.

**If you only need to run the application, this page is enough.**  
Software engineers & contributors: see [docs/README.md](docs/README.md) and [AGENTS.md](AGENTS.md).

---

## Key Capabilities & Feature Matrix

| Capability | Details | Status |
| :--- | :--- | :---: |
| **5-Track Non-Linear Timeline** | Single-canvas `TimelinePane` supporting `T1` (Text), `V1` (Main Video), `V2` (PiP / Overlay), `A1` & `A2` (Audio) | Implemented |
| **Real-Time Playback Preview** | JavaFX `MediaView` backed by native GStreamer 1.0 decoding with V1 + V2 Picture-in-Picture compositing | Implemented |
| **Live Audio Metering & Waveforms** | 16-band real-time audio spectrum VU meter in the Inspector plus FFmpeg-streamed PCM waveform rendering | Implemented |
| **Multi-Pass FFmpeg Export** | Configurable resolution, framerate, video/audio codecs, and container formats via isolated `ProcessBuilder` runs | Implemented |
| **Encrypted `.mediatar` Projects** | AES-256-GCM encrypted XML persistence with per-user auto-generated 256-bit keys (`0600` permissions) | Implemented |
| **Native Linux Packaging** | One-command `.run` portable binary, `.deb` (Debian/Ubuntu), and `.rpm` (Fedora/RHEL/openSUSE) builds | Implemented |

---

## High-Level Architecture

MMediatar is a standalone, single-repository desktop application with zero external backend servers or network sockets. Heavy media decoding and rendering are isolated into native OS layers so the JavaFX Application Thread remains responsive on larger timelines:

```mermaid
flowchart LR
    subgraph UI["JavaFX 22 Desktop UI (Application Thread)"]
        Canvas["MainWorkhorse & TimelinePane\n5-Track Canvas (T1 · V1 · V2 · A1 · A2)"]
        Inspector["Inspector & Live 16-Band VU Meter"]
        ExportUI["Export Dialog (Ctrl+E)"]
    end

    subgraph Native["Native Media & Subprocess Layer (Background Threads)"]
        GST["JavaFX Media + GStreamer 1.0\nHardware / Native Playback"]
        FF["ffmpeg & ffprobe Subprocesses\nPCM Waveforms · Probing · Multi-Pass Render"]
    end

    subgraph Storage["Local Filesystem (Zero Telemetry)"]
        Proj["AES-256-GCM .mediatar XML\n~/.config/mediatar/project.key (0600)"]
        Logs["Rolling Logs & Exports\n~/.local/state/mediatar/"]
    end

    Canvas <--> Inspector
    Canvas --> GST
    ExportUI --> FF
    Canvas --> FF
    Canvas <--> Proj
    FF --> Logs
```

---

## Tech Stack Summary

| Layer | Technology | Role & Interaction |
| :--- | :--- | :--- |
| **Language & Build** | Java 11+ (OpenJDK), Apache Maven 3.8+ | Strongly typed desktop core, JUnit tests, and reproducible builds |
| **UI & Timeline Canvas** | JavaFX 22.0.1 (`MainWorkhorse`, `TimelinePane`) | Single-canvas 5-track timeline, inspector controls, Solarized/dark themes |
| **Live Preview Engine** | JavaFX Media + GStreamer 1.0 | Native decoding for `V1` main video, `V2` PiP overlay, and live audio spectrum |
| **Processing & Export** | `ffmpeg` & `ffprobe` (native CLI) | Streams PCM audio for waveforms, probes clip metadata, executes multi-pass renders |
| **Project Persistence** | AES-256-GCM XML (`javax.crypto`) | Encrypted `.mediatar` project files and user preferences stored locally |
| **Packaging** | `scripts/build-binary.sh` | Produces portable `.run`, Debian `.deb`, and Fedora/RPM `.rpm` installers |

---

## Prerequisites

- **OS:** Linux (`x86_64` Debian/Ubuntu, Fedora, or Arch Linux)
- **Runtime & Build:** OpenJDK 11+, Apache Maven 3.8+
- **Native Media:** `ffmpeg`, `ffprobe`, and GStreamer 1.0 libraries on system `PATH`

```bash
# Debian / Ubuntu
sudo apt update && sudo apt install -y \
  openjdk-11-jdk maven ffmpeg \
  libgstreamer1.0-0 gstreamer1.0-plugins-base \
  gstreamer1.0-plugins-good gstreamer1.0-plugins-bad gstreamer1.0-libav

# Fedora
sudo dnf install -y \
  java-11-openjdk-devel maven ffmpeg \
  gstreamer1 gstreamer1-plugins-base gstreamer1-plugins-good gstreamer1-plugins-bad-free

# Arch Linux
sudo pacman -S \
  jdk11-openjdk maven ffmpeg \
  gstreamer gst-plugins-base gst-plugins-good gst-plugins-bad
```

---

## Quick Start & Packaging

### Option A: Download Pre-Built Linux Binaries (Recommended for End-Users)

Download a tagged release from [GitHub Releases](https://github.com/Niccher/M-Mediatar/releases) (`.run` portable executable, `.deb`, `.rpm`, and `SHA256SUMS`):

```bash
sha256sum -c SHA256SUMS --ignore-missing
chmod +x Mediatar-*-linux-x86_64.run
./Mediatar-*-linux-x86_64.run
```

### Option B: Clone & Run from Source (Developers & Contributors)

```bash
# 1. Clone the repository
git clone https://github.com/Niccher/M-Mediatar.git
cd M-Mediatar

# 2. Optional: review environment overrides
cp .env.example .env

# 3. Compile and launch via the JavaFX Maven plugin
mvn clean compile
mvn javafx:run
```

### Option C: Build Native Linux Installers

```bash
./scripts/build-binary.sh --portable   # dist/Mediatar-*-linux-x86_64.run
./scripts/build-binary.sh --deb        # Debian/Ubuntu .deb package
./scripts/build-binary.sh --rpm        # Fedora/RHEL/openSUSE .rpm package
./scripts/install-desktop-launcher.sh  # Optional desktop menu entry
```

### What "Running" Looks Like

| Interface Component | How to Open / View | Expected Behavior |
| :--- | :--- | :--- |
| **Main Workspace** | Desktop window launches on startup | 5-track canvas timeline, media pool, playback transport controls |
| **Video Preview** | Centered preview pane | Real-time JavaFX `MediaView` with `V1` main and `V2` PiP compositing |
| **Live VU Meter** | Right Inspector panel | 16-band audio spectrum levels responding live during playback |
| **Export Dialog** | `File → Export Video` or `Ctrl+E` | Resolution, framerate, codec, and container configuration + render progress |

---

## Configuration & Privacy

| Parameter | Configuration Method | Default | Purpose |
| :--- | :--- | :--- | :--- |
| `GST_PLUGIN_PATH` | Env var / JVM option | `/usr/lib/x86_64-linux-gnu/gstreamer-1.0` | Path to system GStreamer 1.0 plugins |
| `MEDIATAR_DEBUG` / `--debug` | Env var / CLI flag | Off | Echo verbose debug logs and stack traces to terminal |
| `MEDIATAR_PROJECT_KEY` | Env var (optional) | Auto-generated 256-bit key (`0600`) | Override local dynamic AES-256-GCM project key |
| Theme / Export Folder | UI Menus | Solarized / `~/Videos/MMediatar/Exports` | UI color theme & rendered output directory |

- **Local-First Privacy:** Built for solo editors, families, and small teams (~1–20 users). Zero telemetry, zero network sockets, and OS-level user isolation prevent any cross-user data mix-up.
- **Dynamic Key Security:** Each user receives an auto-generated 256-bit `SecureRandom` key (`~/.config/mediatar/project.key`, `0600` permissions) for `.mediatar` files — never hardcoded or committed.

See [.env.example](.env.example) and [docs/user/configuration.md](docs/user/configuration.md) for all environment options.

---

## Verification & Testing Commands

Run these checks locally before opening a pull request:

```bash
# Run JUnit test suite
mvn -B test

# Full build & package verification
mvn -B package

# Lint documentation and verify strict MkDocs build
python3 scripts/lint-docs.py
mkdocs build --strict
```

---

## Troubleshooting Quick Reference

| Symptom | Likely Cause | Fix |
| :--- | :--- | :--- |
| `MediaException: MEDIA_UNAVAILABLE` | GStreamer 1.0 native libraries missing | Install GStreamer packages and verify `GST_PLUGIN_PATH` |
| `Cannot run program "ffmpeg"` | `ffmpeg` not on system `PATH` | Install FFmpeg via your distribution package manager |
| Silent audio playback | Audio backend muted or wrong sink | Uncheck Mute toggle and verify PulseAudio / PipeWire volume |
| UI scaling blur on Wayland | Fractional display scaling | Launch with `-Dglass.gtk.uiScale=1.0` or under XWayland |

Full troubleshooting guide: [docs/user/troubleshooting.md](docs/user/troubleshooting.md).

---

## Project Layout & Documentation Map

```text
M-Mediatar/
├── src/                  # JavaFX UI, timeline engine, FFmpeg process wrappers, JUnit tests
├── scripts/              # build-binary.sh, install-desktop-launcher.sh, lint-docs.py
├── docs/                 # Architecture, runbooks, ADRs, user & contributor guides
├── pom.xml               # Maven build configuration (Java 11, JavaFX 22.0.1)
├── mkdocs.yml            # MkDocs documentation site configuration
└── AGENTS.md             # Ground-truth rules & verification commands for AI coding agents
```

| Audience | Document |
| :--- | :--- |
| **Engineers (Start Here)** | [docs/README.md](docs/README.md) · [AGENTS.md](AGENTS.md) |
| **Architecture & Subprocesses** | [docs/architecture/overview.md](docs/architecture/overview.md) · [docs/architecture/communication.md](docs/architecture/communication.md) |
| **Making Changes & Runbooks** | [docs/engineering/making-changes.md](docs/engineering/making-changes.md) · [docs/runbooks/restart.md](docs/runbooks/restart.md) |
| **Governance & Releases** | [CONTRIBUTING.md](CONTRIBUTING.md) · [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) · [SECURITY.md](SECURITY.md) · [CHANGELOG.md](CHANGELOG.md) |

---

## Roadmap, Contributing & License

- **Branch Workflow:** Stage pull requests against the **`dev`** branch (merged into `master` for tagged releases).
- **Focus Areas:** Additional export presets/codecs, timeline performance profiling for 4K/8K timelines, expanded JUnit coverage, and Wayland HiDPI polish.
- **License:** Released under the [MIT License](LICENSE).
