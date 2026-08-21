# LoanPay Android

A self-practice, portfolio Android application built with the latest Android
technologies: a loan-management app where users track devices bought on
installment, watch repayment progress, make payments, apply for new loans,
and request support callbacks — online or offline.

Full-parity teaching twin of **LoanPay iOS** — same domain, same
architecture shape, idiomatic Android implementation. Every place the
platforms pushed the designs apart is documented at the site with a
`// VS-IOS:` tag, and the whole map lives in [PARITY.md](PARITY.md).

Built on the modern first-party stack: Kotlin, Jetpack Compose, Coroutines/
Flow, Hilt, Retrofit + kotlinx.serialization, WorkManager, DataStore,
Android Keystore. Money is `BigDecimal` only.

## Tech highlights

- **Kotlin structured concurrency throughout** — coroutines and Flow/StateFlow,
  `coroutineScope` + `async`/`awaitAll` with `Semaphore`-capped parallelism,
  ViewModel-owned Jobs with structured cancellation (no post-cancel state
  writes, `CancellationException` never swallowed). No RxJava, no callbacks.
- **Jetpack Compose + Material 3** — one `StateFlow<UiState>` per screen
  collected with `collectAsStateWithLifecycle`, type-safe navigation over
  `@Serializable` routes with a real typed unwind (`popBackStack<HomeRoute>`),
  M3 `SearchBar` with suggestions and flow-operator debounce, sticky headers,
  pull-to-refresh, shimmer skeletons that respect the system animator scale,
  haptic confirmation, `FLAG_SECURE` app-switcher privacy.
- **Hand-drawn charts** — repayment progress (one bar per installment + a
  dashed "today" rule via `drawWithContent`) and balance-over-time (Canvas
  line chart), each a single composed accessibility summary.
- **State-machine payment flow** — one sealed `PaymentState`, one synchronous
  `onAction(Action)`, full idempotency-key lifecycle (double-tap-proof, safe
  retry-after-timeout with the byte-identical key, session-expiry recovery),
  remote kill switch.
- **Offline-first** — stale-while-revalidate cache (two-tier: memory over an
  encrypted file) behind a repository decorator with ETag revalidation (a
  304 re-dates the cache without shipping a body or running the serializer),
  "Updated Xm ago" freshness UI, persistent outbox drained on connectivity
  regain (`ConnectivityManager` → `callbackFlow`), on foregrounding, and
  under **WorkManager** (periodic + expedited, network-constrained — the
  flagship `// VS-IOS:` divergence: guarantees vs BGTaskScheduler
  opportunism), plus a WorkManager-guaranteed statement-PDF download with
  WorkInfo-driven progress, flag-gated off by default (`STATEMENT_DOWNLOAD`
  in the flag inventory).
- **Security layer** — SPKI certificate pinning with backup-pin rotation
  runbook, Keystore-backed session (non-exportable AES/GCM keys) holding an
  access + refresh token pair with single-flight 401 recovery (one `/token`
  flight for N concurrent failures, replay with headers intact — wire-tested
  on recorded requests), biometric gate (`BiometricPrompt`), inactivity
  timeout, hardened deep-link parsing (fuzz-tested), best-effort root
  detection (detect-and-signal), one logout sweep for all PII stores, and an
  OAuth2 + PKCE login path end to end against the bundled mock IdP (Custom
  Tabs, S256 challenge, state-echo-or-abort callback, single-use codes) —
  switchable from the debug menu, stub login remains the default.
- **Modular by Gradle** — eight modules enforce the dependency graph;
  feature modules expose a single `FeatureEntry` each and never import
  siblings; `:domain` is pure Kotlin/JVM; `:app` is a bare composition root.
- **176 tests, zero real delays** — `runTest` virtual time first (backoff
  schedules *asserted*, not slept), Turbine for flows, injected clocks,
  scriptable hand-written fakes that route through the real ErrorMapper, and
  MockWebServer integration tests over a real socket (including the
  latch-gated single-flight refresh suite).
- **Engineering hygiene** — GitHub Actions CI (build, all suites, ktlint,
  detekt, secret scan), trunk-based releases with feature flags and snapshot
  manifests, debug tooling compiled out of Release entirely (source-set
  separation, not an `if`).

Non-obvious decisions are documented in-line where they're made, tagged
`// WHY:` (design), `// FINTECH:` (money/PII/idempotency), `// ARCH:`
(boundaries), `// KOTLIN:` (language-level choices), and `// VS-IOS:`
(platform divergences — the most valuable tag in the repo).

## Requirements

- Android Studio (current stable; AGP 9.2, Gradle 9.4 wrapper included)
- JDK 21 (resolved automatically via the daemon toolchain)
- compileSdk 37; any emulator or device on API 26+

## Run it

Open the project in Android Studio and run the `debug` build. The app boots
against an in-process fake backend (deterministic 45-loan book, simulated
latency) — no server needed. Sign in with any non-empty credentials; the
biometric gate follows (it steps aside on devices without a sensor).

**Debug menu:** tap the bug FAB in the corner. From there you can inject
per-endpoint failures (offline / HTTP status / malformed JSON / flaky /
slow), flip feature flags (including the payments kill switch), and switch
backends. Compiled out of Release entirely.

**Real networking (optional):**

```bash
cd scripts/mock-server && npx json-server@0.17.4 db.json --port 3000 --middlewares middleware.js
```

then pick "json-server (10.0.2.2:3000)" in the debug menu. `10.0.2.2` is the
emulator's alias for the host's localhost; cleartext to it is allowed in
debug builds only. See the [mock server README](scripts/mock-server/README.md).

**Deep links** (with the emulator running):

```bash
adb shell am start -a android.intent.action.VIEW -d "loanpay://loans/loan-001"
adb shell am start -a android.intent.action.VIEW -d "loanpay://payment/loan-001/methods"
adb shell am start -a android.intent.action.VIEW -d "loanpay://support/callback/payments"
```

Guarded links opened while logged out park in the pending-destination store
and resume — exactly once — after auth.

## Test it

176 tests across eight modules, zero real delays (`runTest` virtual time +
injected clocks throughout):

```bash
./gradlew :domain:test                        # 10 — money exactness, error taxonomy
./gradlew :data:testDebugUnitTest             # 91 — mappers, fakes, cache, outbox, MockWebServer, token refresh, ETag/304, downloads, PKCE
./gradlew :feature-kit:testDebugUnitTest      # 14 — formatter, deep-link parsing, dispatcher
./gradlew :feature-loans:testDebugUnitTest    # 27 — list VM (pagination, debounce, SWR), form matrix
./gradlew :feature-payment:testDebugUnitTest  # 16 — the state machine, key lifecycle
./gradlew :feature-auth:testDebugUnitTest     # 12 — login (stub + OAuth), biometric gate, callback fuzzing
./gradlew :feature-support:testDebugUnitTest  #  2 — deep-link handler
./gradlew :app:testDebugUnitTest              #  4 — deep-link router / pending destination

./gradlew build   # everything above + assemble + ktlint + detekt
```

CI ([ci.yml](.github/workflows/ci.yml)) runs all of it plus the secret scan
(`scripts/secret-scan.sh`), which gates the build before anything compiles.

## Layout

```
app/                    composition root: NavHost from FeatureEntry set,
                        session gate, deep-link router, debug menu (debug
                        source set only)
domain/                 entities, Money, DomainError, contracts — pure Kotlin/JVM
data/                   DTOs, mappers, fake + Retrofit repos, SWR cache,
                        outbox, Keystore session, environment switch
feature-kit/            design system, routes, deep-link vocabulary, contracts
feature-loans/          loan list / detail / application form
feature-payment/        the payment state machine (the exemplar)
feature-support/        offline-tolerant callback requests
feature-auth/           login + biometric gate
scripts/                mock server, secret scan, release snapshot
```

## Documentation

| Document | What's inside |
|---|---|
| [PARITY.md](PARITY.md) | **The key artifact** — construct-by-construct iOS ⇄ Android map, SAME/DIVERGENT verdicts with reasons |
| [ARCHITECTURE.md](ARCHITECTURE.md) | The map, in under a minute: module graph + one trade-off per layer |
| [CODEBASE_GUIDE.md](CODEBASE_GUIDE.md) | Layer-by-layer guide: practices with proving files, failure modes, quick-reference index |
| [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md) | As-built decisions, each with the scale at which it earns its cost |
| [SECURITY.md](SECURITY.md) | Threat model, mitigations per threat, accepted risks, release checklist |
| [RELEASING.md](RELEASING.md) | Trunk-based releases with flags and short-lived release branches |
| [TESTING.md](TESTING.md) | The two testing philosophies: virtual time vs gated continuations |
| [scripts/mock-server/README.md](scripts/mock-server/README.md) | Running the local json-server backend |
