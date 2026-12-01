# Architecture: Threat Model

This document outlines the threat modeling, STRIDE assessment, and security posture of **MMediatar** as a Linux desktop application interacting with untrusted media files, external subprocesses, and the local file system.

## Trust Boundaries and Attack Surfaces

```mermaid
flowchart TB
    subgraph UntrustedZone [Untrusted Boundary: External Files]
        ExternalMedia[Downloaded Video / Audio Clips\nPotential buffer overflow / parser exploits]
        UntrustedProjects[Shared .mediatar Project Files\nPotential XML injection / file path traversal]
    end

    subgraph DesktopSandbox [Host Process Boundary: Desktop User]
        MMediatar[MMediatar JVM Process\nLocal User Privileges]
        FFmpeg[FFmpeg / FFprobe Subprocesses\nIsolated Native Execution]
        TempStorage[(Temporary Filesystem\n/tmp/mediatar_export*)]
    end

    ExternalMedia -->|Import / Probe| MMediatar
    ExternalMedia -->|Decode / Filter| FFmpeg
    UntrustedProjects -->|Load Project XML| MMediatar
    MMediatar -->|CLI Argument Vector| FFmpeg
    FFmpeg -->|Intermediate Files| TempStorage
```

---

## STRIDE Threat Assessment

| Threat Category | Potential Attack Vector | Impact | Mitigations in Codebase |
|---|---|---|---|
| **Spoofing** | Untrusted project file pretending to be authored by another user. | Low (desktop app). | Projects store local paths; no user credentials or digital signatures are claimed. |
| **Tampering** | Modification of `.mediatar` ciphertext to alter clip properties or inject malicious file paths/XXE payloads. | Medium: Application could load unintended local files or malformed filters. | `ProjectSerializer` writes versioned `v2` `AES/GCM/NoPadding` with a per-user 256-bit key, random 12-byte IV, header AAD, and atomic saves (tampering throws `AEADBadTagException`). XML parsing disables `DOCTYPE`, external entities, and XInclude (`FEATURE_SECURE_PROCESSING`). |
| **Repudiation** | Denying an export operation occurred. | Non-applicable: Local single-user desktop software. | N/A |
| **Information Disclosure** | Intermediate video frames and audio clips stored in world-readable `/tmp`. | Medium: Sensitive video frames accessible to other users on shared Linux machines. | `Files.createTempDirectory()` creates directory with `0700` permissions; `Exporter` deletes temp directories recursively in a `finally` block on success, failure, or cancellation. |
| **Denial of Service** | Malformed media files causing FFmpeg or JavaFX Media decoder to hang, consume 100% CPU, or exhaust `/tmp`. | High: Desktop freeze, disk space exhaustion. | Subprocesses run asynchronously with `ExportHandle.cancel()` (`destroyForcibly()`), probe watchdog timeouts (10s/30s), a 5 MB waveform cap, and discarded stdout/stderr on import transcodes to prevent pipe deadlocks. |
| **Elevation of Privilege** | Command, filtergraph, concat, or path-traversal injection via crafted file names, bitrates, or text overlays. | Critical: Arbitrary code execution or file overwrite under user account. | **Mitigated:** All external processes use `ProcessBuilder` argument vectors (no `/bin/sh`); `ExportConfig.validate()` enforces strict allowlists/regexes; `Exporter` escapes filter paths, concat paths, and validates hex colors; `ExportDialogController.resolveSafeDestinationFile()` blocks path traversal. |

---

## Command Injection Defense in Detail

A classic vulnerability in media tools is executing commands via shell string concatenation (e.g. `Runtime.getRuntime().exec("ffmpeg -i " + filename)`).

In MMediatar, **no shell is invoked**. `Exporter.java` builds an argument array:

```java
List<String> mixCmd = new ArrayList<>();
mixCmd.add("ffmpeg");
mixCmd.add("-hide_banner");
mixCmd.add("-y");
mixCmd.add("-i");
mixCmd.add(v1Master.getAbsolutePath()); // Passed as a single argv element
...
ProcessBuilder pb = new ProcessBuilder(mixCmd);
Process p = pb.start();
```

Because arguments are passed directly to the `execve` syscall:
- Spaces, semicolons, backticks, and pipes (`|`, `&`, `$()`) in file paths cannot trigger command injection.
- Quotation marks in text overlays (`T1` track) do not escape into the shell.

---

## Authenticated Project Encryption (`v2` AES-256-GCM)

`ProjectSerializer.java` encrypts saved `.mediatar` projects using a versioned `v2` binary format (`"MDTR"` magic + `0x02` version + 12-byte random GCM IV + `AES/GCM/NoPadding` ciphertext with 128-bit authentication tag and header AAD):
- **Key Management:** A 256-bit random key is generated per user via `SecureRandom` and persisted in `WorkspaceStorage` (`java.util.prefs.Preferences`).
- **Integrity & Atomicity:** Any byte modification fails GCM tag verification (`AEADBadTagException`). Writes go to a sibling `.tmp` file and atomically replace the target file.
- **Legacy Migration:** Pre-`v2` AES-ECB `.mediatar` files remain readable via a read-only legacy fallback and are transparently upgraded to `v2` on next save.

For security coding standards and sanitization practices, see [Engineering Security](../engineering/security.md).
