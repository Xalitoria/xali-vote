# Rewards and Parties

XaliVote uses a deterministic, pure reward engine backed by atomic SQL counters. Every valid vote updates the player's all-time count, logs the vote with a UTC timestamp, dispenses or queues rewards, and advances the vote party counter.

## Username Validation

Before any vote is counted or any console command runs, XaliVote validates the incoming username (from NuVotifier or the HTTP webhook) against:

```text
^[.*+~!-]?[A-Za-z0-9_]{3,24}$
```

This permits standard Java usernames as well as Floodgate/Geyser Bedrock prefixes (`.`, `*`, `+`, `-`, `~`, `!`). Any malformed name (such as selectors like `@a`, spaces, or MiniMessage tags) is ignored and logged without modifying the database or executing commands.

---

## Reward Rules (`rewards.yml`)

Each player's all-time vote counter starts at `1` on their first vote (`<prefix>vote_counts`, matched case-insensitively via `player_name_lower`). When vote number `n` arrives, XaliVote evaluates every entry in `rewards.yml`:

1. **Matching**: An entry matches when:
   ```text
   n >= after  AND  (n - after) % max(every, 1) == 0
   ```
   An `every` value below `1` is treated as `1` (preventing division by zero).
2. **Exclusion**: After collecting all matching entry names, any entry whose `exclude` list contains the name of another matching entry is suppressed for that vote.
3. **Dispatch**: For every remaining entry, XaliVote runs each string in `commands` (replacing `{player}` with the player's name) followed by any valid `vouchers` entries.

> [!NOTE]
> XaliVote's built-in reward engine is intentionally focused on cumulative vote counts (`after`, `every`, `exclude`, `commands`, `vouchers`). It does not include per-service reward filters, built-in random chance tables, or consecutive-day streaks. To award randomized items or crate keys, dispatch a crate/voucher command (such as XaliCrates or XaliRedeem) from `commands` or `vouchers`.

### Common Reward Recipes

```yaml
# Runs on every vote, unless a milestone or mega-milestone fires on the same vote
basic-vote:
  after: 1
  every: 1
  exclude:
    - milestone
    - mega-milestone
  commands:
    - "eco give {player} 250"
    - "give {player} diamond 1"

# One-time reward on a player's very first vote (set `every` very high)
first-vote:
  after: 1
  every: 1000000
  commands:
    - "say Welcome to voting, {player}!"
    - "give {player} golden_apple 2"

# Fires on votes 10, 15, 20, 25, ... (unless mega-milestone fires)
milestone:
  after: 10
  every: 5
  exclude:
    - mega-milestone
  commands:
    - "eco give {player} 1000"
  vouchers:
    vote-crate: 1

# Fires on votes 50, 100, 150, ... (replaces both basic-vote and milestone)
mega-milestone:
  after: 50
  every: 50
  commands:
    - "eco give {player} 5000"
  vouchers:
    legendary-crate: 1
```

### XaliRedeem Vouchers (Paper Only)

When [XaliRedeem](https://github.com/Xalitoria/xali-redeem) is installed on Paper, the `vouchers` map turns each `<id>: <amount>` entry (with `amount > 0`) into:

```text
xaliredeem admin give {player} <id> <amount>
```

* Voucher IDs must match `[a-z0-9_-]+`; invalid IDs are skipped with a console warning.
* If `rewards.yml` defines `vouchers` while XaliRedeem is not installed, XaliVote logs a warning at startup/reload and omits the vouchers.
* On **Velocity**, XaliRedeem cannot run, so `vouchers` are ignored with a warning. Configure vouchers on backend Paper servers instead.
* In the reverse direction, a XaliRedeem voucher can require a minimum vote count using XaliRedeem's `placeholder` condition with `%xvote_votes%` (see [Placeholders](Placeholders#using-placeholders-with-xaliredeem)).

---

## Offline Vote Queuing and Claiming

XaliVote guarantees that votes are never lost when players are offline or on a different server:

1. **Incrementing**: When a vote arrives, XaliVote increments `<prefix>vote_counts` directly in SQL (`total = total + 1`) and appends a row to `<prefix>vote_log` inside a transaction. Concurrent votes for the same player each receive a distinct, sequential `vote_number`.
2. **Online vs. queued**:
   * If the node has rewards configured (`commands` or `vouchers` non-empty) **and** the player is online and connected, rewards are resolved for that `vote_number` and dispatched immediately. (If the player disconnects during the database transaction, the vote is saved to `<prefix>votes` instead.)
   * If the player is offline—**or if the node has no rewards configured** (for example, a Velocity proxy or a lobby server with empty `rewards.yml`)—the vote is stored in `<prefix>votes` with its assigned `vote_number`.
3. **Claiming on join**:
   * When a player joins a server (or logs into Velocity), XaliVote runs `claim(playerName)` asynchronously.
   * **Rewardless nodes** (`commands` and `vouchers` all empty) leave `<prefix>votes` untouched so the player's pending votes remain intact until they enter a rewarding gameplay server.
   * **Rewarding nodes** fetch all pending rows for the player (case-insensitive, ordered oldest-first by `timestamp`) and delete each row individually by primary key (`DELETE ... WHERE id = ?`), claiming it only if the delete affected `1` row. This guarantees that two servers sharing a database can never double-claim a vote and newly arriving votes are never dropped.

---

## Vote Parties

When `party.enabled: true` in `config.yml`, every valid vote (whether the voter is online or offline, and regardless of vote site) advances the shared counter in `<prefix>vote_party`.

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

### How Parties Trigger

* **Atomic claiming**: XaliVote increments `progress` and executes a guarded SQL update (`WHERE id = 1 AND progress >= <votes>`), subtracting `party.votes` and incrementing `parties`. Even if multiple servers record votes simultaneously on a shared MariaDB/MySQL database, **exactly one** node claims each party number.
* **`once` vs. `commands`**:
  * `party.once` executes once on the node that completed the party, with `{party}` (party number) and `{votes}` (`party.votes`) filled in.
  * `party.commands` executes once per online, connected player whose username passes validation, with `{player}`, `{party}`, and `{votes}` filled in.
* **Cross-server broadcast**: Behind Velocity with `proxy.enabled: true`, the triggering node sends a signed `Message.Party(number)` frame over `xalivote:main` so every other server runs `party.commands` for its own online players. See [Network Setup](Network-Setup#vote-party-relay).
* **Deduplication**: Each node tracks the last 128 seen party numbers in memory so replayed frames can never double-reward players.
* **Lowering `party.votes`**: If you lower `party.votes` below the current `progress`, the next vote catches up by firing all overdue parties (capped at `20` catch-up parties per vote).

---

## HTTP Webhook Voting (Paper Only)

For vote sites or custom integrations that cannot use the NuVotifier TCP protocol, Paper includes an embedded Ktor CIO HTTP listener (`POST /vote`).

### Configuration

```yaml
webhook:
  enabled: true
  port: 8193          # Avoid 8192 if NuVotifier already binds it
  secret: "change-me-to-a-long-random-secret"
```

> [!WARNING]
> The webhook binds to `0.0.0.0` (all interfaces). Always set a strong `webhook.secret` and restrict the port with a firewall so only trusted senders can reach it. If `webhook.secret` is blank, the webhook refuses to start and rejects all requests.

### Request Format and Authentication

Send `POST /vote` with `Content-Type: application/json` (maximum body size: **16 KiB**):

```json
{
  "username": "Steve",
  "serviceName": "example.com",
  "address": "203.0.113.5",
  "secret": "change-me-to-a-long-random-secret"
}
```

* `username` (required, 1–32 chars, must also pass [username validation](#username-validation))
* `serviceName` (required, 1–64 chars)
* `address` (optional, up to 128 chars)
* **Authentication** (compared in constant time): provide the secret via any of:
  1. `Authorization: Bearer <secret>` header
  2. `X-Webhook-Secret: <secret>` header
  3. `"secret"` field in the JSON body (if a header is already supplied and `"secret"` is non-empty, both must match)

Example using `curl`:

```console
user $ curl -i -X POST http://127.0.0.1:8193/vote \
         -H 'Content-Type: application/json' \
         -H 'Authorization: Bearer change-me-to-a-long-random-secret' \
         -d '{"username":"Steve","serviceName":"example.com"}'
```

| HTTP Status | Meaning |
|---|---|
| `200 OK` | Vote accepted and queued for processing (`VoteFlow.process`). |
| `400 Bad Request` | Malformed JSON, blank `username`/`serviceName`, or field exceeds length limits. |
| `401 Unauthorized` | Missing or incorrect secret (or `webhook.secret` is blank). |
| `413 Payload Too Large` | Request body exceeds 16 KiB (`16384` bytes). |

---

## Time-Bounded Leaderboards

Every counted vote inserts a row into `<prefix>vote_log` with `at` (UTC epoch milliseconds) and `service_name`. Leaderboards are queried from that log over time windows—**nothing is ever reset**, so historical votes remain intact and changing `top.time-zone` or `top.week-starts-on` takes effect immediately on the next refresh.

### Supported Periods

| Period Key | Type | Window Definition |
|---|---|---|
| `day` | Calendar | Current calendar day from midnight to next midnight in `top.time-zone` (DST-aware: 23h or 25h on transitions). |
| `week` | Calendar | Current calendar week starting at midnight on `top.week-starts-on` (default `monday`). |
| `month` | Calendar | From midnight on the 1st of the current month to the 1st of the next month. |
| `year` | Calendar | From January 1 at midnight to January 1 of the next year. |
| `rolling_day` | Rolling | Last 24 hours ending now. |
| `rolling_week` | Rolling | Last 7 days (`168` hours) ending now. |
| `rolling_month` | Rolling | Last 30 days (`720` hours) ending now. |
| `rolling_year` | Rolling | Last 365 days (`8760` hours) ending now. |
| `all` | All-time | Read directly from `<prefix>vote_counts` (`total`). |

### Caching, Tie-Breaking, and Midnight Rollover

* **Ordering**: Voters are sorted by vote count descending, then alphabetically by `player_name` ascending.
* **In-memory snapshots**: `Board` loads all 9 periods in one single-pass SQL aggregation every `top.refresh` (default `1m`, minimum `5s`), 2 seconds after any local vote (debounced), and 1 second after calendar midnight (`clock.nextBoundary()`).
* **Expired windows**: Each cached leaderboard is wrapped in a `Snapshot(window, entries)`. If a calendar period ends before the refresh completes, `Snapshot.at()` returns empty rather than serving yesterday's leaderboard as today's.
* **XaliMenu `/vote top`**: The shipped `xalivote:top` GUI displays the `all`-time leaderboard (`xalivote:top` catalog). Use `/vote top <period> [page]` in chat or `%xvote_top_<period>_...%` placeholders for timed periods.
