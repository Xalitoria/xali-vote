# XaliVote

**XaliVote** handles vote rewards, vote parties, vote links, and voter leaderboards on **Paper**, **Folia**, and **Velocity**. Players vote on server list websites to earn rewards and build up network-wide vote parties. Offline votes wait safely until players join, and vote links appear in chat, [XaliMenu](https://wiki.xalitoria.com/xali-menu/) GUIs, and Minecraft's Server Links menu.

## Features

- **Online and offline rewards** — Online players get rewards right away. Offline votes — plus votes received on Velocity or a lobby with no rewards — wait safely in the database until the player joins a rewarding server.
- **Flexible milestone rewards** — `rewards.yml` checks each player's all-time vote count using `after`, `every`, and `exclude` rules to run console commands and give [XaliRedeem](https://wiki.xalitoria.com/xali-redeem/) vouchers.
- **Network-wide vote parties** — Every valid vote counts toward one shared party goal. Even across multiple servers, each party fires only once and rewards every online player on the network.
- **No-reset leaderboards** — Every vote saves its exact time. Daily, weekly, monthly, yearly, rolling, and all-time boards update automatically in your time zone without wiping old votes.
- **Vote links everywhere** — Show your vote sites in `/vote`, Minecraft's pause-menu Server Links screen, and ready-made [XaliMenu](https://wiki.xalitoria.com/xali-menu/) GUIs (`xalivote:vote` and `xalivote:top`).
- **Tamper-proof Velocity sync** — Edit your vote links, Server Links, and vote party settings once on Velocity and sync them automatically to every backend Paper/Folia server.
- **Built-in HTTP webhook (Paper)** — Accepts secret-checked HTTP requests (`POST /vote` in JSON format) from vote sites or tools that do not use NuVotifier.

## Requirements

| Software | Required | Notes |
|---|---|---|
| [Paper](https://papermc.io/downloads/paper) or [Folia](https://papermc.io/software/folia) 26.x (Java 25) | Yes | Runs `xali-vote-<version>-paper.jar` (Folia-safe). |
| [Velocity](https://papermc.io/downloads/velocity) 4.x (Java 25) | Optional | Runs `xali-vote-<version>-velocity.jar` to sync `links`, `server-links`, and `party` settings and relay vote parties. |
| [NuVotifier](https://modrinth.com/plugin/nuvotifier) | Yes (Paper & Velocity) | Receives votes and loads before XaliVote. |
| Database | SQLite (default), MariaDB, or MySQL | Use SQLite on a single server, or shared MariaDB/MySQL across a network. |
| [PlaceholderAPI](https://hangar.papermc.io/HelpChat/PlaceholderAPI) | Optional (Paper) | Adds `%xvote_...%` placeholders read straight from memory. |
| [XaliMenu](https://wiki.xalitoria.com/xali-menu/) (`0.8.0+`) | Optional (Paper) | Adds `/vote` and `/vote top` GUIs, catalogs, and click actions. |
| [XaliRedeem](https://wiki.xalitoria.com/xali-redeem/) | Optional (Paper) | Unlocks `vouchers` in `rewards.yml` and vote-count voucher checks. |
| XaliStaff (`0.2.0+`) | Optional (Velocity) | Adds the live `vote-spy` channel and `{votes-*}` values for `modules.yml`. |

## Quick Start

1. Install **NuVotifier** and `xali-vote-<version>-paper.jar` in `plugins/`, then start the server once to create `config.yml`, `rewards.yml`, and `messages.yml`.
2. Add your vote sites and set `proxy.enabled` in `config.yml`:

   **File:** `plugins/XaliVote/config.yml`
   ```yaml
   proxy:
     enabled: false               # Single server; set to true behind Velocity

   links:                         # Shown in /vote, XaliMenu, and Server Links
     - name: "Minecraft Servers"
       url: "https://example.com/vote"
       description: "Vote once every 24 hours"
     - name: "Top Servers"
       url: "https://top.example.org/vote"

   party:
     enabled: true                # Trigger a vote party every 25 votes
     votes: 25
     commands:
       - "give {player} diamond 2"
     once:
       - "say Vote party #{party}! Everyone online got 2 diamonds!"
   ```

3. Add your reward rules directly at the top level of `rewards.yml` (do not wrap them under a `rules:` key):

   **File:** `plugins/XaliVote/rewards.yml`
   ```yaml
   every_vote:                    # Runs on every vote
     after: 1
     every: 1
     commands:
       - "eco give {player} 250"

   fifth_bonus:                   # Extra reward on votes 5, 10, 15, ...
     after: 5
     every: 5
     commands:
       - "xalicrates give {player} vote 1 virtual"
   ```

4. Reload XaliVote and send a test vote:

   ```text
   /vote reload
   /testvote Steve
   /vote links
   ```

   *(Run `/testvote` with just the player's name — check NuVotifier's `/testvote` help if you want to pass a custom service name.)*

   **What you see in-game for `/vote links`:**

   ```text
   XALIVOTE > Vote for the server, every site counts:
   » Minecraft Servers - Vote once every 24 hours
   » Top Servers
   ```

> [!TIP]
> Running Velocity? Install `xali-vote-<version>-velocity.jar` on the proxy, point every server at one shared MariaDB or MySQL database, and set up `links`, `server-links`, and `party` in `plugins/xalivote/config.yml`. See [Network Setup](Network-Setup).

## Documentation

| Page | Contents |
|---|---|
| [Installation](Installation) | Requirements, Paper and Velocity setup, database setup, building from source, and uninstalling. |
| [Configuration](Configuration) | Starter configs and full key guides for `config.yml`, `rewards.yml`, `messages.yml`, and Velocity files. |
| [Rewards and Parties](Rewards-and-Parties) | Reward stacking (`after`, `every`, `exclude`), XaliRedeem vouchers, offline queues, vote parties, webhooks, and leaderboards. |
| [Network Setup](Network-Setup) | Velocity sync, signed relay security, shared database setup, rewardless lobby queuing, and XaliStaff integration. |
| [Commands and Permissions](Commands-and-Permissions) | Paper (`/vote`) and Velocity (`/xalivotev`) commands, examples, permissions, and LuckPerms setup. |
| [Placeholders](Placeholders) | Scoreboard, hologram, chat, XaliMenu, and XaliStaff examples, plus every `%xvote_...%` and message placeholder. |
| [Troubleshooting](Troubleshooting) | Clear causes and fixes for NuVotifier, webhooks, offline queues, Velocity sync, duplicate votes, time zones, and menus. |

## External Resources

- **License**: GPL-3.0-or-later ([`LICENSE`](https://github.com/Xalitoria/xali-vote/blob/main/LICENSE))
- **GitHub**: [Xalitoria/xali-vote](https://github.com/Xalitoria/xali-vote) ([Releases](https://github.com/Xalitoria/xali-vote/releases), [Issues](https://github.com/Xalitoria/xali-vote/issues))
- **Documentation**: [PaperMC Docs](https://docs.papermc.io/paper/), [Velocity Docs](https://docs.papermc.io/velocity/), [NuVotifier](https://modrinth.com/plugin/nuvotifier), [PlaceholderAPI Wiki](https://wiki.placeholderapi.com/)
