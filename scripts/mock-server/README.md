# Mock server

The same `db.json` the iOS twin uses, served by [json-server](https://github.com/typicode/json-server).

## Run

```bash
cd scripts/mock-server
npx json-server db.json --port 3000
```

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
- Cleartext HTTP to `10.0.2.2` is allowed in **debug builds only** (see
  `app/src/debug/res/xml/network_security_config.xml`).
