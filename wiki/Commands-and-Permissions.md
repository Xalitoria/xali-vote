# Commands and Permissions

All Paper database commands (such as `/vote stats`) run in the background so they never freeze Paper or Folia.

## Paper / Folia Commands

**Main command:** `/xalivote`  
**Aliases:** `/vote`, `/xvote`, `/votes`, `/xvotes`

| Command | Permission | Description |
|---|---|---|
| `/vote` | `xalivote.use` | Opens `menu.name` when XaliMenu is installed and enabled; otherwise prints clickable vote links in chat. |
| `/vote links` | `xalivote.use` | Always prints clickable vote links in chat. Clicking a link opens it in your browser. |
| `/vote menu` | `xalivote.use` | Opens the vote menu. Falls back to chat links if XaliMenu is missing or if run from the console. |
| `/vote top [page]` | `xalivote.use` | With no `page` and XaliMenu enabled, opens `menu.top` (all-time board). With a `page` (`1+`) or without XaliMenu, prints the all-time board in chat. |
| `/vote top <period> [page]` | `xalivote.use` | Prints the chat leaderboard for `<period>`: `day`, `week`, `month`, `year`, `rolling_day`, `rolling_week`, `rolling_month`, `rolling_year`, or `all`. Tab-completes period names. |
| `/vote party` | `xalivote.use` | Shows vote party progress, votes still needed, and total parties held (or `party-off` if disabled). |
| `/vote stats [player]` | `xalivote.use` | Shows vote totals for `[player]` (defaults to yourself; console must pass a name). |
| `/vote admin menus reset [menu]` | `xalivote.admin` | Restores default `vote`, `top`, or both menus in `plugins/XaliVote/menus/`, backs up edited files as `<name>.conf.bak`, and refreshes XaliMenu. |
| `/vote reload` | `xalivote.admin` | Checks and reloads `config.yml`, `rewards.yml`, and `messages.yml` safely (errors leave running settings untouched). |

> [!TIP]
> XaliVote does not include a `/vote fakevote` command. Test rewards and vote parties using NuVotifier's `/testvote <player> [service]` command or Paper's [HTTP webhook](Rewards-and-Parties#http-webhook-voting-paper-only).

## Common Examples

```text
/vote                       # Open the vote GUI or print clickable vote links
/vote links                 # Always print clickable vote links in chat
/vote top month             # View page 1 of this month's top voters
/vote top rolling_week 2    # View page 2 of the last 7 days' top voters
/vote party                 # Check vote party progress
/vote stats Steve           # View Steve's vote count
/vote reload                # Reload config.yml, rewards.yml, and messages.yml on Paper
/vote admin menus reset     # Restore default vote.conf and top.conf (keeps .conf.bak)
/xalivotev                  # (Velocity) Show link count, party goal, and sync status
/xalivotev reload           # (Velocity) Reload proxy config and sync settings to backends
```

**What you see in-game for `/vote top month`:**

```text
XALIVOTE > Top voters, this month
#1 Steve - 24 votes
#2 Alex - 19 votes
#3 Jordan - 15 votes
```

**What you see in-game for `/vote party`:**

```text
XALIVOTE > Vote party
18 of 25 votes counted, 7 to go. Parties so far: 14.
```

## Velocity Commands

**Main command:** `/xalivotev` (no aliases; admin only)

| Command | Permission | Description |
|---|---|---|
| `/xalivotev` | `xalivote.admin` | Shows proxy status: how many entries are in `links` (including invalid entries that are skipped), the vote party goal (or `off`), and whether the proxy relay is enabled (`servers told` whenever the relay is active, even if 0 players have connected and no backend has received settings yet). |
| `/xalivotev reload` | `xalivote.admin` | Safely validates and reloads Velocity's `config.yml` and `rewards.yml`, then pushes updated settings to all backend servers with online players. |

## Permissions

| Permission | Platform | Default | Grants |
|---|---|---|---|
| `xalivote.use` | Paper / Folia | `true` | `/vote`, `/vote links`, `/vote menu`, `/vote top`, `/vote party`, and `/vote stats`. |
| `xalivote.admin` | Paper / Folia, Velocity | `op` (Paper) | `/vote reload`, `/vote admin menus reset`, `/xalivotev`, `/xalivotev reload`, and the XaliStaff `vote-spy` channel on Velocity. |

## Quick LuckPerms Setup

`xalivote.use` is already enabled for everyone on Paper. On Velocity, grant `xalivote.admin` directly because Velocity has no `op` default:

```text
# Grant admin commands (Paper and Velocity) and Velocity XaliStaff vote-spy
/lp group admin permission set xalivote.admin true

# Optional: grant player commands to the default group
/lp group default permission set xalivote.use true

# Optional: block /vote commands on a specific server like auth
/lp group default permission set xalivote.use false server=auth
```
