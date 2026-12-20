# XaliVote

**XaliVote** saves NuVotifier votes and runs reward commands on Paper, Folia, and Velocity. Online players get their rewards right away; offline players get them when they next join. Every configured number of votes triggers a server-wide [vote party](#vote-party).

Players can view vote links or open a menu with `/vote`, and check the [top voters](#placeholders) through commands, menus, or placeholders. Behind Velocity, the proxy plugin [shares its settings](#behind-velocity) and coordinates vote parties across all servers.

**AI assistance:** We use AI to help write code, tests, and docs. A human carefully reviews and tests everything before release.

> [!WARNING]
> **0.x.x versions can break things:** This project is still on a `0.x.x` version and in active development. Configs, commands, APIs, and saved data can change or break between updates, so always back up your server and check the release notes or recent commits before updating.

## Contents

- [Installation](#installation): [Requirements](#requirements), [Modules](#modules),
  [Building and installing](#building-and-installing), [Removal](#removal)
- [Configuration](#configuration): [Files](#files), [config.yml](#configyml), [rewards.yml](#rewardsyml),
  [messages.yml](#messagesyml)
- [Usage](#usage): [Commands](#commands), [Vote links](#vote-links), [Vote party](#vote-party), [Placeholders](#placeholders),
  [Working with other plugins](#working-with-other-plugins), [Behind Velocity](#behind-velocity), [Webhook](#webhook)
- [Development](#development)
- [See also](#see-also)
- [External resources](#external-resources)
- [License](#license)

## Installation

### Requirements

| Software | Needed | Purpose |
|---|---|---|
| Paper or Folia 26.x | Yes | The Minecraft server (Java 25; the jar declares `api-version: 1.21` for compatibility). |
| Velocity 4 | For a network | Optional proxy plugin to share vote links, vote parties, and XaliStaff stats across servers (Java 25). |
| NuVotifier | Yes | Receives the votes. Loads before XaliVote. |
| XaliMenu | No | The vote menus and `xalivote:` [catalogs and action](#xalimenu). Enabled by `menu.enabled` (on by default); requires PlaceholderAPI as well. |
| PlaceholderAPI | No | The [`%xvote_...%` placeholders](#placeholders), read by menus and XaliRedeem's `placeholder` conditions. |
| XaliRedeem | No | Gives vouchers from `vouchers` in `rewards.yml`, see [XaliRedeem](#xaliredeem). |
| [XaliStaff](../staff/README.md) | No | Declares the `vote-spy` channel (`xalivote.admin`), streams live votes and vote parties across the network, and supplies `{votes-total}`, `{votes-pending}`, `{votes-party}`, and `{votes-parties}` to `modules.yml` on Velocity, see [XaliStaff](#xalistaff). |

### Modules

| Module | Description |
|---|---|
| `vote/paper` | The Paper plugin, `xali-vote-<version>-paper.jar`: the vote and join listeners, the webhook (Ktor), `/vote`, the Server Links, and the hooks for XaliMenu, XaliRedeem and PlaceholderAPI. Supports Folia. |
| `vote/velocity` | The Velocity plugin, `xali-vote-<version>-velocity.jar`. The same vote rules on the proxy, and the [link with the servers](#behind-velocity); no webhook, no commands for players. |
| `vote/common` | What both share: the reward rules, the vote flow, the party counter, the database (Exposed), the configuration classes and the signed message format. No platform API. |

### Building and installing

```console
user $ ./gradlew :vote:paper:shadowJar :vote:velocity:shadowJar
```

The jars are written to `build/libs/vote/` as `xali-vote-<version>-paper.jar` and `xali-vote-<version>-velocity.jar`.
Copy the Paper jar into a server's `plugins` folder, or the Velocity jar into the proxy's. The libraries are downloaded
when the plugin loads, so the server or proxy needs internet access once.

For a dev server, `./gradlew :vote:paper:runServer` and `:vote:velocity:runProxy` start one in `vote/paper/run` and
`vote/velocity/run` with the plugin installed (`installPlugin` only installs).

The `paper { }` and `velocity { }` blocks in `vote/build.gradle.kts` come from the [Gradle plugin](../xali-gradle/README.md).
It writes the descriptors, and a loader for each platform that downloads the `api(...)` libraries when the plugin loads.
The Velocity plugin is `mc.xalitoria.vote.velocity.XaliVote`, created by the generated loader once its libraries are in.

### Removal

Delete the jar. `plugins/XaliVote/` (`plugins/xalivote/` on Velocity) and the tables `<prefix>votes`, `<prefix>vote_counts`, `<prefix>vote_log`
and `<prefix>vote_party` stay; delete them to forget the votes. `plugins/XaliVote/menus` stays, and so does any menu of your own in `plugins/XaliMenu/menus`.

## Configuration

### Files

| File | Holds |
|---|---|
| `plugins/XaliVote/config.yml` | The database, the webhook, the links, the party, the menus and the proxy link. |
| `plugins/XaliVote/rewards.yml` | The rewards. |
| `plugins/XaliVote/messages.yml` | What the commands say (Paper). |
| `plugins/XaliVote/vote.db` | The data, with `database.type: sqlite`. |
| `plugins/XaliVote/proxy-settings.dat` | The settings the proxy shared last (Paper, behind Velocity). It is written by the plugin; delete it to forget them. |

On Velocity, the same files — except `messages.yml` and `proxy-settings.dat` — live in `plugins/xalivote/`.

A YAML file the plugin writes (the configuration, the language, the rewards; on the proxy too) is written with its defaults when it is missing and
**never rewritten after**, so your comments and layout stay. A setting or message that a later version adds takes its default
until you add it yourself; to get a fresh file with everything in it, rename yours and reload.

### config.yml

| Key | Default | Meaning |
|---|---|---|
| `database.type` | `sqlite` | `sqlite`, `mariadb` or `mysql`. Use `mariadb` for MariaDB: it has its own driver. |
| `database.table-prefix` | `xalivote_` | Prepended to every table name: letters, digits and underscores. |
| `database.sqlite.filename` | `vote.db` | The SQLite file. |
| `database.mysql` | | `host`, `port`, `database`, `username`, `password`, `use-ssl` and `pool-size`. |
| `webhook.enabled` | `false` | Accept votes over HTTP as well, see [Webhook](#webhook). |
| `webhook.host` | `0.0.0.0` | Address the webhook binds to. Set `127.0.0.1` when a reverse proxy sits in front on the same host. |
| `webhook.port` | `8192` | The port the webhook listens on. NuVotifier listens on 8192 too unless it was told otherwise, so choose another one; if the port is taken the webhook is switched off and the log says so. |
| `webhook.secret` | empty | Shared secret the sender must give. Required when `webhook.enabled` is true: if it is empty or blank, the webhook refuses to start. |
| `links` | none | The places to vote, a list of `name`, `url` and an optional `description`, see [Vote links](#vote-links). |
| `server-links.enabled` | `false` | Also put the links in the game's Server Links screen. |
| `server-links.prefix` | `Vote: ` | Put in front of each name there. |
| `party.enabled` | `false` | Hold a [vote party](#vote-party). |
| `party.votes` | `25` | How many votes make one. |
| `party.commands` | none | Console commands run for every player who is online. |
| `party.once` | none | Console commands run once. |
| `top.size` | `10` | How many top voters are kept for the command, the menu and the placeholders. |
| `top.per-page` | `10` | Lines per page of `/vote top` in chat. |
| `top.refresh` | `1m` | How often they are read from the database again, which is how votes counted elsewhere show up. |
| `top.time-zone` | *(empty)* | The clock the calendar periods of the top follow, a time zone such as `Europe/Paris`. Empty is the server's own. See [Periods](#periods). |
| `top.week-starts-on` | `monday` | The first day of a calendar week: `monday` (ISO 8601, the week number calendars show), `sunday`... |
| `menu.enabled` | `true` | Use XaliMenu for `/vote` when it is installed. |
| `menu.name` | `xalivote:vote` | The menu `/vote` opens: an id, or the name of a menu of your own in `plugins/XaliMenu/menus`. |
| `menu.top` | `xalivote:top` | The menu of the top voters. |
| `menu.write-menus` | `true` | Write the shipped menus that are missing from `plugins/XaliVote/menus`, at start and reload. A file that is there is never changed. |
| `proxy.enabled` | `true` | Behind Velocity, use the proxy plugin's links and party; on the proxy, tell the servers. See [Behind Velocity](#behind-velocity). |

If the database cannot be reached, the plugin logs the error and disables itself.

> [!NOTE]
> The `database` section uses the same `DatabaseConfig` format as other Xali plugins (see [util](../util/README.md)). Older configs used `tablePrefix`, `useSsl`, and `poolSize`; rename them to `table-prefix`, `use-ssl`, and `pool-size` so they are not ignored. `database.serverName` was never read and has been removed.

### rewards.yml

Each entry has a name and says when it fires, for the player's all-time vote number *n* (1 for the first vote):

| Key | Default | Meaning |
|---|---|---|
| `after` | `1` | The first vote number the entry fires on. |
| `every` | `1` | Fires on every *every*-th vote from `after` on: when *n* >= `after` and (*n* - `after`) is a multiple of `every`. Below 1 counts as 1. |
| `commands` | none | Console commands. `{player}` is replaced with the player's name. |
| `vouchers` | none | Vouchers of [XaliRedeem](#xaliredeem) to give: the id of each, with how many. Paper only. |
| `exclude` | none | Names of other entries. The entry does not fire when one of them fires on the same vote. |

**File** `plugins/XaliVote/rewards.yml`

```yaml
basic-vote:
  every: 1
  exclude: [milestone]    # a milestone vote gets the milestone instead
  commands:
    - "give {player} diamond 1"
milestone:
  after: 10
  every: 5                # votes 10, 15, 20, ...
  commands:
    - "give {player} diamond 16"
```

The defaults written on the first start hold these two entries without commands.

### messages.yml

`messages.yml` holds everything `/vote` prints (`links-header`, `link-line`, `link-description`, `link-hover`, `links-footer`, `top-header`, `top-header-period`, `top-line`, `top-empty`, `top-yours`, `top-footer`, `votes`, `party-header`, `party-progress`, `party-footer`, and more). Colors, hex, and MiniMessage work, and any key left empty (`""`) is skipped. Every template in a group shares its placeholders:

- **Top voters (`top-*`):**
  - Header, footer, and empty lines: `{period}`, `{period_key}`, `{previous_page}`, `{current_page}`, `{next_page}`, `{last_page}`, `{per_page}`, `{elements}`, `{label}`, `{command}` (supports clickable page buttons like `<click:run_command:'/{command} {next_page}'>>></click>`).
  - Entry and your-rank lines (`top-line`, `top-yours`): also include `{position}`, `{name}`, `{player}`, `{votes}`.
- **Stats (`votes`):** `{name}`, `{player}`, `{votes}`, `{position}`, `{day}`, `{week}`, `{month}`, `{year}`, `{rolling_day}`..`{rolling_year}`, `{label}`, `{command}`.
- **Party (`party-*`):** `{progress}`, `{votes}`, `{remaining}`, `{parties}`, `{label}`, `{command}`.
- **Links (`links-*`, `link-*`):** `{count}`, `{name}`, `{url}`, `{description}`, `{label}`, `{command}`.

Player names and vote site names are shown as plain text, never parsed as formatting.

## Usage

### Commands

`/xalivote`, also `/vote`, `/xvote`, `/votes` and `/xvotes`, on Paper.

| Command | Permission | Does |
|---|---|---|
| `/vote` | `xalivote.use` | Opens the vote menu, or lists the [links](#vote-links) in chat when there is no menu. |
| `/vote links` | `xalivote.use` | The links in chat; click one to open it. |
| `/vote menu` | `xalivote.use` | Opens the menu; lists the links and says so when there is none. |
| `/vote top [page]` | `xalivote.use` | Opens the menu of the top voters (of all time) when no page is given, or lists them paged in chat. |
| `/vote top <period> [page]` | `xalivote.use` | Lists the top voters of a [period](#periods) paged in chat: `day`, `week`, `month`, `year`, `rolling_day`, `rolling_week`, `rolling_month`, `rolling_year` or `all`. |
| `/vote party` | `xalivote.use` | How far the [party](#vote-party) is. |
| `/vote stats [player]` | `xalivote.use` | A player's votes in all; your own without a name. |
| `/vote admin menus reset [menu]` | `xalivote.admin` | Puts the shipped menu, or both, back, keeping your file as `<name>.conf.bak`. |
| `/vote reload` | `xalivote.admin` | Reloads `config.yml`, `rewards.yml`, and `messages.yml` (note: root-level command, unlike `/vote admin menus reset`). Invalid files change nothing and print the error. |

Everyone has `xalivote.use` unless a permission plugin takes it away; operators have `xalivote.admin`. On the proxy the only command is
`/xalivotev` (`xalivote.admin`): it says what is in force, and `/xalivotev reload` reads the files again and tells the servers.

### Vote links

`links` in `config.yml` lists the places to vote:

**File** `plugins/XaliVote/config.yml`

```yaml
links:
  - name: "Minecraft Servers"
    url: "https://example.com/vote"
    description: "Once a day"
  - name: "Top Servers"
    url: "https://top.example.org/vote"
server-links:
  enabled: true
```

Only an `http` or `https` address with a host counts, so a link cannot send a player to a `file:` or `javascript:` address; a link
without a name or with another address is left out, and the log says which. `/vote` shows them and a click opens one.

With `server-links.enabled` they are added to the game's own **Server Links** screen (the pause menu) as well, each named
`server-links.prefix` and its name. XaliVote removes only what it added, and a player sees a change the next time they join.

### Vote party

With `party.enabled`, every `party.votes` votes (from anyone, on any site) set off a party: `party.commands` run once for every
player who is online, and `party.once` run once.

**File** `plugins/XaliVote/config.yml`

```yaml
party:
  enabled: true
  votes: 50
  commands:
    - "give {player} diamond 2"
  once:
    - "say Vote party #{party}! Everyone gets a gift."
```

In `party.commands`, `{player}` is each online player's name, `{party}` is the party count, and `{votes}` is `party.votes`. Every vote counts toward the party, including votes for offline players. Because `<prefix>vote_party` increments atomically in the shared database, multiple servers count together and exactly one server triggers each party—even if two votes arrive at the same millisecond. Lowering `party.votes` below the current progress immediately triggers any overdue parties.

> [!NOTE]
> A party that is started by a vote counted on this server is run on this server. Behind Velocity it is [run on every server](#behind-velocity),
> which needs the servers to share one MariaDB or MySQL database: with a SQLite file each plugin counts for itself.

### Placeholders

PlaceholderAPI answers from memory (the votes of the players, and the top voters, read every `top.refresh`), never from the database.
The votes of a player who is not online are read in the background the first time they are asked for, and the placeholder is
empty until that is done; after that they come from memory, are read again when 30 seconds old while they keep being asked for, and
are dropped when nobody has asked for ten minutes.

| Placeholder | Is |
|---|---|
| `%xvote_votes%` | The player's votes in all, online or not. |
| `%xvote_votes_<period>%` | The player's votes in a [period](#periods): `%xvote_votes_week%`, `%xvote_votes_rolling_month%`. Read in the background like the votes of a player who is not online, so empty at first and up to 30 seconds behind. |
| `%xvote_position%`, `%xvote_position_<period>%` | The player's place among the top voters of all time, or of a period; empty when they are not among the `top.size` places kept. |
| `%xvote_top_name_<n>%`, `%xvote_top_votes_<n>%` | The player in place *n* (from 1) of the top voters, and their votes. Empty past the last. |
| `%xvote_top_<period>_name_<n>%`, `%xvote_top_<period>_votes_<n>%` | The same for a period: `%xvote_top_week_name_1%`, `%xvote_top_rolling_day_votes_3%`. |
| `%xvote_party_progress%` | Votes counted toward the next party. |
| `%xvote_party_needed%` | `party.votes`. |
| `%xvote_party_remaining%` | Votes still missing before the next party. |
| `%xvote_parties%` | How many vote parties have happened. |
| `%xvote_party_enabled%` | `true` or `false`. |
| `%xvote_links%` | How many vote links are configured. |

#### Periods

Every top is over one period of the server's clock, which is its time zone (or `top.time-zone`) and `top.week-starts-on`.

| Period | Is |
|---|---|
| `day`, `week`, `month`, `year` | The **calendar** day, week, month and year the server is in now: the 25th week or the year 2026. They start over at midnight, on the first day of the week, on the 1st and on January 1, and a day is 23 or 25 hours long where the clocks change. |
| `rolling_day`, `rolling_week`, `rolling_month`, `rolling_year` | The **rolling** last 24 hours, 7 days, 30 days and 365 days, ending now. |
| `all` | Every vote counted. |

Every vote counted is also written to `<prefix>vote_log` with the time it was counted (`at`, milliseconds since the epoch) and the service it came from, and a period's top is the votes of the log whose time is inside it: nothing is ever reset. The top of all time is read from the totals. The menu of the top voters, `/vote top` without a period, shows all time.

### Working with other plugins

#### XaliMenu

With XaliMenu (0.8.0 or newer) installed and `menu.enabled: true`, `/vote` opens the vote menu and `/vote top` opens the leaderboard menu:

- **Where files live:** Shipped menus sit in `plugins/XaliVote/menus` (`vote.conf` and `top.conf`) under XaliMenu's `xalivote` [namespace](../menu/README.md#namespaces): `xalivote:vote` and `xalivote:top`.
- **Never overwritten:** Missing menu files are written when `menu.write-menus` is `true`. Once a file exists, it is yours and updates never overwrite it — edit freely and run `/xmenu reload`.
- **Reset command:** Run `/vote admin menus reset [menu]` to restore the shipped version. Your old copy is backed up beside it as `<name>.conf.bak` (one backup per menu, replaced by the next reset or web editor save), and XaliMenu reloads it.
- **Web editor:** XaliMenu's web editor (0.10.0+) can edit and save these files while keeping their header comments.
- **Old files:** Earlier XaliVote versions wrote `vote.conf` and `votetop.conf` into XaliMenu's own folder. Those files are no longer used (logged on startup). Update any old config to use `xalivote:vote` / `xalivote:top` and delete the old files.

XaliVote registers three extensions in XaliMenu so any menu can use them:

| What | Name | Does |
|---|---|---|
| Catalog | `xalivote:links` | The links, one element each, with `{index}`, `{name}`, `{url}`, `{host}` and `{description}`. |
| Catalog | `xalivote:top` | The top voters, one element each, with `{position}`, `{name}`, `{votes}` and `{uuid}`. |
| Action | `xalivote:link`, `url = "{url}"` (optional `name = "{name}"`) | Sends the clickable vote link in chat (a menu cannot open a web page directly). Anything other than `http://` or `https://` is dropped. |

XaliMenu shows an element's values as plain text, **without colors**, so the menus color them in the item template.

#### XaliRedeem

XaliVote gives vouchers natively through `vouchers:` in `rewards.yml` by running XaliRedeem's console command (`/xaliredeem admin give`), so no compile-time API dependency is needed:

**File** `plugins/XaliVote/rewards.yml`

```yaml
milestone:
  after: 10
  every: 5
  vouchers:
    vote-crate: 1
```

This gives one `vote-crate` voucher on the same vote numbers `commands` would run on. XaliRedeem must be installed on the server (XaliVote warns at startup if `rewards.yml` lists vouchers without it), and each voucher ID must use valid XaliRedeem characters (lowercase letters, digits, `_`, and `-`). **The proxy cannot give vouchers** because XaliRedeem is a Paper plugin: Velocity ignores `vouchers:` and logs a note, so grant vouchers from the server's XaliVote or a server command instead.

The other way around, a voucher can require a vote count through PlaceholderAPI using XaliRedeem's `placeholder` condition:

```yaml
conditions:
  - type: placeholder
    value: "%xvote_votes%"
    operator: ">="
    expected: "10"
```

#### PlaceholderAPI

The [placeholders](#placeholders) are registered when PlaceholderAPI is installed.

#### XaliStaff

When [XaliStaff](../staff/README.md) (`0.2.0`+) is loaded on the Velocity proxy, XaliVote registers:

- **Channel `vote-spy`** (`Votes`, permission `xalivote.admin`) — live votes and vote party starts are streamed across the network via `StaffChannelRegistry.send(..., fallbackToChat = false)`.
- **`{votes-*}` values for `modules.yml`** — `{votes-total}`, `{votes-pending}`, `{votes-party}` and `{votes-parties}`, served from a short-TTL non-blocking cache refreshed asynchronously and updated immediately when a vote arrives.

### Behind Velocity

A server detects that it is behind Velocity the way Paper itself knows: modern forwarding is on in `config/paper-global.yml`
(`proxies.velocity.enabled`, with its `secret`), which is read once at startup. Nothing needs to be set, and the log says
`Velocity forwarding found` when it is. With `proxy.enabled: false` the server ignores the proxy.

Install the Velocity jar on the proxy too, and the proxy's `config.yml` is the **master** of what the servers share:

- **Shared links and party settings:** The proxy sends its `links`, `server-links`, and `party` settings to each server whenever a player connects (throttled to once every 5 seconds per server) and after `/xalivotev reload`. Servers save a copy in `proxy-settings.dat` so restarts keep them. Until the first sync arrives (or without the proxy plugin), each server uses its own `config.yml`. `rewards.yml`, `database`, and `menu` stay local to each server.
- **Network vote parties:** Whichever server (or the proxy) receives the vote that completes the party runs `party.once` once, then notifies the network so every server runs `party.commands` for its online players. If you set `proxy.enabled: false` on Velocity, the proxy only runs its own console commands.

Velocity's console cannot run Paper commands. To give items or run Paper commands on votes, have NuVotifier deliver votes to your Paper servers instead of only the proxy.

Messages travel as plugin messages (hidden messages sent between Paper and Velocity) protected with a domain-bound v2 HMAC-SHA256 signature (`SignedFrames` in `util/link`) using Velocity's forwarding secret. The proxy checks `VELOCITY_FORWARDING_SECRET` first, then the file named by `forwarding-secret-file` in `velocity.toml` (`forwarding.secret` by default). Any unsigned message, message older than 60 seconds, replayed nonce, or message sent by a player is dropped. Because plugin messages ride on a player's connection, an empty server neither sends nor receives them until someone joins; the shared database stays accurate either way.

| Frame | Layout |
|---|---|
| Channel | `xalivote:main`, one frame per message, at most 30,000 bytes. |
| Frame | 32-byte HMAC-SHA256 (bound to domain `"xalivote:main"` and the rest of the frame), then `byte version (2)`, `long milliseconds`, `long nonce`, `byte type`, and the body. |
| `0` Settings | `int n`, `n` links (`UTF name`, `UTF url`, `UTF description`), `boolean enabled`, `UTF prefix` (server links), `boolean enabled`, `int votes`, commands and once (each `int count`, then `UTF` strings). At most 40 links. Proxy to server. |
| `1` Party | `long number`: a party started where the vote was counted. Either way; the proxy passes a server's on to the others. |

Types are only ever added to the end.

### Webhook

With `webhook.enabled` and a non-blank `webhook.secret`, the Paper plugin listens for `POST /vote` with a JSON body, for
services that cannot reach NuVotifier:

```json
{ "username": "Steve", "serviceName": "example.com", "address": "203.0.113.5", "secret": "..." }
```

`username` must match a valid Minecraft username: an optional single leading Bedrock prefix (`.`, `*`, `+`, `-`, `~`, `!`) followed by **3 to 24** ASCII letters, digits, or `_` (`^[.*+~!-]?[A-Za-z0-9_]{3,24}$`). Votes for any other name (from the webhook or NuVotifier) are logged and ignored.

`address` is optional. Send the secret in the JSON `secret` field, in `Authorization: Bearer <secret>`, or in an `X-Webhook-Secret` header. If `webhook.secret` is blank, the webhook refuses to start.

HTTP responses:

- **`200`** — Vote accepted.
- **`400`** — Invalid JSON, blank `username`/`serviceName`, or field length over cap (`username > 32`, `serviceName > 64`, `address > 128`).
- **`401`** — Missing or wrong secret.
- **`408`** — Stalled body read timed out.
- **`413`** — Body larger than 16 KiB.

If NuVotifier also runs on the same machine, change `webhook.port` from its default `8192` (for example, to `8193`) so the two ports do not conflict:

```console
user $ curl -i -X POST http://127.0.0.1:8193/vote -H 'Content-Type: application/json' \
          -H 'Authorization: Bearer ...' \
          -d '{"username":"Steve","serviceName":"example.com"}'
```

> [!WARNING]
> By default (`webhook.host: 0.0.0.0`), the webhook listens on all interfaces and logs a warning. Set `webhook.host` to a specific interface (such as `127.0.0.1` behind a reverse proxy), choose a strong `webhook.secret`, and firewall the port so that only the sender can reach it.

## Development

| Directory | Package | Holds |
|---|---|---|
| `vote/common` | `com.xalitoria.vote` | The shared code: `RewardEngine.kt` (`resolveCommands`), `VoteFlow.kt` (what a vote does, and the `VoteHost` a platform fills in), `Links.kt`, `config/` (`VoteConfig`, `RewardEntry`), `db/` (`DatabaseManager`, `tables/`, `repository/`), and `protocol/` (`Protocol.kt`, the signed messages; `ForwardingSecret` comes from `util`). No platform API; its libraries are `compileOnly`. |
| `vote/paper` | `mc.xalitoria.vote.paper` | The Paper plugin (`XaliVote`, which is the `VoteHost`), `listener/`, `http/VoteWebhook.kt`, `command/VoteCommand.kt`, `board/Board.kt` (what is answered from memory), `link/ServerLinkSync.kt`, `proxy/ProxyLink.kt` and `external/` (`MenuHook`, `RedeemHook` and `VoteExpansion`: the only classes that touch those plugins). |
| `vote/velocity` | `mc.xalitoria.vote.velocity` | The Velocity plugin (`XaliVote`, created by the generated loader), `listener/`, `relay/Relay.kt` and `StaffHook.kt` (XaliStaff channel and values). |

The platform differences (who is online, running a console command, who a party's commands run for) are the `VoteHost` that each
platform's `XaliVote` implements, so the rules in `VoteFlow` run without a server. Both platforms declare their libraries with
`api(...)`, so each gets a loader and nothing but `common` is shaded.

```console
user $ ./gradlew :vote:test
```

| Test | Covers |
|---|---|
| `Rewards` (`Votes.kt`) | `resolveCommands`: `after`, `every` (below 1 counts as 1), `exclude`, and the defaults that give nothing. |
| `Storage` (same file) | The database on SQLite: each player counts their own votes from 1, votes that arrive at once get a number each, and pending votes are claimed once, oldest first. |
| `PartyCount` (`Party.kt`) | The party counter: a party every so many votes, exactly one start for votes that arrive at once, catching up when the setting is lowered, and the top voters' order; the log of votes with their time, the top of the calendar and rolling periods and their edges, and the votes of a player in every period. |
| `Flow` (same file) | `VoteFlow` on a host that only records: online and offline votes, vouchers, a party's `once` and `commands`, a party another server started, and no counting while it is off. |
| `Links` (`Sharing.kt`) | Which addresses a link may have, and that a bad link is left out and reported. |
| `Sharing` (same file) | The signed messages: they survive the trip, and a wrong secret, a changed byte, an old time or a cut frame is turned away; too many links are cut; the forwarding secret is found in `paper-global.yml` and `velocity.toml`. |
| `Vouchers` (same file) | `vouchers` become commands only when something can give them. |
| `ShippedMenusTest` (`vote/paper`) | Shipped menu writing, reset backups, legacy menu detection, and resource validation. |
| `MessagesTest` (`vote/paper`) | Shared placeholders, `{command}`/`{label}` clickable pagination in `top-header`/`top-footer`, `top-yours`, `party-*`, `links-*`, `stats`, blank-line omission, and `top.per-page`. |
| `VoteWebhookTest` (`vote/paper`) | Webhook refuses to start with empty/blank secret, authenticates via JSON `secret`, `Authorization: Bearer`, or `X-Webhook-Secret`, fails closed if secret clears at runtime, validates required fields, and redacts secret in `toString()`. |
| `StaffHookTest` (`vote/velocity`) | XaliStaff `vote-spy` channel declaration, live vote/party formatting, and non-blocking `{votes-*}` value cache. |

The reward rules are a pure function, so a new rule is cheap to cover with a test before the plugins are touched.

What the unit tests do not cover is a server: the menus, the commands, the placeholders and the Server Links were tried on a Folia
server with a bot (see [`menu/live`](../menu/live/README.md)), with NuVotifier's jar and a vote sent to the webhook. The proxy
link was not run on a proxy; its messages and the secret are tested, and the rest is the same plugin-message code as the other Xali plugins.

**Adding a reward key**

1. Add the field to `RewardEntry` (with a default, so an old `rewards.yml` still loads).
2. Apply it in `resolveCommands` and test it in `Rewards`.
3. Document it in the table under [rewards.yml](#rewardsyml).

**Adding a message to the proxy link**

1. Add a case to `Message` and a number at the **end** of `Protocol` (`encode` and `decode`); test it in `Sharing`.
2. Handle it in `ProxyLink` (Paper) and `Relay` (Velocity), and add a row to the table under [Behind Velocity](#behind-velocity).

## See also

- [Gradle plugin](../xali-gradle/README.md) — descriptors and loaders
- [util](../util/README.md) — `DatabaseConfig` and YAML files
- [XaliMenu](../menu/README.md) and [XaliRedeem](../redeem/README.md) — the menus and the vouchers the hooks work with
- [XaliChat](../chat/README.md#proxy-sync) — the same proxy scheme, signed with the forwarding secret
- [Root README](../README.md) — the workspace

## External resources

- [NuVotifier](https://github.com/NuVotifier/NuVotifier) — the vote receiver

## License

Copyright (C) 2026 Xalitoria. Licensed under the **GNU General Public License v3.0 or later** (`GPL-3.0-or-later`), see [`LICENSE`](LICENSE).
