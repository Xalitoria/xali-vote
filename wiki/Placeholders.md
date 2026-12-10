# Placeholders

XaliVote provides placeholders in four places:

1. **PlaceholderAPI (`%xvote_...%`)** on Paper and Folia
2. **Message templates (`messages.yml`)** on Paper and Folia
3. **XaliMenu catalogs and actions (`xalivote:*`)** on Paper and Folia
4. **XaliStaff module values (`{votes-*}`)** on Velocity

## PlaceholderAPI (`%xvote_...%`)

When **PlaceholderAPI** is installed on Paper or Folia, XaliVote registers the persistent **`xvote`** expansion (`%xvote_<key>%`).

> [!NOTE]
> Every `%xvote_...%` placeholder reads from memory so it never slows down the server.
>
> - Online all-time totals (`%xvote_votes%`) load on join, update right away on local votes, and refresh every `top.refresh`.
> - Offline totals and timed totals (`%xvote_votes_<period>%`) load in the background on first request (returning `""` briefly), refresh after 30 seconds while in use, and clear after 10 minutes of inactivity.

### Player Placeholders

| Placeholder | Returns | Example |
|---|---|---|
| `%xvote_votes%` | All-time vote count (`0` if never voted; blank briefly while loading offline). | `42` |
| `%xvote_votes_<period>%` | Votes cast inside `<period>` (cached, refreshes every 30s). | `12` |
| `%xvote_position%` | All-time rank (`1` to `top.size`), or `""` if outside `top.size`. | `3` |
| `%xvote_position_<period>%` | Rank inside `<period>`, or `""` if outside `top.size`. | `1` |

### Leaderboard Placeholders

| Placeholder | Returns | Example |
|---|---|---|
| `%xvote_top_name_<n>%` | Username at all-time rank `<n>` (1-based), or `""`. | `Alex` |
| `%xvote_top_votes_<n>%` | Vote count at all-time rank `<n>`, or `""`. | `128` |
| `%xvote_top_<period>_name_<n>%` | Username at rank `<n>` for `<period>`, or `""`. | `Steve` |
| `%xvote_top_<period>_votes_<n>%` | Vote count at rank `<n>` for `<period>`, or `""`. | `24` |

Valid `<period>` keys: `day`, `week`, `month`, `year`, `rolling_day`, `rolling_week`, `rolling_month`, `rolling_year`, `all`. See [Time-Bounded Leaderboards](Rewards-and-Parties#time-bounded-leaderboards).

### Vote Party and Link Placeholders

| Placeholder | Returns | Example |
|---|---|---|
| `%xvote_party_progress%` | Votes counted toward the next party. | `18` |
| `%xvote_party_needed%` | Votes required per party (`party.votes`). | `25` |
| `%xvote_party_remaining%` | Votes still needed (`0` or higher). | `7` |
| `%xvote_parties%` | Total vote parties held so far. | `14` |
| `%xvote_party_enabled%` | `true` or `false`. | `true` |
| `%xvote_links%` | Number of valid vote links configured. | `4` |

### Usage Examples

#### Scoreboard / TAB Vote Party Tracker

**File:** `plugins/TAB/config.yml` (excerpt)
```yaml
scoreboards:
  default:
    title: "&d&lSERVER"
    lines:
      - "&fVotes: &d%xvote_votes% &7(Month: %xvote_votes_month%)"
      - "&fParty: &a%xvote_party_progress%&7/&f%xvote_party_needed% &7(%xvote_party_remaining% left)"
      - "&7Total parties: &f%xvote_parties%"
```

**What you see in-game:**

```text
Votes: 42 (Month: 12)
Party: 18/25 (7 left)
Total parties: 14
```

#### Monthly Top Voters Hologram

**File:** `plugins/DecentHolograms/holograms/top-voters.yml` (excerpt)
```yaml
lines:
  - "&d&lTop Voters &7(This Month)"
  - "&e#1 &f%xvote_top_month_name_1% &7- &d%xvote_top_month_votes_1%"
  - "&7#2 &f%xvote_top_month_name_2% &7- &d%xvote_top_month_votes_2%"
  - "&6#3 &f%xvote_top_month_name_3% &7- &d%xvote_top_month_votes_3%"
```

**What you see in-game:**

```text
Top Voters (This Month)
#1 Steve - 24
#2 Alex - 19
#3 Notch - 15
```

#### Chat Hover Stats

**File:** `plugins/XaliChat/config.yml` (excerpt)
```yaml
hover:
  - "&fAll-time votes: &a%xvote_votes% &7(Rank #%xvote_position%)"
  - "&fThis month: &a%xvote_votes_month%"
  - "&7Vote on %xvote_links% sites with /vote"
```

**What you see in-game:**

```text
All-time votes: 42 (Rank #3)
This month: 12
Vote on 4 sites with /vote
```

### Using Placeholders with XaliRedeem

[XaliRedeem](https://wiki.xalitoria.com/xali-redeem/) vouchers can require a minimum number of votes with a `placeholder` condition:

**File:** `plugins/XaliRedeem/vouchers/veteran.yml` (excerpt)
```yaml
conditions:
  - type: placeholder
    value: "%xvote_votes%"
    operator: ">="
    expected: "10"
```

## Internal Message Placeholders

Paper's `messages.yml` uses named placeholders. Player usernames and untrusted values are escaped automatically so players cannot inject colors or click actions.

### Format Modifiers

Placeholders in `messages.yml` support these modifiers (`{name|format}` or `{name|format:arg}`):

| Modifier | Input Type | Example | Output |
|---|---|---|---|
| *(none)* | Any | `{votes}` | `1250` |
| `number`, `number:<decimals>` | Number | `{votes\|number}` | `1,250` |
| `plural:<one>,<other>` | Number | `{votes\|plural:vote,votes}` | `vote` for `1`, `votes` otherwise |
| `upper`, `lower` | Text | `{name\|upper}` | Uppercased or lowercased text |

### Available Placeholders by View

| View (`messages.yml` Keys) | Placeholders |
|---|---|
| Links (`links-header`, `links-footer`) | `{count}`, `{label}`, `{command}` |
| Link entry (`link-line`, `link-description`, `link-hover`) | `{name}`, `{url}`, `{description}`, `{count}`, `{label}`, `{command}` (admin-set values keep their formatting) |
| Link opened (`link-opened`) | `{url}` |
| Top voters (`top-header`, `top-header-period`, `top-empty`, `top-footer`) | `{period}`, `{period_key}`, `{previous_page}`, `{current_page}`, `{next_page}`, `{last_page}`, `{per_page}`, `{elements}`, `{label}`, `{command}` |
| Top entries (`top-line`, `top-yours`) | All Top voters placeholders plus `{position}`, `{name}`, `{player}`, `{votes}` |
| Stats — totals (`votes`) | `{name}`, `{player}`, `{votes}`, `{position}` *(blank if unranked)*, `{label}`, `{command}` |
| Stats — calendar (`votes`) | `{day}`, `{week}`, `{month}`, `{year}` |
| Stats — rolling (`votes`) | `{rolling_day}`, `{rolling_week}`, `{rolling_month}`, `{rolling_year}` |
| Vote party (`party-header`, `party-progress`, `party-footer`) | `{progress}`, `{votes}`, `{remaining}`, `{parties}`, `{label}`, `{command}` |
| Player / period errors | `unknown-player`: `{name}`, `{player}`, `{label}`; `unknown-period`: `{period}` |
| Menu messages | `menus-reset`: `{menus}`; `menus-unknown`: `{name}`, `{menus}` |
| Reload messages | `reloaded`: `{links}`, `{party}`, `{proxy}`; `reload-failed`: `{error}` |

## XaliMenu Catalogs and Action

When [XaliMenu](https://wiki.xalitoria.com/xali-menu/) (`0.8.0+`) is installed and `menu.enabled: true`, XaliVote registers its default menus (`xalivote:vote` and `xalivote:top`) and exposes:

| Type | Identifier | Placeholders / Settings |
|---|---|---|
| Catalog | `xalivote:links` | `{index}` (1-based), `{name}`, `{url}`, `{host}`, `{description}` |
| Catalog | `xalivote:top` | `{position}`, `{name}`, `{votes}`, `{uuid}` (cached UUID, or `""`) |
| Action | `xalivote:link` | `url` (required `http`/`https`), `name` (optional, default `"{name}"`). Sends `link-opened` as a clickable chat link. |

> [!NOTE]
> Color codes inside XaliMenu catalog values are stripped for safety. Put color formatting directly in your menu item's `name` and `lore` templates instead.

Example XaliMenu vote-links section:

**File:** `plugins/XaliVote/menus/vote.conf` (excerpt)
```hocon
title = "&8Vote &7({page}/{pages})"
size = 54
refresh = 30s
pages {
  catalog { type = "xalivote:links" }
  # `x` marks the slots where catalog items appear (pair with a matching `matrix` block in the full menu)
  layout = ["#########", "#xxxxxxx#", "#xxxxxxx#", "#xxxxxxx#", "#xxxxxxx#", "####p####"]
  cell = "x"
  item {
    material = "paper"
    name = "&a{name}"
    lore = ["&7{description}", "", "&8{host}", "&eClick to get the link"]
    click.any.actions = [{ type = "xalivote:link", url = "{url}", name = "{name}" }, { type = "close" }]
  }
}
```

## XaliStaff Values (Velocity)

When XaliStaff (`0.2.0+`) is installed on Velocity, XaliVote provides four placeholders for `modules.yml` (cached for 15 seconds). When Velocity processes a vote, `{votes-total}` updates right away and party values reload on the next read. `{votes-pending}` waits for the 15-second cache timer to expire, and each live vote resets that timer. Votes and parties processed directly on Paper do not trigger immediate updates:

| Value | Description | Example |
|---|---|---|
| `{votes-total}` | Target player's all-time vote total. | `42` |
| `{votes-pending}` | `yes` if the player has unclaimed offline votes, otherwise `no`. | `yes` |
| `{votes-party}` | Current vote party progress (`<progress>/<votes>`), or `off` when `party.enabled: false`. | `18/25` |
| `{votes-parties}` | Total vote parties triggered. | `14` |

**File:** `plugins/xalistaff/modules.yml` (excerpt)
```yaml
format: "&7Votes: &a{votes-total} &8(&7Pending: &f{votes-pending}&7, Party: &e{votes-party}&8)"
```
