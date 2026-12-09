# XaliVote

**XaliVote** is a vote reward, vote party, and leaderboard plugin for **Paper**, **Folia**, and **Velocity**. It receives NuVotifier votes (and optional authenticated HTTP webhook requests on Paper), dispatches cumulative and milestone reward commands or XaliRedeem vouchers, queues offline votes in SQL until the player joins, runs atomic cross-server vote parties, tracks time-bounded leaderboards without resetting data, and publishes vote links to chat, XaliMenu GUIs, and Minecraft's Server Links screen.

## Features at a Glance

* **Online and offline vote delivery**: Rewards run immediately for online players; votes for offline players (or votes received on rewardless nodes such as a Velocity proxy or lobby) are queued in the database and claimed atomically, oldest first, when the player joins a rewarding server.
* **Milestone and exclusion rules**: `rewards.yml` evaluates each player's 1-indexed all-time vote total using `after`, `every`, and `exclude` rules, dispatching console commands and optional [XaliRedeem](https://github.com/Xalitoria/xali-redeem) vouchers.
* **Atomic vote parties**: Every valid vote increments a shared database counter (`<prefix>vote_party`). Guarded SQL updates ensure each party triggers once across a multi-server network, and signed Velocity plugin messages notify every backend server to reward its online players.
* **Time-bounded leaderboards**: Every counted vote is stored with a UTC millisecond timestamp in `<prefix>vote_log`. Calendar (`day`, `week`, `month`, `year`) and rolling (`rolling_day`, `rolling_week`, `rolling_month`, `rolling_year`) leaderboards are computed directly from the log using a configurable time zone and week start day—nothing is ever wiped or reset.
* **Vote links, Server Links, and menus**: List clickable voting sites via `/vote`, publish them to Minecraft's pause-menu **Server Links** screen, or display them inside customizable [XaliMenu](https://github.com/Xalitoria/xali-menu) GUIs (`xalivote:vote` and `xalivote:top`).
* **Signed Velocity synchronization**: On a Velocity network, the proxy plugin acts as the master source for vote links, Server Links, and vote party settings, syncing them to backend servers over HMAC-SHA256-signed plugin messages (`xalivote:main`) backed by Velocity's forwarding secret.
* **Built-in HTTP webhook (Paper)**: An optional embedded Ktor server accepts authenticated `POST /vote` JSON payloads for voting sites or services that cannot reach NuVotifier.

## Platform and Dependency Summary

| Component | Target / Requirement | Notes |
|---|---|---|
| **Paper / Folia** | 26.x (`api-version: 1.21`, Java 25) | `xali-vote-<version>-paper.jar`; full Folia region-thread safety. |
| **Velocity** | 4.x (Java 25) | `xali-vote-<version>-velocity.jar`; shares `links`, `server-links`, and `party` settings and relays vote parties. |
| **NuVotifier** | Required (Paper & Velocity) | Loads before XaliVote (`Votifier` on Paper, `nuvotifier` on Velocity). |
| **Database** | SQLite (default), MariaDB, or MySQL | SQLite works out of the box for a single server; MariaDB/MySQL is required for multi-server networks. |
| **PlaceholderAPI** | Optional (Paper) | Registers the `%xvote_...%` expansion, served from memory for lag-free scoreboards and menus. |
| **XaliMenu** | Optional (Paper, 0.8.0+) | Enables `/vote` and `/vote top` GUIs plus the `xalivote:links` / `xalivote:top` catalogs and `xalivote:link` action. |
| **XaliRedeem** | Optional (Paper) | Enables the `vouchers` key in `rewards.yml` and lets vouchers check `%xvote_votes%` via PlaceholderAPI. |
| **XaliStaff** | Optional (Velocity, 0.2.0+) | Registers the `vote-spy` staff channel (`xalivote.admin`) and `{votes-*}` values for `modules.yml`. |

## Quick Start

1. Install **NuVotifier** (or a compatible Votifier plugin) on your Paper/Folia server.
2. Drop `xali-vote-<version>-paper.jar` into `plugins/` and start the server once to generate `config.yml`, `rewards.yml`, and `messages.yml`.
3. Add your voting sites under `links` in `plugins/XaliVote/config.yml` and configure your reward commands in `plugins/XaliVote/rewards.yml`.
4. Run `/vote reload` in-game or from the console to apply changes without restarting.

> [!TIP]
> Running a multi-server Velocity network? Install `xali-vote-<version>-velocity.jar` on the proxy, point every server and the proxy at the same MariaDB or MySQL database, and manage `links`, `server-links`, and `party` once in `plugins/xalivote/config.yml`. See [Network Setup](Network-Setup) for the full architecture.

## Wiki Pages

| Page | Covers |
|---|---|
| [Installation](Installation) | Server requirements, standalone Paper vs. Velocity setup, database configuration, building from source, and clean removal. |
| [Configuration](Configuration) | Complete key-by-key reference for `config.yml`, `rewards.yml`, `messages.yml`, and Velocity settings with exact defaults. |
| [Rewards and Parties](Rewards-and-Parties) | Reward schedules (`after`, `every`, `exclude`, XaliRedeem vouchers), offline vote queuing, vote parties, HTTP webhook setup, and time-bounded leaderboards. |
| [Network Setup](Network-Setup) | Velocity proxy synchronization, HMAC-SHA256 `xalivote:main` protocol, shared database layout, rewardless proxy/lobby queuing, and XaliStaff integration. |
| [Commands and Permissions](Commands-and-Permissions) | Every Paper (`/xalivote` / `/vote`) and Velocity (`/xalivotev`) command, alias, subcommand, and permission node. |
| [Placeholders](Placeholders) | All `%xvote_...%` PlaceholderAPI placeholders, `messages.yml` `SafeFiller` variables and modifiers, XaliMenu catalogs, and XaliStaff values. |
| [Troubleshooting](Troubleshooting) | Solutions for NuVotifier/webhook conflicts, undelivered offline votes, Velocity sync failures, duplicate vote counting, timezone boundaries, and legacy menus. |
