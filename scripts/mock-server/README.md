# Mock server

The same `db.json` the iOS twin uses, served by [json-server](https://github.com/typicode/json-server),
plus a small middleware (`middleware.js`) for the endpoints a collection
store can't express — currently the `POST /token` refresh exchange.

## Run

```bash
cd scripts/mock-server
npx json-server@0.17.4 db.json --port 3000 --middlewares middleware.js
```

(The version is pinned because json-server v1 dropped the `--middlewares`
flag.)

## Use from the app

1. Start the server on the machine running the emulator.
2. In a **debug** build, open the debug menu (bug FAB) → *Environment* →
   select **json-server (10.0.2.2:3000)**.
   `10.0.2.2` is the emulator's alias for the host's localhost.
3. The fake in-process backend stays the default; the switch persists across
   restarts (DataStore).

## Notes

- Money travels as decimal **strings**, dates as ISO — the same wire shape
  the DTOs and the cache use.
- The app reads `/loans` whole and slices pages client-side: json-server's
  pagination envelope changed across major versions, and a plain array keeps
  `db.json` portable between the twins.
- `POST /payments` and `POST /supportCallbacks` receive an
  `Idempotency-Key` header on every attempt; json-server just records the
  body, which is enough to eyeball retries.
- `POST /token` (middleware) exchanges a refresh token for a new access +
  refresh pair, OAuth-style (`grant_type=refresh_token`, snake_case JSON).
  Refresh tokens are single-use: reuse of a consumed token returns 401,
  which is how you demo the "refresh rejected → session ends" path.
- `GET /loans` serves `ETag` and answers `If-None-Match` with `304` out of
  the box (json-server 0.17 rides on Express, whose weak-ETag handling is
  on by default) — the app's cache revalidation works against it unchanged.
- `GET /statement/<loanId>` (middleware) streams a small valid PDF with
  `Content-Length` set, so the statement download shows real progress.
- `GET /authorize` + `POST /token` with `grant_type=authorization_code`
  (middleware) form the mock identity provider for the OAuth + PKCE login:
  `/authorize` validates the PKCE parameters and 302-redirects straight
  back to `loanpay://oauth/callback` with a single-use code; the token
  exchange verifies `BASE64URL(SHA256(code_verifier))` against the exact
  challenge the code was authorized with. Enable "OAuth login" in the
  debug menu to drive it from the app.
- Cleartext HTTP to `10.0.2.2` is allowed in **debug builds only** (see
  `app/src/debug/res/xml/network_security_config.xml`).
