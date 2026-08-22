# SECURITY.md — threat model (lite) and security layer

LoanPay handles money movements and PII on low-end devices in emerging
markets. This document is the map of what we protect, from whom, and how —
each mitigation links to the code that implements it.

## Assets

| Asset | Why it matters |
|---|---|
| Session token | Full account takeover if stolen |
| Cached loan book | Names, national ids, balances, device ids — PII |
| Payment submission path | Direct money movement; double-charge risk |
| Outbox queue | User-authored requests with contact data |
| The APK itself | Tampered builds phishing real customers |

## Trust boundaries

```
┌─────────────────────────── Device ────────────────────────────┐
│  ┌───────────── App sandbox ─────────────┐                    │
│  │  UI ── ViewModels ── domain           │   other apps,      │
│  │        │                              │   root user,       │
│  │  :data │  cache.enc  outbox.json      │   app switcher,    │
│  │        │  session prefs (ciphertext)  │   backups          │
│  │  ┌─────┴─────┐                        │                    │
│  │  │ Keystore  │  ← keys never leave    │                    │
│  │  └───────────┘                        │                    │
│  └───────────┬───────────────────────────┘                    │
└──────────────┼────────────────────────────────────────────────┘
               │  TLS + certificate pinning
               ▼
        api.loanpay.example  (production)
        10.0.2.2:3000        (debug-only mock, cleartext, unpinned)
```

Boundary 1: the network — hostile by default (public Wi-Fi, SIM-swap towns,
corporate MITM boxes). Boundary 2: the device — shared handsets, resold
phones, root access, the recents switcher.

## Mitigations per threat

| Threat | Mitigation | Code |
|---|---|---|
| MITM with a "trusted" CA | SPKI certificate pinning, active + offline backup pin; pin failure is its own error, never shown as a network blip | `RemoteModule.certificatePinner`, `ErrorMapper` → `DomainError.PinningFailure` |
| Cleartext interception | No cleartext anywhere in release; debug allows only 10.0.2.2 for the mock | `app/src/main/res/xml/network_security_config.xml` (+ debug override) |
| Config/pinning division of labor | The network_security_config is the FLOOR (no cleartext from any code path in release — a manifest guarantee, see the release checklist); pinning is the CEILING (our host only accepts our keys). One is app-wide policy, the other per-host identity — neither substitutes for the other | `network_security_config.xml` + `RemoteModule.certificatePinner` (`// ARCH:` at the site) |
| Token theft from storage | AES/GCM under a non-exportable Keystore key; ciphertext at rest — the refresh token (which can mint whole sessions) gets the same treatment as the access token | `KeystoreCipher`, `KeystoreSessionStore` |
| Thundering-herd token refresh | Single-flight 401 recovery: one Mutex-guarded `/token` flight for N concurrent failures, waiters re-read and replay; a REJECTED refresh ends the session through the one logout sweep, and refresh tokens are single-use (rotation) | `TokenRefreshAuthenticator` (wire-tested), `FakeAuthRepository` |
| Cache scraped from disk | Same Keystore key encrypts the loan-book cache file | `FileLoanCache` |
| Data left after logout | One sweep wipes token + cache + outbox; no call site can forget a tier | `KeystoreSessionStore.clearAll`, `LogoutSweep` (tested) |
| Shoulder-surfing the app switcher | FLAG_SECURE while backgrounded; screenshots stay possible in active use | `MainActivity.onPause` |
| Walk-up access to an open session | Biometric gate per process + 5-minute backgrounded inactivity timeout → full re-auth | `SessionManager`, `AuthViewModel` |
| Double charge | Idempotency keys: minted per attempt, byte-identical on retry, header on the wire; payments never auto-retried | `PaymentViewModel`, `PersistentOutbox`, `LoanPayApi` |
| Hostile deep links | Length cap before parsing; strict per-feature id patterns; unknown → logged (type only) + dropped; money screens always behind auth | `DeepLink.parse`, feature handlers (fuzz-tested) |
| Authorization-code interception (OAuth redirect) | PKCE (S256): a stolen code is worthless without the in-process verifier; state echo required on the callback (mismatch ABORTS the pending flow); codes and refresh tokens single-use; callback grammar fuzz-tested under the deep-link discipline | `PkcePair`, `OAuthFlowCoordinator`, `OAuthCallbackHandler` |
| Rooted device | Detect-and-signal: risk TYPE to analytics, dismissible soft warning — never a hard block | `RootDetector`, `AppSessionViewModel` |
| Committed secrets | Grep-based scanner gating CI | `scripts/secret-scan.sh` |
| PII in logs/analytics | No-PII rule at the logging seam; analytics carries error/risk TYPES only; serialization errors report key paths, not payloads | `AppLogger`, `AnalyticsClient`, `ErrorMapper` |
| Data exfiltrated via backup | Auto-backup disabled; nothing on the device is worth backing up — it re-syncs | `AndroidManifest.xml` |

## Pin rotation runbook

Pinning without a rotation plan is a scheduled outage. The rules:

1. **Two pins always.** The active certificate's SPKI hash plus a backup pin
   whose private key lives offline (HSM/safe), never on a server.
2. **Rotate in two releases.** Release N ships old+new pins; only after N has
   saturated the fleet does the server switch certificates; release N+1 may
   drop the old pin. Emerging-market fleets update slowly — measure
   saturation, don't assume it.
3. **Emergency path.** If the active key is compromised, the server moves to
   the backup key immediately — every shipped client already trusts it. Then
   generate a NEW backup pin and start the two-release cycle again.
4. Pins live in ONE place (`RemoteModule`) so an emergency release touches
   one constant.

## Keystore choices (and the auth-bound alternative)

The AES key is generated inside the Keystore, non-exportable, device-only —
`// VS-IOS:` the Keychain twin is `kSecAttrAccessibleWhenUnlockedThisDeviceOnly`
with access control. We deliberately did NOT set
`setUserAuthenticationRequired(true)` (auth-bound keys): that would demand a
biometric per decryption, and this app gates at the SESSION level instead
(BiometricPrompt on process start + inactivity timeout). Trade-off: an
attacker with a fully unlocked, in-session device can read what the user can
read — accepted, because that attacker can also just look at the screen.

## Accepted risks

- **Root wins.** On a rooted device a determined attacker can read process
  memory; we signal and degrade honestly rather than pretend otherwise.
- **Client-side root detection is best-effort.** Hiding from these checks is
  a solved problem for attackers; the signal's value is in the server-side
  fraud models, not in the check itself.
- **Fake auth stub.** Login is a stub against the fake backend; a production
  deployment replaces `AuthRepository` behind the same interface. The OAuth
  path ships as a PKCE flow end to end against the BUNDLED mock IdP — the
  protocol machinery (verifier, state echo, single-use codes) is real, the
  identity provider behind it is not; pointing it at a real IdP is
  configuration plus a client registration, not new code.
- **Placeholder pins.** The pinned host and hashes are placeholders until a
  production endpoint exists; the machinery and runbook are real.

## Release security checklist

- [ ] `scripts/secret-scan.sh` clean (CI enforces)
- [ ] Release build uses the no-cleartext network security config
- [ ] Certificate pins match the CURRENT server cert + offline backup
- [ ] Debug menu absent from the release APK (source-set separation)
- [ ] `allowBackup="false"` still set
- [ ] New screens showing amounts reviewed for FLAG_SECURE interaction
- [ ] New log lines reviewed against the no-PII rule
- [ ] Payment funnel events reviewed: types only, no messages
