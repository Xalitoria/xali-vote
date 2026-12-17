# Installation

Install XaliVote's Paper jar on each game server, and add the optional Velocity jar on a proxy network to keep links and vote parties synced.

- `xali-vote-<version>-paper.jar` — Installs on Paper and Folia (Folia-safe).
- `xali-vote-<version>-velocity.jar` — Installs on Velocity (`xalivote`).

> [!NOTE]
> Both jars download their helper libraries automatically on first startup. Make sure the server has internet access the first time you run a new version.

## Requirements

| Software | Scope | Required | Purpose |
|---|---|---|---|
| Java 25 | [Paper](https://papermc.io/downloads/paper), [Folia](https://papermc.io/software/folia), [Velocity](https://papermc.io/downloads/velocity) | Yes | Required Java version for Paper/Folia 26.x and Xali plugins. |
| Paper or Folia 26.x | Backend server | Yes (Paper jar) | Game server platform (Folia-safe; declares `api-version: 1.21` in `paper-plugin.yml`, built for Paper/Folia 26.x on Java 25). |
| Velocity 4.x | Proxy | Optional | Only needed for the Velocity jar. |
| [NuVotifier](https://modrinth.com/plugin/nuvotifier) | Paper / Velocity | Yes | Receives votes and loads before XaliVote. VotifierPlus (providing `Votifier`) works on Paper/Folia only; Velocity strictly requires `nuvotifier`. |
| [PlaceholderAPI](https://hangar.papermc.io/HelpChat/PlaceholderAPI) | Paper | Optional | Adds `%xvote_...%` placeholders. |
| [XaliMenu](https://wiki.xalitoria.com/xali-menu/) (`0.8.0+`) | Paper | Optional | Powers `/vote` and `/vote top` GUIs and menu catalogs. PlaceholderAPI is only needed if you keep the `%xvote_...%` lines in the shipped `vote.conf`. |
| [XaliRedeem](https://wiki.xalitoria.com/xali-redeem/) | Paper | Optional | Enables `vouchers` inside `rewards.yml`. |
| XaliStaff (`0.2.0+`) | Velocity | Optional | Adds the `vote-spy` channel and `{votes-*}` values for `modules.yml`. |

## Single Server Setup (Paper / Folia)

1. Install **NuVotifier** in `plugins/`.
2. Download `xali-vote-<version>-paper.jar` from [Releases](https://github.com/Xalitoria/xali-vote/releases) (or [build from source](#building-from-source)) and drop it in `plugins/`.
3. Start your server once. XaliVote creates:
   - `plugins/XaliVote/config.yml`
   - `plugins/XaliVote/rewards.yml`
   - `plugins/XaliVote/messages.yml`
   - `plugins/XaliVote/vote.db` (default SQLite database)
   - `plugins/XaliVote/menus/vote.conf` and `top.conf` (when XaliMenu is installed and `menu.write-menus: true`)
4. Edit `plugins/XaliVote/config.yml` to add your vote links (plus `party` or `server-links` if you want them) and turn off proxy mode for a single server:

   **File:** `plugins/XaliVote/config.yml` (excerpt)
   ```yaml
   proxy:
     enabled: false               # Single server; set to true behind Velocity
   ```

5. Edit `plugins/XaliVote/rewards.yml` to add reward commands or vouchers. The default file leaves `commands` empty so nothing runs until you add rewards.
6. Run `/vote reload` and test with `/testvote <player>` (check NuVotifier's `/testvote` help if you want to pass a custom service name).

> [!WARNING]
> If `config.yml` has an invalid value or the database fails to connect on startup, XaliVote logs the error and disables itself so your data stays safe.

## Multi-Server Setup (Velocity + Paper / Folia)

On a Velocity network, XaliVote shares votes through one MariaDB or MySQL database. It also syncs vote links, Server Links, and vote parties over a tamper-proof `xalivote:main` channel.

### Step 1: Check Velocity Modern Forwarding

XaliVote uses Velocity's existing modern forwarding secret automatically:

- **Velocity** checks the `VELOCITY_FORWARDING_SECRET` environment variable first, then reads `forwarding-secret-file` from `velocity.toml` (default `forwarding.secret`).
- **Paper / Folia** reads `proxies.velocity.enabled` and `proxies.velocity.secret` from `config/paper-global.yml` once at startup and logs `Velocity forwarding found`.

### Step 2: Install on Velocity and Backend Servers

1. Place **NuVotifier** and `xali-vote-<version>-velocity.jar` in Velocity's `plugins/` folder.
2. Place **NuVotifier** and `xali-vote-<version>-paper.jar` in each Paper/Folia server's `plugins/` folder.
3. Start Velocity and your backend servers once to create `plugins/xalivote/` (Velocity) and `plugins/XaliVote/` (Paper).
4. Point Velocity and every backend server at the same MariaDB or MySQL database and `table-prefix`, and configure your master `links`, `server-links`, and `party` in Velocity's `plugins/xalivote/config.yml`:

   **File:** `plugins/xalivote/config.yml` (Velocity)
   ```yaml
   database:
     type: mariadb                # Shared MariaDB database across all servers
     table-prefix: xalivote_
     mysql:
       host: 127.0.0.1
       port: 3306
       database: vote
       username: xalivote
       password: "strong-password"
       use-ssl: false
       pool-size: 4

   links:                         # Synced automatically to all backend servers
     - name: "Minecraft Servers"
       url: "https://example.com/vote"
       description: "Vote once every 24 hours"

   server-links:
     enabled: true
     prefix: "Vote: "

   party:
     enabled: true
     votes: 50
     commands:
       - "eco give {player} 1000"
     once:
       - "alert Vote party #{party} started ({votes} votes)"

   proxy:
     enabled: true
   ```

5. Add gameplay rewards to each gameplay server's `plugins/XaliVote/rewards.yml`. Keep Velocity's `plugins/xalivote/rewards.yml` empty (`commands: []`, `vouchers: {}`) unless you want proxy console commands to run (see [XaliRedeem Vouchers](Rewards-and-Parties#xaliredeem-vouchers-paper-only) for how voucher-only rules behave).

> [!WARNING]
> Never send the same NuVotifier vote to both Velocity's XaliVote and a backend server's XaliVote, or every vote will count twice. See [Network Setup](Network-Setup#choosing-where-nuvotifier-receives-votes).

## Database Setup

XaliVote works with SQLite, MariaDB, or MySQL. On startup, it creates four tables under `database.table-prefix` (default `xalivote_`) to store queued offline votes, all-time totals, timestamped vote history, and the vote party counter. Restart the server whenever you change database settings.

### SQLite

Default option for a single server. Stores data in `plugins/XaliVote/vote.db` (or `plugins/xalivote/vote.db` on Velocity):

**File:** `plugins/XaliVote/config.yml`
```yaml
database:
  type: sqlite
  table-prefix: xalivote_
  sqlite:
    filename: vote.db
```

### MariaDB / MySQL

1. Create a database and user on your MariaDB or MySQL server:

   ```sql
   CREATE DATABASE vote CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   CREATE USER 'xalivote'@'%' IDENTIFIED BY 'strong-password';
   GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, INDEX, ALTER ON vote.* TO 'xalivote'@'%';
   FLUSH PRIVILEGES;
   ```

2. Add the same `database` block to `config.yml` on Velocity and every backend server:

   **File:** `plugins/XaliVote/config.yml`
   ```yaml
   database:
     type: mariadb                # Always use mariadb for MariaDB, mysql for MySQL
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
> Always set `database.type: mariadb` for MariaDB servers. Setting `mysql` on MariaDB 11 fails on startup.

## Building from Source

Requires Gradle 9.x and Java 25:

```bash
git clone https://github.com/Xalitoria/xali-vote.git
cd xali-vote
./gradlew :paper:shadowJar :velocity:shadowJar
```

Output jars:

- `build/libs/xali-vote-<version>-paper.jar`
- `build/libs/xali-vote-<version>-velocity.jar`

Run unit tests without a live server:

```bash
./gradlew test
```

Start a local dev server or proxy:

```bash
./gradlew :paper:runServer
./gradlew :velocity:runProxy
```

## Uninstalling

1. Stop your server or proxy and remove `xali-vote-<version>-paper.jar` or `xali-vote-<version>-velocity.jar` from `plugins/`.
2. Your config folders (`plugins/XaliVote/`, `plugins/xalivote/`), menus, and database tables stay safe unless you delete them yourself.
