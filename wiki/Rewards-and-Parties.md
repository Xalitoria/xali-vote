# Rewards and Parties

Each valid vote increments the player's all-time vote counter, appends a timestamped entry to the vote log, delivers or queues rewards, and advances the vote party counter.

## Username validation

Before counting a vote or running commands, XaliVote validates the username against:

```text
^[.*+~!-]?[A-Za-z0-9_]{3,24}$
```

Standard Java names and Floodgate/Geyser Bedrock prefixes (`.`, `*`, `+`, `-`, `~`, `!`) are accepted. Malformed names (such as `@a`, spaces, or MiniMessage tags) are ignored and logged without database changes or command execution.

---

## Reward rules (`rewards.yml`)

Each player's all-time count starts at `1` in `<prefix>vote_counts` (matched case-insensitively by `player_name_lower`). For vote number `n`, XaliVote evaluates `rewards.yml` in three steps:

1. **Match**: A rule matches when:
   ```text
   n >= after  AND  (n - after) % max(every, 1) == 0
   ```
   Values of `every` below `1` are treated as `1`.
2. **Exclude**: Matching rules stack by default. If a matching rule lists another matching rule's name under `exclude`, it is suppressed for that vote.
3. **Dispatch**: For each remaining rule, XaliVote executes `commands` (replacing `{player}` with the voter's name) and then `vouchers`.

> [!NOTE]
> The reward engine operates strictly on cumulative vote counts (`after`, `every`, `exclude`, `commands`, `vouchers`). It does not provide per-site filters, random chance tables, or daily streaks. Dispatch a crate or voucher command (such as XaliCrates or XaliRedeem) from `commands` or `vouchers` for randomized rewards.

### Example configuration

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

# One-time bonus on vote #1 (high `every` prevents repeats)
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

# Runs on votes 10, 20, 30, ... (suppresses both basic-vote and milestone)
mega-milestone:
  after: 10
  every: 10
  commands:
    - "eco give {player} 5000"
  vouchers:
    legendary-crate: 1
```

> [!TIP]
> To trigger `mega-milestone` every 50 votes instead of every 10, set `after: 50` and `every: 50`.

### Walkthrough: vote #1, #5, and #10

Using the `rewards.yml` above:

| Vote # | Rules matched | Suppressed by `exclude` | Rewards given |
|---|---|---|---|
| `#1` | `basic-vote`, `first-vote` | None | Both stack: `$250`, `1 diamond`, `2 golden_apple`, and welcome broadcast. |
| `#2`–`#4` | `basic-vote` | None | `$250` and `1 diamond`. |
| `#5` | `basic-vote`, `milestone` | `basic-vote` (excludes `milestone`) | Only `milestone`: `$1,000` and `1x vote-crate` voucher. |
| `#10` | `basic-vote`, `milestone`, `mega-milestone` | `basic-vote` and `milestone` (both exclude `mega-milestone`) | Only `mega-milestone`: `$5,000` and `1x legendary-crate` voucher. |

### XaliRedeem vouchers (Paper only)

When [XaliRedeem](https://github.com/Xalitoria/xali-redeem) is installed on Paper, each `<id>: <amount>` entry under `vouchers` (with `amount > 0`) executes:

```text
xaliredeem admin give {player} <id> <amount>
```

* Voucher IDs must match `[a-z0-9_-]+`; invalid IDs are skipped with a console warning.
* If XaliRedeem is not installed, XaliVote warns at startup/reload and omits voucher commands.
* Velocity ignores `vouchers` with a warning; configure vouchers on backend Paper servers.
* XaliRedeem vouchers can also require a minimum vote count via `%xvote_votes%` (see [Placeholders](Placeholders#using-placeholders-with-xaliredeem)).

---

## Offline vote queuing and claiming

1. **Count and log**: XaliVote increments `<prefix>vote_counts` (`total = total + 1`) and inserts a row into `<prefix>vote_log` inside one SQL transaction. Concurrent votes for the same player receive sequential, distinct `vote_number` values.
2. **Deliver or queue**:
   * If the node has rewards configured (`commands` or `vouchers` non-empty) and the player is online, rewards run immediately for that `vote_number`. If the player disconnects during the database write, the vote is saved to `<prefix>votes`.
   * If the player is offline—or the node has no rewards configured (such as Velocity or a lobby)—the vote is inserted into `<prefix>votes` with its `vote_number`.
3. **Claim on join**:
   * Rewardless nodes leave `<prefix>votes` untouched when a player connects.
   * Rewarding nodes query pending rows asynchronously (case-insensitive, oldest first by `timestamp`) and delete each row individually (`DELETE ... WHERE id = ?`), granting rewards only when the delete affects `1` row. This prevents double-claiming across servers sharing a database.

---

## Vote parties

When `party.enabled: true`, every valid vote (online or offline, any service) increments `<prefix>vote_party`.

**File:** `plugins/XaliVote/config.yml`
```yaml
party:
  enabled: true
  votes: 50
  commands:
    - "give {player} diamond 2"
    - "eco give {player} 500"
  once:
    - "say Vote party #{party}! Everyone online received a gift ({votes} votes)."
```

### Trigger behavior

* **Atomic claiming**: XaliVote runs a guarded SQL update (`WHERE id = 1 AND progress >= <votes>`) that subtracts `party.votes` and increments `parties`. Only one node claims each party number even under concurrent votes.
* **`party.once` vs. `party.commands`**:
  * `party.once` runs once on the node that triggered the party (`{party}`, `{votes}`).
  * `party.commands` runs once per online, connected player whose name passes validation (`{player}`, `{party}`, `{votes}`).
* **Cross-server relay**: Behind Velocity with `proxy.enabled: true`, the triggering node sends a signed `Message.Party(number)` frame on `xalivote:main` so every other server runs `party.commands` for its online players. See [Network Setup](Network-Setup#vote-party-relay).
* **Deduplication**: Each node tracks the last 128 party numbers in memory to ignore replayed frames.
* **Lowering `party.votes`**: If `party.votes` is lowered below current `progress`, the next vote fires overdue parties up to a cap of `20` per vote.

---

## HTTP webhook voting (Paper only)

Paper includes an embedded Ktor CIO HTTP listener (`POST /vote`) for vote sites or custom tools that do not use NuVotifier.

### Configuration

**File:** `plugins/XaliVote/config.yml`
```yaml
webhook:
  enabled: true
  port: 8193          # Avoid 8192 if NuVotifier already binds it
  secret: "change-me-to-a-long-random-secret"
```

> [!WARNING]
> The webhook binds `0.0.0.0`. Always set a strong `webhook.secret` and restrict the port with a firewall. If `webhook.secret` is blank, the webhook refuses to start and rejects all requests.

### Request format and authentication

Send `POST /vote` with `Content-Type: application/json` (maximum body size: 16 KiB):

```json
{
  "username": "Steve",
  "serviceName": "example.com",
  "address": "203.0.113.5",
  "secret": "change-me-to-a-long-random-secret"
}
```

* `username`: required, 1–32 chars, must pass [username validation](#username-validation).
* `serviceName`: required, 1–64 chars.
* `address`: optional, up to 128 chars.
* **Secret** (constant-time comparison): supply via `Authorization: Bearer <secret>`, `X-Webhook-Secret: <secret>`, or the JSON `"secret"` field. If both a header and a non-empty JSON `"secret"` are sent, both must match `webhook.secret`.

Test request:

```console
user $ curl -i -X POST http://127.0.0.1:8193/vote \
         -H 'Content-Type: application/json' \
         -H 'Authorization: Bearer change-me-to-a-long-random-secret' \
         -d '{"username":"Steve","serviceName":"example.com"}'
```

| Status | Meaning |
|---|---|
| `200 OK` | Vote accepted and queued for processing. |
| `400 Bad Request` | Malformed JSON, blank `username`/`serviceName`, or field length exceeded. |
| `401 Unauthorized` | Missing or invalid secret, or `webhook.secret` is blank. |
| `413 Payload Too Large` | Body exceeds 16 KiB (`16384` bytes). |

---

## Time-bounded leaderboards

Every counted vote inserts a row into `<prefix>vote_log` with `at` (UTC epoch milliseconds) and `service_name`. Timed leaderboards are computed from this log—data is never wiped, and changing `top.time-zone` or `top.week-starts-on` applies on the next refresh.

### Supported periods

| Period | Type | Window |
|---|---|---|
| `day` | Calendar | Midnight to next midnight in `top.time-zone` (DST-aware: 23h or 25h on transitions). |
| `week` | Calendar | Current week starting at midnight on `top.week-starts-on` (default `monday`). |
| `month` | Calendar | Midnight on the 1st of the current month to the 1st of the next month. |
| `year` | Calendar | January 1 at midnight to January 1 of the next year. |
| `rolling_day` | Rolling | Last 24 hours. |
| `rolling_week` | Rolling | Last 7 days (`168` hours). |
| `rolling_month` | Rolling | Last 30 days (`720` hours). |
| `rolling_year` | Rolling | Last 365 days (`8760` hours). |
| `all` | All-time | Read directly from `<prefix>vote_counts` (`total`). |

### Caching and rollover

* **Tie-breaking**: Sorted by vote count descending, then `player_name` ascending.
* **Refresh schedule**: All 9 periods load in a single SQL pass every `top.refresh` (default `1m`, minimum `5s`), 2 seconds after a local vote (debounced), and 1 second after calendar midnight.
* **Midnight expiry**: Each cached period stores its time window in a `Snapshot`. Once midnight passes in `top.time-zone`, yesterday's snapshot expires immediately instead of displaying yesterday's leaderboard as today's.
* **XaliMenu `/vote top`**: The shipped `xalivote:top` GUI displays the `all`-time board (`xalivote:top` catalog). Use `/vote top <period> [page]` or `%xvote_top_<period>_...%` for timed periods.
