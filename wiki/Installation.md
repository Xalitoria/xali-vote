# Installation

XaliVote ships as two platform artifacts built from a shared core:

* **`xali-vote-<version>-paper.jar`** — For Paper and Folia servers (`POSTWORLD` load, Folia-safe).
* **`xali-vote-<version>-velocity.jar`** — For Velocity proxies (plugin ID `xalivote`).

> [!NOTE]
> Both jars use a generated runtime library loader (`loader.json`) that downloads runtime libraries (Kotlin stdlib, coroutines, serialization, kaml, Exposed, HikariCP/JDBC drivers, Ktor on Paper, and Xali shared libraries) on first start. The server or proxy needs internet access the first time a version is loaded.

## Requirements

| Software / Plugin | Scope | Required | Purpose |
|---|---|---|---|
| **Java 25** | Paper, Folia, Velocity | Yes | Runtime JVM required by Paper/Folia 26.x and Xali plugins. |
| **Paper or Folia 26.x** | Backend server | Yes (for Paper jar) | Server platform (`api-version: 1.21`, `folia-supported: true`). |
| **Velocity 4.x** | Proxy | Optional | Required only when using the Velocity proxy module. |
| **NuVotifier** (or VotifierPlus) | Paper / Velocity | Yes | Receives Votifier votes (`Votifier` on Paper, `nuvotifier` on Velocity); loads before XaliVote. |
| **PlaceholderAPI** | Paper | No | Registers `%xvote_...%` placeholders used by scoreboards, XaliMenu, and XaliRedeem. |
| **XaliMenu** (`0.8.0+`) | Paper | No | Powers `/vote` and `/vote top` menus and registers `xalivote:` catalogs and actions. Requires PlaceholderAPI. |
| **XaliRedeem** | Paper | No | Enables `vouchers` rewards in `rewards.yml` via `/xaliredeem admin give`. |
| **XaliStaff** (`0.2.0+`) | Velocity | No | Registers the `vote-spy` staff channel and `{votes-*}` values in `modules.yml`. |

## Standalone Paper / Folia Installation

For a single server (without a Velocity proxy):

1. Ensure **NuVotifier** (or another plugin providing the `Votifier` plugin name and `VotifierEvent`) is installed in `plugins/`.
2. Download `xali-vote-<version>-paper.jar` from [Releases](https://github.com/Xalitoria/xali-vote/releases) (or [build from source](#building-from-source)) and place it in `plugins/`.
3. Start the server. On first start, XaliVote creates:
   * `plugins/XaliVote/config.yml`
   * `plugins/XaliVote/rewards.yml`
   * `plugins/XaliVote/messages.yml`
   * `plugins/XaliVote/vote.db` (default SQLite database)
   * `plugins/XaliVote/menus/vote.conf` and `top.conf` (if XaliMenu is installed and `menu.write-menus: true`)
4. Edit `config.yml` to add your voting sites under `links` (and optionally enable `party` or `server-links`), and add console commands or vouchers to `rewards.yml`.
5. Run `/vote reload`.

> [!WARNING]
> If XaliVote cannot parse its configuration or cannot connect to the configured database at startup, it logs the error and disables itself automatically.

## Velocity Proxy + Backend Installation

On a Velocity network, XaliVote coordinates across the proxy and backend servers using two mechanisms:

1. **Shared MariaDB or MySQL database** — Stores all-time vote counts, timestamped vote logs, offline pending vote queues, and the shared vote party counter.
2. **Signed plugin messaging (`xalivote:main`)** — Syncs `links`, `server-links`, and `party` settings from Velocity to Paper servers and broadcasts vote party triggers across every server.

### Step 1: Verify Velocity Modern Forwarding

XaliVote automatically signs and verifies plugin messages using **Velocity's forwarding secret**—no separate secret needs to be added to XaliVote's config:

* On **Velocity**, XaliVote reads the `VELOCITY_FORWARDING_SECRET` environment variable, or falls back to the file named by `forwarding-secret-file` in `velocity.toml` (default: `forwarding.secret`).
* On **Paper/Folia**, XaliVote reads `proxies.velocity.enabled` and `proxies.velocity.secret` from `config/paper-global.yml` once at startup. When detected, the console logs `Velocity forwarding found`.

### Step 2: Install on Velocity and Backend Servers

1. Install **NuVotifier** and `xali-vote-<version>-velocity.jar` into Velocity's `plugins/` folder.
2. Install **NuVotifier** (required dependency) and `xali-vote-<version>-paper.jar` into each backend Paper/Folia server's `plugins/` folder.
3. Start the proxy and backend servers once to generate their configuration files (`plugins/xalivote/` on Velocity, `plugins/XaliVote/` on Paper).
4. Configure the **same MariaDB or MySQL database** and `table-prefix` in `config.yml` on Velocity and every backend server.
5. Configure `links`, `server-links`, and `party` in **Velocity's** `plugins/xalivote/config.yml` (Velocity acts as the master when `proxy.enabled: true`).
6. Configure per-server gameplay rewards in each backend server's `plugins/XaliVote/rewards.yml`, and leave Velocity's `rewards.yml` empty (no `commands`) unless you specifically want Velocity console commands to run.

> [!WARNING]
> Avoid routing the same NuVotifier vote to **both** Velocity's XaliVote and a backend server's XaliVote, or every vote will be counted twice. See [Network Setup](Network-Setup#choosing-where-nuvotifier-receives-votes) for the recommended topologies.

## Database Setup

XaliVote supports **SQLite**, **MariaDB**, and **MySQL** using HikariCP and Exposed.

### SQLite (Default, Single Server)

No external service is required. Data is stored in `plugins/XaliVote/vote.db` (or `plugins/xalivote/vote.db` on Velocity):

```yaml
database:
  type: sqlite
  table-prefix: xalivote_
  sqlite:
    filename: vote.db
```

### MariaDB / MySQL (Multi-Server Networks)

Create an empty database and user on your SQL server, then configure `config.yml`:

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
> Always set `database.type: mariadb` when connecting to a MariaDB server. MySQL Connector/J cannot read MariaDB 11 metadata and will fail during schema inspection.

### Tables Created

On startup, XaliVote automatically creates and migrates four tables using your configured `table-prefix` (default `xalivote_`):

| Table | Purpose |
|---|---|
| `<prefix>votes` | Queued offline/unclaimed votes (deleted atomically when claimed on join). |
| `<prefix>vote_counts` | All-time vote total per player (used for milestones and all-time top voters). |
| `<prefix>vote_log` | Append-only log of every counted vote with UTC epoch timestamp (`at`) and `service_name` (used for calendar and rolling leaderboards). |
| `<prefix>vote_party` | Single-row counter (`id = 1`) tracking `progress` toward the next party and total `parties` held. |

## Building from Source

XaliVote is built from the Xali workspace with Gradle 9.x and Java 25. From the workspace root:

```console
user $ ./gradlew :vote:paper:shadowJar :vote:velocity:shadowJar
```

Compiled jars are written to `build/libs/vote/`:

* `build/libs/vote/xali-vote-<version>-paper.jar`
* `build/libs/vote/xali-vote-<version>-velocity.jar`

To run the full unit test suite (rewards engine, SQLite storage, vote parties, periods, signed frames, menus, messages, HTTP webhook, and XaliStaff hook):

```console
user $ ./gradlew :vote:test
```

To launch a local test server or proxy with XaliVote pre-installed:

```console
user $ ./gradlew :vote:paper:runServer
user $ ./gradlew :vote:velocity:runProxy
```

## Removal

1. Stop the server (or proxy) and delete `xali-vote-<version>-paper.jar` (or `xali-vote-<version>-velocity.jar`) from `plugins/`.
2. Configuration and data directories (`plugins/XaliVote/` on Paper, `plugins/xalivote/` on Velocity), shipped menus (`plugins/XaliVote/menus/`), and database tables (`<prefix>votes`, `<prefix>vote_counts`, `<prefix>vote_log`, `<prefix>vote_party`) are preserved automatically. Delete them manually if you want to erase all vote history.
