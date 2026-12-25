#!/usr/bin/env bash
# Upgrade an unmodified 1.3.0 checkout; keep custom edits and repository history safe.
set -euo pipefail
source_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd -P)
target=${1:?Usage: bash scripts/update-project.sh /path/to/existing/repository}
python3 "$source_dir/scripts/update-project.py" "$source_dir" "$target"
