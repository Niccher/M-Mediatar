# Engineering: Security Architecture

This document outlines the security architecture, input sanitization standards, and cryptographic implementations across **MMediatar**.

## Subprocess Command Sanitization

A critical security boundary in MMediatar is the execution of external CLI utilities (`ffmpeg` and `ffprobe`).

### Safe Process Invocation Pattern

**Rule:** Never concatenate shell strings or invoke `/bin/sh -c`.

```java
// SECURE PATTERN: Argument array passed directly to OS execve syscall
List<String> cmd = new ArrayList<>();
cmd.add("ffmpeg");
cmd.add("-y");
cmd.add("-i");
cmd.add(untrustedFilePath); // Cannot break out of argument boundary
ProcessBuilder pb = new ProcessBuilder(cmd);
Process p = pb.start();
```

Because arguments are passed as discrete elements in the `argv` array:
- Space characters in filenames do not require quotation marks.
- Characters such as `;`, `&&`, `|`, `$(...)`, or `` ` `` are interpreted literally as path characters by the filesystem, preventing shell command injection.

---

## FFmpeg Filtergraph Text Escaping

While command line arguments are safe from shell injection, FFmpeg's internal filtergraph parser interprets certain characters specially within filter strings (e.g. `drawtext` or `amix`).

### `drawtext` Filter Escaping Rules

When drawing text overlays from the `T1` track:
- **Colons (`:`)** separate filter parameters.
- **Single quotes (`'`)** delimit string literals.
- **Backslashes (`\`)** escape internal characters.

Any user-supplied text content must be escaped before injection into a filter string:

```java
public static String escapeDrawText(String input) {
    if (input == null) return "";
    return input.replace("\\", "\\\\")
                .replace("'", "\\'")
                .replace(":", "\\:");
}
```

---

## Project Encryption Implementation

Project state is encrypted on disk via `ProjectSerializer` using authenticated encryption (`v2` format):

| Attribute | Specification |
|---|---|
| **Algorithm** | Advanced Encryption Standard (AES-GCM) |
| **Cipher Transformation** | `AES/GCM/NoPadding` (128-bit authentication tag) |
| **Key Size** | 256-bit (32 bytes) |
| **Key Material** | Per-user `SecureRandom` key persisted in `WorkspaceStorage` (`java.util.prefs.Preferences`) |
| **Header & AAD** | 4-byte magic `"MDTR"` + 1-byte version `0x02` (authenticated as AAD) + 12-byte random IV per save |
| **XML Hardening** | `FEATURE_SECURE_PROCESSING`, `disallow-doctype-decl`, external entities/DTDs and XInclude disabled |

### Legacy Compatibility & Future Options

1. **Legacy `v1` Read-Only Fallback:** Existing pre-`v2` `.mediatar` files lacking the `"MDTR\x02"` header are decrypted via legacy fallback and upgraded to `v2` AES-256-GCM on next save.
2. **Optional Cross-Machine Passphrases:** Future releases may add an optional user-provided passphrase mode (PBKDF2-HMAC-SHA256) for sharing encrypted `.mediatar` files across workstations.

For version compatibility and dependency matrices, see [release.md](release.md).
