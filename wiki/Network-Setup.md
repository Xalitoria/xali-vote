# Network Setup

On a Velocity network, XaliVote keeps vote counts, offline queues, vote parties, and vote links unified across all servers using two components:

1. A **shared MariaDB or MySQL database** (`<prefix>votes`, `<prefix>vote_counts`, `<prefix>vote_log`, `<prefix>vote_party`).
2. **HMAC-SHA256-signed plugin messages** over channel `xalivote:main` between Velocity and Paper/Folia servers.

## How Velocity Synchronization Works

### Automatic Secret Discovery

XaliVote reuses Velocity's existing **modern forwarding secret** so no extra key configuration is required:

* **Velocity** reads the `VELOCITY_FORWARDING_SECRET` environment variable; if unset, it reads the file named by `forwarding-secret-file` in `velocity.toml` (default: `forwarding.secret`).
* **Paper/Folia** reads `proxies.velocity.enabled` and `proxies.velocity.secret` from `config/paper-global.yml` **once at startup**. When present and `proxy.enabled: true`, the log prints `Velocity forwarding found`.

If `proxy.enabled: false` on a Paper server, that server ignores Velocity and uses its own `config.yml` `links`, `server-links`, and `party`. If `proxy.enabled: false` on Velocity (or the forwarding secret cannot be read), Velocity sends nothing to backend servers and executes `party.commands` on its own console instead.

### Master Settings Sync (`links`, `server-links`, `party`)

When `proxy.enabled: true` on both Velocity and Paper:

* Velocity's `plugins/xalivote/config.yml` is the **master** for `links` (up to 40 valid `http`/`https` links), `server-links`, and `party`.
* Whenever a player connects to a backend server (`ServerPostConnectEvent`), Velocity sends a signed `Settings` frame to that server (debounced to at most once every **5 seconds** per server) and updates the player's Server Links screen if `server-links.enabled: true`.
* Running `/xalivotev reload` on Velocity immediately pushes the updated settings to every backend server that currently has at least one connected player.
* Backend Paper servers persist the last received settings to `plugins/XaliVote/proxy-settings.dat`, so restarts retain the proxy's links and party configuration even before the first player joins.
* Settings that remain **local per server**: `database`, `rewards.yml`, `messages.yml`, `webhook`, `top`, and `menu`.

> [!NOTE]
> Because Minecraft plugin messages travel over an active player connection, an empty backend server neither sends nor receives `xalivote:main` frames until a player connects. Database counts and pending vote queues remain accurate regardless.

### Vote Party Relay

Every node connected to the shared MariaDB/MySQL database increments the same `<prefix>vote_party` row:

1. Whichever node (Velocity or a Paper server) records the vote that completes a party atomically claims party number `N` in SQL and runs `party.once` locally.
2. That node emits a signed `Message.Party(N)` frame on `xalivote:main`:
   * If Velocity triggered the party, Velocity does **not** run `party.commands` on its own console (when its relay is active, `partyPlayers()` returns empty); instead, it sends `Message.Party(N)` to every backend server with online players.
   * If a Paper server triggered the party, it runs `party.commands` for its own online players and sends `Message.Party(N)` to Velocity, which verifies the signature and forwards the frame to every other backend server with online players.
3. Each receiving Paper server deduplicates party number `N` (tracking the last 128 party numbers) and runs `party.commands` for its online players.

---

## Choosing Where NuVotifier Receives Votes

XaliVote's `xalivote:main` channel syncs **settings and party triggers**—it does **not** forward raw NuVotifier votes. Instead, raw votes are stored and claimed through the **shared database**. Both `vote/velocity` and `vote/paper` listen for `VotifierEvent` whenever NuVotifier delivers a vote to them, so **only one tier should receive each vote from NuVotifier**.

### Pattern A: NuVotifier on Velocity + Rewardless Proxy (Recommended for Networks)

1. Point voting sites at **NuVotifier on Velocity** with NuVotifier forwarding disabled (set `forwarding.method: none` in NuVotifier's Velocity config).
2. Point Velocity and all Paper servers at the **same MariaDB/MySQL database**.
3. Leave Velocity's `plugins/xalivote/rewards.yml` **empty** (`commands: []`, `vouchers: {}`).
4. Configure your gameplay rewards in each rewarding backend server's `plugins/XaliVote/rewards.yml` (leave non-rewarding lobbies with empty `rewards.yml` too).

**How votes flow:**
* Velocity receives the vote from NuVotifier, increments `<prefix>vote_counts`, writes `<prefix>vote_log`, advances `<prefix>vote_party` (broadcasting any triggered party to all Paper servers), and—because Velocity has no rewards configured—**always queues the vote into `<prefix>votes`** without stealing it.
* Lobbies with empty `rewards.yml` leave `<prefix>votes` untouched when the player connects.
* When the player joins (or switches into) a rewarding Paper gameplay server, Paper's `JoinListener` atomically claims all pending votes from `<prefix>votes` and runs that server's `rewards.yml` commands and XaliRedeem vouchers.

> [!NOTE]
> Under Pattern A, if a player is *already* online on a Paper gameplay server when Velocity receives their vote, the vote is queued in `<prefix>votes` and dispensed the next time they join or switch to a rewarding server.

### Pattern B: NuVotifier on a Specific Paper Server (Instant Online Rewards)

If you want online players on a specific gameplay server (such as a single Survival server behind Velocity) to receive rewards immediately without rejoining:

1. Point voting sites (or NuVotifier proxy forwarding) at that **Paper server**, and do **not** let Velocity's XaliVote also receive the same `VotifierEvent` (for example, do not install `xali-vote-velocity` on Velocity if NuVotifier on Velocity forwards votes to Paper, or run NuVotifier directly on the Paper server).
2. Share the MariaDB/MySQL database across Paper servers so leaderboards (`%xvote_...%`) and vote parties stay synchronized across the network.

> [!WARNING]
> Never let NuVotifier fire `VotifierEvent` on **both** Velocity (with `xali-vote-velocity`) and a Paper server (with `xali-vote-paper`) for the same vote. Both plugins would increment `<prefix>vote_counts`, append `<prefix>vote_log`, and increment `<prefix>vote_party`, doubling every vote and party counter.

---

## Shared Database Configuration

Every server and the proxy must use the same `database.type`, `database.table-prefix`, and `database.mysql` target:

```yaml
database:
  type: mariadb
  table-prefix: xalivote_
  mysql:
    host: 10.0.0.10
    port: 3306
    database: xalivote
    username: xalivote
    password: "strong-password"
    use-ssl: false
    pool-size: 4
```

* With SQLite, each server writes to its own local `vote.db` file and cannot share vote totals, offline queues, or vote party progress.
* Use `mariadb` for MariaDB servers and `mysql` for MySQL servers.

---

## Wire Protocol (`xalivote:main`)

All frames on `xalivote:main` are sealed using `SignedFrames` from `com.xalitoria:link`. Velocity intercepts and marks every `xalivote:main` message `handled()` so clients never see it and forged client messages are dropped immediately.

| Property | Value |
|---|---|
| **Channel** | `xalivote:main` |
| **Max frame size** | `30,000` bytes (under Bukkit's 32,766-byte limit) |
| **Max clock skew** | `60,000` ms (60 seconds); older or future-skewed frames are rejected |
| **Envelope** | `32-byte HMAC-SHA256` + `byte version (1)` + `long timestampMillis` + `byte type` + payload |
| **Type `0` (`Settings`)** | Proxy → Server: `int linkCount` (max `40`), `linkCount` × (`UTF name`, `UTF url`, `UTF description`), `boolean serverLinks.enabled`, `UTF serverLinks.prefix`, `boolean party.enabled`, `int party.votes`, `stringList party.commands`, `stringList party.once`. |
| **Type `1` (`Party`)** | Bidirectional: `long partyNumber`. Proxy relays verified backend-originated party frames to all other servers with connected players. |

---

## XaliStaff Proxy Integration

When [XaliStaff](https://github.com/Xalitoria/xali-staff) (`0.2.0+`) is installed on the Velocity proxy alongside `xali-vote-velocity`, XaliVote automatically hooks into it:

* **Channel `vote-spy`** (display name `Votes`, permission `xalivote.admin`): Streams live vote notifications (`Vote #<total> <player> via <service>`) and vote party triggers (`Vote party #<number> started (<votes> votes)`) to staff subscribed to the channel (`fallbackToChat = false`).
* **Staff values for `modules.yml`**: Exposes `{votes-total}`, `{votes-pending}`, `{votes-party}`, and `{votes-parties}` from a non-blocking 15-second TTL cache that updates immediately when votes or parties arrive. See [Placeholders](Placeholders#xalistaff-values-velocity).
