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
names=(device editorial auth)

git -C "$backend" fetch --quiet origin
commit="$(git -C "$backend" rev-parse --verify --end-of-options "$ref^{commit}")"

# Read every spec before replacing any, so that a failure leaves the vendored set as it was
staging="$(mktemp -d)"
trap 'rm -rf "$staging"' EXIT
for name in "${names[@]}"; do
  git -C "$backend" show "$commit:contracts/$name.openapi.json" > "$staging/$name.json"
done

for name in "${names[@]}"; do
  mv "$staging/$name.json" "$here/$name.json"
done
printf '%s\n' "$commit" > "$here/SOURCE_COMMIT"
echo "Specs synced from $commit"
