# Internal API and Data Contracts

While **MMediatar** is an offline desktop application without an external HTTP REST interface, its internal components communicate across strictly defined Java DTOs, XML persistence contracts, and FFmpeg filtergraph protocols.

---

## 1. Export Configuration Contract (`ExportConfig.java`)

The `ExportConfig` object encapsulates all rendering parameters passed from the UI dialog to the background export worker.

### Fields and Types

| Field | Type | Required | Constraints / Valid Values | Description |
|---|---|---|---|---|
| `destinationFile` | `java.io.File` | Yes | Non-null, strictly inside selected directory | Final rendered output file path. |
| `resolution` | `String` | Video only | Matches `^\d{2,5}x\d{2,5}$` (e.g. `"1920x1080"`) | Output dimensions in `WIDTHxHEIGHT` format. |
| `framerate` | `int` | Video only | `[1, 240]` (UI presets `[24, 120]`) | Framerate per second. |
| `videoBitrate` | `String` | Video only | Matches `^\d+[kKmM]?$` (e.g. `"5000k"`) | Target video bitrate passed to FFmpeg `-b:v`. |
| `videoCodec` | `String` | Video only | `"libx264"`, `"libx265"`, `"vp9"`, `"mpeg4"` | Video encoder passed to `-c:v`. |
| `audioCodec` | `String` | Yes | `"aac"`, `"mp3"`, `"flac"`, `"libvorbis"`, `"libopus"`, `"pcm_s16le"`, `"copy"` | Audio encoder passed to `-c:a`. |
| `audioBitrate` | `String` | Yes | Matches `^\d+[kKmM]?$` (e.g. `"192k"`) | Target audio bitrate passed to `-b:a`. |
| `format` | `String` | Yes | `".mp4"`, `".mkv"`, `".webm"`, `".avi"`, `".mov"`, `".3gp"`, `".mp3"`, `".aac"`, `".m4a"`, `".flac"`, `".ogg"` | Output container file extension. |
| `callback` | `LogCallback` | No | Optional `ExportConfig.LogCallback` | Interface receiving live FFmpeg logs and completion state. |

### Callback & Handle Definitions

```java
public interface LogCallback {
    void onLog(String message);
    void onComplete(boolean success, File outputFile);
}

// Returned by Exporter.exportTimeline(tracks, config)
public static class ExportHandle {
    public void cancel();
    public boolean isCancelled();
}
```

---

## 2. Timeline Clip Data Contract (`TimelineClip`)

The `TimelineClip` inner class in `MainWorkhorse.java` defines the state of a single edit segment on the timeline.

| Property | Type | Default | Description |
|---|---|---|---|
| `mediaItem` | `MediaItem` | `null` (text) | Underlying source file and waveform cache. |
| `startSeconds` | `double` | `0.0` | Position of clip in seconds relative to timeline origin. |
| `durationSeconds` | `double` | `5.0` | Active timeline duration of the clip. |
| `mediaStartOffset`| `double` | `0.0` | In-point offset into source media file. |
| `playbackSpeed` | `double` | `1.0` | Playback speed multiplier (`[0.25, 4.0]`). |
| `opacity` | `double` | `1.0` | Visual transparency (`[0.0, 1.0]`). |
| `scale` | `double` | `1.0` | PiP scaling factor for track `V2` (`[0.1, 3.0]`). |
| `posX` | `double` | `0.0` | X-axis coordinate offset (`[-640, 640]`, normalized to canvas width on export). |
| `posY` | `double` | `0.0` | Y-axis coordinate offset (`[-360, 360]`, normalized to canvas height on export). |
| `isMuted` | `boolean` | `false` | Audio mute toggle flag. |
| `aliasName` | `String` | `null` | Optional user-defined display name override. |
| `textContent` | `String` | `"New Title"` | Overlay text string (track `T1` only). |
| `textColor` | `String` | `"#ffffff"` | Hex color string for overlay text (validated against `^#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?$`). |
| `fontSize` | `int` | `48` | Font size in points for text overlay. |
| `durationCustomized` | `boolean` | `false` | Prevents async `ffprobe` completion from overwriting user trims/splits. |

---

## 3. Project XML File Contract

When decrypted, the `.mediatar` XML document adheres to the following element hierarchy:

```
<project version="1.0">
  ├── <mediaPool>
  │     └── <file> [string: absolute path] </file> (0..*)
  └── <tracks>
        └── <track name="[T1|V1|V2|A1|A2]" type="[TEXT|VIDEO|AUDIO]"> (5)
              └── <clip> (0..*)
                    ├── <filePath> [string: path] </filePath> (0..1)
                    ├── <start> [double] </start>
                    ├── <duration> [double] </duration>
                    ├── <offset> [double] </offset>
                    ├── <speed> [double] </speed>
                    ├── <opacity> [double] </opacity>
                    ├── <scale> [double] </scale>
                    ├── <posX> [double] </posX>
                    ├── <posY> [double] </posY>
                    ├── <isMuted> [boolean] </isMuted>
                    ├── <aliasName> [string] </aliasName> (0..1)
                    ├── <textContent> [string] </textContent> (TEXT only)
                    ├── <textColor> [string: hex] </textColor> (TEXT only)
                    └── <fontSize> [int] </fontSize> (TEXT only)
```

---

## 4. Subprocess Execution Protocol

All invocations of `ffmpeg` adhere to the standard exit code convention:
- **Exit Code 0:** Execution succeeded; intermediate or target file verified on filesystem.
- **Exit Code Non-Zero:** Process terminated with an error; standard error contents captured and routed to `LogCallback.onLog()`.

For details on the JavaFX service architecture, see [services/jvm.md](../services/jvm.md).
