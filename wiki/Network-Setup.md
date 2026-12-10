# Network Setup

On Velocity networks, XaliVote coordinates counts, offline queues, vote parties, and vote links using two mechanisms:

1. A shared MariaDB or MySQL database (`<prefix>votes`, `<prefix>vote_counts`, `<prefix>vote_log`, `<prefix>vote_party`).
2. HMAC-SHA256-signed plugin messages on channel `xalivote:main` between Velocity and Paper/Folia servers.

## Velocity synchronization

### Automatic secret discovery

XaliVote signs and verifies `xalivote:main` frames with Velocity's existing modern forwarding secret:

* **Velocity** reads `VELOCITY_FORWARDING_SECRET` from the environment, or falls back to the file set by `forwarding-secret-file` in `velocity.toml` (default: `forwarding.secret`).
* **Paper / Folia** reads `proxies.velocity.enabled` and `proxies.velocity.secret` from `config/paper-global.yml` once at startup and logs `Velocity forwarding found`.

If `proxy.enabled: false` on Paper, that server uses its own local `links`, `server-links`, and `party` settings. If `proxy.enabled: false` on Velocity (or the secret cannot be read), Velocity sends no frames and executes `party.commands` on its own console.

### Master settings sync (`links`, `server-links`, `party`)

When `proxy.enabled: true` on both Velocity and Paper:

* Velocity's `plugins/xalivote/config.yml` is the master source for `links` (up to 40 valid `http`/`https` links), `server-links`, and `party`.
* On `ServerPostConnectEvent`, Velocity sends a signed `Settings` frame to the backend server (debounced to once per 5 seconds per server) and updates the player's Server Links if `server-links.enabled: true`.
* `/xalivotev reload` pushes updated settings immediately to every backend server with at least one connected player.
* Backend servers persist the latest settings to `plugins/XaliVote/proxy-settings.dat`, preserving them across restarts before any player joins.
* Local-only per server: `database`, `rewards.yml`, `messages.yml`, `webhook`, `top`, and `menu`.

> [!NOTE]
> Plugin messages require an active player connection. An empty backend server receives `xalivote:main` updates as soon as a player joins. Database counts and queued votes remain accurate regardless.

### Vote party relay

All nodes share one `<prefix>vote_party` counter row:

1. The node (Velocity or Paper) that records the completing vote atomically claims party number `N` in SQL and runs `party.once` locally.
2. That node sends a signed `Message.Party(N)` frame on `xalivote:main`:
   * If Velocity triggered the party, Velocity does not run `party.commands` on its own console; it sends `Message.Party(N)` to every backend server with online players.
   * If a Paper server triggered the party, it runs `party.commands` for its own online players and sends `Message.Party(N)` to Velocity, which verifies the signature and relays it to every other server with online players.
3. Each receiving Paper server deduplicates party `N` (last 128 numbers tracked in memory) and runs `party.commands` for its online players.

---

## Choosing where NuVotifier receives votes

`xalivote:main` syncs settings and party alerts only—it does not forward raw NuVotifier votes. Raw votes travel through the shared database. Because both `xali-vote-velocity` and `xali-vote-paper` handle `VotifierEvent`, only one tier should receive each vote from NuVotifier.

### Option A: NuVotifier on Velocity + rewardless proxy (recommended)

1. Point vote sites at NuVotifier on Velocity with forwarding disabled (`forwarding.method: none` in NuVotifier's Velocity config).
2. Point Velocity and all Paper servers at the same MariaDB or MySQL database.
3. Keep Velocity's `plugins/xalivote/rewards.yml` and any lobby servers' `rewards.yml` empty (`commands: []`, `vouchers: {}`).
4. Configure gameplay rewards in each gameplay server's `plugins/XaliVote/rewards.yml`.

**File:** `plugins/xalivote/rewards.yml` (Velocity and lobby — rewardless)
```yaml
basic-vote:
  every: 1
  after: 1
  commands: []
  vouchers: {}
  exclude: []
```

**File:** `plugins/XaliVote/rewards.yml` (Survival — rewarding)
```yaml
basic-vote:
  every: 1
  after: 1
  commands:
    - "eco give {player} 250"
    - "give {player} diamond 1"
  vouchers: {}
  exclude:
    - milestone
milestone:
  every: 5
  after: 5
  commands:
    - "eco give {player} 1000"
  vouchers:
    vote-crate: 1
  exclude: []
```

**Vote flow:**

1. Velocity receives the vote, increments `<prefix>vote_counts`, writes `<prefix>vote_log`, advances `<prefix>vote_party` (broadcasting any triggered party), and—because its `rewards.yml` is empty—queues the vote into `<prefix>votes`.
2. Lobbies with empty `rewards.yml` leave `<prefix>votes` untouched when the player joins.
3. When the player joins or switches to Survival, Paper claims all pending votes atomically (oldest first) and executes Survival's `rewards.yml`.

> [!NOTE]
> Under Option A, if a player is already online on Survival when Velocity receives their vote, the vote stays in `<prefix>votes` and is delivered the next time they join or switch to a rewarding server.

### Option B: NuVotifier on a specific Paper server (instant online rewards)

Use this layout when online players on one main gameplay server must receive rewards immediately without rejoining:

1. Point vote sites (or NuVotifier forwarding) at that Paper server, and ensure Velocity's XaliVote does not also receive the same `VotifierEvent` (for example, omit `xali-vote-velocity` when Velocity's NuVotifier forwards votes, or run NuVotifier directly on the Paper server).
2. Share the MariaDB/MySQL database across Paper servers to keep leaderboards and vote parties synchronized.

> [!WARNING]
> Never let NuVotifier fire `VotifierEvent` on both Velocity (with `xali-vote-velocity`) and a Paper server (with `xali-vote-paper`) for the same vote. Both nodes will count the vote and double `<prefix>vote_counts`, `<prefix>vote_log`, and `<prefix>vote_party`.

---

## Shared database configuration

All nodes must use the same `database.type`, `database.table-prefix`, and `database.mysql` target:

**File:** `plugins/XaliVote/config.yml` (and **`plugins/xalivote/config.yml`**)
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

SQLite stores data in local per-server files and cannot be shared across nodes. Use `mariadb` for MariaDB and `mysql` for MySQL.

---

## Wire protocol (`xalivote:main`)

Frames are sealed with `SignedFrames`. Velocity marks all `xalivote:main` messages `handled()` so clients never see them and forged client packets are dropped.

| Property | Value |
|---|---|
| Channel | `xalivote:main` |
| Max frame size | `30,000` bytes (under Bukkit's 32,766-byte limit) |
| Max clock skew | `60,000` ms (60 seconds); skewed frames are rejected |
| Envelope | `32-byte HMAC-SHA256` + `byte version (1)` + `long timestampMillis` + `byte type` + payload |
| Type `0` (`Settings`) | Proxy → Server: `int linkCount` (max `40`), `linkCount` × (`UTF name`, `UTF url`, `UTF description`), `boolean serverLinks.enabled`, `UTF serverLinks.prefix`, `boolean party.enabled`, `int party.votes`, `stringList party.commands`, `stringList party.once`. |
| Type `1` (`Party`) | Bidirectional: `long partyNumber`. Proxy relays verified backend-originated party frames to all other servers with connected players. |

---

## XaliStaff proxy integration

When XaliStaff (`0.2.0+`) is installed on Velocity alongside `xali-vote-velocity`, XaliVote registers automatically:

* **Channel `vote-spy`** (display name `Votes`, permission `xalivote.admin`): Streams live votes (`Vote #<total> <player> via <service>`) and vote parties (`Vote party #<number> started (<votes> votes)`) to subscribed staff (`fallbackToChat = false`).
* **Module values**: Exposes `{votes-total}`, `{votes-pending}`, `{votes-party}`, and `{votes-parties}` for `modules.yml` from a non-blocking 15-second TTL cache refreshed immediately on live votes and parties. See [Placeholders](Placeholders#xalistaff-values-velocity).
