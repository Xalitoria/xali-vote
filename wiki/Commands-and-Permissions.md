# Commands and Permissions

Players use `/vote` to open vote links, check vote party progress, and view top voters. Admins reload configs and reset default menus with `/vote reload` and `/xalivotev`. All database commands (like `/vote stats`) run in the background so they never freeze Paper or Folia.

## Paper / Folia Commands

**Main command:** `/xalivote`  
**Aliases:** `/vote`, `/xvote`, `/votes`, `/xvotes`

| Command | Permission | Description |
|---|---|---|
| `/vote` | `xalivote.use` | Opens `menu.name` when XaliMenu is installed and on; otherwise prints clickable vote links in chat. |
| `/vote links` | `xalivote.use` | Always prints clickable vote links in chat. Clicking a link opens it in your browser. |
| `/vote menu` | `xalivote.use` | Opens the vote menu. Falls back to chat links if XaliMenu is missing or run from the console. |
| `/vote top [page]` | `xalivote.use` | With no `page` and XaliMenu on, opens `menu.top` (all-time board). With a `page` (`1+`) or without XaliMenu, prints the all-time board in chat. |
| `/vote top <period> [page]` | `xalivote.use` | Prints the chat leaderboard for `<period>`: `day`, `week`, `month`, `year`, `rolling_day`, `rolling_week`, `rolling_month`, `rolling_year`, or `all`. Tab-completes period names. |
| `/vote party` | `xalivote.use` | Shows vote party progress, votes left, and total parties held (or `party-off` if disabled). |
| `/vote stats [player]` | `xalivote.use` | Shows vote totals for `[player]` (defaults to yourself; console must pass a name). |
| `/vote admin menus reset [menu]` | `xalivote.admin` | Restores default `vote`, `top`, or both menus in `plugins/XaliVote/menus/`, backs up edited files as `<name>.conf.bak`, and refreshes XaliMenu. |
| `/vote reload` | `xalivote.admin` | Checks and reloads `config.yml`, `rewards.yml`, and `messages.yml` safely (errors leave running settings untouched). |

> [!TIP]
> XaliVote does not include a `/vote fakevote` command. Test rewards and vote parties using NuVotifier's `/testvote <player>` command (check NuVotifier's `/testvote` help to pass a custom service name) or Paper's [HTTP webhook](Rewards-and-Parties#http-webhook-voting-paper-only).

## Common Examples

- Open the vote GUI or print clickable vote links: `/vote`
- Always print clickable vote links in chat: `/vote links`
- View page 1 of this month's top voters: `/vote top month`
- View page 2 of the last 7 days' top voters: `/vote top rolling_week 2`
- Check vote party progress: `/vote party`
- View Steve's vote count: `/vote stats Steve`
- Reload `config.yml`, `rewards.yml`, and `messages.yml` on Paper: `/vote reload`
- Restore default `vote.conf` and `top.conf` (keeps `.conf.bak`): `/vote admin menus reset`
- *(Velocity)* Show link count, party goal, and sync status: `/xalivotev`
- *(Velocity)* Reload proxy config and sync settings to backends: `/xalivotev reload`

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
| `/xalivotev` | `xalivote.admin` | Shows how many vote links are set, the vote party goal, and whether syncing to backend servers is turned on. |
| `/xalivotev reload` | `xalivote.admin` | Safely checks and reloads Velocity's `config.yml` and `rewards.yml`, then sends updated settings to all backend servers with online players. |

## Permissions

| Permission | Platform | Default | Grants |
|---|---|---|---|
| `xalivote.use` | Paper / Folia | `true` | `/vote`, `/vote links`, `/vote menu`, `/vote top`, `/vote party`, and `/vote stats`. |
| `xalivote.admin` | Paper / Folia, Velocity | `op` (Paper) | `/vote reload`, `/vote admin menus reset`, `/xalivotev`, `/xalivotev reload`, and the XaliStaff `vote-spy` channel on Velocity. |

## Quick LuckPerms Setup

`xalivote.use` is already on for everyone on Paper. On Velocity, grant `xalivote.admin` directly because Velocity has no `op` default.

Grant admin commands (Paper and Velocity) and Velocity XaliStaff `vote-spy`:

```text
/lp group admin permission set xalivote.admin true
```

Optional — explicitly grant player commands or block `/vote` on a specific server like `auth`:

```text
/lp group default permission set xalivote.use true
/lp group default permission set xalivote.use false server=auth
```
