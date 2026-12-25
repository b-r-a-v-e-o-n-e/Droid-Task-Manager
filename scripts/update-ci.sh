#!/usr/bin/env bash
# Compatibility alias for the versioned project updater.
set -euo pipefail
exec bash "$(dirname "${BASH_SOURCE[0]}")/update-project.sh" "$@"
