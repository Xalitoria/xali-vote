# Placeholders

XaliVote provides placeholders in four contexts:

1. **PlaceholderAPI (`%xvote_...%`)** on Paper/Folia
2. **Internal message templates (`messages.yml`)** via `SafeFiller` on Paper/Folia
3. **XaliMenu catalogs and actions (`xalivote:*`)** on Paper/Folia
4. **XaliStaff module values (`{votes-*}`)** on Velocity

---

## PlaceholderAPI (`%xvote_...%`)

When **PlaceholderAPI** is installed on Paper/Folia, XaliVote registers a persistent expansion with identifier **`xvote`**.

> [!NOTE]
> Every `%xvote_...%` placeholder answers **from memory** (never blocking the main/region thread on SQL), making them safe for scoreboards, tab lists, holograms, and XaliMenu updates.
>
> * Online player all-time totals (`%xvote_votes%`) are loaded on join, updated immediately on local votes, and refreshed every `top.refresh`.
> * Offline player totals and per-player period counts (`%xvote_votes_<period>%`) use an asynchronous `OfflineCache`: the first request triggers a background database query (returning `""` until it completes), cached values refresh when older than **30 seconds**, and entries unused for **10 minutes** are evicted.

### Player Placeholders

| Placeholder | Returns | Notes |
|---|---|---|
| `%xvote_votes%` | Player's all-time vote count | Returns `0` if no player context or never voted; `""` briefly on cold cache for an offline player. |
| `%xvote_votes_<period>%` | Player's votes in `<period>` | Example: `%xvote_votes_week%`, `%xvote_votes_rolling_month%`. Async cached (up to 30s behind). |
| `%xvote_position%` | Player's all-time leaderboard rank (`1`..`top.size`) | Returns `""` if the player is not within the top `top.size` places. |
| `%xvote_position_<period>%` | Player's leaderboard rank in `<period>` | Example: `%xvote_position_day%`, `%xvote_position_rolling_week%`. Returns `""` outside `top.size`. |

### Leaderboard Placeholders

| Placeholder | Returns | Notes |
|---|---|---|
| `%xvote_top_name_<n>%` | Username at all-time rank `<n>` (`1`-indexed) | Returns `""` if `<n>` exceeds available entries or `top.size`. |
| `%xvote_top_votes_<n>%` | Vote count at all-time rank `<n>` | Returns `""` if `<n>` exceeds available entries or `top.size`. |
| `%xvote_top_<period>_name_<n>%` | Username at rank `<n>` for `<period>` | Example: `%xvote_top_week_name_1%`, `%xvote_top_rolling_day_name_3%`. |
| `%xvote_top_<period>_votes_<n>%` | Vote count at rank `<n>` for `<period>` | Example: `%xvote_top_month_votes_1%`, `%xvote_top_rolling_year_votes_5%`. |

Valid `<period>` keys: `day`, `week`, `month`, `year`, `rolling_day`, `rolling_week`, `rolling_month`, `rolling_year`, `all`.

### Vote Party and Link Placeholders

| Placeholder | Returns |
|---|---|
| `%xvote_party_progress%` | Votes currently counted toward the next vote party. |
| `%xvote_party_needed%` | Votes required to trigger a party (`party.votes`). |
| `%xvote_party_remaining%` | Votes still needed (`max(party.votes - progress, 0)`). |
| `%xvote_parties%` | Total number of vote parties triggered so far. |
| `%xvote_party_enabled%` | `true` or `false`. |
| `%xvote_links%` | Number of valid configured vote links. |

### Using Placeholders with XaliRedeem

[XaliRedeem](https://github.com/Xalitoria/xali-redeem) vouchers can gate redemption behind a player's vote count using a `placeholder` condition:

```yaml
conditions:
  - type: placeholder
    value: "%xvote_votes%"
    operator: ">="
    expected: "10"
```

---

## Internal Message Placeholders (`messages.yml`)

Paper's `messages.yml` uses `SafeFiller` (`Locale.ROOT`), which automatically escapes player-supplied strings so names cannot inject MiniMessage tags or click events.

### Format Modifiers

Any numeric, timestamp, or text placeholder in `messages.yml` supports `LocalizedPlaceholders` modifiers (`{name|format}` or `{name|format:arg}`):

| Modifier | Input Type | Example | Output |
|---|---|---|---|
| *(none)* | Any | `{votes}` | Raw string (`1250`) |
| `number`, `number:<decimals>` | Number | `{votes\|number}` | Grouped number (`1,250`) |
| `plural:<one>,<other>` | Number | `{votes\|plural:vote,votes}` | `vote` for `1`, `votes` for all other numbers |
| `duration`, `duration:ms` | Seconds / ms | `{time\|duration}` | Human-readable duration |
| `date:<pattern>` | Epoch ms / Instant | `{at\|date:yyyy-MM-dd}` | UTC formatted date |
| `upper`, `lower` | Text | `{name\|upper}` | Uppercased or lowercased text |

### Available Placeholders by View

| View (`messages.yml` keys) | Placeholders |
|---|---|
| **Links** (`links-header`, `links-footer`) | `{count}`, `{label}`, `{command}` |
| **Link entry** (`link-line`, `link-description`, `link-hover`) | `{name}`, `{url}`, `{description}`, `{count}`, `{label}`, `{command}` (admin-authored values keep formatting) |
| **Link clicked from menu** (`link-opened`) | `{url}` |
| **Top voters** (`top-header`, `top-header-period`, `top-empty`, `top-footer`) | `{period}`, `{period_key}`, `{previous_page}`, `{current_page}`, `{next_page}`, `{last_page}`, `{per_page}`, `{elements}`, `{label}`, `{command}` |
| **Top entries** (`top-line`, `top-yours`) | All **Top voters** placeholders above plus `{position}`, `{name}`, `{player}`, `{votes}` |
| **Stats** (`votes`) | `{name}`, `{player}`, `{votes}`, `{position}` (empty if unranked), `{day}`, `{week}`, `{month}`, `{year}`, `{rolling_day}`, `{rolling_week}`, `{rolling_month}`, `{rolling_year}`, `{label}`, `{command}` |
| **Vote party** (`party-header`, `party-progress`, `party-footer`) | `{progress}`, `{votes}`, `{remaining}`, `{parties}`, `{label}`, `{command}` |
| **Errors & admin** | `unknown-player`: `{name}`, `{player}`, `{label}`; `unknown-period`: `{period}`; `menus-reset`: `{menus}`; `menus-unknown`: `{name}`, `{menus}`; `reloaded`: `{links}`, `{party}`, `{proxy}`; `reload-failed`: `{error}` |

---

## XaliMenu Catalogs and Action

When [XaliMenu](https://github.com/Xalitoria/xali-menu) (`0.8.0+`) is installed and `menu.enabled: true`, XaliVote registers its menus under namespace **`xalivote`** (`xalivote:vote` and `xalivote:top`) and exposes two catalogs and one action for any menu to use:

| Type | Identifier | Placeholders / Parameters |
|---|---|---|
| **Catalog** | `xalivote:links` | `{index}` (1-indexed), `{name}`, `{url}`, `{host}`, `{description}` |
| **Catalog** | `xalivote:top` | `{position}`, `{name}`, `{votes}`, `{uuid}` (cached offline UUID if known, else `""`) |
| **Action** | `xalivote:link` | `url` (required, must resolve to `http`/`https`), `name` (optional, default `"{name}"`). Sends `messages.yml`'s `link-opened` in chat as a clickable URL. |

> [!NOTE]
> XaliMenu passes catalog element values through `verbatim()`, stripping color codes from values. Apply colors in the menu item's `name` and `lore` template instead.

---

## XaliStaff Values (Velocity)

When [XaliStaff](https://github.com/Xalitoria/xali-staff) (`0.2.0+`) is installed on Velocity, XaliVote registers the following non-blocking values for XaliStaff's `modules.yml` (cached for 15 seconds, refreshed immediately on live votes and parties):

| Value | Description |
|---|---|
| `{votes-total}` | All-time vote total of the target player. |
| `{votes-pending}` | `yes` if the player has unclaimed offline votes in `<prefix>votes`, otherwise `no`. |
| `{votes-party}` | Current vote party progress formatted as `<progress>/<votes>`, or `off` when `party.enabled: false`. |
| `{votes-parties}` | Total number of vote parties triggered so far. |
