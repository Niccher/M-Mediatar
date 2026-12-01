# ADR 0003: AES-Encrypted XML for Project Persistence

- **Status:** Accepted
- **Deciders:** MMediatar Architecture Team
- **Date:** 2026-09-15

## Context and Problem Statement

MMediatar needs to save and load project state (media pool file paths, 5-track layout, clip offsets, durations, speed settings, volume levels, and text overlays).

Should project files be stored as open JSON/YAML, binary Java serialization, an embedded SQLite database, or AES-encrypted XML?

## Decision Drivers

- **Zero Third-Party Dependencies:** Must serialize and deserialize using built-in JDK standard libraries (`java.xml` and `javax.crypto`).
- **Data Integrity & Obfuscation:** Prevent accidental corruption or manual editing that breaks timeline invariants.
- **Portability:** Single-file archive easily shared between Linux workstations.

## Considered Options

1. **Option 1: Java Standard Object Serialization:** `ObjectOutputStream` / `Serializable`.
2. **Option 2: Embedded SQLite Database:** Local SQL database file storing relational tables.
3. **Option 3: Cleartext JSON / YAML:** Plain text structured documents (requires Jackson or Gson).
4. **Option 4: AES-256-GCM Encrypted XML Document:** W3C DOM XML tree encrypted with authenticated AES-GCM using standard JDK crypto (`javax.crypto`).

## Decision Outcome

Chosen **Option 4: AES-256-GCM Encrypted XML Document** (`.mediatar`, implemented in `ProjectSerializer.java`), hardened against XXE and written atomically via sibling temp files.

### Consequences

#### Positive
- **No External Dependencies:** Uses `javax.xml.parsers.DocumentBuilder` (with XXE protections) and `javax.crypto.Cipher` (`AES/GCM/NoPadding`) bundled in OpenJDK 11.
- **Backwards Compatibility:** XML schema enables optional tags and graceful fallback parsing; legacy `v1` files are transparently read and upgraded to `v2` on save.
- **Authenticated Integrity:** 128-bit GCM tag + header AAD detects any ciphertext tampering or file corruption immediately.

#### Negative
- **Machine-Bound Default Key:** Per-user keys stored in `Preferences` are local to the user profile; cross-machine sharing requires an optional passphrase export mode in a future release.
- **Manual Diagnostics Overhead:** Troubleshooting corrupted project files requires decrypting with the user's key before inspecting the XML tree.

For backup and offline XML diagnostics, see [Runbook: Backup and Restore](../runbooks/backup-and-restore.md).
