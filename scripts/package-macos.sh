#!/usr/bin/env bash
#
# macOS packaging: a `.app` app-image, delivered as one tar.gz.
#
# The `.app` is tarred rather than zipped, and that is not a preference. macOS `.app` bundles carry an executable
# launcher inside `Contents/MacOS/`, and a plain `zip` drops the execute bit — the extracted bundle then refuses to
# launch with an error that says nothing about permissions (EC-REL-6). `tar -czf` preserves the mode.
#
# Usage: ./scripts/package-macos.sh [--print-icon]
#   --print-icon  print the icon path and exit before any build, so a workflow never holds an icon path.

set -euo pipefail

# `--print-icon` must not start gradlew to resolve a version it does not use.
if [ "${1:-}" = "--print-icon" ]; then
    APP_VERSION="${APP_VERSION:-dev}"
fi

# shellcheck source=jpackage-common.sh
. "$(dirname "${BASH_SOURCE[0]}")/jpackage-common.sh"

ICON="${ICON_DIR}/BookLoom.icns"

if [ "${1:-}" = "--print-icon" ]; then
    printf '%s\n' "${ICON}"
    exit 0
fi

require_jpackage
require_input
require_icon "${ICON}"
prepare_output
build_runtime
banner

ARCH="$(arch_word)"

echo "==> app-image"
jpackage "${JPACKAGE_ARGS[@]}" --type app-image --icon "${ICON}"

APP_BUNDLE="${OUTPUT_DIR}/${APP_NAME}.app"
if [ ! -d "${APP_BUNDLE}" ]; then
    echo "error: jpackage reported success but ${APP_BUNDLE} does not exist." >&2
    exit 1
fi

TARBALL="${OUTPUT_DIR}/${APP_NAME}-${FULL_VERSION}-macos-${ARCH}.tar.gz"
echo "==> ${TARBALL}"
tar -czf "${TARBALL}" -C "${OUTPUT_DIR}" "${APP_NAME}.app"

echo "==> done"
ls -1 "${OUTPUT_DIR}"
