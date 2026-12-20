# XaliVote

**XaliVote** is a Folia-safe voting plugin for Paper, Folia, and Velocity networks. It receives votes from NuVotifier or voting-site HTTP webhooks, runs per-vote and milestone rewards, triggers automatic vote parties, and tracks rolling leaderboards with optional XaliMenu and XaliRedeem integration.

**AI assistance:** We use AI to help write code, tests, and docs. A human carefully reviews and tests everything before release.

> [!WARNING]
> **0.x.x — Early Development:** XaliVote is on `0.7.4` and in active development. Configs, commands, and saved data can change between minor updates. Back up your server and check the release notes or commit log before updating.

## Documentation

Read the full guides on the **[Xalitoria Wiki](https://wiki.xalitoria.com/xali-vote/)**, or browse the Markdown sources in [`wiki/`](wiki/):

- [Home](wiki/Home.md) — overview and quick start
- [Installation](wiki/Installation.md) — Paper, Folia, and Velocity setup
- [Configuration](wiki/Configuration.md) — `config.yml`, vote links, and webhook receiver
- [Rewards and Parties](wiki/Rewards-and-Parties.md) — reward rules, milestones, streaks, and vote parties
- [Network Setup](wiki/Network-Setup.md) — Velocity relay, shared SQL, and queued offline rewards
- [Commands and Permissions](wiki/Commands-and-Permissions.md) — `/vote`, `/voteparty`, `/votetop`, and staff commands
- [Placeholders](wiki/Placeholders.md) — PlaceholderAPI (`%xvote_...%`) and language placeholders
- [Troubleshooting](wiki/Troubleshooting.md) — common fixes and diagnostics

## Features

- **Flexible vote intake:** listens to NuVotifier and signed/secret HTTP webhooks from voting sites.
- **Rewards and vote parties:** supports random/tiered rewards, cumulative milestones, offline queuing, and server-wide vote parties.
- **Rolling leaderboards:** event-backed daily, weekly, monthly, and all-time rankings with `/votetop` and XaliMenu GUIs.
- **Network sync:** relays votes across Paper/Folia servers behind Velocity using signed plugin messages.

## Requirements

- **Server:** Paper or Folia `26.x` on **Java 25** (declares `api-version: 1.21`; Velocity `4.x` optional for network sync).
- **Required plugin:** NuVotifier (`Votifier` on Paper, `nuvotifier` on Velocity).
- **Optional integrations:** PlaceholderAPI, XaliMenu, XaliRedeem, XaliStaff.

## Building

From the workspace root (see [`../README.md`](../README.md)):

```console
user $ scripts/xali build vote --jar
```

Paper and Velocity jars are written to `build/libs/vote/`.

## License

Copyright (C) 2026 Xalitoria. Licensed under the **GNU General Public License v3.0 or later** (`GPL-3.0-or-later`), see [`LICENSE`](LICENSE).
