# Configuration

XaliVote writes YAML configuration files with their defaults on first start and **never rewrites an existing file**, preserving your comments and formatting. Any key added in a newer version falls back to its default value until you add it manually. To generate a fresh file containing every current key, rename the existing file and run `/vote reload` (or `/xalivotev reload` on Velocity).

## Files Overview

### Paper / Folia (`plugins/XaliVote/`)

| File | Purpose |
|---|---|
| `config.yml` | Database, HTTP webhook, vote links, Server Links, vote party, leaderboard (`top`), XaliMenu (`menu`), and Velocity (`proxy`) settings. |
| `rewards.yml` | Cumulative and milestone reward rules (`after`, `every`, `commands`, `vouchers`, `exclude`). |
| `messages.yml` | Player-facing chat templates, headings, period labels, and command responses (kebab-case keys). |
| `vote.db` | Local SQLite database file (when `database.type: sqlite`). |
| `proxy-settings.dat` | Binary cache of the last `links`, `server-links`, and `party` settings received from Velocity. Managed by the plugin; delete to clear cached proxy settings. |
| `menus/vote.conf`, `menus/top.conf` | Shipped XaliMenu definitions written when missing (`menu.write-menus: true`). Never overwritten unless you run `/vote admin menus reset`. |

### Velocity (`plugins/xalivote/`)

| File | Purpose |
|---|---|
| `config.yml` | Same schema as Paper's `config.yml`. `links`, `server-links`, and `party` are synced to backend servers when `proxy.enabled: true`. `webhook`, `top`, and `menu` are unused on Velocity. |
| `rewards.yml` | Same schema as Paper's `rewards.yml`. Only proxy console commands run here; `vouchers` are ignored on Velocity with a startup warning. Leave empty (`commands: []`) if backend Paper servers should dispense rewards. |
| `vote.db` | Local SQLite file when `database.type: sqlite` (not recommended for multi-server networks). |

---

## `config.yml`

Every key is validated on startup and during `/vote reload`. Invalid values (such as an unknown time zone or out-of-range port) abort the reload without altering active settings.

### Database (`database`)

| Key | Default | Description |
|---|---|---|
| `database.type` | `sqlite` | `sqlite`, `mariadb`, or `mysql` (case-insensitive). Always use `mariadb` for MariaDB servers. |
| `database.table-prefix` | `xalivote_` | Prefix prepended to all four table names. Must match `[A-Za-z0-9_]*`. Changing it requires a restart and creates new tables. |
| `database.sqlite.filename` | `vote.db` | SQLite file name inside the plugin data directory. |
| `database.mysql.host` | `localhost` | Database server hostname or IP address. |
| `database.mysql.port` | `3306` | Database server port. |
| `database.mysql.database` | `vote` | Database/schema name. |
| `database.mysql.username` | `root` | Database user name. |
| `database.mysql.password` | `""` | Database password. |
| `database.mysql.use-ssl` | `false` | Enables SSL (`sslMode=verify-full` for MariaDB, `useSSL=true` for MySQL). |
| `database.mysql.pool-size` | `4` | Maximum HikariCP connection pool size. |

> [!NOTE]
> Older XaliVote configurations used camelCase database keys (`tablePrefix`, `useSsl`, `poolSize`). Update them to kebab-case (`table-prefix`, `use-ssl`, `pool-size`), as unknown keys are ignored and would silently revert to defaults.

### HTTP Webhook (`webhook`) — Paper Only

| Key | Default | Description |
|---|---|---|
| `webhook.enabled` | `false` | Enables the embedded Ktor HTTP server accepting `POST /vote` requests. |
| `webhook.port` | `8192` | Port to bind on `0.0.0.0` (`1`–`65535`). NuVotifier also defaults to `8192`; choose a different free port or the webhook will fail to bind and turn itself off. |
| `webhook.secret` | `""` | Shared secret required on every request. **Mandatory when `webhook.enabled: true`**: if empty or blank, the webhook refuses to start and rejects all requests. |

### Vote Links (`links` and `server-links`)

| Key | Default | Description |
|---|---|---|
| `links` | `[]` | List of vote sites. Each entry accepts `name` (required), `url` (required, must be `http://` or `https://` with a non-blank host), and `description` (optional, default `""`). Invalid entries are skipped and logged. Up to 40 links are synced over Velocity. |
| `server-links.enabled` | `false` | Publishes valid vote links to Minecraft's pause-menu **Server Links** screen. |
| `server-links.prefix` | `"Vote: "` | Prefix prepended to each link's `name` in the Server Links screen. Supports color codes and MiniMessage. |

Example:

```yaml
links:
  - name: "Minecraft Servers"
    url: "https://example.com/vote"
    description: "Vote once every 24 hours"
  - name: "Top Servers"
    url: "https://top.example.org/vote"

server-links:
  enabled: true
  prefix: "Vote: "
```

### Vote Party (`party`)

| Key | Default | Description |
|---|---|---|
| `party.enabled` | `false` | Enables counting votes toward vote parties. |
| `party.votes` | `25` | Number of votes required to trigger a party (minimum `1`). |
| `party.commands` | `[]` | Console commands executed once for each online player when a party fires. Supports `{player}`, `{party}`, and `{votes}`. |
| `party.once` | `[]` | Console commands executed once on the node that triggered the party. Supports `{party}` and `{votes}`. |

### Leaderboards (`top`) — Paper Only

| Key | Default | Description |
|---|---|---|
| `top.size` | `10` | Number of ranked voters cached in memory for `/vote top`, XaliMenu, and `%xvote_top_...%` (`1`–`100`). |
| `top.per-page` | `10` | Entries displayed per page in chat `/vote top` (minimum `1`). |
| `top.refresh` | `1m` | How often the in-memory leaderboard, party progress, and online totals re-query the database (duration string such as `30s`, `1m`, `5m`; minimum effective interval `5s`). Also refreshes automatically at calendar midnight and 2 seconds after any local vote. |
| `top.time-zone` | `""` | IANA time zone ID for calendar periods (`day`, `week`, `month`, `year`), e.g. `Europe/Paris` or `America/New_York`. Empty uses the server's JVM default time zone. |
| `top.week-starts-on` | `monday` | First day of a calendar week (`monday`, `tuesday`, `wednesday`, `thursday`, `friday`, `saturday`, or `sunday`). `monday` follows ISO 8601. |

### XaliMenu Integration (`menu`) — Paper Only

| Key | Default | Description |
|---|---|---|
| `menu.enabled` | `true` | Opens XaliMenu GUIs for `/vote` and `/vote top` when XaliMenu is installed. Falls back to chat lists if disabled or if XaliMenu is absent. |
| `menu.name` | `xalivote:vote` | Menu ID opened by `/vote` and `/vote menu` (shipped `xalivote:vote` or a custom menu name in `plugins/XaliMenu/menus`). |
| `menu.top` | `xalivote:top` | Menu ID opened by `/vote top` (without a period or page number). |
| `menu.write-menus` | `true` | Writes missing shipped menus (`vote.conf`, `top.conf`) into `plugins/XaliVote/menus` on startup and reload. Existing files are never overwritten. |

### Velocity Synchronization (`proxy`)

| Key | Default | Description |
|---|---|---|
| `proxy.enabled` | `true` | On **Paper**: accepts shared `links`, `server-links`, and `party` settings and party triggers from Velocity (requires modern Velocity forwarding in `config/paper-global.yml`). On **Velocity**: shares settings and relays vote parties to backend servers. |

---

## `rewards.yml`

`rewards.yml` is a YAML map of named reward entries. Each entry evaluates against the player's 1-indexed all-time vote count (`n`).

| Key | Default | Description |
|---|---|---|
| `after` | `1` | First all-time vote number on which this rule can fire. |
| `every` | `1` | Firing interval from `after` onward: fires when `n >= after` and `(n - after) % every == 0`. Values below `1` are treated as `1`. |
| `commands` | `[]` | Console commands to execute. `{player}` is replaced with the voting player's name. |
| `vouchers` | `{}` | Map of `<voucher-id>: <amount>` for [XaliRedeem](https://github.com/Xalitoria/xali-redeem). Paper only; IDs must match `[a-z0-9_-]+`; amounts `<= 0` are ignored. |
| `exclude` | `[]` | List of other rule names. If any listed rule also fires on the same vote, this rule is suppressed. |

Default file written on first start (contains no commands so nothing runs until you configure it):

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

See [Rewards and Parties](Rewards-and-Parties) for complete configuration recipes.

---

## `messages.yml` — Paper Only

`messages.yml` controls every player-facing message on Paper. Keys are written in **kebab-case**. Legacy `&` codes, hex gradients (`{#a0a>}...{#fff<}`), and MiniMessage tags (including `<click:run_command:'...'>`) all work. Setting any structural line (such as `links-footer`, `top-yours`, `top-footer`, or `party-footer`) to `""` omits that line cleanly.

> [!NOTE]
> Player names and untrusted strings are inserted verbatim via `SafeFiller` and are never parsed as MiniMessage or color formatting. For the full placeholder list per template, see [Placeholders](Placeholders#internal-message-placeholders-messagesyml).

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

### Example: Clickable Pagination in `top-footer`

Because `top-*` templates share `PageMeta` placeholders and `{command}`, you can add clickable page navigation directly in `messages.yml`:

```yaml
top-yours: "&7Your rank: &d#{position} &7with &f{votes|number} &7{votes|plural:vote,votes}"
top-footer: "<click:run_command:'/{command} {previous_page}'>&d« Prev</click> &7Page &f{current_page}&7/&f{last_page} <click:run_command:'/{command} {next_page}'>&dNext »</click>"
```
