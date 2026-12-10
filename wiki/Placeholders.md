# Placeholders

XaliVote provides placeholders in four contexts:

1. PlaceholderAPI (`%xvote_...%`) on Paper/Folia
2. Message templates (`messages.yml`) via `SafeFiller` on Paper/Folia
3. XaliMenu catalogs and actions (`xalivote:*`) on Paper/Folia
4. XaliStaff module values (`{votes-*}`) on Velocity

---

## PlaceholderAPI (`%xvote_...%`)

When PlaceholderAPI is installed on Paper/Folia, XaliVote registers a persistent expansion with identifier `xvote`.

> [!NOTE]
> All `%xvote_...%` placeholders read from memory without blocking the main or region thread on SQL.
>
> * Online all-time totals (`%xvote_votes%`) load on join, update immediately on local votes, and refresh every `top.refresh`.
> * Offline totals and per-player timed totals (`%xvote_votes_<period>%`) use an asynchronous `OfflineCache`: the first request triggers a background SQL query (returning `""` briefly), entries refresh after 30 seconds, and unused entries evict after 10 minutes.

### Player placeholders

| Placeholder | Returns | Sample output |
|---|---|---|
| `%xvote_votes%` | All-time vote count (`0` if never voted; `""` briefly on cold cache for offline players). | `42` |
| `%xvote_votes_<period>%` | Votes in `<period>` (async cached, up to 30s behind). | `12` |
| `%xvote_position%` | All-time rank (`1`..`top.size`), or `""` if outside `top.size`. | `3` |
| `%xvote_position_<period>%` | Rank in `<period>`, or `""` if outside `top.size`. | `1` |

### Leaderboard placeholders

| Placeholder | Returns | Sample output |
|---|---|---|
| `%xvote_top_name_<n>%` | Username at all-time rank `<n>` (`1`-indexed), or `""`. | `Alex` |
| `%xvote_top_votes_<n>%` | Vote count at all-time rank `<n>`, or `""`. | `128` |
| `%xvote_top_<period>_name_<n>%` | Username at rank `<n>` for `<period>`, or `""`. | `Steve` |
| `%xvote_top_<period>_votes_<n>%` | Vote count at rank `<n>` for `<period>`, or `""`. | `24` |

Valid `<period>` keys: `day`, `week`, `month`, `year`, `rolling_day`, `rolling_week`, `rolling_month`, `rolling_year`, `all`. See [Time-bounded leaderboards](Rewards-and-Parties#time-bounded-leaderboards).

### Vote party and link placeholders

| Placeholder | Returns | Sample output |
|---|---|---|
| `%xvote_party_progress%` | Votes counted toward the next party. | `18` |
| `%xvote_party_needed%` | Votes required per party (`party.votes`). | `25` |
| `%xvote_party_remaining%` | Votes remaining (`max(party.votes - progress, 0)`). | `7` |
| `%xvote_parties%` | Total vote parties triggered. | `14` |
| `%xvote_party_enabled%` | `true` or `false`. | `true` |
| `%xvote_links%` | Number of valid configured vote links. | `4` |

---

### Usage examples

#### Scoreboard / TAB vote party tracker

**File:** `plugins/TAB/config.yml`
```yaml
scoreboards:
  default:
    title: "&d&lSERVER"
    lines:
      - "&fVotes: &d%xvote_votes% &7(Month: %xvote_votes_month%)"
      - "&fParty: &a%xvote_party_progress%&7/&f%xvote_party_needed% &7(%xvote_party_remaining% left)"
      - "&7Total parties: &f%xvote_parties%"
```

Sample output:

```text
Votes: 42 (Month: 12)
Party: 18/25 (7 left)
Total parties: 14
```

#### Monthly top voters hologram

**Hologram lines** (e.g. DecentHolograms or FancyHolograms)
```yaml
lines:
  - "&d&lTop Voters &7(This Month)"
  - "&e#1 &f%xvote_top_month_name_1% &7- &d%xvote_top_month_votes_1%"
  - "&7#2 &f%xvote_top_month_name_2% &7- &d%xvote_top_month_votes_2%"
  - "&6#3 &f%xvote_top_month_name_3% &7- &d%xvote_top_month_votes_3%"
```

Sample output:

```text
Top Voters (This Month)
#1 Steve - 24
#2 Alex - 19
#3 Notch - 15
```

#### Chat hover / player stats

```yaml
hover:
  - "&fAll-time votes: &a%xvote_votes% &7(Rank #%xvote_position%)"
  - "&fThis month: &a%xvote_votes_month%"
  - "&7Vote on %xvote_links% sites with /vote"
```

Sample output:

```text
All-time votes: 42 (Rank #3)
This month: 12
Vote on 4 sites with /vote
```

### Using placeholders with XaliRedeem

[XaliRedeem](https://github.com/Xalitoria/xali-redeem) vouchers can require a minimum vote count via a `placeholder` condition:

```yaml
conditions:
  - type: placeholder
    value: "%xvote_votes%"
    operator: ">="
    expected: "10"
```

---

## Internal message placeholders (`messages.yml`)

Paper's `messages.yml` uses `SafeFiller` (`Locale.ROOT`), escaping player-supplied strings so names cannot inject MiniMessage tags or click events.

### Format modifiers

Placeholders in `messages.yml` support `LocalizedPlaceholders` modifiers (`{name|format}` or `{name|format:arg}`):

| Modifier | Input type | Example | Output |
|---|---|---|---|
| *(none)* | Any | `{votes}` | `1250` |
| `number`, `number:<decimals>` | Number | `{votes\|number}` | `1,250` |
| `plural:<one>,<other>` | Number | `{votes\|plural:vote,votes}` | `vote` for `1`, `votes` otherwise |
| `duration`, `duration:ms` | Seconds / ms | `{time\|duration}` | Human-readable duration |
| `date:<pattern>` | Epoch ms / Instant | `{at\|date:yyyy-MM-dd}` | UTC formatted date |
| `upper`, `lower` | Text | `{name\|upper}` | Uppercased or lowercased text |

### Available placeholders by view

| View (`messages.yml` keys) | Placeholders |
|---|---|
| Links (`links-header`, `links-footer`) | `{count}`, `{label}`, `{command}` |
| Link entry (`link-line`, `link-description`, `link-hover`) | `{name}`, `{url}`, `{description}`, `{count}`, `{label}`, `{command}` (admin values keep formatting) |
| Link opened (`link-opened`) | `{url}` |
| Top voters (`top-header`, `top-header-period`, `top-empty`, `top-footer`) | `{period}`, `{period_key}`, `{previous_page}`, `{current_page}`, `{next_page}`, `{last_page}`, `{per_page}`, `{elements}`, `{label}`, `{command}` |
| Top entries (`top-line`, `top-yours`) | All Top voters placeholders plus `{position}`, `{name}`, `{player}`, `{votes}` |
| Stats (`votes`) | `{name}`, `{player}`, `{votes}`, `{position}` (empty if unranked), `{day}`, `{week}`, `{month}`, `{year}`, `{rolling_day}`, `{rolling_week}`, `{rolling_month}`, `{rolling_year}`, `{label}`, `{command}` |
| Vote party (`party-header`, `party-progress`, `party-footer`) | `{progress}`, `{votes}`, `{remaining}`, `{parties}`, `{label}`, `{command}` |
| Errors & admin | `unknown-player`: `{name}`, `{player}`, `{label}`; `unknown-period`: `{period}`; `menus-reset`: `{menus}`; `menus-unknown`: `{name}`, `{menus}`; `reloaded`: `{links}`, `{party}`, `{proxy}`; `reload-failed`: `{error}` |

---

## XaliMenu catalogs and action

When [XaliMenu](https://github.com/Xalitoria/xali-menu) (`0.8.0+`) is installed and `menu.enabled: true`, XaliVote registers menus under namespace `xalivote` (`xalivote:vote`, `xalivote:top`) and exposes:

| Type | Identifier | Placeholders / parameters |
|---|---|---|
| Catalog | `xalivote:links` | `{index}` (1-indexed), `{name}`, `{url}`, `{host}`, `{description}` |
| Catalog | `xalivote:top` | `{position}`, `{name}`, `{votes}`, `{uuid}` (cached offline UUID, or `""`) |
| Action | `xalivote:link` | `url` (required, `http`/`https`), `name` (optional, default `"{name}"`). Sends `link-opened` as a clickable chat link. |

> [!NOTE]
> XaliMenu passes catalog values through `verbatim()`, stripping color codes. Apply colors in the menu item's `name` and `lore` templates instead.

---

## XaliStaff values (Velocity)

When XaliStaff (`0.2.0+`) is installed on Velocity, XaliVote registers non-blocking values for `modules.yml` (15-second TTL cache, refreshed immediately on live votes and parties):

| Value | Description | Sample output |
|---|---|---|
| `{votes-total}` | Target player's all-time vote total. | `42` |
| `{votes-pending}` | `yes` if unclaimed votes exist in `<prefix>votes`, else `no`. | `yes` |
| `{votes-party}` | Current progress as `<progress>/<votes>`, or `off` when `party.enabled: false`. | `18/25` |
| `{votes-parties}` | Total vote parties triggered. | `14` |
