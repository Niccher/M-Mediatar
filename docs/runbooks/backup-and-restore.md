# Runbook: Backup and Restore

This runbook describes backup, disaster recovery, and offline XML diagnostics for **MMediatar** project files (`.mediatar`).

## 1. Project Backup Strategy

Because `.mediatar` files store references (absolute filesystem paths) to raw media clips rather than embedding the raw video payloads:
- A complete project archive requires backing up **both** the `.mediatar` project file and the directory containing the source media clips.

### Creating a Self-Contained Project Archive

To create a portable tarball containing the project and all associated media:

```bash
#!/bin/bash
PROJECT_NAME="my_video_project"
PROJECT_FILE="/path/to/${PROJECT_NAME}.mediatar"
MEDIA_DIR="/path/to/project_media"
BACKUP_DIR="$HOME/MediatarBackups"

mkdir -p "$BACKUP_DIR"
tar -czvf "${BACKUP_DIR}/${PROJECT_NAME}_$(date +%Y%m%d_%H%M%S).tar.gz" \
    "$PROJECT_FILE" \
    "$MEDIA_DIR"
```

---

## 2. Offline Diagnostics: Inspecting `.mediatar` Project Files

MMediatar saves `.mediatar` projects in a versioned `v2` authenticated format:
`[4-byte magic "MDTR"][1-byte version 0x02][12-byte random GCM IV][AES-256-GCM ciphertext + 128-bit auth tag]`.

- **Key Storage:** The per-user 256-bit key is stored Base64-encoded in Java `Preferences` (`WorkspaceStorage.getOrCreateProjectKey()`, node `com.nicch.mediatar`, key `project_encryption_key`).
- **Tamper Detection:** Any modification to the header, IV, or ciphertext fails GCM authentication (`AEADBadTagException`) on load.
- **Recovery:** Use `ProjectSerializer.loadProject(File)` (or restore from a timestamped backup copy) rather than editing raw ciphertext with OpenSSL. Pre-`v2` legacy files remain readable by MMediatar and upgrade to `v2` automatically when re-saved.

---

## 3. Relinking Moved Media Files

If media files were relocated to a new directory or transferred to another workstation:

1. Decrypt the project file to XML as described above.
2. Perform a search-and-replace on the directory path:
   ```bash
   sed -i 's|/old/path/to/media|/new/path/to/media|g' recovered_project.xml
   ```
3. Re-encrypt the XML file to `.mediatar`.
4. Open the project in MMediatar. The clips will immediately reconnect to their new paths.

For emergency application resets, see [restart.md](restart.md).
