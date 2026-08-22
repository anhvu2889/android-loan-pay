# CODEBASE_GUIDE.md — harvested from the code and its tags

Practices below are stated as rules, each with the file that PROVES it and
the bug you'd ship without it. Tag vocabulary: `// WHY:` design reasoning,
`// FINTECH:` money/PII/idempotency, `// ARCH:` boundaries, `// KOTLIN:`
language choices, `// VS-IOS:` twin contrasts.

## Domain layer

**Money is a type, not a number.** `domain/money/Money.kt`
Scale pinned to the currency's minor unit at construction, HALF_EVEN once,
cross-currency arithmetic throws. Without it: `0.1 + 0.2` drift — MoneyTest
demonstrates 100×$0.01 failing to reach $1.00 in Double.
> "A loan book that drifts by a cent per operation is a regulatory incident,
> not a rounding quirk."

**Penny-exact allocation.** `data/fake/FakeSeed.buildInstallments`
Divide rounding DOWN, remainder into the last installment; sum equals
principal to the cent, asserted for all 45 loans. Without it: "divide and
round each" silently creates or destroys money.

**Errors are a closed vocabulary.** `domain/error/DomainError.kt` +
`data/error/ErrorMapper.kt`
One sealed hierarchy, one mapper, one boundary. Without it: every ViewModel
grows its own `when (e) { is IOException … }` and one of them forgets 401.

**enum vs sealed, the house rule.** `domain/model/LoanStatus.kt`
Enum for bare tags; sealed the moment any case carries data. Stated once,
applied everywhere (`FailureMode`, `PaymentState`, `OutboxPayload`).

## Data layer

**The fake is honest or it is harmful.** `data/fake/FakeGateway.kt`
Fakes throw REAL transport exceptions through the REAL ErrorMapper, and the
fake payment server deduplicates by idempotency key. Without it: the mapping
layer is dead code until staging, where mapping bugs are expensive.

**Cancellation is control flow, not failure.** `data/error/MappingCall.kt`
`CancellationException` rethrown unmapped; `domainCatching` in ViewModels
does the same. Without it: a cancelled screen-exit Job runs its catch block
and writes state into a dead screen — the zombie-UI bug.

**Decorate, don't complicate.** `data/cache/SwrLoanRepository.kt`
SWR is a decorator over the repository interface; network path, fake and
environment switch sit under it unchanged. Without it: cache logic smears
into every repository method and every test doubles in size.

**Revalidate, don't re-ship.** the 304 path in `SwrLoanRepository` +
`ConditionalLoanReads`
The cached entry's ETag rides as If-None-Match; a 304 advances freshness
with no body on the wire and the serializer never running (proven by a
counting-converter spy). Without it: every foreground refetch re-ships an
unchanged loan book — paid for in radio, battery and decode time on
exactly the low-end devices this app targets.
> "The SWR decorator saves the user from blank screens; the conditional GET
> saves the radio and the serializer from re-shipping what the encrypted
> cache already holds."

**The queue owns its retry state.** `data/outbox/PersistentOutbox.kt` +
`OutboxWorker`
The worker always returns success; attempts/backoff/FAILED live in the
queue. Without it: WorkManager's backoff fights the queue's, and an
operation can retry forever or never.

**Downloads ride the queue; the record owns the retries.**
`data/download/StatementDownloadWorker.kt` + `StatementDownloader`
The statement PDF streams to a temp file and promotes atomically; the
worker ALWAYS returns success and attempts/outcome live in
`StatementDownloadRecords` — the outbox's queue-owns-retry-state rule,
applied to reads. Without it: a download dying with the process — or
WorkManager's backoff and the app's retry logic fighting over the same
failure.

**One refresh, many replays.** `data/remote/TokenRefreshAuthenticator.kt`
A 401 gets ONE bounded recovery: single-flight refresh behind a Mutex with
a double-checked token read (waiters re-read the session and replay without
a second refresh), give-up once `priorResponse` shows a replay already
happened, and a REJECTED refresh runs the one logout sweep. Without it: a
thundering herd of refreshes on wake — every in-flight request minting its
own token, the last write winning, the rest instantly stale.
> "N concurrent 401s → 1 refresh, N replays, 0 refresh loops; the legacy
> teardown is byte-for-byte the failure case, not a removed behavior."

**A stolen code must be worthless.** `data/oauth/PkcePair.kt` +
`OAuthFlowCoordinator`
PKCE S256 (challenge = BASE64URL(SHA256(verifier))), verifier never leaves
the process until the direct token exchange, state echo required, mismatch
ABORTS the pending flow, codes single-use. Without it: the OAuth redirect
rides a custom scheme any app on the device can claim — an intercepted
code would be a full session.

## Feature layer

**onAction is synchronous.** `feature-payment/…/PaymentViewModel.kt`
Guards decide before anything suspends; Ready→Paying happens before
`launch{}` returns. Without it: the double-tap window — two payments from
one angry thumb. Tested: three taps, one submission.
> "The idempotency key lives OUTSIDE the state — states are replaced
> wholesale, but the key must survive Ready→Paying→Failed→Paying unchanged."

**The UI trigger may over-fire because the ViewModel is strict.**
`LoanListScreen.PaginationTrigger` + `LoanListViewModel.loadNextPage`
derivedStateOf collapses scroll noise; a four-way guard admits exactly one
load per page. Without the guard: page 1 loads three times on one scroll.
Tested.

**Retry is a policy, not a reflex.** `LoanListViewModel.loadFirstPageWithRetry`
Injected schedule, retryable-errors only, initial read-only load only —
never payments ("a timeout may have landed — a human retries with the SAME
key"). Without it: an auto-retried payment timeout is a double charge.

**Forms keep the user's work.** `ApplicationFormViewModel`
Failure returns to Editing with every field intact. Without it: a network
blip costs a national-id typed on a phone keyboard.

## UI layer

**One money renderer.** `feature-kit/components/AmountText.kt` +
`MoneyFormatter`
Display pins fraction digits; the a11y description is spoken currency ("412
US Dollar and 50 cents"). Without it: some screen eventually rounds, and
TalkBack spells "$412.50" symbol by symbol.

**Never color-only.** `StatusBadge.kt` — icon + text + tint, merged
semantics. Without it: overdue and active are identical in grayscale.

**Retry only when retryable.** `StateContainer.kt`
NotFound gets no Retry button. Without it: users learn retrying fixes
nothing, then skip it when it would have.

**Announce outcomes.** `PaymentScreen` liveRegion on failure, maintenance
and success. Without it: a TalkBack user taps Pay into silence.

## Composition root

**Features are plugins.** `AppShell.kt` + `FeatureEntry` multibinding
The NavHost is the sum of registrations; the deep-link table likewise.
Without it: `:app` imports every screen and every feature PR edits the same
file — merge-conflict central.

**Debug tooling is absent, not hidden.** `app/src/debug/…/DebugShellModule`
vs `src/release/…` — the release APK does not CONTAIN the menu. Without it:
one flipped boolean ships failure knobs to production.

## Quick-reference index

| I need to… | Look at |
|---|---|
| Add a screen to an existing feature | that feature's `FeatureEntry` + a route in its routes file |
| Add a whole feature | recipe in the final report; contracts in `feature-kit/contracts/` |
| Add an error case | `DomainError` → `ErrorMapper` → exhaustive `when`s light up |
| Understand 401 recovery / token refresh | `TokenRefreshAuthenticator` + its MockWebServer suite |
| Understand cache revalidation (ETag/304) | `ConditionalLoanReads` → the 304 branch in `SwrLoanRepository` |
| Add a background transfer | `StatementDownloadWorker` (queue-owned retry state) + `WorkManagerStatementDownloads` (WorkInfo → status) |
| Understand the OAuth/PKCE login | `OAuthFlowCoordinator` (begin/complete) → `OAuthCallbackHandler` (hardened redirect) → `LoginModeSection` (debug switch) |
| Add a flag | `FeatureFlag` enum (owner/purpose/removal required) — debug menu picks it up automatically |
| Add an analytics event | `AnalyticsEvent` sealed set → `ConsoleAnalytics` when forces serialization |
| Break an endpoint in a demo | debug FAB → Fake backend → per-endpoint knob |
| Point at the real mock server | `scripts/mock-server/README.md` |
| Understand a VS-IOS divergence | PARITY.md, then the `// VS-IOS:` comment at the named file |
| Cut a release | RELEASING.md + `scripts/release-snapshot.sh` |
