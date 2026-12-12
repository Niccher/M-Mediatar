# MMediatar

> **Work in Progress — Hobby Project Built to Scale:** MMediatar started as a passion/hobby desktop video editor for Linux, designed with a clean architecture that scales to handle larger timelines and heavy media workloads. **Fellow coders and contributors are very welcome** — see [CONTRIBUTING.md](CONTRIBUTING.md) to jump in!

A lightweight, multi-track non-linear desktop video editor for Linux built with JavaFX and FFmpeg. Features 5-track timeline editing (text, 2 video, 2 audio), real-time playback preview, waveform visualization, encrypted `.mediatar` project files, and a multi-pass FFmpeg export engine.

**Tech Stack:** Java 11+ (OpenJDK) · JavaFX 22.0.1 · Apache Maven 3.8+ · FFmpeg & FFprobe (native CLI) · GStreamer 1.0 (native media runtime) · AES-256-GCM XML persistence.

**If you only need to run the application, this page is enough.**  
Software engineers & contributors: see [docs/README.md](docs/README.md).

## How Components Interact

MMediatar is a standalone single-repository desktop application (no external servers or sibling microservices). Heavy media processing is isolated into native OS layers so the UI stays responsive even on larger projects:

| Layer / Component | Technology | Role & Interaction |
|---|---|---|
| **UI & Timeline Canvas** | JavaFX 22 (`MainWorkhorse`, `TimelinePane`) | Single-canvas 5-track timeline (`T1`, `V1`, `V2`, `A1`, `A2`), inspector, themes, and playback controls |
| **Live Preview Engine** | JavaFX Media + GStreamer 1.0 | Hardware/native decoding for V1 main video, V2 PiP overlay, and 16-band live audio VU meter |
| **Processing & Export** | `ffmpeg` & `ffprobe` Subprocesses | Streams PCM audio for waveforms, probes media metadata, and runs multi-pass renders via `ProcessBuilder` |
| **Project & Log Storage** | Local Filesystem (AES-256-GCM XML) | Stores encrypted `.mediatar` projects, user preferences, and rolling logs (`~/.local/state/mediatar/`) |

## What “Running” Looks Like

| Interface Component | How to Open / View | Description |
|---|---|---|
| Main Workspace | Desktop window launches on startup | 5-track canvas timeline, media pool, playback controls |
| Video Preview | Centered preview pane | Real-time JavaFX `MediaView` with V1 main and V2 PiP |
| Live VU Meter | Right Inspector panel | 16-band audio spectrum levels during playback |
| Export Dialog | File → Export Video or `Ctrl+E` | Configurable resolution, framerate, codecs, and container formats |

## Prerequisites

- **OS:** Linux (`x86_64` Debian/Ubuntu, Fedora, Arch)
- **Runtime & Build:** OpenJDK 11+, Apache Maven 3.8+
- **Native Media:** `ffmpeg`, `ffprobe`, and GStreamer 1.0 libraries on system `PATH`

```bash
# Debian / Ubuntu
sudo apt update && sudo apt install -y openjdk-11-jdk maven ffmpeg libgstreamer1.0-0 gstreamer1.0-plugins-base gstreamer1.0-plugins-good gstreamer1.0-plugins-bad gstreamer1.0-libav

# Fedora
sudo dnf install -y java-11-openjdk-devel maven ffmpeg gstreamer1 gstreamer1-plugins-base gstreamer1-plugins-good gstreamer1-plugins-bad-free

# Arch Linux
sudo pacman -S jdk11-openjdk maven ffmpeg gstreamer gst-plugins-base gst-plugins-good gst-plugins-bad
```

## Setup and Run

### Option A: Download Pre-built Linux Binaries (Recommended for End-Users)

Download a tagged release from [GitHub Releases](https://github.com/Niccher/M-Mediatar/releases) (`.run` portable executable, `.deb`, `.rpm`, `SHA256SUMS`, plus GitHub's automatic source `.zip`/`.tar.gz` archives):

```bash
sha256sum -c SHA256SUMS --ignore-missing
chmod +x Mediatar-*-linux-x86_64.run
./Mediatar-*-linux-x86_64.run
```

### Option B: Clone & Build from Source (Developers & Contributors)

1. Clone the repository:
   ```bash
   git clone https://github.com/Niccher/M-Mediatar.git
   cd M-Mediatar
   ```
2. Compile and launch with the JavaFX Maven plugin:
   ```bash
   mvn clean compile
   mvn javafx:run
   ```
3. Or package a standalone Linux binary (`.run`, `.deb`, or `.rpm`):
   ```bash
   ./scripts/build-binary.sh --portable   # dist/Mediatar-1.0.1-linux-x86_64.run
   ./scripts/build-binary.sh --deb        # Debian/Ubuntu .deb installer
   ./scripts/build-binary.sh --rpm        # Fedora/RHEL/openSUSE .rpm installer
   ```

## Configuration Users May Change

| Parameter | Configuration Method | Default | Purpose |
|---|---|---|---|
| `GST_PLUGIN_PATH` | Env var / JVM option | `/usr/lib/x86_64-linux-gnu/gstreamer-1.0` | Path to GStreamer 1.0 plugins |
| `MEDIATAR_DEBUG` / `--debug` | Env var / CLI flag | Off | Echo verbose debug logs and stack traces to terminal |
| `MEDIATAR_PROJECT_KEY` | Env var (optional) | Auto-generated 256-bit key (`0600`) | Override local dynamic AES-256-GCM project key |
| Theme / Export Folder | UI Menus | Solarized / `~/Videos/MMediatar/Exports` | UI color theme & rendered output directory |

See [.env.example](.env.example) and [docs/user/configuration.md](docs/user/configuration.md) for all environment options and key storage details.

## Privacy, Scale & Data Governance

- **Local-First Privacy:** Built for solo editors, families, and small teams (~20 users). Zero telemetry, zero network sockets, and OS-level user isolation ensure no cross-user data mix-up.
- **Dynamic Key Security:** Each user gets an auto-generated 256-bit `SecureRandom` key (`~/.config/mediatar/project.key`, `0600` permissions) for AES-256-GCM `.mediatar` files—never hardcoded or committed.
- **Built to Scale:** Heavy 4K/8K transcoding and rendering run in isolated `ffmpeg` subprocesses with single-canvas timeline rendering so the editor scales cleanly per workstation.

## Something Went Wrong?

| Symptom | Cause | Solution |
|---|---|---|
| `MediaException: MEDIA_UNAVAILABLE` | GStreamer native libraries not found | Install GStreamer packages and verify `GST_PLUGIN_PATH` |
| `Cannot run program "ffmpeg"` | `ffmpeg` not in system `PATH` | Install FFmpeg via your package manager |
| Silent audio playback | Audio backend muted or wrong device | Uncheck Mute toggle and verify PulseAudio/PipeWire volume |
| UI scaling blur on Wayland | Fractional display scaling | Launch with `-Dglass.gtk.uiScale=1.0` or under XWayland |

Detailed troubleshooting: [docs/user/troubleshooting.md](docs/user/troubleshooting.md).

## Software Engineers & Contributors

We actively welcome fellow coders — whether you want to fix a bug, improve timeline performance, add export codecs, or polish the UI. Stage all pull requests against the **`dev`** branch (which is merged into `master` for releases).

- **Engineering Index:** [docs/README.md](docs/README.md)
- **Architecture Overview:** [docs/architecture/overview.md](docs/architecture/overview.md)
- **Subprocess Communication:** [docs/architecture/communication.md](docs/architecture/communication.md)
- **How to Make Changes:** [docs/engineering/making-changes.md](docs/engineering/making-changes.md)

## License & Community

- **License:** [MIT License](LICENSE)
- **Contributing Guide:** [CONTRIBUTING.md](CONTRIBUTING.md)
- **Code of Conduct:** [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)
- **Security Policy:** [SECURITY.md](SECURITY.md)
- **Changelog:** [CHANGELOG.md](CHANGELOG.md)
