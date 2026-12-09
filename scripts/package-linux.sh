#!/usr/bin/env bash
#
# Linux packaging: an app-image, delivered as one tar.gz. There is no installer type: the portable image works
# without installation on every distribution.
#
# Usage: ./scripts/package-linux.sh

set -euo pipefail

# shellcheck source=jpackage-common.sh
. "$(dirname "${BASH_SOURCE[0]}")/jpackage-common.sh"

require_jpackage
require_input
prepare_output
build_runtime
banner

ARCH="$(arch_word)"
ICON="${ICON_PNG_DIR}/bookloom-512.png"
require_icon "${ICON}"

echo "==> app-image"
jpackage "${JPACKAGE_ARGS[@]}" --type app-image --icon "${ICON}"

IMAGE_DIR="${OUTPUT_DIR}/${APP_NAME}"
if [ ! -d "${IMAGE_DIR}" ]; then
    echo "error: jpackage reported success but ${IMAGE_DIR} does not exist." >&2
    exit 1
fi

TARBALL="${OUTPUT_DIR}/${APP_NAME}-${FULL_VERSION}-linux-${ARCH}.tar.gz"
echo "==> ${TARBALL}"
tar -czf "${TARBALL}" -C "${OUTPUT_DIR}" "${APP_NAME}"

echo "==> done"
ls -1 "${OUTPUT_DIR}"
