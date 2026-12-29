# Operating Sighted

The release Worker is `sighted` at https://sighted.kieran-ai.workers.dev. Use the checked-in `server/wrangler.jsonc` explicitly. The previous playtest has its own address, Worker and SQLite storage. Updates to this release do not deploy to that service. No account credential belongs in the repository.

## Release checks

Run these commands at the repository root with Node 24 or newer and Wrangler 4. The SQLite test may print Node's experimental API warning.

1. Run `sighted.cmd verify` on Windows, or the Node commands in the README. This covers the production SQLite board and two Java clients against a private loopback HTTP server.
2. Run `wrangler dev --local --test-scheduled --config server/wrangler.jsonc --ip 127.0.0.1 --port 18792 --var WRITES_PAUSED:false`. Use fresh local storage for repeated trials. The catalogue download needs internet access.
3. In a second terminal run `node server/smoke.mjs`. This triggers the local scheduled refresh and writes only to the loopback Worker. It simulates ten local test networks with ten listeners each, sends a report, checks that all 100 receive it, then verifies the removal and abuse controls. Keep synthetic sightings off the public service.
4. With JDK 17, run `gradlew.bat workerSmoke` on Windows or `sh gradlew workerSmoke` elsewhere. Two local clients exercise the packaged plugin against the Worker. Expect one cross-world chat alert and banner, no sender alert, an unchanged HTTP response and no duplicate on reconnect.
5. Run `node server/check.mjs` against production to check readiness, HTTP reads and an initial WebSocket snapshot. Use `--paused` when verifying a planned freeze. A nonzero exit needs investigation. Check the two-player steps in [release.md](release.md) before wider distribution.

In local testing 100 of 100 listeners received the update and removal. This measures local fan-out only. A simulated 24-hour healthy connection used one handshake and no repeated HTTP reads. The earlier five-second polling loop would make 17,280 reads per continuously active client per day. A continuously empty HTTP fallback made 2,162 requests in the simulation. With an unchanged snapshot the Worker returns HTTP 304 without a body. The client retains the original sample time. A new listing, suppression or expiry changes the validator. Ping frames, reconnects and user actions are separate.

## Publish, pause and recover

Check the active version with `wrangler deployments status --config server/wrangler.jsonc` and record it before deploying. Run from a reviewed checkout. The configuration defaults to paused writes.

- Deploy with reports and flags paused using `wrangler deploy --config server/wrangler.jsonc`. Existing records stay readable and expire normally. An empty JSON object submitted to the sightings endpoint should return 503 while paused.
- Check `node server/check.mjs --paused`. Allow time for deployment propagation. Investigate any stale catalogue or missing stream before resuming.
- Enable writes with `wrangler deploy --config server/wrangler.jsonc --var WRITES_PAUSED:false`. Recheck with `node server/check.mjs`. An empty JSON object should now return 400. Do not use a valid sighting to test production.
- For a bad release, pause first. Check the previous version for compatible Durable Object migrations and settings. Use `wrangler rollback VERSION_ID --config server/wrangler.jsonc` only for a compatible version, then recheck its write mode, health, stream and expiry. Rolling back code does not restore a database snapshot.

## Data, limits and operations

The Worker serves a single SQLite Durable Object. It uses [hibernating WebSockets](https://developers.cloudflare.com/durable-objects/best-practices/websockets/) for read-only snapshots. New reports and removals trigger an update. Clients expire rows locally. The server limits connections to 12 per network and 2,000 overall. These are protective ceilings, not tested capacity. The edge limits each network to 120 reads, 20 connection attempts and 12 write attempts per minute. A network is an IPv4 address or IPv6 /64. Cloudflare edge limits can differ by location. The board independently enforces the following rules.

- Four accepted reports per network per rolling minute, at least four seconds apart. Across networks accept at most eight per ten seconds and 40 per minute. Limit the board to 100 active rows including suppressed entries.
- Keep one report per world, target and area for its original lifetime. A hidden entry remains reserved until expiry. A maximum of five distinct flags per network per minute can count. The original network cannot vote. Three other networks suppress a report. If two or more reports from a network are currently suppressed, it cannot add new reports until fewer than two remain. This lasts at most five minutes and does not prevent flagging. Coordinated false claims and votes are still possible.
- The operator sees IP addresses. The board stores only a salted network digest with accepted records and rate-limit entries, and uses the digest as a socket tag. A server-generated ID links flags to a specific report. SQL alarms remove records after their expiry and keep short-lived anti-spam entries for at least a minute. No raw address or name is stored in the board. Worker request logging is off.
- A scheduled task checks the [RuneLite world list](https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/game/WorldClient.java) every ten minutes and the [item price list](https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/game/ItemClient.java) hourly. The read-only `/health` endpoint shows the last successful scheduled refresh. The production probe fails when that timestamp is missing or at least 25 minutes old. For an initial deployment only, `--bootstrap` allows a missing timestamp while waiting for the first run. It still requires fresh catalogues. Repeat without that flag after the first run. A failed download preserves the last good data. World data older than an hour suspends new reports. Prices older than 24 hours suspend non-coin loot. Check the pinned API base in `server/catalog.mjs` when RuneLite changes versions. The board recalculates value and rejects totals below 10,000 or above 2,147,483,647 gp. Clients still check public ownership, tradeability and remaining time in game.
- Check the Worker and Durable Object dashboards for request volume, exceptions, socket activity, storage and latency. Investigate sustained 429 or 503 responses and catalogue staleness. Review failed scheduled runs in the dashboard. The probe runs on demand.
