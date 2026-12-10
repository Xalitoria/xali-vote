# Troubleshooting

Common issues with XaliVote and clear ways to solve them.

## NuVotifier and Webhooks

### NuVotifier Votes Do Not Trigger Rewards

**Why this happens:** Common causes include:

- NuVotifier failed to load before XaliVote, or XaliVote disabled itself on a config or database error.
- Your firewall is blocking port `8192`, or Paper's HTTP webhook tried to use the same port (`The webhook could not listen on 0.0.0.0:8192 (...)`).
- The voter's username failed validation (must be 3–24 letters, numbers, or underscores, with an optional Bedrock prefix).

**How to fix it:**

1. Confirm NuVotifier loaded before XaliVote and XaliVote enabled cleanly with no startup errors.
2. Run `/testvote Steve test` in the console. If NuVotifier logs nothing, check your firewall and NuVotifier's `config.yml`.
3. If Paper's HTTP webhook is turned on, pick a different port (and bind `127.0.0.1` if running behind a reverse proxy):

   **File:** `plugins/XaliVote/config.yml`
   ```yaml
   webhook:
     enabled: true
     host: "127.0.0.1"
     port: 8193
     secret: "change-me-to-a-long-random-secret"
   ```

4. Always test with a valid 3–24 character Minecraft username.

### HTTP Webhook Returns `401`, `400`, `408`, `413`, or Refuses to Start

**Why this happens:**

- **`webhook.secret` is empty:** XaliVote never starts the HTTP server at all, so callers get "connection refused" instead of `401 Unauthorized`.
- **Secret mismatch (`401 Unauthorized`):** The header (`Authorization: Bearer` or `X-Webhook-Secret`) or JSON `"secret"` does not match `webhook.secret`. If both headers (or a header and non-empty JSON `"secret"`) are sent, all of them must match, and only `Authorization: Bearer` trims extra spaces.
- **Invalid request (`400 Bad Request`):** Malformed JSON, blank `username` or `serviceName`, or field limits exceeded (`username` max 32, `serviceName` max 64, `address` max 128).
- **Slow client (`408 Request Timeout`):** The sender took longer than **10 seconds** to finish transmitting the request body.
- **Body too large (`413 Payload Too Large`):** The JSON payload exceeded 16 KiB (`16,384` bytes).

**How to fix it:**

1. Set a strong, non-empty `webhook.secret` (and `webhook.host: "127.0.0.1"` if behind Nginx or Caddy), then run `/vote reload`:

   **File:** `plugins/XaliVote/config.yml`
   ```yaml
   webhook:
     enabled: true
     host: "127.0.0.1"
     port: 8193
     secret: "my-super-secret-token"
   ```

2. Send a quick test request with `curl`:

   ```bash
   curl -i -X POST http://127.0.0.1:8193/vote \
     -H 'Content-Type: application/json' \
     -H 'Authorization: Bearer my-super-secret-token' \
     -d '{"username":"Steve","serviceName":"test"}'
   ```

   You should get `HTTP/1.1 200 OK`. See [HTTP Webhook Voting](Rewards-and-Parties#http-webhook-voting-paper-only).

## Offline Rewards and Duplicate Votes

### Offline Votes Are Not Delivered When Players Join

**Why this happens:**

- The default `rewards.yml` leaves `commands: []` and `vouchers: {}` empty, so the server treats itself as rewardless and leaves queued votes alone.
- Velocity and backend servers point to different databases, use different `table-prefix` values, or still use local SQLite (`vote.db`).
- `rewards.yml` only contains `vouchers` (no `commands`), and either the server is Velocity or [XaliRedeem](https://wiki.xalitoria.com/xali-redeem/) is not installed (or the voucher ID is invalid / amount is `<= 0`). XaliVote leaves those votes queued until the player joins a server with XaliRedeem. *(If a rule has both `commands` and `vouchers`, the command still runs and only the voucher is skipped.)*

**How to fix it:**

1. Add at least one command or valid voucher to your gameplay server's `rewards.yml` (at the top level — not under a `rules:` key) and run `/vote reload`:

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

2. Verify Velocity and every Paper server share the exact same MariaDB or MySQL database and `database.table-prefix`.
3. Check the console log for any XaliRedeem voucher warnings.

### Votes or Vote Party Progress Count Twice

**Why this happens:** NuVotifier is delivering the same vote to both `xali-vote-velocity` and `xali-vote-paper`, so both plugins count it.

**How to fix it:** Only receive each NuVotifier vote on one tier. For the recommended Velocity layout:

1. Turn off NuVotifier forwarding on Velocity (`forwarding.method: none` in NuVotifier's Velocity config).
2. Leave Velocity's `plugins/xalivote/rewards.yml` empty so Velocity queues votes into the shared database.
3. Let backend Paper gameplay servers claim queued votes when players join.

See [Network Setup](Network-Setup#choosing-where-nuvotifier-receives-votes).

## Velocity Sync

### Links, Server Links, or Vote Parties Do Not Sync from Velocity

**Why this happens:**

- Modern Velocity forwarding is missing or edited in `config/paper-global.yml` without restarting Paper (Paper reads `paper-global.yml` only on startup).
- Velocity's forwarding secret (`VELOCITY_FORWARDING_SECRET` or `forwarding.secret`) does not match `proxies.velocity.secret` on Paper.
- `proxy.enabled` is set to `false` on Velocity or Paper.
- Nobody is online on the backend server (plugin messages wait until a player joins).
- Server clocks are more than 60 seconds apart, causing signed sync messages to be rejected.
- Too many vote links (over 40) or huge command lists pushed the sync packet over 30,000 bytes.

**How to fix it:**

1. Confirm `proxies.velocity.enabled: true` and matching `secret` in `config/paper-global.yml`, then restart Paper. Look for `Velocity forwarding found` on Paper and `Sharing the links and the party with the servers on xalivote:main` on Velocity.
2. Confirm `proxy.enabled: true` on both Velocity and Paper.
3. Join the backend server (or run `/xalivotev reload` while someone is online). Paper saves synced settings to `plugins/XaliVote/proxy-settings.dat`.
4. Sync all host clocks with NTP (automatic network time sync, such as Linux's `chronyd` or `systemd-timesyncd` service).
5. Trim `links` (maximum 40) or party commands if you see the size-limit warning.
6. If you removed `xali-vote-velocity` and Paper still shows old links, delete `plugins/XaliVote/proxy-settings.dat` or set `proxy.enabled: false`.

## Leaderboards and Placeholders

### Leaderboards Reset at the Wrong Time or Placeholders Return Blank

**Why this happens:**

- Right after midnight in `top.time-zone`, yesterday's board clears immediately and stays empty until new votes arrive.
- A blank `top.time-zone` uses the host machine's default time zone (often `UTC`), or `top.week-starts-on` (default `monday`) differs from what you want.
- `%xvote_votes_<period>%` and offline `%xvote_votes%` fetch in the background the first time they are requested, returning `""` briefly before showing cached results (refreshed every 30s).
- Votes counted on other servers show up on Paper's leaderboard at the next `top.refresh` interval (default `1m`).

**How to fix it:** Set `top` directly in `plugins/XaliVote/config.yml` and run `/vote reload`:

**File:** `plugins/XaliVote/config.yml`
```yaml
top:
  size: 10
  per-page: 10
  refresh: "30s"                 # Minimum 5s (shorter values clamp up to 5s)
  time-zone: "America/New_York"
  week-starts-on: "sunday"
```

## Database and Menus

### Database Startup Error or Ignored Config Keys

**Why this happens:**

- `database.type` is set to `mysql` on a MariaDB server (MariaDB 11 requires `mariadb`).
- Old joined-word camelCase keys (`tablePrefix`, `useSsl`, `poolSize`) are ignored and fall back to defaults.
- `database.table-prefix` contains symbols other than letters, digits, and underscores.

**How to fix it:** Use `type: mariadb` (for MariaDB) and hyphenated lowercase kebab-case keys, then restart the server:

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

### Warnings About Old XaliMenu Files

**Why this happens:** Earlier versions of XaliVote placed menus inside `plugins/XaliMenu/menus/` (`vote.conf` and `votetop.conf`). Current versions keep default menus in `plugins/XaliVote/menus/` under `xalivote:vote` and `xalivote:top`.

**How to fix it:**

1. Update `menu` in `plugins/XaliVote/config.yml` to use the namespaced menu IDs:

   **File:** `plugins/XaliVote/config.yml`
   ```yaml
   menu:
     enabled: true
     name: "xalivote:vote"
     top: "xalivote:top"
     write-menus: true
   ```

2. Delete the old `plugins/XaliMenu/menus/vote.conf` and `plugins/XaliMenu/menus/votetop.conf` files.
3. Run `/vote reload` (or `/vote admin menus reset` to restore the default menus).
