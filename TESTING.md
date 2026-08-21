# TESTING.md

154 unit tests across 8 modules; zero real delays, zero flakiness by
construction. `./gradlew build` runs everything plus ktlint and detekt.

## The two testing philosophies

The twins reach the same goal — deterministic async tests — from opposite
directions, and the difference is the most instructive testing contrast in
the pair.

### Android: virtual time (this repo)

`runTest` replaces the coroutine scheduler with a virtual clock. Every
`delay`, `debounce`, and backoff in production code becomes a NO-COST jump:

```kotlin
vm.onAction(QueryChanged("gal"))
advanceTimeBy(400)          // 400 "milliseconds" pass instantly
assertEquals(listOf("gal"), repository.searchCalls)
assertEquals(500L, testScheduler.currentTime)   // backoff ASSERTED, not slept
```

Production code stays untouched — it calls `delay()` like it means it, and
the test decides what a millisecond costs. The retry test asserts the exact
backoff schedule (500ms, then 1s, then error at t=1.5s) in microseconds of
wall time. The 5.6-second "slow endpoint" test finishes instantly.

The price: everything must run on the test dispatcher. `Dispatchers.setMain`
in a rule, injected clocks (`AppClock`) for wall-time reads, and discipline
about never hard-coding `Dispatchers.IO` in a ViewModel.

### iOS twin: gated continuations

Swift's `Task.sleep` has no virtual clock in XCTest, so the twin gates
progress by hand: fakes expose continuations the test resumes explicitly —
"the network answers WHEN I SAY SO":

```swift
let gate = FakeLoanService()          // suspends until released
let task = Task { await model.load() }
XCTAssertEqual(model.state, .loading)
gate.release(.success(page))          // NOW the response arrives
```

The price is inverted: production code stays natural, but every fake grows
explicit choreography, and time-based assertions ("retried after exactly
500ms") are awkward — the twin asserts SEQUENCE, this repo asserts sequence
AND schedule.

**The moral:** virtual time tests *what the clock does*; gated continuations
test *what order things happen in*. Kotlin's scheduler made the stronger
tool cheap, so this repo leans on it everywhere.

## House patterns

- **Scriptable doubles, not mocks** — hand-written fakes with knobs
  (`TestLoanRepository.failuresBeforeSuccess`, `ScriptedDelivery.failures`)
  keep behavior in one readable place and survive interface evolution.
- **The fakes are honest** — the fake payment server deduplicates by
  idempotency key; the fake gateway throws REAL transport exceptions through
  the REAL ErrorMapper. A dishonest fake tests a world that doesn't exist.
- **Policy as a test** — the DomainError retryability matrix and the
  fee formula are product decisions pinned by tests, so changing them is a
  visible act.
- **MockWebServer for the wire** — real socket, real interceptors, real
  parsing; only the server is scripted. Headers (Bearer, X-Correlation-ID,
  Idempotency-Key) are asserted on recorded requests.
- **Concurrency proven on recorded requests** — the single-flight token
  refresh is asserted at the wire, not on mocks: the scripted server GATES
  its `/token` response behind latches until every concurrent client has
  taken its 401, then the suite counts exactly ONE recorded `/token`
  request and checks the replayed payment carries the byte-identical
  `Idempotency-Key`. Latches, never sleeps — the overlap is forced by
  construction, so the test cannot pass by luck or fail by timing.
- **Injectable clocks** — `AppClock` for freshness/timeout logic
  (`MutableClock().advance(5.minutes)` beats sleeping five minutes by
  exactly five minutes).
- **testTags double as test hooks** — every interactive element is tagged
  for future UI tests without layout-text coupling.

## What is deliberately not unit-tested

Keystore-bound code (`KeystoreCipher`, `KeystoreSessionStore` token half),
`BiometricPrompt`, WorkManager scheduling, and `ConnectivityManager`
callbacks — all Android-runtime-bound, all isolated behind seams so the
logic AROUND them is tested (`LogoutSweep`, `SessionManager`,
`PersistentOutbox`, VMs with fake monitors). These are instrumentation-test
candidates, accepted as such.
