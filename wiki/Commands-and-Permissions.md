# Commands and Permissions

## Paper / Folia commands

Root command: `/xalivote`  
Aliases: `/vote`, `/xvote`, `/votes`, `/xvotes`

Database queries (`/vote stats`) run asynchronously off the region thread for Folia compatibility.

| Command | Permission | Description |
|---|---|---|
| `/vote` | `xalivote.use` | Opens `menu.name` for players when XaliMenu is enabled; otherwise prints clickable vote links in chat. |
| `/vote links` | `xalivote.use` | Prints all valid vote links in chat. Clicking opens the URL in the browser. |
| `/vote menu` | `xalivote.use` | Opens the vote menu. Prints `no-menu` and falls back to chat links if XaliMenu is unavailable or run from console. |
| `/vote top [page]` | `xalivote.use` | Without `page` (with XaliMenu enabled for a player), opens `menu.top` (all-time board). With `page` (`1+`) or without XaliMenu, prints the paged all-time board in chat. |
| `/vote top <period> [page]` | `xalivote.use` | Prints the paged chat leaderboard for `<period>`: `day`, `week`, `month`, `year`, `rolling_day`, `rolling_week`, `rolling_month`, `rolling_year`, or `all`. Tab-completes period names. |
| `/vote party` | `xalivote.use` | Displays vote party progress, votes remaining, and total parties held (or `party-off` when disabled). |
| `/vote stats [player]` | `xalivote.use` | Displays vote totals for `[player]` (defaults to sender; console must specify a name). Tab-completes visible online players. |
| `/vote admin menus reset [menu]` | `xalivote.admin` | Restores shipped `vote`, `top`, or both menus in `plugins/XaliVote/menus/`, backs up modified files as `<name>.conf.bak`, and re-registers the folder with XaliMenu. |
| `/vote reload` | `xalivote.admin` | Validates and reloads `config.yml`, `rewards.yml`, and `messages.yml` atomically (errors leave active settings unchanged). Updates webhook, proxy link, hooks, links, and leaderboard cache. |

> [!TIP]
> XaliVote has no `/vote fakevote` command. Test rewards and vote parties with NuVotifier's `/testvote <player> [service]` command or Paper's [HTTP webhook](Rewards-and-Parties#http-webhook-voting-paper-only).

---

## Common command examples

```text
/vote                       # Open the vote menu or show clickable links in chat
/vote links                 # Always print clickable links in chat
/vote top month             # Show page 1 of this month's top voters
/vote top rolling_week 2    # Show page 2 of the last 7 days' top voters
/vote party                 # Show current vote party progress
/vote stats Steve           # Show Steve's vote count
/xalivote reload            # Reload config.yml, rewards.yml, and messages.yml on Paper
/vote admin menus reset     # Restore shipped vote.conf and top.conf (keeps .conf.bak)
/xalivotev                  # (Velocity) Show link count, party target, and sync status
/xalivotev reload           # (Velocity) Reload proxy config and push settings to backends
```

---

## Velocity commands

Root command: `/xalivotev` (no aliases; admin-only)

| Command | Permission | Description |
|---|---|---|
| `/xalivotev` | `xalivote.admin` | Prints proxy status: link count, vote party threshold (or `off`), and backend sync state (`told` / `not told`). |
| `/xalivotev reload` | `xalivote.admin` | Validates and reloads Velocity's `config.yml` and `rewards.yml` atomically, updates the relay, and pushes new settings to all backend servers with connected players. |

---

## Permissions

| Permission | Platform | Default | Grants |
|---|---|---|---|
| `xalivote.use` | Paper / Folia | `true` | `/vote`, `/vote links`, `/vote menu`, `/vote top`, `/vote party`, and `/vote stats`. |
| `xalivote.admin` | Paper / Folia, Velocity | `op` (Paper) | `/vote reload`, `/vote admin menus reset`, `/xalivotev`, `/xalivotev reload`, and the XaliStaff `vote-spy` channel on Velocity. |

## Quick LuckPerms setup

`xalivote.use` defaults to `true` on Paper. On Velocity, grant `xalivote.admin` explicitly because Velocity has no `op` default:

```text
# Grant admin commands (Paper and Velocity) and Velocity XaliStaff vote-spy
/lp group admin permission set xalivote.admin true

# Optional: explicitly grant player commands to default group
/lp group default permission set xalivote.use true

# Optional: deny /vote commands on a specific backend server
/lp group default permission set xalivote.use false server=auth
```
