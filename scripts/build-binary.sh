#!/usr/bin/env bash
# ==============================================================================
# Mediatar Native Binary & Cross-Distro Package Builder
# ==============================================================================
# Usage:
#   ./scripts/build-binary.sh [--portable | --app-image | --deb | --rpm]
#
# Modes:
#   --portable   (default) Single self-extracting Linux executable:
#                dist/Mediatar-<version>-linux-<arch>.run (works on any distro)
#   --app-image  Standalone native directory: dist/Mediatar/bin/Mediatar
#   --deb        Debian/Ubuntu package: dist/mediatar_<version>_<arch>.deb
#   --rpm        Fedora/RHEL/openSUSE package: dist/mediatar-<version>-1.<arch>.rpm
# ==============================================================================
set -euo pipefail

MODE="--portable"
if [ "$#" -gt 1 ]; then
    echo "Usage: $0 [--portable | --app-image | --deb | --rpm]" >&2
    exit 1
elif [ "$#" -eq 1 ]; then
    MODE="$1"
fi

case "${MODE}" in
    --portable|--app-image|--deb|--rpm) ;;
    -h|--help)
        sed -n '2,15p' "$0"
        exit 0
        ;;
    *)
        echo "❌ Unknown option: ${MODE}" >&2
        echo "Usage: $0 [--portable | --app-image | --deb | --rpm]" >&2
        exit 1
        ;;
esac

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
RESOURCES_DIR="${PROJECT_ROOT}/src/main/resources/com/nicch/mediatar"
DIST_DIR="${PROJECT_ROOT}/dist"
APP_NAME="Mediatar"
if [ -z "${APP_VERSION:-}" ]; then
    APP_VERSION="$(sed -n 's|.*<version>\([^<]*\)</version>.*|\1|p' "${PROJECT_ROOT}/pom.xml" | head -n 1 | sed 's/-SNAPSHOT$//')"
    APP_VERSION="${APP_VERSION:-1.0.0}"
fi
JAVAFX_VERSION="22.0.1"
ARCH="$(uname -m)"

# Check required JDK & archive tools early
for cmd in javac jar jpackage tar gzip sha256sum; do
    if ! command -v "${cmd}" >/dev/null 2>&1; then
        echo "❌ Required tool not found on PATH: ${cmd}" >&2
        exit 1
    fi
done

if [ "${MODE}" = "--deb" ] && ! command -v dpkg-deb >/dev/null 2>&1; then
    echo "❌ --deb requires 'dpkg-deb' (Debian/Ubuntu packaging tools)." >&2
    exit 1
fi

if [ "${MODE}" = "--rpm" ] && ! command -v rpmbuild >/dev/null 2>&1; then
    echo "❌ --rpm requires 'rpmbuild' (install 'rpm-build' on Fedora/RHEL or 'rpm' on Debian/Ubuntu)." >&2
    exit 1
fi

# Resolve JavaFX modular JARs from local Maven cache or system OpenJFX
resolve_javafx_modules() {
    local m2_jfx="${HOME}/.m2/repository/org/openjfx"
    local sys_jfx="/usr/share/openjfx/lib"
    local modules=(javafx-base javafx-graphics javafx-controls javafx-fxml javafx-media)
    local found=()

    if [ -d "${m2_jfx}" ]; then
        local all_found=1
        for mod in "${modules[@]}"; do
            local jar_file="${m2_jfx}/${mod}/${JAVAFX_VERSION}/${mod}-${JAVAFX_VERSION}-linux.jar"
            if [ -f "${jar_file}" ]; then
                found+=("${jar_file}")
            else
                all_found=0
                break
            fi
        done
        if [ "${all_found}" -eq 1 ]; then
            printf '%s\n' "${found[@]}"
            return 0
        fi
    fi

    if [ -d "${sys_jfx}" ]; then
        printf '%s\n' "${sys_jfx}"
        return 0
    fi

    echo "❌ JavaFX ${JAVAFX_VERSION} Linux JARs not found in '${m2_jfx}' or '${sys_jfx}'." >&2
    echo "   Run 'mvn dependency:resolve' once with network access, or install openjfx." >&2
    exit 1
}

STAGING_DIR="$(mktemp -d "${TMPDIR:-/tmp}/mediatar_build.XXXXXX")"
cleanup() {
    rm -rf "${STAGING_DIR}"
}
trap cleanup EXIT

CLASSES_DIR="${STAGING_DIR}/classes"
MODS_DIR="${STAGING_DIR}/mods"
mkdir -p "${CLASSES_DIR}" "${MODS_DIR}" "${DIST_DIR}"

echo "==> Resolving JavaFX modules..."
while IFS= read -r entry; do
    if [ -d "${entry}" ]; then
        cp "${entry}"/*.jar "${MODS_DIR}/"
    else
        cp "${entry}" "${MODS_DIR}/"
    fi
done < <(resolve_javafx_modules)

echo "==> Compiling Mediatar (Java 11 target)..."
javac --release 11 \
    --module-path "${MODS_DIR}" \
    -d "${CLASSES_DIR}" \
    "${PROJECT_ROOT}/src/main/java/module-info.java" \
    "${PROJECT_ROOT}/src/main/java/com/nicch/mediatar/"*.java

cp -r "${PROJECT_ROOT}/src/main/resources/"* "${CLASSES_DIR}/"

# Embed dynamic build metadata so the About dialog never displays stale version/date info
BUILD_DATE="$(date -u '+%Y-%m-%d')"
GIT_COMMIT="$(git -C "${PROJECT_ROOT}" rev-parse --short HEAD 2>/dev/null || echo 'dev')"
cat <<EOF > "${CLASSES_DIR}/com/nicch/mediatar/build.properties"
app.version=${APP_VERSION}
build.date=${BUILD_DATE}
git.commit=${GIT_COMMIT}
EOF

echo "==> Packaging modular Mediatar.jar..."
jar --create \
    --file "${MODS_DIR}/Mediatar-${APP_VERSION}.jar" \
    --module-version "${APP_VERSION}" \
    --main-class com.nicch.mediatar.App \
    -C "${CLASSES_DIR}" .

# Detect host GStreamer path as default JVM property for app-image / deb / rpm
DEFAULT_GST_PATH="/usr/lib/x86_64-linux-gnu/gstreamer-1.0"
for candidate in \
    "/usr/lib/x86_64-linux-gnu/gstreamer-1.0" \
    "/usr/lib64/gstreamer-1.0" \
    "/usr/lib/gstreamer-1.0" \
    "/usr/lib/aarch64-linux-gnu/gstreamer-1.0"; do
    if [ -d "${candidate}" ]; then
        DEFAULT_GST_PATH="${candidate}"
        break
    fi
done

ICON_ARG=()
if [ -f "${RESOURCES_DIR}/icon_256.png" ]; then
    ICON_ARG=(--icon "${RESOURCES_DIR}/icon_256.png")
fi

# Suppress JDK 24+ JavaFX JNI/Unsafe warnings when packaging on modern JDKs
JDK_MAJOR="$(java -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -n 1)"
JDK_MAJOR="${JDK_MAJOR:-11}"
JDK_RUNTIME_OPTS=()
if [ "${JDK_MAJOR}" -ge 24 ] 2>/dev/null; then
    JDK_RUNTIME_OPTS=(
        --java-options "--enable-native-access=javafx.graphics,javafx.media"
        --java-options "--sun-misc-unsafe-memory-access=allow"
    )
fi

build_jpackage() {
    local pkg_type="$1"
    local out_dir="$2"
    local include_host_gst="$3"
    rm -rf "${out_dir:?}/${APP_NAME}"
    local gst_opts=()
    if [ "${include_host_gst}" -eq 1 ]; then
        gst_opts=(
            --java-options "-DGST_PLUGIN_PATH=${DEFAULT_GST_PATH}"
            --java-options "-Djava.library.path=${DEFAULT_GST_PATH}"
        )
    fi
    local linux_pkg_opts=()
    if [ "${pkg_type}" = "deb" ] || [ "${pkg_type}" = "rpm" ]; then
        linux_pkg_opts=(
            --linux-shortcut
            --linux-menu-group "AudioVideo;Video;"
            --linux-app-category "AudioVideo"
        )
    fi
    jpackage \
        --type "${pkg_type}" \
        --name "${APP_NAME}" \
        --app-version "${APP_VERSION}" \
        --vendor "Niccher" \
        --description "Lightweight JavaFX multi-track video and audio editor" \
        --module-path "${MODS_DIR}" \
        --module "com.nicch.mediatar/com.nicch.mediatar.App" \
        "${JDK_RUNTIME_OPTS[@]}" \
        "${gst_opts[@]}" \
        "${linux_pkg_opts[@]}" \
        "${ICON_ARG[@]}" \
        --dest "${out_dir}"
}

update_checksums() {
    local sums_file="${DIST_DIR}/SHA256SUMS"
    (
        cd "${DIST_DIR}"
        shopt -s nullglob
        local artifacts=( *.run *.deb *.rpm )
        if [ "${#artifacts[@]}" -gt 0 ]; then
            sha256sum "${artifacts[@]}" > "${sums_file}"
            echo "==> Updated checksums: ${sums_file}"
            cat "${sums_file}"
        fi
    )
}

case "${MODE}" in
    --app-image)
        echo "==> Building standalone native app-image..."
        build_jpackage "app-image" "${DIST_DIR}" 1
        echo "✅ Built native app-image: ${DIST_DIR}/${APP_NAME}/bin/${APP_NAME}"
        ;;
    --deb)
        echo "==> Building Debian/Ubuntu .deb package..."
        rm -f "${DIST_DIR}"/mediatar_*.deb
        build_jpackage "deb" "${DIST_DIR}" 1
        echo "✅ Built .deb package in ${DIST_DIR}/"
        ls -lh "${DIST_DIR}"/*.deb
        update_checksums
        ;;
    --rpm)
        echo "==> Building Fedora/RHEL/openSUSE .rpm package..."
        rm -f "${DIST_DIR}"/mediatar-*.rpm
        build_jpackage "rpm" "${DIST_DIR}" 1
        echo "✅ Built .rpm package in ${DIST_DIR}/"
        ls -lh "${DIST_DIR}"/*.rpm
        update_checksums
        ;;
    --portable)
        echo "==> Building app-image for single-file portable executable..."
        PKG_STAGE="${STAGING_DIR}/pkg"
        mkdir -p "${PKG_STAGE}"
        # Omit host-specific GStreamer paths from Mediatar.cfg so the .run stub detects them at runtime
        build_jpackage "app-image" "${PKG_STAGE}" 0

        # Bundle multi-resolution icons inside the portable payload for automatic desktop/dock integration
        mkdir -p "${PKG_STAGE}/${APP_NAME}/share/icons"
        for size in 16 32 48 64 128 256 512; do
            if [ -f "${RESOURCES_DIR}/icon_${size}.png" ]; then
                cp "${RESOURCES_DIR}/icon_${size}.png" "${PKG_STAGE}/${APP_NAME}/share/icons/"
            fi
        done
        if [ -f "${RESOURCES_DIR}/icon.svg" ]; then
            cp "${RESOURCES_DIR}/icon.svg" "${PKG_STAGE}/${APP_NAME}/share/icons/"
        fi

        echo "==> Compressing payload..."
        PAYLOAD_TGZ="${STAGING_DIR}/payload.tar.gz"
        tar -C "${PKG_STAGE}" -czf "${PAYLOAD_TGZ}" "${APP_NAME}"
        PAYLOAD_HASH="$(sha256sum "${PAYLOAD_TGZ}" | awk '{print $1}' | cut -c1-16)"

        OUT_BIN="${DIST_DIR}/${APP_NAME}-${APP_VERSION}-linux-${ARCH}.run"
        echo "==> Assembling single-file executable: ${OUT_BIN}..."
        cat <<EOF > "${OUT_BIN}"
#!/bin/sh
set -eu
# Self-extracting cross-distro Mediatar launcher (payload hash: ${PAYLOAD_HASH})
SELF_DIR="\$(cd "\$(dirname "\$0")" && pwd)"
SELF_PATH="\${SELF_DIR}/\$(basename "\$0")"
CACHE_BASE="\${XDG_CACHE_HOME:-\$HOME/.cache}/mediatar"
APP_CACHE="\${CACHE_BASE}/${APP_VERSION}-${PAYLOAD_HASH}"
BIN_PATH="\${APP_CACHE}/${APP_NAME}/bin/${APP_NAME}"
BUNDLED_ICONS="\${APP_CACHE}/${APP_NAME}/share/icons"
DATA_HOME="\${XDG_DATA_HOME:-\$HOME/.local/share}"
DESKTOP_DIR="\${DATA_HOME}/applications"
DESKTOP_FILE="\${DESKTOP_DIR}/mediatar.desktop"
ICON_BASE="\${DATA_HOME}/icons/hicolor"

ACTION="run"
SKIP_DESKTOP=0
for arg in "\$@"; do
    case "\${arg}" in
        --install-desktop) ACTION="install" ;;
        --uninstall-desktop) ACTION="uninstall" ;;
        --no-desktop-install) SKIP_DESKTOP=1 ;;
    esac
done

refresh_desktop_caches() {
    if command -v update-desktop-database >/dev/null 2>&1; then
        update-desktop-database "\${DESKTOP_DIR}" >/dev/null 2>&1 || true
    fi
    if command -v gtk-update-icon-cache >/dev/null 2>&1; then
        gtk-update-icon-cache -f -t "\${ICON_BASE}" >/dev/null 2>&1 || true
    fi
}

uninstall_desktop_entry() {
    rm -f "\${DESKTOP_FILE}"
    for size in 16 32 48 64 128 256 512; do
        rm -f "\${ICON_BASE}/\${size}x\${size}/apps/mediatar.png"
    done
    rm -f "\${ICON_BASE}/scalable/apps/mediatar.svg"
    refresh_desktop_caches
}

if [ "\${ACTION}" = "uninstall" ]; then
    uninstall_desktop_entry
    echo "Removed Mediatar desktop entry and icons."
    exit 0
fi

if [ ! -x "\${BIN_PATH}" ]; then
    mkdir -p "\${CACHE_BASE}"
    TMP_EXTRACT="\$(mktemp -d "\${CACHE_BASE}/.extract.XXXXXX")"
    trap 'rm -rf "\${TMP_EXTRACT}"' EXIT INT TERM
    MARKER_LINE="\$(awk '/^__MEDIATAR_PAYLOAD_BELOW__$/ {print NR + 1; exit 0}' "\$0")"
    tail -n "+\${MARKER_LINE}" "\$0" | tar -xzf - -C "\${TMP_EXTRACT}"
    rm -rf "\${APP_CACHE}"
    mv "\${TMP_EXTRACT}" "\${APP_CACHE}"
    trap - EXIT INT TERM
fi

install_desktop_entry() {
    mkdir -p "\${DESKTOP_DIR}"
    if [ -d "\${BUNDLED_ICONS}" ]; then
        for size in 16 32 48 64 128 256 512; do
            if [ -f "\${BUNDLED_ICONS}/icon_\${size}.png" ]; then
                mkdir -p "\${ICON_BASE}/\${size}x\${size}/apps"
                cp "\${BUNDLED_ICONS}/icon_\${size}.png" "\${ICON_BASE}/\${size}x\${size}/apps/mediatar.png"
            fi
        done
        if [ -f "\${BUNDLED_ICONS}/icon.svg" ]; then
            mkdir -p "\${ICON_BASE}/scalable/apps"
            cp "\${BUNDLED_ICONS}/icon.svg" "\${ICON_BASE}/scalable/apps/mediatar.svg"
        fi
    fi
    cat <<DESKTOP_EOF > "\${DESKTOP_FILE}"
[Desktop Entry]
Version=1.0
Type=Application
Name=MMediatar
GenericName=Video Editor
Comment=Lightweight JavaFX multi-track video and audio editor
Exec="\${SELF_PATH}" %F
Icon=mediatar
Terminal=false
Categories=AudioVideo;Video;AudioVideoEditing;
StartupNotify=true
StartupWMClass=${APP_NAME}
Keywords=video;audio;editor;timeline;ffmpeg;mediatar;
DESKTOP_EOF
    chmod +x "\${DESKTOP_FILE}" 2>/dev/null || true
    refresh_desktop_caches
}

if [ "\${ACTION}" = "install" ]; then
    install_desktop_entry
    echo "Installed Mediatar desktop entry at \${DESKTOP_FILE}"
    exit 0
fi

if [ "\${SKIP_DESKTOP}" -eq 0 ]; then
    if [ ! -f "\${DESKTOP_FILE}" ] || ! grep -Fq "Exec=\"\${SELF_PATH}\"" "\${DESKTOP_FILE}" 2>/dev/null; then
        install_desktop_entry || true
    fi
fi

# Auto-detect distro GStreamer 1.0 plugin directory (consumed by App.java without JAVA_TOOL_OPTIONS noise)
DETECTED_GST="\${GST_PLUGIN_PATH:-}"
if [ -z "\${DETECTED_GST}" ]; then
    for gst_dir in \
        /usr/lib/x86_64-linux-gnu/gstreamer-1.0 \
        /usr/lib64/gstreamer-1.0 \
        /usr/lib/gstreamer-1.0 \
        /usr/lib/aarch64-linux-gnu/gstreamer-1.0; do
        if [ -d "\${gst_dir}" ]; then
            DETECTED_GST="\${gst_dir}"
            break
        fi
    done
fi
if [ -n "\${DETECTED_GST}" ]; then
    export GST_PLUGIN_PATH="\${DETECTED_GST}"
fi

exec "\${BIN_PATH}" "\$@"
__MEDIATAR_PAYLOAD_BELOW__
EOF
        cat "${PAYLOAD_TGZ}" >> "${OUT_BIN}"
        chmod +x "${OUT_BIN}"
        echo "✅ Built single-file cross-distro executable:"
        ls -lh "${OUT_BIN}"
        update_checksums
        ;;
esac
