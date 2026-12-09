#!/usr/bin/env bash
# Refreshes the vendored OpenAPI specs from a local checkout of the backend repository.
# The copies are byte-identical to the backend's contracts/ at the recorded commit; never edit
# them by hand. Local adjustments live in the spec pre-pass (build-logic), not here.
#
# Usage: device-api/openapi/sync.sh <path-to-backend-checkout> [git-ref, default origin/main]
set -euo pipefail

backend="${1:?path to the backend checkout}"
ref="${2:-origin/main}"
here="$(cd "$(dirname "$0")" && pwd)"

git -C "$backend" fetch --quiet origin
commit="$(git -C "$backend" rev-parse "$ref")"

for name in device editorial auth; do
  git -C "$backend" show "$commit:contracts/$name.openapi.json" > "$here/$name.json"
done

printf '%s\n' "$commit" > "$here/SOURCE_COMMIT"
echo "Specs synced from $commit"
