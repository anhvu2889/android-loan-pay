# RELEASING.md — trunk-based releases with flags

## The model

- **main is always releasable.** Every PR lands on main behind CI; incomplete
  work ships dark behind feature flags, never on long-lived branches.
- **Release branches are short-lived cuts.** `release/<version>` branches off
  main at the cut, exists for stabilization + tagging, and is deleted after
  the release ships. Nothing is developed on it.
- **Fixes flow main → release, never the reverse.** A bug found during
  stabilization is fixed ON MAIN and cherry-picked to the release branch —
  cherry-pick FROM main ONLY. This makes "is the fix on main?" a
  non-question; release branches can never hold the only copy of a fix.
- **Flag state at cut decides contents.** The feature set of a release is
  whatever the flag inventory says at cut time — a feature "makes the train"
  by having its flag defaulted on in main before the cut, not by merging at
  the last minute. Missing the cut costs one train, not a rebase.

## Two-train timeline

```
main ──o──o──o──o──o──o──o──o──o──o──o──o──o──o──o──o──▶
           │cut 1.0.0            │cut 1.1.0
           ▼                     ▼
 release/1.0.0 ──c──●            release/1.1.0 ──c──c──●
                    │tag v1.0.0                       │tag v1.1.0
                    ▼                                 ▼
                 ship 1.0.0                        ship 1.1.0

 o = merged PR on main     c = cherry-pick from main     ● = tag + manifest
```

While 1.0.0 stabilizes, main keeps moving toward 1.1.0 — the trains are
independent. A feature that isn't flag-ready when 1.1.0 cuts simply rides
1.2.0; no branch juggling.

**One-line contrast with versioned multi-repo:** trunk + flags trades "which
combination of module versions is this release?" (a matrix that needs a
solver) for "which SHA and which flag states?" (a single manifest line).

## Cutting a release

1. Verify main is green and `scripts/secret-scan.sh` is clean.
2. Review the flag inventory (`FeatureFlag` enum) — flag states at this
   moment ARE the release contents.
3. `git checkout -b release/<version> main`
4. `scripts/release-snapshot.sh <version>` — tags `v<version>` and writes
   `releases/<version>-manifest.json` (SHA + flag snapshot). The manifest is
   the release's birth certificate: exactly which code, exactly which flags.
5. Stabilize: fixes land on main, cherry-pick with `git cherry-pick -x` (the
   `-x` records provenance).
6. Ship; delete the branch. The tag and manifest stay forever.

## Rollback

Runtime flag flips (the payments kill switch) handle feature-level incidents
without a release. A binary-level rollback re-ships the previous tag — which
the manifest makes reproducible, flags included.
