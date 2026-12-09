# Commands and Permissions

## Paper / Folia Commands

Root command: **`/xalivote`**  
Aliases: **`/vote`**, **`/xvote`**, **`/votes`**, **`/xvotes`**

All database reads (`/vote stats`) run asynchronously off the region thread for full Folia compatibility.

| Command | Permission | Description |
|---|---|---|
| `/vote` | `xalivote.use` | Opens the configured vote menu (`menu.name`) for players when XaliMenu is enabled; otherwise prints the clickable vote links in chat. |
| `/vote links` | `xalivote.use` | Displays all valid vote links in chat. Clicking a link opens the URL in the player's browser. |
| `/vote menu` | `xalivote.use` | Opens the vote menu. If XaliMenu is disabled/absent (or run from console), prints `no-menu` and falls back to the chat link list. |
| `/vote top [page]` | `xalivote.use` | Without `page` (and when XaliMenu is enabled for a player), opens `menu.top` (all-time top voters). With a `page` number (1+), or when no menu is available, prints the paged all-time leaderboard in chat. |
| `/vote top <period> [page]` | `xalivote.use` | Prints the paged leaderboard in chat for a specific period: `day`, `week`, `month`, `year`, `rolling_day`, `rolling_week`, `rolling_month`, `rolling_year`, or `all`. Tab-completes period names. |
| `/vote party` | `xalivote.use` | Displays current vote party progress, votes remaining, and total parties held (or `party-off` when disabled). |
| `/vote stats [player]` | `xalivote.use` | Shows vote statistics for `[player]` (defaults to yourself; console must supply a player name). Tab-completes visible online player names. |
| `/vote admin menus reset [menu]` | `xalivote.admin` | Restores shipped `vote`, `top`, or both menus into `plugins/XaliVote/menus/`, backing up any modified file as `<name>.conf.bak`, and re-registers the folder with XaliMenu. |
| `/vote reload` | `xalivote.admin` | Validates and reloads `config.yml`, `rewards.yml`, and `messages.yml`. If any file fails validation or YAML parsing, nothing changes and the error is reported. Re-evaluates webhook, proxy link, hooks, links, and refreshes the leaderboard cache. |

> [!TIP]
> XaliVote does not include a built-in `/vote fakevote` command. To test your reward rules and vote parties, send a test vote using **NuVotifier's** `/testvote <player> [service]` command, or enable the Paper [HTTP webhook](Rewards-and-Parties#http-webhook-voting-paper-only) and post a test payload with `curl`.

---

## Velocity Commands

Root command: **`/xalivotev`** (no aliases; admin-only)

| Command | Permission | Description |
|---|---|---|
| `/xalivotev` | `xalivote.admin` | Prints the proxy's active status: link count, vote party threshold (or `off`), and whether backend servers are being synced (`told` / `not told`). |
| `/xalivotev reload` | `xalivote.admin` | Validates and reloads Velocity's `config.yml` and `rewards.yml` (atomic on error), updates the relay, and pushes new settings to all backend servers with at least one connected player. |

---

## Permissions

XaliVote registers two permission nodes:

| Permission | Platform | Default | Grants |
|---|---|---|---|
| `xalivote.use` | Paper / Folia | `true` (everyone) | Access to `/vote`, `/vote links`, `/vote menu`, `/vote top`, `/vote party`, and `/vote stats`. |
| `xalivote.admin` | Paper / Folia, Velocity | `op` (Paper) | Access to `/vote reload`, `/vote admin menus reset`, `/xalivotev`, `/xalivotev reload`, and the XaliStaff `vote-spy` channel on Velocity. |
