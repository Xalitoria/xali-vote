# XaliVote

XaliVote is a vote rewards, vote party, and leaderboard plugin for Paper, Folia, and Velocity. It receives votes from NuVotifier (and an optional HTTP webhook on Paper), runs reward commands or [XaliRedeem](https://github.com/Xalitoria/xali-redeem) vouchers, queues offline votes in SQL until the player joins, runs cross-server vote parties, tracks time-bounded leaderboards without resetting history, and displays vote links in chat, [XaliMenu](https://github.com/Xalitoria/xali-menu) GUIs, and Minecraft's Server Links screen.

## Overview

* **Online and offline delivery**: Online players receive rewards immediately. Offline votes—and votes received on nodes with empty `rewards.yml` (such as a Velocity proxy or lobby)—are stored in SQL and claimed oldest-first when the player joins a rewarding server.
* **Cumulative reward rules**: `rewards.yml` matches each player's all-time vote count against `after`, `every`, and `exclude` rules to run console commands and optional [XaliRedeem](https://github.com/Xalitoria/xali-redeem) vouchers.
* **Atomic vote parties**: Valid votes increment a shared `<prefix>vote_party` row. Guarded SQL updates ensure each party triggers once across a network, and signed Velocity plugin messages notify backend servers to reward online players.
* **Non-resetting leaderboards**: Counted votes are appended to `<prefix>vote_log` with a UTC millisecond timestamp. Calendar (`day`, `week`, `month`, `year`) and rolling (`rolling_day`, `rolling_week`, `rolling_month`, `rolling_year`) boards are queried from that log using a configured time zone and week start day.
* **Vote links and menus**: Links appear in `/vote`, Minecraft's pause-menu Server Links screen, and [XaliMenu](https://github.com/Xalitoria/xali-menu) GUIs (`xalivote:vote` and `xalivote:top`).
* **Signed Velocity sync**: On Velocity networks, the proxy distributes `links`, `server-links`, and `party` settings to Paper servers over HMAC-SHA256-signed `xalivote:main` messages using Velocity's forwarding secret.
* **HTTP webhook (Paper)**: An optional embedded Ktor server accepts authenticated `POST /vote` JSON payloads for sites that do not support NuVotifier.

## Platform summary

| Component | Requirement | Notes |
|---|---|---|
| [Paper](https://papermc.io/downloads/paper) / [Folia](https://papermc.io/software/folia) | 26.x (`api-version: 1.21`, Java 25) | `xali-vote-<version>-paper.jar`; Folia region-thread safe. |
| [Velocity](https://papermc.io/downloads/velocity) | 4.x (Java 25) | `xali-vote-<version>-velocity.jar`; syncs `links`, `server-links`, and `party` settings and relays vote parties. |
| [NuVotifier](https://modrinth.com/plugin/nuvotifier) | Required (Paper & Velocity) | Loads before XaliVote (`Votifier` on Paper, `nuvotifier` on Velocity). |
| Database | SQLite (default), MariaDB, or MySQL | SQLite for a single server; MariaDB or MySQL for multi-server networks. |
| [PlaceholderAPI](https://hangar.papermc.io/HelpChat/PlaceholderAPI) | Optional (Paper) | Registers `%xvote_...%` served from memory. |
| [XaliMenu](https://wiki.xalitoria.com/xali-menu/) | Optional (Paper, `0.8.0+`) | Provides `/vote` and `/vote top` GUIs, `xalivote:links` / `xalivote:top` catalogs, and `xalivote:link` action. |
| [XaliRedeem](https://wiki.xalitoria.com/xali-redeem/) | Optional (Paper) | Enables `vouchers` in `rewards.yml` and `%xvote_votes%` voucher conditions. |
| XaliStaff | Optional (Velocity, `0.2.0+`) | Adds the `vote-spy` channel (`xalivote.admin`) and `{votes-*}` values for `modules.yml`. |

## Quick start

1. Install **NuVotifier** and `xali-vote-<version>-paper.jar` in `plugins/`, then start the server once to generate `config.yml`, `rewards.yml`, and `messages.yml`.
2. Add your vote sites in `config.yml` and reward rules in `rewards.yml`:

**File:** `plugins/XaliVote/rewards.yml`
```yaml
rules:
  every_vote:
    every: 1
    commands:
      - "eco give {player} 250"
  fifth_bonus:
    every: 5
    commands:
      - "xalicrates give {player} vote 1 virtual"
```

3. Reload and run a test vote:

```text
/vote reload
/testvote Steve test
```

> [!TIP]
> For multi-server Velocity setups, install `xali-vote-<version>-velocity.jar` on the proxy, point every node at the same MariaDB or MySQL database, and configure `links`, `server-links`, and `party` in `plugins/xalivote/config.yml`. See [Network Setup](Network-Setup).

## Documentation

| Page | Contents |
|---|---|
| [Installation](Installation) | Requirements, standalone and Velocity installation, database setup, building from source, and removal. |
| [Configuration](Configuration) | Example configs and key reference for `config.yml`, `rewards.yml`, `messages.yml`, and Velocity files. |
| [Rewards and Parties](Rewards-and-Parties) | Reward stacking (`after`, `every`, `exclude`), XaliRedeem vouchers, offline queuing, vote parties, HTTP webhooks, and leaderboards. |
| [Network Setup](Network-Setup) | Velocity sync, `xalivote:main` protocol, shared database layout, rewardless proxy/lobby queuing, and XaliStaff integration. |
| [Commands and Permissions](Commands-and-Permissions) | Paper (`/xalivote` / `/vote`) and Velocity (`/xalivotev`) commands, usage examples, permissions, and LuckPerms setup. |
| [Placeholders](Placeholders) | `%xvote_...%` PlaceholderAPI tags with config examples, `messages.yml` variables, XaliMenu catalogs, and XaliStaff values. |
| [Troubleshooting](Troubleshooting) | Problem/Fix entries for NuVotifier, webhooks, offline queues, Velocity sync, duplicate votes, time zones, databases, and legacy menus. |

## External Resources

- **GitHub**: [Xalitoria/xali-vote](https://github.com/Xalitoria/xali-vote) ([Releases](https://github.com/Xalitoria/xali-vote/releases), [Issues](https://github.com/Xalitoria/xali-vote/issues), [License](https://github.com/Xalitoria/xali-vote/blob/main/LICENSE))
- **Documentation**: [PaperMC Docs](https://docs.papermc.io/paper/), [Velocity Docs](https://docs.papermc.io/velocity/), [NuVotifier](https://modrinth.com/plugin/nuvotifier), [PlaceholderAPI Wiki](https://wiki.placeholderapi.com/)
