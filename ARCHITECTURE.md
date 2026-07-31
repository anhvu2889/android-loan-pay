# ARCHITECTURE.md

## Module graph

```
                       ┌──────────────┐
                       │     :app     │  composition root: NavHost from
                       └──┬───┬───┬───┘  FeatureEntry set, session gate,
              ┌───────────┘   │   └───────────┐        deep-link router,
              ▼               ▼               ▼        debug shell (debug
   ┌──────────────┐  ┌──────────────┐  ┌──────────────┐   source set only)
   │:feature-loans│  │:feature-     │  │:feature-     │  + :feature-auth
   │ list/detail/ │  │  payment     │  │  support     │
   │ apply        │  │ state machine│  │ callback     │
   └──────┬───────┘  └──────┬───────┘  └──────┬───────┘
          └──────────┬──────┴─────────────────┘
                     ▼
             ┌──────────────┐   design system, FeatureEntry/DebugMenu/
             │ :feature-kit │   DeepLink contracts, nav contracts
             └──────┬───────┘   (HomeRoute/LoginRoute/PaymentRoute)
                    ▼
             ┌──────────────┐   entities, Money, DomainError, repository
             │   :domain    │   interfaces, outbox types, flags, clock —
             └──────────────┘   pure Kotlin/JVM, zero Android imports
                    ▲
             ┌──────┴───────┐   DTOs+mappers, ONE ErrorMapper, fakes with
             │    :data     │   failure knobs, SWR cache decorator, outbox,
             └──────────────┘   Retrofit path, session/Keystore, env switch
                                (:app → :data; features never see :data)
```

Rules the graph enforces at compile time: features never depend on each
other; features never see `:data`; `:domain` sees nothing; `:app` sees
everything and owns nothing.

## One trade-off per layer

**:domain** — pure JVM buys instant tests and framework-independence; the
cost is that time, connectivity and logging all need seam interfaces
(`AppClock`, `ConnectivityMonitor`, `AppLogger`) that a lazier design would
just read globally.

**:data** — the fake backend is the RUNTIME DEFAULT, not a test double. Cost:
every fake must be faithful (route through the same ErrorMapper, honor
idempotency like a real server). Benefit: demos, tests and first checkout
need zero setup, and the debug menu can break any endpoint at will.

**:feature-kit** — carries contracts AND components, deliberately DI-free.
Cost: the app module must provide its singletons (`PendingDestinationStore`).
Benefit: previews never drag the object graph in, and the contract surface
features share stays tiny and visible.

**features** — one public `FeatureEntry` per module; everything else
internal. Cost: cross-feature navigation needs contracts in `:feature-kit`
instead of direct calls. Benefit: "add FeatureX touching only its module" is
literally true (see the final report's 5-step recipe).

**:app** — pure composition root. Cost: some genuinely app-level logic
(session gating, deep-link routing) lives here and is tested here rather
than in a feature. Benefit: features are order-independent plugins; deleting
one removes its routes, knobs and links atomically.

## Cross-cutting decisions

- **Errors**: one vocabulary (`DomainError`), one mapper, at one boundary.
  ViewModels are provably exhaustive about failure.
- **SWR as a decorator**: `LoanSnapshots` wraps `LoanRepository`; the
  network path, the fake, and the environment switch all sit UNDER the cache
  unchanged.
- **Money**: `BigDecimal` in, decimal STRINGS on every wire (network, cache
  file), formatting only in `MoneyFormatter`.
- **The debug menu is assembled, not authored** — sections arrive via
  multibinding from the code they control, and the release APK does not
  contain the menu (source-set separation, not an `if`).
