# Rewards and Parties

Every valid vote adds 1 to the player's all-time vote count, saves a timestamped log entry for leaderboards, delivers or queues their rewards, and moves the vote party counter forward.

## Username Validation

Before counting a vote or running commands, XaliVote checks that the username looks like a real Minecraft name. XaliVote accepts usernames from 3 to 24 characters (covering Java Edition letters, numbers, and underscores plus optional Bedrock/Floodgate prefixes `.`, `*`, `+`, `-`, `~`, or `!`). Invalid names (like `@a`, names with spaces, or color tags) are ignored and logged without touching the database or running commands.

## Reward Rules (`rewards.yml`)

Votes are counted per username (capital letters don't matter). A player's first vote is vote #1. For vote number `n`, XaliVote checks `rewards.yml` in three steps:

1. **Match:** A rule matches if `n` is at least `after` and falls on every `every` votes from there (for example, `after: 5, every: 5` matches votes `5, 10, 15, 20...`). Any `every` value below `1` acts like `1`.
2. **Exclude:** Matching rules stack by default. If a matching rule lists another matching rule under `exclude`, it steps aside for that vote.
3. **Run rewards:** For every remaining matching rule, XaliVote runs `commands` (replacing `{player}` with the voter's username) and then gives `vouchers`.

> [!NOTE]
> `rewards.yml` works purely on all-time vote counts (`after`, `every`, `exclude`, `commands`, `vouchers`). For random drops or crate keys, run a crate or voucher command (like [XaliCrates](https://wiki.xalitoria.com/xali-crates/) or [XaliRedeem](https://wiki.xalitoria.com/xali-redeem/)) inside `commands` or `vouchers`.

### Example Rewards File

**File:** `plugins/XaliVote/rewards.yml`
```yaml
# Runs on every vote unless milestone or mega-milestone also matches
basic-vote:
  after: 1
  every: 1
  exclude:
    - milestone
    - mega-milestone
  commands:
    - "eco give {player} 250"
    - "give {player} diamond 1"

# One-time welcome bonus on vote #1 (a huge `every` prevents repeats)
first-vote:
  after: 1
  every: 1000000
  commands:
    - "say Welcome to voting, {player}!"
    - "give {player} golden_apple 2"

# Runs on votes 5, 10, 15, 20, ... unless mega-milestone also matches
milestone:
  after: 5
  every: 5
  exclude:
    - mega-milestone
  commands:
    - "eco give {player} 1000"
  vouchers:
    vote-crate: 1

# Runs on votes 10, 20, 30, ... (replaces both basic-vote and milestone)
mega-milestone:
  after: 10
  every: 10
  commands:
    - "eco give {player} 5000"
  vouchers:
    legendary-crate: 1
```

> [!TIP]
> Want `mega-milestone` every 50 votes instead of every 10? Change `after: 50` and `every: 50`.

### Walkthrough: Vote #1, #5, and #10

Using the `rewards.yml` above:

| Vote # | Rules Matched | Skipped by `exclude` | Rewards Given |
|---|---|---|---|
| `#1` | `basic-vote`, `first-vote` | None | Both stack: `$250`, `1 diamond`, `2 golden_apple`, and welcome broadcast. |
| `#2`–`#4` | `basic-vote` | None | `$250` and `1 diamond`. |
| `#5` | `basic-vote`, `milestone` | `basic-vote` (its `exclude` list includes `milestone`) | Only `milestone`: `$1,000` and `1x vote-crate` voucher. |
| `#10` | `basic-vote`, `milestone`, `mega-milestone` | `basic-vote` and `milestone` | Only `mega-milestone`: `$5,000` and `1x legendary-crate` voucher. |

### XaliRedeem Vouchers (Paper Only)

When [XaliRedeem](https://wiki.xalitoria.com/xali-redeem/) is installed on Paper, each `<id>: <amount>` entry under `vouchers` (with `amount > 0`) runs:

```text
xaliredeem admin give {player} <id> <amount>
```

- Voucher IDs may only contain lowercase letters, numbers, underscores (`_`), and hyphens (`-`). Invalid IDs are skipped with a console warning.
- If XaliRedeem is not installed on Paper, XaliVote logs a warning on startup/reload and skips voucher lines.
- Velocity also skips `vouchers` with a warning because XaliRedeem is Paper-only — put vouchers on backend Paper servers instead.
- If `rewards.yml` has **only** voucher rules (no `commands`) on Velocity, or on Paper without XaliRedeem (or with only invalid IDs or amounts `<= 0`), XaliVote treats this server as not giving direct rewards and leaves votes queued until a server with XaliRedeem claims them.
- If **any** rule runs a command, this server counts as rewarding — the command runs and only the missing voucher is skipped.
- XaliRedeem vouchers can also require a minimum vote count using `%xvote_votes%` (see [Placeholders](Placeholders#using-placeholders-with-xaliredeem)).

## Offline Vote Queuing and Claiming

1. **Count and log:** XaliVote adds `1` to the player's total and logs the vote safely in one database step. Even two votes arriving at the exact same moment get separate, sequential vote numbers.
2. **Deliver or queue:**
   - If the server has runnable rewards (at least one command, or a valid voucher with XaliRedeem installed) and the player is online, rewards run right away. If the player logs out mid-save, the vote is queued for later.
   - If the player is offline, the vote stays queued with its vote number. The same happens if the server has no runnable rewards (Velocity, an empty lobby, or voucher-only Paper without XaliRedeem).
3. **Claim on join:**
   - Servers with no runnable rewards leave queued votes untouched so players can claim them on a real gameplay server.
   - Rewarding servers claim pending votes one by one (oldest first) so each vote is guaranteed to be rewarded **only once**, even across multiple servers sharing a database.

## Vote Parties

When `party.enabled: true`, every valid vote (online or offline, from any site) adds `1` to the shared vote party counter.

**File:** `plugins/XaliVote/config.yml`
```yaml
party:
  enabled: true
  votes: 50                      # Trigger a party every 50 votes
  commands:
    - "give {player} diamond 2"
    - "eco give {player} 500"
  once:
    - "say Vote party #{party}! Everyone online received a gift ({votes} votes)."
```

**What you see in-game when a player checks `/vote party` and when the party fires:**

```text
XALIVOTE > Vote party
49 of 50 votes counted, 1 to go. Parties so far: 13.

[Server] Vote party #14! Everyone online received a gift (50 votes).
```

### How Parties Fire

- **Single trigger across your network:** Even if multiple votes arrive at once on different servers, only one server or proxy claims each party number.
- **`party.once` vs. `party.commands`:**
  - `party.once` runs once on whichever server or proxy triggered the party (`{party}`, `{votes}`).
  - `party.commands` runs once for each online player with a valid username (`{player}`, `{party}`, `{votes}`).
- **Cross-server relay:** Behind Velocity with `proxy.enabled: true`, the triggering server sends a signed party notice over `xalivote:main` so every other server runs `party.commands` for its own online players. See [Network Setup](Network-Setup#vote-party-relay).
- **Duplicate protection:** Each server remembers the last 128 party numbers so a party never runs twice.
- **Lowering `party.votes`:** If you lower `party.votes` below the current progress, the next vote triggers any overdue parties (up to `20` per vote).

## HTTP Webhook Voting (Paper Only)

Paper includes a built-in HTTP webhook (`POST /vote`) for vote sites or custom tools that do not use NuVotifier. **NuVotifier** (or VotifierPlus providing `Votifier`) is still required for XaliVote to load on Paper, even if you only use the HTTP webhook.

### Configuration

**File:** `plugins/XaliVote/config.yml`
```yaml
webhook:
  enabled: true
  host: "127.0.0.1"              # Default "0.0.0.0"; use "127.0.0.1" behind Nginx/Caddy
  port: 8193                     # Avoid 8192 if NuVotifier uses it
  secret: "change-me-to-a-long-random-secret"
```

> [!WARNING]
> By default, `webhook.host` is `"0.0.0.0"` (all network connections). Always set a strong `webhook.secret`, and either bind `"127.0.0.1"` behind a web proxy or lock down the port with a firewall. If `webhook.secret` is blank, XaliVote never starts the HTTP server (callers get "connection refused", not `401 Unauthorized`).

### Request Format and Authentication

Send `POST /vote` with `Content-Type: application/json` (maximum body size: 16 KiB, or 16,384 bytes):

```json
{
  "username": "Steve",
  "serviceName": "example.com",
  "address": "203.0.113.5",
  "secret": "change-me-to-a-long-random-secret"
}
```

- `username`: Required, 1–32 non-blank characters. The webhook accepts any 1–32 character name with `200 OK` (`"Vote queued"`), then runs [username validation](#username-validation) in the background. Invalid names like `"ab"` or `"@a"` are silently dropped instead of returning `400`.
- `serviceName`: Required, 1–64 non-blank characters.
- `address`: Optional, up to 128 characters.
- **Secret:** Send your `webhook.secret` using `Authorization: Bearer <secret>`, `X-Webhook-Secret: <secret>`, or the JSON `"secret"` field. If you send **both** headers, both must match (and any non-empty JSON `"secret"` must also match). Extra spaces are trimmed only from `Authorization: Bearer`, not from `X-Webhook-Secret` or the JSON `"secret"`.

Test request with `curl`:

```bash
curl -i -X POST http://127.0.0.1:8193/vote \
  -H 'Content-Type: application/json' \
  -H 'Authorization: Bearer change-me-to-a-long-random-secret' \
  -d '{"username":"Steve","serviceName":"example.com"}'
```

| Status | Meaning |
|---|---|
| `200 OK` | Vote accepted and queued for processing (including 1–32 character usernames that later fail background validation and are dropped). |
| `400 Bad Request` | Broken JSON, missing/blank `username` or `serviceName`, or a field is too long. |
| `401 Unauthorized` | Missing or wrong secret. |
| `408 Request Timeout` | The sender took longer than **10 seconds** to finish sending the request body. |
| `413 Payload Too Large` | Request body is larger than 16 KiB (`16,384` bytes). |

## Time-Bounded Leaderboards

Every counted vote saves its exact time and site name. Timed leaderboards read straight from that history, so data never needs to be wiped. Changing `top.time-zone` or `top.week-starts-on` takes effect on the next refresh.

### Supported Periods

| Period | Type | Window |
|---|---|---|
| `day` | Calendar | Midnight to next midnight in `top.time-zone` (23h or 25h on Daylight Saving Time switch days). |
| `week` | Calendar | Current week starting at midnight on `top.week-starts-on` (default `monday`). |
| `month` | Calendar | Midnight on the 1st of this month to the 1st of next month. |
| `year` | Calendar | January 1 at midnight to January 1 of next year. |
| `rolling_day` | Rolling | Last 24 hours. |
| `rolling_week` | Rolling | Last 7 days (`168` hours). |
| `rolling_month` | Rolling | Last 30 days (`720` hours). |
| `rolling_year` | Rolling | Last 365 days (`8760` hours). |
| `all` | All-time | Total all-time votes for every player. |

### Caching and Rollover

- **Ties:** Ranks are numbered **in order (`1, 2, 3`)**, not shared (unlike XaliPlaytime and XaliRefer). Players are sorted by vote count (highest first). Ties are broken alphabetically by username (timed leaderboards sort uppercase before lowercase; `all` uses your database's sort order).
- **Refresh schedule:** All 9 periods reload together every `top.refresh` (default `1m`, minimum `5s`), shortly after a local vote, and one second after midnight in `top.time-zone`.
- **Clean midnight reset:** Once midnight passes in your time zone, yesterday's board clears right away instead of showing yesterday's leaders as today's.
- **XaliMenu `/vote top`:** The default `xalivote:top` GUI shows the `all`-time leaderboard. Use `/vote top <period> [page]` or `%xvote_top_<period>_...%` for timed leaderboards.
