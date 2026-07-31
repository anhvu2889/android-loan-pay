#!/usr/bin/env bash
# Secret scanner: greps the tracked tree for shapes that should never be
# committed. Wired into CI; run locally with scripts/secret-scan.sh.
#
# FINTECH: a leaked key in git history is compromised FOREVER — rotation is
# the only fix, and prevention is three orders of magnitude cheaper. The
# scanner is deliberately dumb (grep, no network, no vendor), so it can never
# be down, slow, or exfiltrating the thing it scans.
set -euo pipefail

cd "$(dirname "$0")/.."

PATTERNS=(
    # Private key material
    'BEGIN (RSA|EC|DSA|OPENSSH|PGP) PRIVATE KEY'
    # Cloud provider key shapes
    'AKIA[0-9A-Z]{16}'
    'AIza[0-9A-Za-z_-]{35}'
    # Generic assigned secrets in source (quoted, non-trivial length)
    '(password|passwd|secret|api_key|apikey|auth_token)[[:space:]]*[:=][[:space:]]*"[^"${][^"]{7,}"'
    # OAuth/JWT-ish blobs
    'eyJ[A-Za-z0-9_-]{20,}\.eyJ[A-Za-z0-9_-]{20,}'
)

EXCLUDES=(
    ':!*.png' ':!*.webp' ':!*.jar'
    ':!scripts/secret-scan.sh'
)

status=0
for pattern in "${PATTERNS[@]}"; do
    if git grep -nIE "$pattern" -- . "${EXCLUDES[@]}" 2>/dev/null; then
        echo "^^ potential secret matches pattern: $pattern" >&2
        status=1
    fi
done

if [ "$status" -ne 0 ]; then
    echo "secret-scan: FAILED — remove the secret and rotate it; history remembers." >&2
    exit 1
fi
echo "secret-scan: clean"
