# Architecture Overview

MMediatar is an offline, standalone single-repository desktop multi-track video editor built on the Java Virtual Machine using JavaFX 22.0.1 and native FFmpeg subprocesses. There are no external backend microservices or sibling repositories—all runtime interactions happen between the JVM desktop process and native Linux OS subsystems.

## Scalability, Privacy & Data Governance

Although MMediatar began as a **work-in-progress hobby project** aimed at solo editors, families, and small creative teams (~20 users), its architecture is intentionally structured to scale gracefully as projects and media files grow:
- **Subprocess Offloading:** Heavy transcoding, waveform downmixing, and multi-pass rendering run in external native `ffmpeg`/`ffprobe` processes rather than inside the JVM heap, keeping memory bounded and the UI responsive on multi-gigabyte 4K/8K video assets.
- **Single-Canvas Timeline Virtualization:** `TimelinePane` renders all 5 tracks and clips onto a single double-buffered 2D `Canvas` instead of instantiating thousands of JavaFX scene-graph nodes, enabling smooth scrubbing and zooming on dense timelines.
- **Streaming Audio Waveforms:** Audio peaks are downsampled on the fly via FFmpeg (`-ac 1 -ar 50 -f s8 -`) so long audio tracks consume minimal RAM.
- **Modular Packaging:** JPMS (`module-info.java`) + `jlink`/`jpackage` support self-contained distribution across Linux distributions.
- **Local-First Privacy & Isolation:** Because MMediatar runs strictly offline inside each user's OS account with zero telemetry and no shared server database, cross-user data mix-up is structurally impossible. Each user's `.mediatar` project files are protected by an auto-generated 256-bit `SecureRandom` key stored locally with owner-only `0600` permissions (`WorkspaceStorage`). Small teams sharing `.mediatar` files across machines can coordinate via an explicit `MEDIATAR_PROJECT_KEY` override (see `.env.example`).

## System Context (C4 Context)

```mermaid
flowchart TB
    User([Desktop User / Editor])
    
    subgraph HostSystem [Linux Desktop Host]
        MMediatar[MMediatar Application\nJava 11 / JavaFX 22]
        FFmpegProc[FFmpeg & FFprobe\nCLI Subprocesses]
        GStreamerLib[GStreamer 1.0\nNative Shared Libraries]
        LocalFS[(Local File System\nVideos, Audio, Projects)]
        DisplayAudio[Display & Audio Subsystems\nWayland / X11 & PulseAudio / PipeWire]
    end

    User -->|Keyboard, Mouse & File Chooser| MMediatar
    MMediatar -->|CLI Subprocess Execution| FFmpegProc
    MMediatar -->|JNI / JNA Media Playback| GStreamerLib
    MMediatar -->|Read / Write .mediatar & Media| LocalFS
    FFmpegProc -->|Read Sources & Render Output| LocalFS
    GStreamerLib -->|Render Video & Sound| DisplayAudio
    MMediatar -->|Present GUI & VU Bars| DisplayAudio
```

---

## Container & Component Architecture (C4 Container)

Within the JVM process, MMediatar is partitioned into decoupled subsystems:

```mermaid
flowchart TB
    subgraph MMediatarJVM [JVM Process: MMediatar]
        Bootstrap[Bootstrap & Lifecycle\nApp.java / MMediatar.java]
        
        subgraph UI [User Interface Layer]
            FXML[FXML Layouts\nmainworkhorse.fxml / export_dialog.fxml]
            Workhorse[Controller: MainWorkhorse.java\nEvent Routing, State & Transport]
            Timeline[Canvas Widget: TimelinePane.java\nMulti-track rendering, scrubbing, blade, snap]
            Theme[ThemeManager.java\nSolarized / Dark / Light CSS]
        end

        subgraph CoreEngine [Core Desktop Engine]
            Preview[Preview Subsystem\nMediaView x2 V1 & V2 PiP, 16-band VU]
            Serializer[ProjectSerializer.java\nAES-256-GCM Encrypted XML Persistence]
            ExportBridge[Exporter.java & ExportConfig.java\nFiltergraph construction & subprocess runner]
        end
    end

    subgraph NativeOS [Native Linux OS]
        FFMPEG[ffmpeg / ffprobe\nExternal Subprocesses]
        GST[libgstreamer-1.0.so\nDecoding & Playback]
        DISK[(Disk Storage\n.mediatar XML & Rendered Video)]
    end

    Bootstrap --> UI
    UI --> CoreEngine
    Workhorse --> Timeline
    Workhorse --> Preview
    Workhorse --> Serializer
    Workhorse --> ExportBridge
    
    Preview -->|Decoder binding| GST
    Serializer -->|AES-256-GCM read/write| DISK
    ExportBridge -->|ProcessBuilder CLI invocation| FFMPEG
    FFMPEG -->|Temporary clips & final encode| DISK
```

---

## Subsystem Breakdown

| Subsystem | Primary Source Files | Runtime Role | Communication Mechanism |
|---|---|---|---|
| **Bootstrap & Lifecycle** | `App.java`, `MMediatar.java` | Initializes JavaFX runtime, loads icons, sets up responsive primary Stage | In-process JavaFX `Application.launch()` |
| **Main Workhorse Controller** | `MainWorkhorse.java` | Manages track data models, playhead animation timer, audio sync, transport controls, inspector panel | JavaFX property bindings & event handlers |
| **Timeline Canvas** | `TimelinePane.java` | Custom `Canvas` widget drawing 5 tracks (T1, V1, V2, A1, A2), clips, selection borders, playhead, snapping lines, waveforms | Direct double-buffered 2D canvas drawing |
| **Preview & VU Meter** | `MainWorkhorse.java`, `TimelinePane.java` | Two stacked `MediaView` elements (V1 primary, V2 picture-in-picture) and 16-band `AudioSpectrumListener` | JavaFX `MediaPlayer` callbacks |
| **Rendering Pipeline** | `Exporter.java`, `ExportConfig.java` | Translates timeline track state into complex FFmpeg command lines (gap filling, concat, amix, overlay, drawtext) | Standard I/O stream redirection via `ProcessBuilder` |
| **Project Persistence** | `ProjectSerializer.java`, `WorkspaceStorage.java` | Serializes tracks, clips, speeds, and overlays into AES-256-GCM encrypted XML files (`.mediatar`) and manages default user directories/keys | In-memory XXE-hardened DOM parser (`javax.xml`), `Cipher`, and `java.util.prefs` |
| **Diagnostics & OS Integration** | `AppLog.java`, `PlatformUtils.java`, `AboutDialog.java` | Rolling activity logs (`~/.local/state/mediatar/mediatar.log`), cached OS/FFmpeg/file-manager probing, and 3-tab About/Diagnostics modal | Standard I/O streams, `ProcessBuilder`, and JavaFX `Stage` |
| **Theming** | `ThemeManager.java` | Controls unified color palette across workspace and dialogs | Dynamic JavaFX inline CSS injection |

---

## Process Model and Trust Boundaries

- **Single User Desktop Application:** MMediatar runs entirely within the user's desktop session. There are no remote daemon processes, server ports, or multi-tenant boundaries.
- **Process Isolation:** Heavy media rendering and transcoding are isolated to external `ffmpeg` subprocesses. If FFmpeg crashes due to a corrupt codec stream, the JVM UI remains responsive and captures the standard error log.
- **File System Permissions:** The application operates strictly with the privileges of the running Linux user account, accessing media files and project storage locally.

For deep dive into subprocess interaction, see [communication.md](communication.md).  
For the persistence schema and encryption details, see [data-and-storage.md](data-and-storage.md).
