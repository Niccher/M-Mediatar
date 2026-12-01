# MMediatar

A lightweight, multi-track non-linear desktop video editor for Linux built with JavaFX and FFmpeg. Features 5-track timeline editing (text, 2 video, 2 audio), real-time playback preview, waveform visualization, and a multi-pass FFmpeg export engine.

Stack: Java 11 (OpenJDK), JavaFX 22.0.1, Maven, FFmpeg (native).

**If you only need to run the application, this page is enough.**  
Software engineers: see [docs/README.md](docs/README.md).

## What “running” looks like

| Interface Component | How to Open / View | Description |
|---|---|---|
| Main Workspace | Desktop window launches on startup | 5-track canvas timeline, media pool, playback controls |
| Video Preview | Centered preview pane | Real-time JavaFX MediaView with V1 main and V2 PiP |
| Live VU Meter | Right Inspector panel | 16-band audio spectrum levels during playback |
| Export Dialog | File → Export Video or `Ctrl+E` | Configurable resolution, framerate, codecs, and container formats |

## Prerequisites

- **Operating System:** Linux (x86_64 Debian/Ubuntu, Fedora, Arch)
- **Java Development Kit:** OpenJDK 11 or later
- **Build Tool:** Apache Maven 3.8+
- **Media Engine:** `ffmpeg` and `ffprobe` installed on system `PATH`
- **Native Runtime:** GStreamer 1.0 libraries (for JavaFX Media playback on Linux)

```bash
# Debian / Ubuntu
sudo apt update && sudo apt install -y openjdk-11-jdk maven ffmpeg libgstreamer1.0-0 gstreamer1.0-plugins-base gstreamer1.0-plugins-good gstreamer1.0-plugins-bad gstreamer1.0-libav

# Fedora
sudo dnf install -y java-11-openjdk-devel maven ffmpeg gstreamer1 gstreamer1-plugins-base gstreamer1-plugins-good gstreamer1-plugins-bad-free

# Arch Linux
sudo pacman -S jdk11-openjdk maven ffmpeg gstreamer gst-plugins-base gst-plugins-good gst-plugins-bad
```

## Setup and Run

### Option A: Download Pre-built Linux Binaries (Recommended)

Download the latest release from [GitHub Releases](https://github.com/Niccher/M-Mediatar/releases) (`.run` single-file cross-distro executable, `.deb` for Debian/Ubuntu, `.rpm` for Fedora/RHEL/openSUSE, and `SHA256SUMS`):

```bash
# Verify checksum and launch the portable executable
sha256sum -c SHA256SUMS --ignore-missing
chmod +x Mediatar-*-linux-x86_64.run
./Mediatar-*-linux-x86_64.run
```

### Option B: Build and Run from Source

Numbered, copy-pasteable steps to launch from terminal:

1. Clone repository:
   ```bash
   git clone https://github.com/Niccher/M-Mediatar.git
   cd M-Mediatar
   ```
2. Build the project:
   ```bash
   mvn clean compile
   ```
3. Launch with JavaFX plugin (recommended):
   ```bash
   mvn javafx:run
   ```
4. Or build a single-file cross-distro Linux executable (or native `.deb`/`.rpm`):
   ```bash
   ./scripts/build-binary.sh --portable   # dist/Mediatar-1.0.0-linux-x86_64.run
   ./scripts/build-binary.sh --deb        # Debian/Ubuntu .deb installer
   ./scripts/build-binary.sh --rpm        # Fedora/RHEL/openSUSE .rpm installer
   ```

## Configuration Users May Change

| Parameter | Configuration Method | Default | Purpose |
|---|---|---|---|
| `gst.plugin.path` / `GST_PLUGIN_PATH` | Maven property / JVM option | `/usr/lib/x86_64-linux-gnu/gstreamer-1.0` | Path to GStreamer 1.0 plugins |
| `java.library.path` | JVM option | `/usr/lib/x86_64-linux-gnu/gstreamer-1.0` | Path to native GStreamer libraries |
| Theme | View Themes menu | Solarized | UI color theme (Solarized, Dark, Light) |
| Export Destination | Export Dialog directory chooser | `~/Videos/MMediatar/Exports` | Rendered output directory (`Final_Render.*`) |

Full configuration reference: [docs/user/configuration.md](docs/user/configuration.md).

## Something Went Wrong?

| Symptom | Cause | Solution |
|---|---|---|
| `MediaException: MEDIA_UNAVAILABLE` | GStreamer native libraries not found | Ensure GStreamer packages are installed and check `GST_PLUGIN_PATH` |
| `Cannot run program "ffmpeg"` | `ffmpeg` not in system `PATH` | Install FFmpeg via package manager (`sudo apt install ffmpeg`) |
| Silent audio playback | System audio backend muted or wrong device | Uncheck Mute toggle and check system PulseAudio/PipeWire volume |
| UI scaling blur on Wayland | Fractional display scaling | Launch with `-Dglass.gtk.uiScale=1.0` or under XWayland |

Detailed resolution steps: [docs/user/troubleshooting.md](docs/user/troubleshooting.md).

## Software Engineers

- **Engineering Index:** [docs/README.md](docs/README.md)
- **Architecture Overview:** [docs/architecture/overview.md](docs/architecture/overview.md)
- **Subprocess Communication:** [docs/architecture/communication.md](docs/architecture/communication.md)
- **How to Make Changes:** [docs/engineering/making-changes.md](docs/engineering/making-changes.md)
