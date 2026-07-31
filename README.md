# LoanPay Android

A loan-management app for an emerging-markets fintech — phones on
installment, the phone is the collateral. Full-parity teaching twin of
**LoanPay iOS**: same domain, same architecture shape, idiomatic Android
implementation, every platform divergence documented at the site with
`// VS-IOS:` tags.

Kotlin · Jetpack Compose (M3) · Hilt · Coroutines/Flow · Retrofit +
kotlinx.serialization · WorkManager · DataStore · Keystore. Money is
`BigDecimal` only. 146 unit tests on virtual time; detekt + ktlint + secret
scan in CI.

## Run it

Open in Android Studio and run the `debug` build — the in-process fake
backend is the default; no setup. The bug FAB opens the debug menu (failure
knobs per endpoint, flags, environment). To use the real HTTP path, see
`scripts/mock-server/README.md`.

## Read it

| Doc | What |
|---|---|
| [PARITY.md](PARITY.md) | **The key artifact** — construct-by-construct iOS↔Android map |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Module graph + one trade-off per layer |
| [CODEBASE_GUIDE.md](CODEBASE_GUIDE.md) | Practices harvested from the code, with proving files |
| [TESTING.md](TESTING.md) | Virtual time vs gated continuations — the two philosophies |
| [SECURITY.md](SECURITY.md) | Threat model, mitigations, pin-rotation runbook |
| [RELEASING.md](RELEASING.md) | Trunk-based trains with flags |
| [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md) | As-built plan + decision log |
