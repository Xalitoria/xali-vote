# Installation

XaliVote provides two platform jars:

* `xali-vote-<version>-paper.jar` — Paper and Folia (`POSTWORLD` load, Folia-safe).
* `xali-vote-<version>-velocity.jar` — Velocity (plugin ID `xalivote`).

> [!NOTE]
> Both jars use a runtime library loader (`loader.json`) that downloads dependencies (Kotlin, coroutines, serialization, kaml, Exposed, HikariCP/JDBC drivers, Ktor on Paper, and Xali libraries) on first start. Internet access is required the first time a version loads.

## Requirements

| Software | Scope | Required | Purpose |
|---|---|---|---|
| Java 25 | [Paper](https://papermc.io/downloads/paper), [Folia](https://papermc.io/software/folia), [Velocity](https://papermc.io/downloads/velocity) | Yes | Required JVM for Paper/Folia 26.x and Xali plugins. |
| Paper or Folia 26.x | Backend server | Yes (Paper jar) | Server platform (`api-version: 1.21`, `folia-supported: true`). |
| Velocity 4.x | Proxy | Optional | Required only for the Velocity jar. |
| [NuVotifier](https://modrinth.com/plugin/nuvotifier) (or VotifierPlus) | Paper / Velocity | Yes | Receives Votifier votes (`Votifier` on Paper, `nuvotifier` on Velocity); loads before XaliVote. |
| [PlaceholderAPI](https://hangar.papermc.io/HelpChat/PlaceholderAPI) | Paper | No | Registers `%xvote_...%` placeholders. |
| [XaliMenu](https://wiki.xalitoria.com/xali-menu/) (`0.8.0+`) | Paper | No | Powers `/vote` and `/vote top` GUIs and `xalivote:` catalogs/actions. Requires PlaceholderAPI. |
| [XaliRedeem](https://wiki.xalitoria.com/xali-redeem/) | Paper | No | Enables `vouchers` in `rewards.yml` via `/xaliredeem admin give`. |
| XaliStaff (`0.2.0+`) | Velocity | No | Registers the `vote-spy` channel and `{votes-*}` values in `modules.yml`. |

## Single-server installation (Paper / Folia)

1. Install NuVotifier (or another plugin providing `Votifier` and `VotifierEvent`) in `plugins/`.
2. Download `xali-vote-<version>-paper.jar` from [Releases](https://github.com/Xalitoria/xali-vote/releases) (or [build from source](#building-from-source)) and copy it into `plugins/`.
3. Start the server once. XaliVote generates:
   * `plugins/XaliVote/config.yml`
   * `plugins/XaliVote/rewards.yml`
   * `plugins/XaliVote/messages.yml`
   * `plugins/XaliVote/vote.db` (default SQLite database)
   * `plugins/XaliVote/menus/vote.conf` and `top.conf` (when XaliMenu is installed and `menu.write-menus: true`)
4. Edit `plugins/XaliVote/config.yml` to add vote sites under `links` (and enable `party` or `server-links` if desired).
5. Edit `plugins/XaliVote/rewards.yml` to add reward commands or vouchers. The default file leaves `commands` empty so nothing runs automatically.
6. Run `/vote reload` and verify with NuVotifier's `/testvote <player> test`.

> [!WARNING]
> If configuration parsing or database connection fails at startup, XaliVote logs the error and disables itself.

See [Configuration](Configuration) for complete single-server and multi-server config examples.

## Multi-server installation (Velocity + Paper / Folia)

On a Velocity network, XaliVote coordinates nodes through a shared MariaDB/MySQL database and HMAC-SHA256-signed `xalivote:main` plugin messages.

### Step 1: Verify Velocity modern forwarding

XaliVote reuses Velocity's existing forwarding secret automatically:

* **Velocity** reads the `VELOCITY_FORWARDING_SECRET` environment variable, or falls back to the file set by `forwarding-secret-file` in `velocity.toml` (default: `forwarding.secret`).
* **Paper / Folia** reads `proxies.velocity.enabled` and `proxies.velocity.secret` from `config/paper-global.yml` once at startup and logs `Velocity forwarding found` on success.

### Step 2: Install on proxy and backend servers

1. Place NuVotifier and `xali-vote-<version>-velocity.jar` in Velocity's `plugins/` directory.
2. Place NuVotifier (required dependency) and `xali-vote-<version>-paper.jar` in each Paper/Folia server's `plugins/` directory.
3. Start the proxy and backend servers once to generate `plugins/xalivote/` (Velocity) and `plugins/XaliVote/` (Paper).
4. Configure the same MariaDB or MySQL database and `table-prefix` in `config.yml` on Velocity and every backend server.
5. Configure `links`, `server-links`, and `party` in Velocity's `plugins/xalivote/config.yml` (master copy when `proxy.enabled: true`).
6. Configure gameplay rewards in each backend server's `plugins/XaliVote/rewards.yml`. Keep Velocity's `plugins/xalivote/rewards.yml` empty (`commands: []`, `vouchers: {}`) unless proxy console commands are intended.

> [!WARNING]
> Do not route the same NuVotifier vote to both Velocity's XaliVote and a backend server's XaliVote, or each vote is counted twice. See [Network Setup](Network-Setup#choosing-where-nuvotifier-receives-votes).

## Database setup

XaliVote uses HikariCP and Exposed with SQLite, MariaDB, or MySQL.

### SQLite (single server)

Default configuration, stored in `plugins/XaliVote/vote.db` (or `plugins/xalivote/vote.db` on Velocity):

**File:** `plugins/XaliVote/config.yml`
```yaml
database:
  type: sqlite
  table-prefix: xalivote_
  sqlite:
    filename: vote.db
```

### MariaDB / MySQL (multi-server)

Create an empty database and dedicated user:

```sql
CREATE DATABASE vote CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'xalivote'@'%' IDENTIFIED BY 'strong-password';
GRANT ALL PRIVILEGES ON vote.* TO 'xalivote'@'%';
FLUSH PRIVILEGES;
```

Configure the same block in `config.yml` on Velocity and all backend servers:

**File:** `plugins/XaliVote/config.yml`
```yaml
database:
  type: mariadb        # Use "mariadb" for MariaDB, "mysql" for MySQL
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

> [!IMPORTANT]
> Always set `database.type: mariadb` for MariaDB servers. MySQL Connector/J cannot read MariaDB 11 metadata and fails during schema inspection.

### Tables created

XaliVote creates and migrates four tables automatically using `database.table-prefix` (default `xalivote_`):

| Table | Purpose |
|---|---|
| `<prefix>votes` | Queued offline/unclaimed votes (deleted atomically per row on claim). |
| `<prefix>vote_counts` | All-time vote total per player (milestones and all-time top). |
| `<prefix>vote_log` | Append-only log of counted votes with UTC epoch timestamp (`at`) and `service_name`. |
| `<prefix>vote_party` | Single-row counter (`id = 1`) holding `progress` and total `parties`. |

## Building from source

Requires Gradle 9.x and Java 25:

```console
user $ git clone https://github.com/Xalitoria/xali-vote.git
user $ cd xali-vote
user $ ./gradlew :paper:shadowJar :velocity:shadowJar
```

Output jars:

* `paper/build/libs/xali-vote-<version>-paper.jar`
* `velocity/build/libs/xali-vote-<version>-velocity.jar`

Run the test suite:

```console
user $ ./gradlew test
```

Launch a local test server or proxy:

```console
user $ ./gradlew :paper:runServer
user $ ./gradlew :velocity:runProxy
```

## Removal

1. Stop the server or proxy and remove `xali-vote-<version>-paper.jar` or `xali-vote-<version>-velocity.jar` from `plugins/`.
2. Data directories (`plugins/XaliVote/`, `plugins/xalivote/`), menus (`plugins/XaliVote/menus/`), and database tables are preserved automatically. Remove them manually if vote history is no longer needed.
