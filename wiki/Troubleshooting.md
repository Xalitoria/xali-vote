# Troubleshooting

## NuVotifier votes are not triggering

**Problem:** Sending a vote produces no rewards, no count increment, or no log output.

* NuVotifier did not load before XaliVote, or XaliVote disabled itself on a config/database error.
* Firewall or NuVotifier configuration blocks TCP port `8192`.
* Paper's HTTP webhook shares port `8192` with NuVotifier and fails to bind (`The webhook could not listen on port 8192`).
* The username fails `^[.*+~!-]?[A-Za-z0-9_]{3,24}$` (`Ignored a vote from <service> for a name no player can have`).

**Fix:**

1. Confirm `Votifier` (Paper) or `nuvotifier` (Velocity) loaded before XaliVote and XaliVote enabled without errors.
2. Run `/testvote Steve test` in console. If NuVotifier logs nothing, check firewall rules and NuVotifier's `config.yml`.
3. If Paper's HTTP webhook is enabled, assign a separate port:

   **File:** `plugins/XaliVote/config.yml`
   ```yaml
   webhook:
     enabled: true
     port: 8193
     secret: "change-me-to-a-long-random-secret"
   ```
4. Test with a valid 3–24 character Minecraft username.

---

## HTTP webhook returns 401, 400, 413, or does not start

**Problem:** Requests to `POST /vote` are rejected or the listener fails to start.

* `webhook.secret` is empty (the webhook refuses to start and fails closed with `401 Unauthorized`).
* Secret header (`Authorization: Bearer` / `X-Webhook-Secret`) and JSON `"secret"` do not match `webhook.secret` (when both are sent, both must match).
* `400 Bad Request`: invalid JSON, blank `username`/`serviceName`, or field limits exceeded (`username` ≤ 32, `serviceName` ≤ 64, `address` ≤ 128).
* `413 Payload Too Large`: body exceeds 16 KiB (`16384` bytes).

**Fix:**

1. Configure a non-blank secret in `plugins/XaliVote/config.yml` and run `/vote reload`:

   **File:** `plugins/XaliVote/config.yml`
   ```yaml
   webhook:
     enabled: true
     port: 8193
     secret: "my-super-secret-token"
   ```
2. Verify with `curl`:

   ```console
   user $ curl -i -X POST http://127.0.0.1:8193/vote \
            -H 'Content-Type: application/json' \
            -H 'Authorization: Bearer my-super-secret-token' \
            -d '{"username":"Steve","serviceName":"test"}'
   ```
   Expected response: `HTTP/1.1 200 OK`. See [HTTP webhook voting](Rewards-and-Parties#http-webhook-voting-paper-only).

---

## Offline votes are not delivered on join

**Problem:** Votes were recorded while offline (or on Velocity), but no rewards run when the player joins a backend server.

* The default `rewards.yml` has empty `commands: []` and `vouchers: {}`. Nodes with no rewards are treated as rewardless and leave `<prefix>votes` untouched.
* Nodes point to different databases, use different `table-prefix` values, or still use local SQLite (`vote.db`).
* A rule defines only `vouchers`, but XaliRedeem is absent or the voucher ID violates `[a-z0-9_-]+`.

**Fix:**

1. Add at least one command or valid voucher to the gameplay server's `rewards.yml` and run `/vote reload`:

   **File:** `plugins/XaliVote/rewards.yml`
   ```yaml
   basic-vote:
     after: 1
     every: 1
     commands:
       - "eco give {player} 250"
     vouchers: {}
     exclude: []
   ```
2. Confirm Velocity and every Paper server share the same MariaDB/MySQL database and `database.table-prefix`.
3. Check startup logs for `rewards.yml gives vouchers in ...` or `Voucher '<id>' ... is not a name XaliRedeem can have`.

---

## Velocity synchronization is not working

**Problem:** Links, Server Links, or vote parties configured on Velocity do not reach backend Paper servers.

* Modern Velocity forwarding is missing or changed in `config/paper-global.yml` without a full Paper restart (Paper reads `paper-global.yml` once at startup).
* `VELOCITY_FORWARDING_SECRET` / `forwarding.secret` on Velocity does not match `proxies.velocity.secret` on Paper byte-for-byte.
* `proxy.enabled` is `false` on Velocity or Paper.
* No player is connected to the backend server (`xalivote:main` frames require a player connection).
* Host clocks differ by more than 60 seconds (`60,000` ms max skew).
* Settings exceed `30,000` bytes or `40` links (`The settings are too big to share with the servers`).

**Fix:**

1. Verify `proxies.velocity.enabled: true` and matching `secret` in `config/paper-global.yml`, then restart Paper. Confirm `Velocity forwarding found` on Paper and `Sharing the links and the party with the servers on xalivote:main` on Velocity.
2. Set `proxy.enabled: true` on both Velocity and Paper.
3. Join the backend server (or run `/xalivotev reload` while a player is online). Paper caches received settings in `plugins/XaliVote/proxy-settings.dat`.
4. Enable NTP (`chronyd` or `systemd-timesyncd`) on all hosts.
5. Shorten `links` (max 40) or `party` command lists if the size limit warning appears.
6. If `xali-vote-velocity` was removed and Paper still shows old settings, delete `plugins/XaliVote/proxy-settings.dat` or set `proxy.enabled: false`.

---

## Duplicate votes or doubled vote party counts

**Problem:** Every vote increments `<prefix>vote_counts`, `<prefix>vote_log`, and `<prefix>vote_party` twice.

NuVotifier delivers `VotifierEvent` to both `xali-vote-velocity` and `xali-vote-paper` for the same vote.

**Fix:**

Receive NuVotifier votes on one tier only. For the standard Velocity layout:

1. Disable NuVotifier forwarding on Velocity (`forwarding.method: none` in NuVotifier's Velocity config).
2. Leave Velocity's `plugins/xalivote/rewards.yml` empty so Velocity queues votes into the shared MariaDB/MySQL database.
3. Let Paper gameplay servers claim queued votes on join.

See [Network Setup](Network-Setup#choosing-where-nuvotifier-receives-votes).

---

## Leaderboard time zone, midnight resets, or blank placeholders

**Problem:** Calendar leaderboards are empty after midnight, roll over at the wrong hour/day, show delayed cross-server totals, or return `""` for `%xvote_votes_<period>%`.

* At midnight in `top.time-zone`, yesterday's `Snapshot` expires immediately and remains empty until the `nextBoundary + 1s` refresh completes and new votes arrive.
* `top.time-zone` is empty (defaults to JVM time zone) or `top.week-starts-on` differs from the expected week start. DST transitions produce 23h or 25h days by design.
* `%xvote_votes_<period>%` and offline `%xvote_votes%` run an asynchronous SQL lookup on cold cache (returning `""` once, then serving cached values refreshed every 30s).
* Cross-server votes appear in Paper's in-memory board on the next `top.refresh` cycle (default `1m`).

**Fix:**

Configure `top` explicitly in `plugins/XaliVote/config.yml` and run `/vote reload`:

**File:** `plugins/XaliVote/config.yml`
```yaml
top:
  size: 10
  per-page: 10
  refresh: "30s"               # Minimum 5s
  time-zone: "America/New_York"
  week-starts-on: "sunday"     # Default: monday (ISO 8601)
```

---

## Database errors on startup

**Problem:** XaliVote fails to connect, throws an `INFORMATION_SCHEMA` error on MariaDB, ignores database settings after an upgrade, or rejects `table-prefix`.

* `database.type` is set to `mysql` against a MariaDB server (MySQL Connector/J cannot read MariaDB 11 metadata).
* Legacy camelCase keys (`tablePrefix`, `useSsl`, `poolSize`) are ignored.
* `database.table-prefix` contains characters outside `[A-Za-z0-9_]*`.

**Fix:**

Use `type: mariadb` (for MariaDB) and kebab-case keys, then restart:

**File:** `plugins/XaliVote/config.yml`
```yaml
database:
  type: mariadb
  table-prefix: xalivote_
  mysql:
    host: 127.0.0.1
    port: 3306
    database: vote
    username: xalivote
    password: "strong-password"
    use-ssl: false
    pool-size: 4
```

---

## XaliMenu legacy menu warnings

**Problem:** Startup logs warn about leftover `plugins/XaliMenu/menus/vote.conf` or `votetop.conf` files (or old `layout`/`legend` syntax).

Earlier versions wrote menus into `plugins/XaliMenu/menus/`. Current versions write shipped menus to `plugins/XaliVote/menus/` under namespace `xalivote` (`xalivote:vote` and `xalivote:top`).

**Fix:**

1. Point `config.yml` at the namespaced menu IDs:

   **File:** `plugins/XaliVote/config.yml`
   ```yaml
   menu:
     enabled: true
     name: "xalivote:vote"
     top: "xalivote:top"
     write-menus: true
   ```
2. Delete `plugins/XaliMenu/menus/vote.conf` and `plugins/XaliMenu/menus/votetop.conf`.
3. Run `/vote reload` (or `/vote admin menus reset` to restore the shipped `vote` and `top` menus).
