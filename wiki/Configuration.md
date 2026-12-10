# Configuration

XaliVote writes default YAML files on first start and never overwrites existing files, preserving comments and formatting. Keys introduced in newer versions fall back to their defaults until added manually. To generate a fresh file with all current keys, rename the existing file and run `/vote reload` (or `/xalivotev reload` on Velocity).

## Files

### Paper / Folia (`plugins/XaliVote/`)

| File | Purpose |
|---|---|
| `config.yml` | Database, HTTP webhook, vote links, Server Links, vote party, leaderboards (`top`), XaliMenu (`menu`), and Velocity (`proxy`) settings. |
| `rewards.yml` | Cumulative and milestone reward rules (`after`, `every`, `commands`, `vouchers`, `exclude`). |
| `messages.yml` | Player-facing chat templates, headings, period labels, and command responses (kebab-case keys). |
| `vote.db` | Local SQLite database when `database.type: sqlite`. |
| `proxy-settings.dat` | Binary cache of the latest `links`, `server-links`, and `party` settings from Velocity. Delete to clear cached proxy settings. |
| `menus/vote.conf`, `menus/top.conf` | Shipped XaliMenu definitions written when missing (`menu.write-menus: true`). Overwritten only via `/vote admin menus reset`. |

### Velocity (`plugins/xalivote/`)

| File | Purpose |
|---|---|
| `config.yml` | Same schema as Paper's `config.yml`. Syncs `links`, `server-links`, and `party` when `proxy.enabled: true`. `webhook`, `top`, and `menu` are unused. |
| `rewards.yml` | Same schema as Paper's `rewards.yml`. Only proxy console commands run; `vouchers` are ignored with a warning. Leave `commands: []` empty when backend Paper servers handle rewards. |
| `vote.db` | Local SQLite file when `database.type: sqlite` (not for multi-server networks). |

---

## Configuration examples

### Single-server setup (SQLite, vote links, vote party, HTTP webhook)

**File:** `plugins/XaliVote/config.yml`
```yaml
database:
  type: sqlite
  table-prefix: xalivote_
  sqlite:
    filename: vote.db

webhook:
  enabled: true
  port: 8193                              # Avoid 8192 if NuVotifier binds it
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
  votes: 25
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
  enabled: false
```

### Multi-server setup (MariaDB + Velocity)

Use the same database block on Velocity and every backend server. Manage `links`, `server-links`, and `party` on Velocity.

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

# links, server-links, and party are received from Velocity while proxy.enabled is true.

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

See [Network Setup](Network-Setup) for proxy forwarding, rewardless lobby configuration, and vote party relay details.

---

## `config.yml` reference

All keys are validated at startup and on `/vote reload`. Invalid values (unknown time zone, invalid port, bad table prefix) abort reload without changing active settings.

### Database (`database`)

| Key | Default | Description |
|---|---|---|
| `database.type` | `sqlite` | `sqlite`, `mariadb`, or `mysql` (case-insensitive). Use `mariadb` for MariaDB servers. |
| `database.table-prefix` | `xalivote_` | Prepended to all four table names. Must match `[A-Za-z0-9_]*`. Changing it requires a restart and creates new tables. |
| `database.sqlite.filename` | `vote.db` | SQLite filename inside the plugin data directory. |
| `database.mysql.host` | `localhost` | Database host or IP address. |
| `database.mysql.port` | `3306` | Database port. |
| `database.mysql.database` | `vote` | Database/schema name. |
| `database.mysql.username` | `root` | Database username. |
| `database.mysql.password` | `""` | Database password. |
| `database.mysql.use-ssl` | `false` | Enables SSL (`sslMode=verify-full` for MariaDB, `useSSL=true` for MySQL). |
| `database.mysql.pool-size` | `4` | Maximum HikariCP connection pool size. |

> [!NOTE]
> Older configs used camelCase database keys (`tablePrefix`, `useSsl`, `poolSize`). Rename them to kebab-case (`table-prefix`, `use-ssl`, `pool-size`); unknown keys are ignored and revert to defaults.

### HTTP webhook (`webhook`) — Paper only

| Key | Default | Description |
|---|---|---|
| `webhook.enabled` | `false` | Starts the embedded Ktor HTTP server for `POST /vote`. |
| `webhook.port` | `8192` | Port bound on `0.0.0.0` (`1`–`65535`). NuVotifier defaults to `8192`; choose another free port to avoid bind failure. |
| `webhook.secret` | `""` | Shared secret required on every request. Mandatory when `webhook.enabled: true`; if blank, the webhook refuses to start and rejects all requests. |

### Vote links (`links` and `server-links`)

| Key | Default | Description |
|---|---|---|
| `links` | `[]` | List of vote sites. Fields: `name` (required), `url` (required, `http://` or `https://` with non-blank host), `description` (optional, default `""`). Invalid entries are skipped and logged. Up to 40 links sync over Velocity. |
| `server-links.enabled` | `false` | Publishes valid vote links to Minecraft's pause-menu Server Links screen. |
| `server-links.prefix` | `"Vote: "` | Prefix added before each link `name` in Server Links. Supports color codes and MiniMessage. |

### Vote party (`party`)

| Key | Default | Description |
|---|---|---|
| `party.enabled` | `false` | Counts valid votes toward vote parties. |
| `party.votes` | `25` | Votes required per party (minimum `1`). |
| `party.commands` | `[]` | Console commands run once per online player when a party fires. Placeholders: `{player}`, `{party}`, `{votes}`. |
| `party.once` | `[]` | Console commands run once on the triggering node. Placeholders: `{party}`, `{votes}`. |

### Leaderboards (`top`) — Paper only

| Key | Default | Description |
|---|---|---|
| `top.size` | `10` | Ranked voters cached in memory for `/vote top`, XaliMenu, and `%xvote_top_...%` (`1`–`100`). |
| `top.per-page` | `10` | Entries per page in chat `/vote top` (minimum `1`). |
| `top.refresh` | `1m` | Refresh interval for leaderboards, party progress, and online totals (`30s`, `1m`, `5m`; minimum `5s`). Also refreshes at calendar midnight and 2 seconds after a local vote. |
| `top.time-zone` | `""` | IANA time zone ID for calendar periods (`day`, `week`, `month`, `year`), e.g. `Europe/Paris` or `America/New_York`. Empty uses the JVM default time zone. |
| `top.week-starts-on` | `monday` | First day of a calendar week (`monday`–`sunday`). `monday` follows ISO 8601. |

### XaliMenu integration (`menu`) — Paper only

| Key | Default | Description |
|---|---|---|
| `menu.enabled` | `true` | Opens XaliMenu GUIs for `/vote` and `/vote top` when XaliMenu is installed. Falls back to chat when disabled or absent. |
| `menu.name` | `xalivote:vote` | Menu ID for `/vote` and `/vote menu` (shipped `xalivote:vote` or a custom menu in `plugins/XaliMenu/menus`). |
| `menu.top` | `xalivote:top` | Menu ID for `/vote top` (without a period or page argument). |
| `menu.write-menus` | `true` | Writes missing shipped menus (`vote.conf`, `top.conf`) to `plugins/XaliVote/menus` on startup and reload. Never overwrites existing files. |

### Velocity synchronization (`proxy`)

| Key | Default | Description |
|---|---|---|
| `proxy.enabled` | `true` | On Paper: accepts `links`, `server-links`, `party`, and party triggers from Velocity (requires modern Velocity forwarding in `config/paper-global.yml`). On Velocity: shares settings and relays vote parties to backend servers. |

---

## `rewards.yml` reference

`rewards.yml` is a YAML map of named reward rules evaluated against each player's 1-indexed all-time vote total (`n`).

| Key | Default | Description |
|---|---|---|
| `after` | `1` | First all-time vote number where this rule can match. |
| `every` | `1` | Repeat interval from `after`: matches when `n >= after` and `(n - after) % every == 0`. Values `< 1` are treated as `1`. |
| `commands` | `[]` | Console commands to run. `{player}` is replaced with the voter's name. |
| `vouchers` | `{}` | Map of `<voucher-id>: <amount>` for [XaliRedeem](https://github.com/Xalitoria/xali-redeem). Paper only; IDs must match `[a-z0-9_-]+`; amounts `<= 0` are ignored. |
| `exclude` | `[]` | List of other rule names. If any listed rule also matches on the same vote, this rule is skipped. |

Default file written on first start (empty commands so nothing executes until configured):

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

See [Rewards and Parties](Rewards-and-Parties) for reward recipes and a stacking walkthrough.

---

## `messages.yml` reference — Paper only

`messages.yml` defines player-facing messages on Paper using kebab-case keys. Legacy `&` codes, hex gradients (`{#a0a>}...{#fff<}`), and MiniMessage tags (including `<click:run_command:'...'>`) are supported. Setting optional lines (`links-footer`, `top-yours`, `top-footer`, `party-footer`) to `""` omits them.

> [!NOTE]
> Untrusted values such as player names are inserted via `SafeFiller` and are never parsed as formatting or MiniMessage tags. See [Placeholders](Placeholders#internal-message-placeholders-messagesyml) for per-template variables.

| Key | Default |
|---|---|
| `links-header` | `{#a0a>}&lXALI{#fff<}&f&lVOTE &7> &dVote for the server, every site counts:` |
| `link-line` | `&7» &d{name}` |
| `link-description` | ` &7- {description}` |
| `link-hover` | `&7Click to open &f{url}` |
| `links-footer` | `""` |
| `no-links` | `There is nowhere to vote yet.` |
| `link-opened` | `&aOpen it here: &f{url}` |
| `top-header` | `{#a0a>}&lXALI{#fff<}&f&lVOTE &7> &dTop voters` |
| `top-header-period` | `{#a0a>}&lXALI{#fff<}&f&lVOTE &7> &dTop voters, {period}` |
| `period-day` | `today` |
| `period-week` | `this week` |
| `period-month` | `this month` |
| `period-year` | `this year` |
| `period-rolling-day` | `in the last 24 hours` |
| `period-rolling-week` | `in the last 7 days` |
| `period-rolling-month` | `in the last 30 days` |
| `period-rolling-year` | `in the last 365 days` |
| `period-all` | `of all time` |
| `top-line` | `&d#{position} &f{name} &7- {votes\|number} {votes\|plural:vote,votes}` |
| `top-empty` | `Nobody has voted yet.` |
| `top-yours` | `""` |
| `top-footer` | `""` |
| `votes` | `&f{name} &7has voted &f{votes\|number} &7{votes\|plural:time,times}.` |
| `party-header` | `{#a0a>}&lXALI{#fff<}&f&lVOTE &7> &dVote party` |
| `party-progress` | `&7{progress\|number} of {votes\|number} votes counted, &f{remaining\|number} &7to go. Parties so far: &f{parties\|number}.` |
| `party-footer` | `""` |
| `party-off` | `There is no vote party on this server.` |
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

### Clickable pagination in `top-footer`

**File:** `plugins/XaliVote/messages.yml`
```yaml
top-yours: "&7Your rank: &d#{position} &7with &f{votes|number} &7{votes|plural:vote,votes}"
top-footer: "<click:run_command:'/{command} {previous_page}'>&d« Prev</click> &7Page &f{current_page}&7/&f{last_page} <click:run_command:'/{command} {next_page}'>&dNext »</click>"
```
