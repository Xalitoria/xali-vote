# Network Setup

On a Velocity network, XaliVote keeps vote counts, offline queues, vote parties, and vote links in sync in two ways:

1. One shared MariaDB or MySQL database (storing queued votes, all-time totals, vote history, and the vote party counter).
2. Signed plugin messages on channel `xalivote:main` between Velocity and your backend Paper/Folia servers.

## Velocity Synchronization

### Automatic Secret Discovery

XaliVote automatically signs and verifies messages on `xalivote:main` using Velocity's existing modern forwarding secret:

- **Velocity** checks the `VELOCITY_FORWARDING_SECRET` environment variable first, then reads `forwarding-secret-file` from `velocity.toml` (default `forwarding.secret`).
- **Paper / Folia** reads `proxies.velocity.enabled` and `proxies.velocity.secret` from `config/paper-global.yml` once at startup and logs `Velocity forwarding found`.

If `proxy.enabled: false` on Paper, that server uses its own local `links`, `server-links`, and `party` settings. If `proxy.enabled: false` on Velocity (or the forwarding secret is missing), Velocity sends no sync messages and runs `party.commands` on its own console instead.

### Master Settings Sync (`links`, `server-links`, `party`)

When `proxy.enabled: true` on both Velocity and Paper:

- Velocity's `plugins/xalivote/config.yml` acts as the master copy for `links` (up to 40 valid `http`/`https` links), `server-links`, and `party`.
- When a player connects to a backend server, Velocity sends signed settings to that server (at most once every 5 seconds per server). If `server-links.enabled: true`, Velocity also updates the player's pause-menu Server Links. If `server-links.enabled: false`, Velocity actively **clears all Server Links** on every backend connect — including links set by Paper or other plugins.
- Running `/xalivotev reload` pushes fresh settings right away to every backend server with at least one online player. It does **not** push updated Server Links to already-online players; they see the new links the next time they connect or switch servers.
- Backend servers save the latest proxy settings to `plugins/XaliVote/proxy-settings.dat`, keeping them ready after a restart even before anyone joins.
- Local-only per server: `database`, `rewards.yml`, `messages.yml`, `webhook`, `top`, and `menu`.

> [!NOTE]
> Plugin messages need at least one online player on the target server to travel. An empty backend server receives updated settings the moment a player joins. Database vote counts and queued offline rewards stay accurate either way.

### Vote Party Relay

All servers and Velocity share one vote party counter in the database:

1. Whichever node (Velocity or Paper) receives the vote that hits the party target claims party number `N` safely in the database and runs `party.once` locally.
2. That node broadcasts a signed party message on `xalivote:main`:
   - If Velocity triggered the party, Velocity does not run `party.commands` on its own console; it forwards the party notice to every backend server with online players.
   - If a Paper server triggered the party, it runs `party.commands` for its own online players and notifies Velocity. Velocity verifies the signature and forwards the notice to every other server with online players.
3. Each receiving Paper server checks that party number `N` has not already run locally (tracking the last 128 parties in memory) and runs `party.commands` for its online players.

## Choosing Where NuVotifier Receives Votes

The `xalivote:main` channel syncs settings and vote party alerts — it does not forward individual votes. Individual votes travel through your shared database. Because both the Velocity and Paper jars listen to NuVotifier, only **one** tier should receive each vote.

### Option A: NuVotifier on Velocity + Rewardless Proxy (Recommended)

1. Point your voting sites at NuVotifier on Velocity and turn off NuVotifier forwarding (`forwarding.method: none` in NuVotifier's Velocity config).
2. Point Velocity and all backend Paper servers at the same MariaDB or MySQL database.
3. Keep Velocity's `plugins/xalivote/rewards.yml` and any lobby servers' `rewards.yml` empty (`commands: []`, `vouchers: {}`).
4. Add your gameplay rewards to each gameplay server's `plugins/XaliVote/rewards.yml`.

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

**How a vote flows:**

1. Velocity receives the vote, updates the player's vote count and vote log, advances the vote party (relaying any triggered party), and queues the vote because its own `rewards.yml` is empty.
2. Lobbies with empty `rewards.yml` leave queued votes alone when the player joins.
3. When the player joins or switches to Survival, Survival claims every waiting vote oldest-first and gives their rewards.

> [!NOTE]
> Under Option A, if a player is already playing on Survival when Velocity receives their vote, the vote waits safely in the queue and delivers the next time they join or switch to a rewarding server.

### Option B: NuVotifier on One Paper Server (Instant Online Rewards)

Pick this layout if online players on one main gameplay server need rewards the second they vote without rejoining:

1. Point voting sites (or NuVotifier forwarding) at that Paper server, and make sure Velocity's XaliVote does not also receive the same vote. For example, leave `xali-vote-velocity` uninstalled if Velocity's NuVotifier forwards votes, or send votes straight to the Paper server.
2. Share the same MariaDB or MySQL database across your Paper servers so leaderboards and vote parties stay in sync.

> [!WARNING]
> Never let NuVotifier deliver the same vote to both `xali-vote-velocity` and `xali-vote-paper`. Both plugins will count it, doubling player vote counts, leaderboard logs, and vote party progress.

## Shared Database Configuration

Every server and Velocity must share the exact same `database.type`, `database.table-prefix`, and `database.mysql` settings:

**File:** `plugins/XaliVote/config.yml` (and `plugins/xalivote/config.yml`)
```yaml
database:
  type: mariadb
  table-prefix: xalivote_
  mysql:
    host: 10.0.0.10
    port: 3306
    database: vote
    username: xalivote
    password: "strong-password"
    use-ssl: false
    pool-size: 4
```

SQLite only saves to a local file on one server and cannot be shared across a network. Always use `mariadb` for MariaDB and `mysql` for MySQL.

## Relay Security (`xalivote:main`)

Messages between Velocity and Paper use **v2 signed frames** on channel `xalivote:main`:

- **HMAC-SHA256 + channel binding:** Every message is signed using Velocity's modern forwarding secret and bound to `xalivote:main` (channel binding), so messages from other channels cannot be reused.
- **Single-use replay protection:** Each message carries a timestamp and a random nonce (a one-time random number). Messages older than **60 seconds** or reused nonces are rejected automatically.
- **Client blocking:** Velocity intercepts `xalivote:main` so Minecraft clients never see internal traffic and cannot forge fake settings or vote parties.
- **Size and link limits:** Synced settings stay under 30,000 bytes and hold up to 40 vote links, plus `server-links` and `party` rules.

## XaliStaff Proxy Integration

When XaliStaff (`0.2.0+`) is installed on Velocity alongside `xali-vote-velocity`, XaliVote registers two features automatically:

- **Channel `vote-spy`** (permission `xalivote.admin`): Streams live votes (`Vote #<total> <player> via <service>`) and vote parties (`Vote party #<number> started (<votes> votes)`) to subscribed staff. It only fires when **Velocity's** own XaliVote processes the vote or triggers the party. It does **not** fire under Option B (NuVotifier on Paper) or when Velocity relays a Paper-triggered party.
- **Module values:** Provides `{votes-total}`, `{votes-pending}`, `{votes-party}`, and `{votes-parties}` for `modules.yml`, cached for 15 seconds. When Velocity processes a vote, `{votes-total}` updates right away and party values are marked stale to reload on the next read. `{votes-pending}` stays unchanged until the 15-second cache timer expires (and each live vote resets that 15-second timer for that player). Votes handled directly on Paper do not trigger immediate updates.

**File:** `plugins/xalistaff/modules.yml` (excerpt)
```yaml
format: "&7Votes: &a{votes-total} &8(&7Pending: &f{votes-pending}&7, Party: &e{votes-party}&8)"
```

See [Placeholders](Placeholders#xalistaff-values-velocity) for every XaliStaff placeholder.
