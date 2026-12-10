# Configuration

XaliVote writes default YAML files on first start and **never overwrites your edits**. Any new keys added in future updates automatically use built-in defaults until you add them. To see a clean copy of the latest defaults, rename your existing file and run `/vote reload` (or `/xalivotev reload` on Velocity).

## Configuration Files

### Paper / Folia (`plugins/XaliVote/`)

| File | Purpose |
|---|---|
| `config.yml` | Database, HTTP webhook, vote links, Server Links, vote party, leaderboards (`top`), XaliMenu (`menu`), and Velocity (`proxy`) settings. |
| `rewards.yml` | Cumulative and milestone reward rules (`after`, `every`, `commands`, `vouchers`, `exclude`). |
| `messages.yml` | Chat messages, headers, period labels, and command responses (kebab-case keys). |
| `vote.db` | Local SQLite database when `database.type: sqlite`. |
| `proxy-settings.dat` | Saved copy of the latest `links`, `server-links`, and `party` settings sent by Velocity. Delete to clear cached proxy settings. |
| `menus/vote.conf`, `menus/top.conf` | Default XaliMenu files written when missing (`menu.write-menus: true`). Replaced only by `/vote admin menus reset`. |

### Velocity (`plugins/xalivote/`)

| File | Purpose |
|---|---|
| `config.yml` | Same layout as Paper's `config.yml`. Syncs `links`, `server-links`, and `party` when `proxy.enabled: true`. `webhook`, `top`, and `menu` are ignored on Velocity. |
| `rewards.yml` | Same layout as Paper's `rewards.yml`. Runs proxy console commands only (`vouchers` are ignored with a warning because XaliRedeem is Paper-only). If `rewards.yml` has **only** voucher rules (no `commands`), Velocity treats itself as rewardless and leaves votes queued until a server with XaliRedeem claims them. If a rule has both `commands` and `vouchers`, the command still runs and only the voucher is skipped. |
| `vote.db` | Local SQLite file when `database.type: sqlite` (not for multi-server networks). |

## Starter Configurations

See [Network Setup](Network-Setup) for proxy forwarding, rewardless lobby queuing, and vote party relay details.

### Single Server

SQLite storage, vote links, Server Links, vote party, and Paper's HTTP webhook:

**File:** `plugins/XaliVote/config.yml`
```yaml
database:
  type: sqlite
  table-prefix: xalivote_
  sqlite:
    filename: vote.db

webhook:
  enabled: true
  host: "127.0.0.1"              # Listen on localhost behind a reverse proxy (default 0.0.0.0)
  port: 8193                     # Avoid 8192 if NuVotifier uses it
  secret: "replace-with-a-long-random-secret"

links:
  - name: "Minecraft Servers"
    url: "https://example.com/vote"
    description: "Vote once every 24 hours"
  - name: "Top Servers"
    url: "https://top.example.org/vote"

server-links:
  enabled: true
  prefix: "Vote: "

party:
  enabled: true
  votes: 25                      # Fire a vote party every 25 votes
  commands:
    - "eco give {player} 500"
    - "give {player} diamond 2"
  once:
    - "say Vote party #{party}! Everyone online received a gift ({votes} votes)."

top:
  size: 10
  per-page: 10
  refresh: "1m"
  time-zone: "America/New_York"
  week-starts-on: "monday"

menu:
  enabled: true
  name: "xalivote:vote"
  top: "xalivote:top"
  write-menus: true

proxy:
  enabled: false                 # Standalone server
```

### Multi-Server Network

Use the same `database` block on Velocity and every backend server. Manage `links`, `server-links`, and `party` once on Velocity:

**File:** `plugins/xalivote/config.yml` (Velocity)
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

links:
  - name: "Minecraft Servers"
    url: "https://example.com/vote"
    description: "Vote once every 24 hours"
  - name: "Top Servers"
    url: "https://top.example.org/vote"

server-links:
  enabled: true
  prefix: "Vote: "

party:
  enabled: true
  votes: 50
  commands:
    - "eco give {player} 1000"
    - "give {player} diamond 3"
  once:
    - "alert Vote party #{party} started ({votes} votes)"

proxy:
  enabled: true
```

**File:** `plugins/XaliVote/config.yml` (Backend Paper / Folia)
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

webhook:
  enabled: false

# links, server-links, and party come from Velocity while proxy.enabled is true.

top:
  size: 10
  per-page: 10
  refresh: "30s"
  time-zone: "Europe/Paris"
  week-starts-on: "monday"

menu:
  enabled: true
  name: "xalivote:vote"
  top: "xalivote:top"
  write-menus: true

proxy:
  enabled: true
```

## Main Config Reference

Settings in `config.yml` are checked on startup and on `/vote reload`. Invalid values stop a reload safely without touching your running settings.

### Database (`database`)

Changing any `database.*` setting requires a **full server or proxy restart** (`/vote reload` does not reconnect the database).

| Key | Default | Description |
|---|---|---|
| `database.type` | `sqlite` | `sqlite`, `mariadb`, or `mysql`. Always use `mariadb` for MariaDB servers. |
| `database.table-prefix` | `xalivote_` | Prefix added to all four table names (letters, digits, and underscores only). |
| `database.sqlite.filename` | `vote.db` | SQLite filename inside the plugin folder. |
| `database.mysql.host` | `localhost` | Database host or IP address. |
| `database.mysql.port` | `3306` | Database port. |
| `database.mysql.database` | `vote` | Database name. |
| `database.mysql.username` | `root` | Database username. |
| `database.mysql.password` | `""` | Database password. |
| `database.mysql.use-ssl` | `false` | Encrypts database connections with TLS/SSL. |
| `database.mysql.pool-size` | `4` | Maximum simultaneous database connections. |

> [!NOTE]
> Older configs used joined-word camelCase keys (`tablePrefix`, `useSsl`, `poolSize`). Rename them to hyphenated lowercase kebab-case keys (`table-prefix`, `use-ssl`, `pool-size`), because unknown keys are ignored and fall back to defaults.

### HTTP Webhook (`webhook`) — Paper Only

| Key | Default | Description |
|---|---|---|
| `webhook.enabled` | `false` | Starts the built-in HTTP server for `POST /vote`. |
| `webhook.host` | `"0.0.0.0"` | Address the webhook listens on (must not be blank). Set to `"127.0.0.1"` when running behind a reverse proxy like Nginx or Caddy. |
| `webhook.port` | `8192` | Port to listen on (`1`–`65535`). NuVotifier also defaults to `8192`, so pick a different port (like `8193`) if NuVotifier uses `8192`. |
| `webhook.secret` | `""` | Shared secret required on every request. If left blank, XaliVote never starts the HTTP server (callers get connection refused, not `401 Unauthorized`). |

### Vote Links (`links` and `server-links`)

| Key | Default | Description |
|---|---|---|
| `links` | `[]` | List of vote sites. Each entry has `name` (required), `url` (required `http://` or `https://` address), and `description` (optional). Invalid entries are skipped with a warning. Up to 40 links sync over Velocity. |
| `server-links.enabled` | `false` | Adds your valid vote links to Minecraft's pause-menu Server Links screen. On Velocity, setting this to `false` actively **clears all Server Links** on every backend connect (including links set by Paper or other plugins). |
| `server-links.prefix` | `"Vote: "` | Text shown before each link `name` in Server Links. Supports color codes and MiniMessage. |

### Vote Party (`party`)

| Key | Default | Description |
|---|---|---|
| `party.enabled` | `false` | Counts valid votes toward vote parties. |
| `party.votes` | `25` | Votes required to trigger a party (minimum `1`). |
| `party.commands` | `[]` | Console commands run once for each online player when a party fires. Placeholders: `{player}`, `{party}`, `{votes}`. |
| `party.once` | `[]` | Console commands run once on the server or proxy that triggered the party. Placeholders: `{party}`, `{votes}`. |

### Leaderboards (`top`) — Paper Only

| Key | Default | Description |
|---|---|---|
| `top.size` | `10` | How many ranked voters stay cached in memory for `/vote top`, XaliMenu, and `%xvote_top_...%` (`1`–`100`). |
| `top.per-page` | `10` | Entries per page in `/vote top` (`>= 1`). |
| `top.refresh` | `1m` | How often leaderboards, party progress, and online totals refresh (`30s`, `1m`, `5m`). Values shorter than `5s` are silently clamped up to `5s` instead of failing validation. Also refreshes right after midnight and shortly after a local vote. |
| `top.time-zone` | `""` | Time zone for daily, weekly, monthly, and yearly resets (like `Europe/Paris` or `America/New_York`). Blank uses the server's system time zone. |
| `top.week-starts-on` | `monday` | First day of a calendar week (`monday` through `sunday`). |

### XaliMenu Integration (`menu`) — Paper Only

| Key | Default | Description |
|---|---|---|
| `menu.enabled` | `true` | Opens [XaliMenu](https://wiki.xalitoria.com/xali-menu/) GUIs for `/vote` and `/vote top` when XaliMenu is installed. Falls back to chat when disabled or missing. |
| `menu.name` | `xalivote:vote` | Menu ID opened by `/vote` and `/vote menu`. |
| `menu.top` | `xalivote:top` | Menu ID opened by `/vote top` (without a period or page number). |
| `menu.write-menus` | `true` | Writes missing default menus (`vote.conf`, `top.conf`) into `plugins/XaliVote/menus/` on startup and reload. Never overwrites existing files. |

### Velocity Sync (`proxy`)

| Key | Default | Description |
|---|---|---|
| `proxy.enabled` | `true` | On Paper: receives `links`, `server-links`, `party`, and vote party triggers from Velocity (requires modern Velocity forwarding in `config/paper-global.yml`). On Velocity: shares those settings and relays vote parties to backend servers. |

## Rewards File Reference (`rewards.yml`)

`rewards.yml` is a map of named reward rules at the top level of the file. Each rule is checked against the player's 1-based all-time vote total (`n`):

| Key | Default | Description |
|---|---|---|
| `after` | `1` | First vote number where this rule can match. |
| `every` | `1` | How often it repeats starting from `after` (values under `1` count as `1`). |
| `commands` | `[]` | Console commands to run. `{player}` is replaced with the voter's username. |
| `vouchers` | `{}` | Map of `<voucher-id>: <amount>` for [XaliRedeem](https://wiki.xalitoria.com/xali-redeem/) (Paper only; lowercase letters, digits, `_`, `-`; amounts `<= 0` are ignored). |
| `exclude` | `[]` | Other rule names that override this one. If any listed rule also matches on the same vote, this rule is skipped. |

Default file generated on first start (empty commands so nothing executes until you add rewards):

**File:** `plugins/XaliVote/rewards.yml`
```yaml
basic-vote:
  every: 1
  after: 1
  commands: []
  vouchers: {}
  exclude:
    - milestone
milestone:
  every: 5
  after: 10
  commands: []
  vouchers: {}
  exclude: []
```

See [Rewards and Parties](Rewards-and-Parties) for complete reward recipes and a vote-by-vote walkthrough.

## Messages File Reference (`messages.yml`) — Paper Only

`messages.yml` controls every chat message on Paper using kebab-case keys. You can use legacy `&` codes, hex gradients (`{#a0a>}...{#fff<}`), and MiniMessage tags like `<click:run_command:'...'>`. Set optional lines (`links-footer`, `top-yours`, `top-footer`, `party-footer`) to `""` to hide them.

> [!NOTE]
> Player names and untrusted text are escaped automatically so players cannot inject colors or click actions. See [Placeholders](Placeholders#internal-message-placeholders) for every variable available in each message.

### Vote Links Messages

| Key | Default |
|---|---|
| `links-header` | `{#a0a>}&lXALI{#fff<}&f&lVOTE &7> &dVote for the server, every site counts:` |
| `link-line` | `&7» &d{name}` |
| `link-description` | ` &7- {description}` |
| `link-hover` | `&7Click to open &f{url}` |
| `links-footer` | `""` |
| `no-links` | `There is nowhere to vote yet.` |
| `link-opened` | `&aOpen it here: &f{url}` |

### Leaderboard and Period Messages

| Key | Default |
|---|---|
| `top-header` | `{#a0a>}&lXALI{#fff<}&f&lVOTE &7> &dTop voters` |
| `top-header-period` | `{#a0a>}&lXALI{#fff<}&f&lVOTE &7> &dTop voters, {period}` |
| `top-line` | `&d#{position} &f{name} &7- {votes\|number} {votes\|plural:vote,votes}` |
| `top-empty` | `Nobody has voted yet.` |
| `top-yours` | `""` |
| `top-footer` | `""` |
| `period-day` / `period-week` / `period-month` / `period-year` | `today`, `this week`, `this month`, `this year` |
| `period-rolling-day` / `period-rolling-week` / `period-rolling-month` / `period-rolling-year` | `in the last 24 hours`, `in the last 7 days`, `in the last 30 days`, `in the last 365 days` |
| `period-all` | `of all time` |

### Vote Stats and Vote Party Messages

| Key | Default |
|---|---|
| `votes` | `&f{name} &7has voted &f{votes\|number} &7{votes\|plural:time,times}.` |
| `party-header` | `{#a0a>}&lXALI{#fff<}&f&lVOTE &7> &dVote party` |
| `party-progress` | `&7{progress\|number} of {votes\|number} votes counted, &f{remaining\|number} &7to go. Parties so far: &f{parties\|number}.` |
| `party-footer` | `""` |
| `party-off` | `There is no vote party on this server.` |

### Menus, Admin, and Error Messages

| Key | Default |
|---|---|
| `no-menu` | `There is no menu, so here is the list instead.` |
| `menus-reset` | `Reset to the shipped version: {menus}. A file that was there is kept beside it as .conf.bak.` |
| `menus-current` | `Nothing to reset: that is already the shipped version.` |
| `menus-unknown` | `There is no menu {name}. The menus: {menus}.` |
| `menus-unavailable` | `The menus are not turned on, or XaliMenu is not installed.` |
| `not-player` | `You must be a player to use this command.` |
| `unknown-player` | `{name} has never voted.` |
| `unknown-period` | `Unknown period: {period}` |
| `database-failed` | `Could not read the votes; see the console.` |
| `reloaded` | `Configuration reloaded: {links\|number} {links\|plural:link,links}, party {party}, proxy {proxy}.` |
| `reload-failed` | `The configuration was not reloaded: {error}` |

### Clickable Pagination Example

Add clickable page buttons and your own rank at the bottom of `/vote top`:

**File:** `plugins/XaliVote/messages.yml` (excerpt)
```yaml
top-yours: "&7Your rank: &d#{position} &7with &f{votes|number} &7{votes|plural:vote,votes}"
top-footer: "<click:run_command:'/{command} {previous_page}'>&d« Prev</click> &7Page &f{current_page}&7/&f{last_page} <click:run_command:'/{command} {next_page}'>&dNext »</click>"
```
