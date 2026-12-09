# Troubleshooting

## NuVotifier Votes Are Not Triggering

1. **Confirm NuVotifier loaded before XaliVote**: Check startup logs for `Votifier` (Paper) or `nuvotifier` (Velocity) and confirm XaliVote enabled without database or config errors.
2. **Verify NuVotifier port and token/key**: Test with NuVotifier's `/testvote <player> test` command or a vote list tester. If NuVotifier itself logs nothing, check your firewall (default TCP port `8192`) and NuVotifier's `config.yml` host/port/tokens.
3. **Check for HTTP webhook port collision**: Both NuVotifier and XaliVote's `webhook.port` default to `8192`. If `webhook.enabled: true` on Paper, change `webhook.port` to a different unused port (such as `8193`); otherwise the webhook logs `The webhook could not listen on port 8192` and disables itself.
4. **Check username validation**: XaliVote ignores votes whose username does not match `^[.*+~!-]?[A-Za-z0-9_]{3,24}$` (logging `Ignored a vote from <service> for a name no player can have`). Test with a valid 3–24 character Minecraft name.

## HTTP Webhook Returns 401 or Refuses to Start

* **`webhook.secret` is empty**: The webhook refuses to start if `webhook.secret` is empty or blank, and fails closed with `401 Unauthorized` if cleared at runtime. Set a non-blank secret and run `/vote reload`.
* **Header or JSON mismatch**: Send the secret via `Authorization: Bearer <secret>`, `X-Webhook-Secret: <secret>`, or the JSON `"secret"` field. If you pass both a header and a non-empty JSON `"secret"`, both must match `webhook.secret`.
* **`400 Bad Request` / `413 Payload Too Large`**: Ensure `username` and `serviceName` are non-blank strings (`username` <= 32 chars, `serviceName` <= 64 chars, `address` <= 128 chars) and total payload size is under 16 KiB.

## Offline Votes Are Not Delivering on Join

1. **Check `rewards.yml` on the server the player joined**:
   * The default `rewards.yml` created on first start has **empty** `commands: []` and `vouchers: {}`. A node with no configured commands or vouchers is treated as a **rewardless node**—it leaves pending rows in `<prefix>votes` untouched so another server can dispense them.
   * Add at least one command or voucher to `rewards.yml` on the gameplay server and run `/vote reload`.
2. **Verify shared database settings**: If Velocity (or another server) queued the offline vote, both nodes must point to the **same** MariaDB/MySQL database and use the **same** `database.table-prefix`. Using SQLite keeps separate `vote.db` files on each server.
3. **Check XaliRedeem voucher warnings**: If a reward only configures `vouchers` and XaliRedeem is not installed (or the voucher ID contains uppercase letters or characters outside `[a-z0-9_-]+`), the voucher command resolves to nothing. Check startup logs for `rewards.yml gives vouchers in ...` or `Voucher '<id>' ... is not a name XaliRedeem can have`.

## Velocity Synchronization Is Not Working

1. **Verify modern Velocity forwarding**:
   * On **Paper**, `config/paper-global.yml` must have `proxies.velocity.enabled: true` and the matching `secret`. Paper reads this **once at startup**, so changing `paper-global.yml` requires a full server restart (not `/vote reload`). Look for `Velocity forwarding found` in Paper's startup log.
   * On **Velocity**, ensure `VELOCITY_FORWARDING_SECRET` or `forwarding-secret-file` (`forwarding.secret`) exists and matches Paper's secret byte-for-byte. Look for `Sharing the links and the party with the servers on xalivote:main` in Velocity's startup log.
2. **Check `proxy.enabled`**: Must be `true` on both Velocity and Paper.
3. **An empty server will not sync yet**: Plugin messages on `xalivote:main` ride a player connection. If a backend server has zero players online during `/xalivotev reload`, it receives the new settings as soon as the next player connects (cached afterward in `plugins/XaliVote/proxy-settings.dat`).
4. **Check system clock sync (NTP)**: Signed frames reject timestamps skewed by more than **60 seconds** (`MAX_SKEW_MILLIS = 60_000`). If your Velocity host and Paper host clocks differ by more than a minute, every frame is silently dropped. Enable NTP (`chronyd` / `systemd-timesyncd`) on all hosts.
5. **Settings frame too large**: `xalivote:main` enforces a 30,000-byte maximum frame and caps synced `links` at 40 entries. If Velocity logs `The settings are too big to share with the servers`, shorten your `links` or `party` command lists.
6. **Stale cached settings after removing proxy plugin**: If you stopped using XaliVote on Velocity, delete `plugins/XaliVote/proxy-settings.dat` on Paper or set `proxy.enabled: false`.

## Duplicate Votes or Double Vote Party Counts Across Proxy + Backend

This happens when **NuVotifier** delivers the same vote to **both** Velocity (`xali-vote-velocity`) and a backend Paper server (`xali-vote-paper`):

* Both plugins listen to `VotifierEvent` and increment `<prefix>vote_counts`, `<prefix>vote_log`, and `<prefix>vote_party`.
* **Fix**: Choose one tier to receive NuVotifier votes. In the standard Velocity setup, disable NuVotifier's proxy-to-backend vote forwarding (`forwarding.method: none` in NuVotifier on Velocity), leave Velocity's `rewards.yml` empty so Velocity queues votes to the shared MariaDB/MySQL database, and let Paper servers claim pending votes on join. See [Network Setup](Network-Setup#choosing-where-nuvotifier-receives-votes).

## Leaderboard Timezone, Midnight Boundaries, or Empty Placeholders

* **Calendar tops appear empty right after midnight**: `Board` wraps each calendar leaderboard in a `Snapshot(window, entries)`. Once midnight passes in `top.time-zone`, yesterday's snapshot expires immediately (`Snapshot.at()` returns empty) until the scheduled midnight refresh (`nextBoundary + 1s`) finishes—and remains empty until someone votes in the new day/week/month/year.
* **Wrong day or week boundary**: Verify `top.time-zone` is a valid IANA time zone ID (such as `America/New_York` or `Europe/Paris`; blank uses the server's JVM time zone) and check `top.week-starts-on` (default `monday`, ISO 8601). Note that DST transitions produce 23-hour or 25-hour calendar days by design.
* **`%xvote_votes_<period>%` or offline `%xvote_votes%` is blank on first display**: Because PlaceholderAPI queries never block on SQL, the first lookup kicks off an asynchronous database query and returns `""` until the query completes. Subsequent lookups return the cached value (refreshed every 30 seconds while queried).
* **Cross-server votes take a moment to appear in `/vote top`**: Votes recorded on another server appear in Paper's in-memory `Board` on the next `top.refresh` cycle (default `1m`). Lower `top.refresh` (minimum effective interval `5s`) if you want faster cross-server leaderboard updates.

## Database Errors on Startup

* **MariaDB failing with `INFORMATION_SCHEMA` error**: Change `database.type` from `mysql` to `mariadb`. MariaDB requires the MariaDB JDBC driver (`org.mariadb.jdbc.Driver`).
* **Database settings ignored after upgrading**: Old versions used camelCase keys (`tablePrefix`, `useSsl`, `poolSize`). Rename them to `table-prefix`, `use-ssl`, and `pool-size`.
* **Invalid table prefix**: `database.table-prefix` may only contain ASCII letters, digits, and underscores (`[A-Za-z0-9_]*`).

## XaliMenu Legacy Menu Warnings

Earlier versions of XaliVote wrote `vote.conf` and `votetop.conf` directly into `plugins/XaliMenu/menus/`. Current versions store shipped menus in `plugins/XaliVote/menus/` under namespace `xalivote` (`xalivote:vote` and `xalivote:top`).

If startup logs warn about leftover `plugins/XaliMenu/menus/vote.conf` or `votetop.conf` files:

1. Update `menu.name: xalivote:vote` and `menu.top: xalivote:top` in `plugins/XaliVote/config.yml`.
2. Delete the old `vote.conf` / `votetop.conf` files from `plugins/XaliMenu/menus/` (especially if the warning notes old `layout`/`legend` syntax that newer XaliMenu versions no longer draw).
3. Run `/vote reload` (or `/vote admin menus reset` to restore the shipped `vote` and `top` menus).
