# PARITY.md — construct-by-construct map between the twins

The core deliverable for an iOS engineer reading this repo. Every row names
the construct, both implementations, and whether the twins are the SAME idea
in two syntaxes or genuinely DIVERGENT — with the one-line reason when they
are.

Legend: **SAME** = same concept, idiomatic spelling differs.
**DIVERGENT** = the platforms pushed the designs apart; reason given.

## State & UI

| Construct | iOS | Android | Verdict |
|---|---|---|---|
| Screen state exposure | `@Observable` model, properties observed implicitly by `body` | `StateFlow<UiState>` collected explicitly (`LoanListViewModel`) | DIVERGENT — Compose makes the subscription an explicit, lifecycle-aware call; SwiftUI hides it in body tracking |
| Observation in UI | body re-evaluates on change | `collectAsStateWithLifecycle` (`LoansFeatureEntry`) | DIVERGENT — Android must SAY it stops observing off-screen; iOS gets it because body simply doesn't run |
| Async work ownership | Tasks owned by the model, cancelled in `deinit` | `viewModelScope` Jobs (`PaymentViewModel`) | SAME — but Android's cancellation is framework-wired, iOS's is hand-written |
| Effect on enter/param change | `.task(id:)` | `LaunchedEffect(key)` (`PaymentTrigger`, success haptics) | SAME |
| UI-local state | `@State` / `@SceneStorage` | `remember` / `rememberSaveable` (`LoanRow` menu) | SAME |
| Value-carrying closed types | enum with associated values (`PaymentState`) | sealed interface with data classes (`PaymentState.kt`) | SAME — Kotlin spells "associated value" as a constructor property; exhaustive `when` = exhaustive `switch` |
| Component inputs | values + closures | values + lambdas, never ViewModels (`LoanRow`) | SAME |

## Concurrency & flows

| Construct | iOS | Android | Verdict |
|---|---|---|---|
| Search debounce | hand-rolled `Task.sleep` + cancel previous task | `debounce(300)` flow operator (`LoanListViewModel.observeQuery`) | DIVERGENT — Kotlin ships the pattern as a named, virtual-time-testable operator; Swift builds it from primitives |
| Capped parallel fan-out | `TaskGroup`, counting in flight | `coroutineScope` + `async`/`awaitAll` + `Semaphore(4)` (`loadSummary`) | DIVERGENT — the Semaphore caps concurrency declaratively; TaskGroup meters manually |
| Parallel fail-together load | `async let` + `try await` | `coroutineScope` + `async`/`awaitAll` (`PaymentViewModel.loadContext`) | SAME — both cancel siblings on first failure |
| Listener → stream bridge | `AsyncStream` over NWPathMonitor | `callbackFlow` over NetworkCallback (`AndroidConnectivityMonitor`) | SAME |
| Cold→hot bridging | `@Observable` is hot by default | `stateIn(WhileSubscribed)` (`AppSessionViewModel`) | DIVERGENT — Kotlin makes the sharing policy an explicit, tunable argument |
| Cancellation etiquette | don't catch `CancellationError` broadly | rethrow `CancellationException` unmapped (`MappingCall.kt`) | SAME — both punish the same mistake with zombie work |
| Single-flight token refresh | hand-built actor: waiters JOIN the in-flight refresh task, then each replays its own request by hand | `okhttp3.Authenticator` + `Mutex` with a double-checked token re-read (`TokenRefreshAuthenticator`) | DIVERGENT — the platform ships the replay machinery: OkHttp re-sends the original request with headers intact and `priorResponse` chained as the loop guard; the twin hand-builds both the joining and the replay |

## Background & persistence

| Construct | iOS | Android | Verdict |
|---|---|---|---|
| Background sync | `BGTaskScheduler` — the app REQUESTS, the OS grants opportunistically | `WorkManager` — constraints + GUARANTEED execution (`OutboxWorker`) | **DIVERGENT — the flagship.** Guarantee vs opportunity reshapes the design: Android's scheduled drain is the primary path; iOS must treat foreground drains as primary |
| Statement download | background `URLSession` + delegate — the app is relaunched into a delegate callback and must choreograph its own resurrection to finish the transfer | `StatementDownloadWorker` — WorkManager guarantees execution; progress/terminal state via WorkInfo | DIVERGENT — extends the flagship row: with the wake-up guaranteed, Android's design point moves from "who wakes us" to "who owns retry state" (the request record, per the queue-owns-retry-state rule); iOS spends its design budget on the wake-up itself |
| Secret storage | Keychain (`ThisDeviceOnly`) | Keystore key + own ciphertext file (`KeystoreCipher`, `KeystoreSessionStore`) | DIVERGENT — Keychain is storage+crypto in one API; Android splits keys (Keystore) from storage (yours) |
| Auth-bound keys | Keychain access control (`biometryCurrentSet`) | `setUserAuthenticationRequired` (deliberately NOT set — session-level gate instead, see SECURITY.md) | SAME concept — both twins chose the session-level gate |
| File-at-rest protection | FileProtection classes (OS encrypts by lock state) | app-managed AES/GCM via Keystore (`FileLoanCache`) | DIVERGENT — iOS ties file crypto to device lock automatically; Android hands you a key and a decision |
| Conditional GET revalidation | hand-rolled ETag/If-None-Match beside the protected cache | hand-rolled ETag/If-None-Match beside the encrypted cache (`ConditionalLoanReads`, the 304 path in `SwrLoanRepository`) | SAME by choice — both platforms ship a transparent HTTP cache (URLCache / OkHttp Cache) that writes its own plaintext files; both twins hand-roll the validator so the mechanism stays visible and the cached loan book stays under their own encryption |
| App-switcher privacy | `scenePhase` + `privacySensitive` redaction | `FLAG_SECURE` on pause (`MainActivity`) | DIVERGENT — iOS REDACTS content (per-view opt-in, keeps context); Android BLANKS the window (coarse, cannot miss a view) |

## Navigation

| Construct | iOS | Android | Verdict |
|---|---|---|---|
| Typed routes | `Hashable` route enum in `NavigationStack` path | `@Serializable` route classes (`LoansRoutes.kt`, `AppRoutes.kt`) | SAME |
| Unwind after payment | truncate the typed path array | `popBackStack<HomeRoute>(inclusive=false)` (`PaymentFeatureEntry`) | SAME — array surgery vs named operation, identical guarantee: the consumed confirmation is not back-reachable |
| Deep-link dispatch | prefix table on first path component | `DeepLinkDispatcher` prefix table via `FeatureEntry` | SAME |
| Route decoding | typed path element | `SavedStateHandle.toRoute()` (`LoanDetailViewModel`) | SAME (payment VM reads the raw key — documented JVM-testability trade) |

## Architecture & tooling

| Construct | iOS | Android | Verdict |
|---|---|---|---|
| Modules | SPM packages | Gradle modules with `api`/`implementation` (`settings.gradle.kts`) | DIVERGENT — Gradle's api/implementation split makes transitive visibility a per-dependency decision; SPM exposes products wholesale |
| Composition root | hand-built in the App struct | Hilt modules + multibinding (`LoanPayApp`, `DataModule`) | DIVERGENT — codegen'd, compile-checked graph vs explicit hand wiring; the FeatureEntry SET is the visible seam in both |
| Swipe row action | `.swipeActions` (non-destructive built in) | `SwipeToDismissBox` + `confirmValueChange=false` (`LoanRow`) | DIVERGENT — Android's dismiss component must be taught not to dismiss |
| Search UI | `.searchable` modifier (owns presentation) | M3 `SearchBar` (caller owns expansion state) (`LoanSearchBar`) | DIVERGENT — M3 hands state up; .searchable keeps it |
| Lint | SwiftLint | detekt + ktlint (`config/detekt/detekt.yml`) | SAME — detekt guards design (LargeClass/LongMethod), ktlint guards formatting |
| HTTP test double | `StubURLProtocol` inside URLSession | `MockWebServer` — a REAL socket (`RetrofitApiIntegrationTest`) | DIVERGENT — MockWebServer exercises actual connection code; URLProtocol swaps the transport out beneath the API |
| Async test determinism | gated continuations (hand-built) | `runTest` virtual time (every VM test) | DIVERGENT — see TESTING.md, the two philosophies chapter |
| Cert pinning | URLSession delegate challenge handler (manual SPKI compare) | `CertificatePinner` (declarative) (`RemoteModule`) | DIVERGENT — same pins, one platform ships the machinery |
| Integrity check | jailbreak detection (Cydia paths, sandbox probes) | root detection (su paths, test-keys, writable dirs) (`RootDetector`) | SAME — different artifacts, identical detect-and-signal philosophy |
| Money type | struct over `Decimal` | data class over `BigDecimal` (`Money.kt`) | SAME — and both twins ban the platform float |
| Manual pagination | hand-rolled (no platform lib chosen) | hand-rolled, `// VS-IOS:` notes Paging3 as the platform library (`Page.kt`) | SAME by choice — Android deliberately skips Paging3 so the mechanism stays visible |
| Value-type ids | one-field struct | `@JvmInline value class` (`LoanId`) | SAME — both erase at runtime |
| Reduced motion | `UIAccessibility.isReduceMotionEnabled` | animator duration scale (`rememberReducedMotion`) | SAME concept, different system signal |
| OAuth login surface | `ASWebAuthenticationSession` — browser sheet with the callback URL built into the API | Custom Tabs (`androidx.browser`) + the hardened `loanpay://oauth/callback` deep link (`AuthFeatureEntry`, `OAuthCallbackHandler`) | SAME concept — one browser hand-off, PKCE + state echo on both; the seam differs: iOS gets the callback as a completion handler, Android receives it as one more deep link under the same validation discipline |
