#!/usr/bin/env bash
# Release snapshot: tags the current commit and writes the release manifest —
# the SHA and the flag inventory as they stand at the cut. See RELEASING.md.
#
# Usage: scripts/release-snapshot.sh <version>   (e.g. 1.0.0)
set -euo pipefail

VERSION="${1:?usage: release-snapshot.sh <version>}"
cd "$(dirname "$0")/.."

SHA="$(git rev-parse HEAD)"
DATE="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
FLAGS_FILE="domain/src/main/kotlin/com/anhvu/loanpay/domain/flags/FeatureFlag.kt"

# WHY: the flag snapshot is harvested from the SOURCE inventory, not typed by
# hand — a manifest that can drift from the code it describes is worse than
# no manifest.
flags_json="$(
    /usr/bin/awk '
        /key = "/    { gsub(/.*key = "|",.*/, ""); key=$0 }
        /defaultValue = / { gsub(/.*defaultValue = |,.*/, ""); printf "%s        { \"key\": \"%s\", \"default\": %s }", sep, key, $0; sep=",\n" }
    ' "$FLAGS_FILE"
)"

mkdir -p releases
MANIFEST="releases/${VERSION}-manifest.json"
cat > "$MANIFEST" <<JSON
{
    "version": "${VERSION}",
    "sha": "${SHA}",
    "cutAt": "${DATE}",
    "flags": [
${flags_json}
    ]
}
JSON

git tag -a "v${VERSION}" -m "LoanPay ${VERSION} — see ${MANIFEST}"
echo "tagged v${VERSION} at ${SHA}"
echo "manifest: ${MANIFEST}"
cat "$MANIFEST"
