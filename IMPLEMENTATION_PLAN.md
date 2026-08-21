# IMPLEMENTATION_PLAN.md — as built

Fourteen stacked PRs in dependency order, each green (build + tests + ktlint
+ detekt) before the next stacked on it. Merge bottom-up with regular merge
commits (not squash — squash rewrites history and breaks the stack above).

| # | Branch | PR | Contents |
|---|---|---|---|
| 1 | feature/project-skeleton | #2 | 8-module workspace, version catalog (verified latest stable), detekt/ktlint, CI |
| 2 | feature/domain-model | #3 | Money (BigDecimal-only), entities, DomainError, outbox types, contracts, flag inventory |
| 3 | feature/data-foundation | #4 | DTOs+mappers, the ONE ErrorMapper, fake backend with per-endpoint knobs, flags/logging/analytics |
| 4 | feature/design-system | #5 | Theme, PrimaryButton/StatusBadge/AmountText/StateContainer/SyncBadge, FeatureEntry contract |
| 5 | feature/loan-list | #6 | App shell + NavHost, list states, manual pagination, debounced search, swipe action, Semaphore(4) summary, auto-retry, debug menu |
| 6 | feature/loan-detail-form | #7 | Typed-route detail, Coil, both charts, application form with focus chain + live validation |
| 7 | feature/payment-flow | #8 | The state machine: idempotency-key lifecycle, double-tap guard, kill switch, typed unwind |
| 8 | feature/auth-session | #9 | Login stub, BiometricPrompt, Keystore token store, inactivity timeout, FLAG_SECURE, pending destination |
| 9 | feature/deep-links | #10 | Prefix-table dispatcher, per-feature validated handlers, support feature, park-until-auth |
| 10 | feature/offline-cache | #11 | Snapshot/Origin, SWR decorator, two-tier cache, connectivity banner, invalidation on payment |
| 11 | feature/offline-outbox | #12 | Persistent queue, WorkManager + connectivity + foreground drains, sync badge |
| 12 | feature/real-api | #13 | Retrofit + interceptors, environment switch, json-server mock, MockWebServer tests |
| 13 | feature/security-hardening | #14 | Pinning, encrypted cache, root detection, secret scan, SECURITY.md |
| 14 | feature/release-docs | #15 | RELEASING.md, release snapshot script + demo train, PARITY.md and this doc set |

## Session continuity & transfer efficiency (as built, on main)

The phase that puts one bounded recovery attempt in front of the session
teardown and cuts redundant transfer on the refresh-heavy read path.

| Step | Contents |
|---|---|
| Token-pair session | `SessionToken` grows a rotating refresh half (Keystore ciphertext like the access half); fake backend + json-server middleware issue and validate pairs single-use |
| Single-flight refresh | `TokenRefreshAuthenticator`: Mutex + double-checked re-read, replay-once via `priorResponse`, rejected refresh runs the existing logout sweep; wire-tested (one `/token` for N concurrent 401s, byte-identical `Idempotency-Key` on replay) |
| Conditional GET | ETag beside each two-tier cache entry, `If-None-Match` on revalidation; a 304 re-dates the entry with no body shipped and no serializer run (counting-converter spy); both backends serve the conditional shape |
| Statement download | `StatementDownloadWorker`: one-time, network-constrained, expedited-where-permitted; streams the PDF to a temp file and promotes atomically; progress/terminal state via WorkInfo, attempts in the request record (queue-owns-retry-state); LoanDetail row behind the off-by-default `STATEMENT_DOWNLOAD` flag |
| OAuth2 + PKCE login | Custom Tabs → mock IdP `/authorize` → hardened `loanpay://oauth/callback` (strict grammar, state echo required) → `/token` code+verifier exchange into the existing Keystore session; refresh rides the Slice-1 Authenticator; behind the debug menu's "OAuth login" switch, stub login stays the default |

## Decision log (scale ⇄ trade-off form)

Each entry: the decision, what it buys at this scale, and what it would cost
at a different scale.

1. **No build-logic convention plugins.** At 8 modules, one visible root
   block beats an included build's indirection. At 30+ modules the repeated
   `android {}` blocks would flip the trade — convention plugins then.
2. **Manual pagination over Paging3.** The dedupe guard, reset semantics and
   end-of-list logic are the LESSON; Paging3 would absorb all three. A
   production list with placeholders/separators/jump-to-position flips it.
3. **Fake backend as runtime default.** Zero-setup demos and honest failure
   knobs; at the scale of a real backend team, contract tests against the
   real API schema would join it, not replace it.
4. **SWR only where staleness is tolerable** (list, detail) — payment context
   is always network-fresh. More cached surfaces would demand cache
   versioning and TTL policy; two surfaces don't.
5. **File caches, not Room.** Whole-snapshot read/write has no queries; a
   database's migration machinery would be pure cost. Any query ("overdue
   only, sorted") flips it immediately.
6. **One KeystoreCipher for token AND cache** instead of Jetpack
   EncryptedFile: one crypto path to review; security-crypto's
   maintenance-deprecation decided the tiebreak.
7. **Session-level biometric gate, not auth-bound keys.** Per-decryption
   biometrics would prompt on every cache read; the inactivity timeout
   covers the walk-up threat at vastly better UX. A wallet-grade app (keys
   signing transactions) flips it.
8. **Switching repositories under the SWR decorator.** Caching and
   idempotency behave identically against fake and real backends — the
   environment switch cannot change semantics, only latency and data.
9. **Raw SavedStateHandle key in PaymentViewModel** (vs `toRoute`):
   `toRoute` round-trips through android.os.Bundle and would force
   Robolectric onto the state-machine suite. Detail keeps `toRoute` as the
   teaching example; payment keeps JVM tests. Documented at both sites.
10. **Provider<Outbox> to break the session↔network↔outbox cycle** rather
    than restructuring the sweep out of SessionStore — the domain contract
    ("logout is ONE call") outranked graph purity; the deferred lookup is
    documented where it happens.
11. **A Channel (not SharedFlow) for deep-link events**: cold-start links
    arrive before the collector exists; replay would re-navigate on every
    recomposition. Buffered channel = exactly-once, order-preserving.
12. **detekt thresholds tuned, not suppressed**: constructorThreshold 12
    (entities are records), LongMethod 120 (Compose screens), ReturnCount
    guard-clause exclusion — each with the reasoning in `detekt.yml`.
13. **Single-flight refresh via an OkHttp Authenticator, not an
    Interceptor.** Earns its cost the moment two requests can 401 at once —
    which is always: list, summary and detail fan out together on every
    wake. The Authenticator ships OkHttp's replay-once machinery (headers
    intact, `priorResponse` chained); an Interceptor would re-implement
    both the replay and the loop guard by hand. Never cut.
14. **Hand-rolled ETag over OkHttp's HTTP cache.** OkHttp's cache would do
    conditional GET transparently — into its own PLAINTEXT files. Rolling
    the validator by hand keeps the mechanism visible in the SWR decorator
    and the cached loan book encrypted under our own Keystore key. A cache
    that didn't hold PII (or didn't need encrypting) flips this back to
    the platform cache immediately.
15. **Statement download under WorkManager, not a plain suspending call.**
    The queue transfers users background through: leave the screen, kill
    the process, lose the network — the PDF still lands. A plain call in
    the ViewModel is cheaper and right for small, screen-bound fetches;
    a user-visible file with no size ceiling is neither.
16. **PKCE for the browser login, even against a mock IdP.** The redirect
    rides a custom scheme any installed app can claim, so the code must be
    worthless without the in-process verifier — that threat is real
    regardless of who the IdP is, and any REAL IdP will demand PKCE
    anyway. Below this scale: the stub login, dev only, which is exactly
    what the default mode still is.
